#!/usr/bin/env python3
"""Original procedural acoustic diagnostics, not real-instrument ground truth."""
import argparse
import hashlib
import json
import math
import os
from pathlib import Path


def create(root):
    import numpy as np
    import soundfile as sf

    root = Path(root).resolve()
    if root.is_relative_to(Path(__file__).resolve().parents[1]):
        raise ValueError("Probe audio must stay outside repository")
    root.mkdir(mode=0o700, parents=True, exist_ok=False)
    sample_rate, duration = 44100, 1.3
    clock = np.arange(round(sample_rate * duration)) / sample_rate
    cases = [
        ("vibrato", [(0.15, 1.1, 443.7)], 30.0, False, False),
        ("reattack", [(0.15, 0.45, 443.7), (0.49, 0.85, 443.7)], 0.0, False, False),
        ("short", [(0.12, 0.19, 523.25), (0.28, 0.65, 443.7)], 0.0, False, False),
        ("breath_rest", [(0.1, 0.35, 443.7), (0.7, 1.05, 493.88)], 0.0, True, False),
        ("bend", [(0.15, 1.1, 443.7)], 0.0, False, True),
        ("noise_only", [], 0.0, True, False),
    ]
    records = []
    for case_index, case in enumerate(cases):
        name, notes, vibrato, breath, bend = case
        samples = np.zeros(len(clock))
        target = np.zeros(len(clock))
        for onset, offset, hz in notes:
            active = (clock >= onset) & (clock < offset)
            local = clock[active] - onset
            cents = vibrato * np.sin(2 * math.pi * 5.2 * local)
            if bend:
                cents += 70 * np.sin(2 * math.pi * local / (offset - onset))
            frequency = hz * np.exp2(cents / 1200)
            phase = 2 * math.pi * np.cumsum(frequency) / sample_rate
            envelope = np.minimum(np.minimum(local / 0.008, (offset - onset - local) / 0.012), 1).clip(0, 1)
            samples[active] += 0.3 * envelope * (np.sin(phase) + 0.24 * np.sin(2 * phase) + 0.1 * np.sin(3 * phase))
            target[active] = frequency
        if breath:
            random = np.random.default_rng(3500 + case_index)
            active = (clock >= 0.42) & (clock < 0.6)
            samples[active] += 0.035 * random.standard_normal(active.sum()) * np.sin(math.pi * (clock[active] - 0.42) / 0.18)
        path = root / (name + ".wav")
        # Create exclusively with private permissions before libsndfile opens it.
        descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        os.close(descriptor)
        sf.write(path, samples, sample_rate, subtype="PCM_16")
        frames = []
        for time in np.arange(0.005, duration, 0.01):
            hz = target[min(round(float(time) * sample_rate), len(target) - 1)]
            frames.append({"time_s": float(time), "hz": float(hz) if hz > 0 else None})
        records.append({"id": "probe:" + name, "recording_id": name, "dataset": "procedural-diagnostic", "version": "1",
                        "source": "scripts/transcription_probes.py", "license": "original procedural signals; no third-party audio",
                        "split": "test", "group": "procedural-diagnostic:" + name, "audio": str(path),
                        "audio_sha256": hashlib.sha256(path.read_bytes()).hexdigest(), "duration_s": len(samples) / sample_rate,
                        "exploratory_subset": True, "diagnostic_class": name,
                        "reference": {"frames": frames, "notes": [{"onset_s": onset, "offset_s": offset, "hz": hz} for onset, offset, hz in notes],
                                      "note_timing": "exact procedural event commands; not human acoustic boundaries"},
                        "label_limitations": ["Toy harmonic/noise signals, not independent real instruments or a training corpus.",
                                              "Bend note target is nominal center pitch; continuous frames retain actual generated F0."]})
    manifest = root / "manifest.jsonl"
    with manifest.open("x", encoding="utf-8") as stream:
        os.chmod(manifest, 0o600)
        for record in records:
            stream.write(json.dumps(record, allow_nan=False) + "\n")
    return manifest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output-dir", required=True, type=Path)
    arguments = parser.parse_args()
    print(create(arguments.output_dir))


if __name__ == "__main__":
    main()
