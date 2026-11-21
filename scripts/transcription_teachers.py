#!/usr/bin/env python3
"""Export score-free pretrained acoustic teachers on their centered source clock.

CPU only, four Torch threads by default. Thresholds are predeclared, not fitted:
PESTO confidence >= 0.5; CREPE periodicity >= 0.21 (upstream speech example).
Both additionally require centered 64 ms source-audio RMS >= -60 dBFS.
These are operational abstention rules, not calibrated probabilities.
"""

import argparse
import collections
import importlib.metadata
import json
import math
import os
from pathlib import Path
import time
import typing

from transcription_inventory import sha256
from transcription_resources import process_peak_rss_bytes

PESTO_HASH = "16c32e06ddd950e3e4866dfa3c7f8a87c4988f8adf43e57977b189f031f26f3e"
THRESHOLDS = {"pesto": 0.5, "crepe": 0.21}
REPO = Path(__file__).resolve().parents[1]
SOURCES = {
    "pesto": "https://github.com/SonyCSLParis/pesto",
    "crepe": "https://github.com/maxrmorrison/torchcrepe",
}


def verify_audio(record):
    path = Path(record["audio"])
    if not path.is_absolute():
        raise ValueError("Manifest audio paths must be absolute")
    if sha256(path) != record["audio_sha256"]:
        raise ValueError(f"Audio SHA256 mismatch: {record['id']}")
    return path


def read_audio(record):
    import numpy as np
    import soundfile as sf

    path = verify_audio(record)
    audio, sr = sf.read(path, dtype="float32", always_2d=True)
    if sr <= 0 or len(audio) == 0 or not np.isfinite(audio).all():
        raise ValueError("Audio must have finite samples and positive duration")
    return audio.mean(axis=1), sr


def centered_times(count, hop, sample_rate, duration_s):
    """Keep native centers strictly inside the source; never stretch time."""
    if count <= 0 or hop <= 0 or sample_rate <= 0 or not math.isfinite(duration_s) or duration_s <= 0:
        raise ValueError("Invalid native clock or empty teacher coverage")
    times = [i * hop / sample_rate for i in range(count)]
    kept = [t for t in times if t < duration_s]
    step = hop / sample_rate
    # A missing final native center is an inference error, not unvoiced audio.
    if not kept or duration_s - kept[-1] > step + 1e-9:
        raise ValueError("Teacher does not cover the complete source duration")
    # Center padding can add one endpoint, not arbitrary excess frames.
    if times[-1] > duration_s + step + 1e-9:
        raise ValueError("Teacher has excessive padded coverage")
    return kept


def source_rms(audio, sample_rate, times):
    import numpy as np

    energy = np.concatenate(([0.0], np.cumsum(np.square(audio, dtype=np.float64))))
    radius = max(1, round(0.032 * sample_rate))
    values = []
    for t in times:
        center = round(t * sample_rate)
        lo, hi = max(0, center - radius), min(len(audio), center + radius)
        values.append(math.sqrt(max(0.0, float(energy[hi] - energy[lo])) / (hi - lo)))
    return values


def export_frames(pitches, confidence, times, rms, threshold):
    if len(pitches) != len(confidence) or len(times) != len(rms) or len(times) > len(pitches):
        raise ValueError("Mismatched teacher frame arrays")
    frames = []
    previous = -1.0
    for t, hz, conf, amplitude in zip(times, pitches, confidence, rms):
        t, hz, conf, amplitude = map(float, (t, hz, conf, amplitude))
        if (not all(math.isfinite(x) for x in (t, hz, conf, amplitude))
                or hz <= 0 or not 0 <= conf <= 1 or amplitude < 0 or t <= previous):
            raise ValueError("Invalid teacher frame values or clock")
        reasons = []
        if amplitude < 0.001:
            reasons.append("silence")
        if conf < threshold:
            reasons.append("low_confidence")
        frames.append({"time_s": t, "hz": None if reasons else hz,
                       "confidence": conf, "raw_hz": hz, "raw_confidence": conf,
                       "source_rms": amplitude, "abstention": reasons})
        previous = t
    return frames


def safe_pesto(torch, checkpoint):
    """Use restricted unpickling, never PESTO's weights_only=False loader.

    This exact bundled checkpoint contains OmegaConf configuration containers.
    Only their inspected data classes (no resolvers/functions) are allowlisted;
    a byte hash pin is checked before deserialization. No unsafe retry exists.
    """
    from omegaconf import DictConfig, ListConfig, OmegaConf
    from omegaconf.base import ContainerMetadata, Metadata
    from omegaconf.nodes import AnyNode
    from pesto.data import Preprocessor
    from pesto.model import PESTO, Resnet1d

    if sha256(checkpoint) != PESTO_HASH:
        raise ValueError("Unrecognized PESTO checkpoint bytes")
    allowed = [DictConfig, ListConfig, ContainerMetadata, Metadata, AnyNode,
               typing.Any, list, dict, int, collections.defaultdict]
    with torch.serialization.safe_globals(allowed):
        state = torch.load(checkpoint, map_location="cpu", weights_only=True)
    def plain(value):
        return OmegaConf.to_container(value, resolve=False) if OmegaConf.is_config(value) else value
    params, hcqt = plain(state["hparams"]), plain(state["hcqt_params"])
    model = PESTO(Resnet1d(**plain(params["encoder"])),
                  preprocessor=Preprocessor(hop_size=10.0, **hcqt),
                  crop_kwargs=plain(params["pitch_shift"]), reduction="alwa")
    # No kernels exist yet; all learned checkpoint keys must match exactly.
    model.load_state_dict(state["state_dict"], strict=True)
    return model.eval()


def load_teacher(teacher, threads):
    import torch

    torch.set_num_threads(threads)
    torch.set_num_interop_threads(1)
    torch.manual_seed(0)
    if teacher == "pesto":
        import pesto
        package = pesto
        checkpoint = Path(pesto.__file__).parent / "weights" / "mir-1k_g7.ckpt"
        model = safe_pesto(torch, checkpoint)
    else:
        import torchcrepe
        package = torchcrepe
        checkpoint = Path(torchcrepe.__file__).parent / "assets" / "full.pth"
        torchcrepe.load.model("cpu", "full")
        model = torchcrepe.infer.model
    metadata = {
        "teacher": teacher, "model": "mir-1k_g7" if teacher == "pesto" else "full",
        "checkpoint_sha256": sha256(checkpoint), "checkpoint_file": checkpoint.name,
        "source": SOURCES[teacher], "device": "cpu", "torch_threads": threads,
        "package_version": importlib.metadata.version("pesto-pitch" if teacher == "pesto" else "torchcrepe"),
        "torch_version": torch.__version__,
        "dependencies": {name: importlib.metadata.version(name) for name in
                         ("torchaudio", "numpy", "scipy", "soundfile")},
        "license": "LGPL-3.0" if teacher == "pesto" else "MIT",
        "license_source": SOURCES[teacher] + ("/blob/master/LICENSE.md" if teacher == "pesto" else "/blob/master/LICENSE"),
        "checkpoint_license_note": "Bundled upstream weights; repository license stated, no separately verified checkpoint grant.",
        "checkpoint_loading": ("Pinned bundled bytes; weights_only=True with inspected OmegaConf data-class allowlist; no unsafe fallback or arbitrary checkpoint path."
                               if teacher == "pesto" else "Installed torchcrepe loader; PyTorch restricted weights-only loading, no unsafe override."),
        "training_datasets_reported": ["MIR-1K"] if teacher == "pesto" else
            ["MIR-1K", "Bach10", "RWC-Synth", "MedleyDB", "MDB-STEM-Synth", "NSynth"],
        "training_source": (SOURCES[teacher] if teacher == "pesto" else "https://github.com/marl/crepe") + "/blob/master/README.md",
        "training_overlap": "GuitarSet is not listed in upstream training datasets; omission is not proof of no recording/performer overlap. MIR-1K overlaps both teachers; Bach10, MedleyDB and NSynth overlap CREPE training.",
        "decoder": "alwa" if teacher == "pesto" else "weighted_argmax; no Viterbi",
        "confidence_threshold": THRESHOLDS[teacher], "silence_rms_dbfs": -60,
        "silence_window_s": 0.064, "silence_edge_policy": "clip window to source, no padded samples",
        "threshold_policy": "Predeclared, not fitted to reference labels; PESTO 0.5 operational cutoff; CREPE 0.21 upstream speech example, no smoothing.",
        "clock": "Native centered frames starting at zero; integer native hop near 10 ms; centers >= source duration trimmed; no score warp.",
        "rss_caveat": "Linux current-exec VmHWM KiB, includes imports/model/setup and previous records; unavailable elsewhere. Not inherited pre-exec ru_maxrss, per-record allocation or device memory.",
        "inference_inputs": "SHA256-verified source mono waveform and sample rate only; no reference labels/scores",
    }
    metadata["package_source_sha256"] = {
        p.name: sha256(p) for p in sorted(Path(package.__file__).parent.glob("*.py"))
    }
    return torch, package, model, metadata


def predict(torch, package, model, teacher, audio, sample_rate):
    tensor = torch.from_numpy(audio)
    with torch.inference_mode():
        if teacher == "pesto":
            pitch, conf, _ = model(tensor, sr=sample_rate, convert_to_freq=True, return_activations=False)
            hop, clock_rate = int(10.0 * sample_rate / 1000 + 0.5), sample_rate
        else:
            # Explicit 16k resampling avoids torchcrepe's source-hop integer
            # truncation (e.g. 22050 Hz -> 159 rather than 160 native samples).
            tensor = tensor.unsqueeze(0)
            if sample_rate != 16000:
                tensor = package.resample(tensor, sample_rate)
            pitch, conf = package.predict(tensor, 16000, hop_length=160,
                fmin=50.0, fmax=2006.0, model="full",
                decoder=package.decode.weighted_argmax, return_periodicity=True,
                batch_size=256, device="cpu", pad=True)
            hop, clock_rate = 160, 16000
    return pitch.reshape(-1).cpu().tolist(), conf.reshape(-1).cpu().tolist(), hop, clock_rate


def private_output(path):
    path = Path(path).resolve()
    if path.is_relative_to(REPO):
        raise ValueError("Private predictions must be outside the repository")
    path.parent.mkdir(parents=True, exist_ok=True)
    descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    return os.fdopen(descriptor, "w", encoding="utf-8")


def run(manifest, teacher, output, threads=4):
    if threads <= 0:
        raise ValueError("Threads must be positive")
    # Strip labels before creating the inference loop, retaining identity only.
    with Path(manifest).open(encoding="utf-8") as stream:
        records = [{k: row[k] for k in ("id", "audio", "audio_sha256")}
                   for line in stream if line.strip() for row in [json.loads(line)]]
    if not records or len({r["id"] for r in records}) != len(records):
        raise ValueError("Manifest must contain unique nonempty records")
    with private_output(output) as stream:
        setup_start = time.perf_counter()
        torch, package, model, metadata = load_teacher(teacher, threads)
        import_setup_s = time.perf_counter() - setup_start
        for index, record in enumerate(records):
            start = time.perf_counter()
            audio, sample_rate = read_audio(record)
            duration = len(audio) / sample_rate
            setup_start = time.perf_counter()
            if teacher == "pesto" and model.preprocessor.hcqt_sr != sample_rate:
                model.preprocessor.hcqt_sr = sample_rate
                model.preprocessor._reset_hcqt_kernels()
            kernel_setup_s = time.perf_counter() - setup_start
            pitches, conf, hop, clock_rate = predict(torch, package, model, teacher, audio, sample_rate)
            times = centered_times(len(pitches), hop, clock_rate, duration)
            frames = export_frames(pitches, conf, times, source_rms(audio, sample_rate, times), THRESHOLDS[teacher])
            peak_rss = process_peak_rss_bytes()
            row = {"id": record["id"], "audio_sha256": record["audio_sha256"],
                   "sample_rate": sample_rate, "duration_s": duration,
                   "runtime_s": time.perf_counter() - start - kernel_setup_s,
                   "setup_s": kernel_setup_s + (import_setup_s if index == 0 else 0.0),
                   "process_peak_rss_kib": peak_rss // 1024 if peak_rss is not None else None,
                   "native_hop_samples": hop, "native_sample_rate": clock_rate,
                   "frames": frames, "teacher_metadata": metadata}
            stream.write(json.dumps(row, allow_nan=False, separators=(",", ":")) + "\n")
            stream.flush()
    return len(records)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--teacher", required=True, choices=("pesto", "crepe"))
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--threads", type=int, default=4)
    args = parser.parse_args()
    count = run(args.manifest, args.teacher, args.output, args.threads)
    print(json.dumps({"records": count, "teacher": args.teacher, "output": str(args.output)}))


if __name__ == "__main__":
    main()
