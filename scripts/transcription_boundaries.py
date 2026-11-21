#!/usr/bin/env python3
"""Score-free source-time boundary ablations over unchanged acoustic F0 frames.

The constants below are fixed engineering priors, not fitted to reference labels.
An event always needs supplied voiced F0; energy/flux alone cannot create one.
"""

import argparse
import bisect
import json
import math
import os
from pathlib import Path
import statistics
import time

from transcription_evaluate import frames_validated, jsonl, notes_validated
from transcription_inventory import sha256
from transcription_resources import process_peak_rss_bytes


CONSTANTS = {
    "feature_window_s": 0.030,
    "feature_step_s": 0.010,
    "energy_floor_rms": 1e-7,
    "relative_energy_floor": 0.001,
    "attack_context_s": 0.040,
    "attack_flux": 0.18,
    "attack_energy_ratio": 1.40,
    "strong_flux": 0.60,
    "strong_flux_energy_ratio": 1.10,
    "reattack_refractory_s": 0.045,
    "pitch_change_cents": 85.0,
    "pitch_confirmation_s": 0.020,
    "pitch_context_s": 0.200,
    "attack_release_s": 0.020,
    "duration_attack_s": 0.030,
    "duration_release_s": 0.035,
    "release_energy_ratio": 0.12,
    "maximum_frame_gap_s": 0.040,
}


def extract_features(samples, sample_rate, step_s=0.01):
    """Return centered 30-ms Hann spectral-flux and rectangular RMS features.

    Input is mono (samples,) or (samples, channels), in linear amplitude units.
    Centers lie at integer source samples, including sample zero; zero padding
    at the edges never shifts the source clock. Flux is positive magnitude
    difference divided by the preceding spectrum's L1 energy, clipped at 2.
    Dependencies are deliberately lazy so importing the decoder needs no ML stack.
    """
    import numpy as np

    if not math.isfinite(sample_rate) or sample_rate <= 0:
        raise ValueError("Positive sample rate required")
    if not math.isfinite(step_s) or step_s <= 0:
        raise ValueError("Positive feature step required")
    audio = np.asarray(samples, dtype=np.float64)
    if audio.ndim == 2 and audio.shape[1]:
        audio = audio.mean(axis=1)
    if audio.ndim != 1 or not np.isfinite(audio).all():
        raise ValueError("Finite mono or sample-major multichannel audio required")
    if not audio.size:
        return []
    hop = max(1, round(sample_rate * step_s))
    half = max(1, round(sample_rate * CONSTANTS["feature_window_s"] / 2))
    width = 2 * half + 1
    window = np.hanning(width)
    padded = np.pad(audio, (half, half))
    previous = None
    features = []
    for center in range(0, len(audio), hop):
        segment = padded[center:center + width]
        spectrum = np.abs(np.fft.rfft(segment * window))
        flux = 0.0 if previous is None else min(
            2.0, float(np.maximum(spectrum - previous, 0).sum()) / max(float(previous.sum()), 1e-12)
        )
        features.append({"time_s": center / sample_rate,
                         "rms": float(np.sqrt(np.mean(segment * segment))), "flux": flux})
        previous = spectrum
    return features


def decoder_metadata(mode):
    """Describe the frozen priors and evidence scope without accessing a reference."""
    if mode not in ("attack", "duration"):
        raise ValueError("Boundary mode must be attack or duration")
    return {
        "mode": mode, "version": 1, "constants": dict(CONSTANTS),
        "pitch": "median supplied supported F0; no quantization or reference input",
        "clock": "source-centered samples; F0 cells bounded by adjacent midpoints",
        "duration_prior": "bounded attack/release evidence; no minimum event duration",
    }


def _feature_evidence(features, duration_s):
    previous = -1.0
    times, energies, fluxes = [], [], []
    for feature in features:
        stamp, rms, flux = (feature[key] for key in ("time_s", "rms", "flux"))
        if (not all(math.isfinite(value) for value in (stamp, rms, flux))
                or stamp < 0 or stamp <= previous or stamp > duration_s or rms < 0 or flux < 0):
            raise ValueError("Features require ordered source times and finite nonnegative energy/flux")
        times.append(stamp)
        energies.append(rms)
        fluxes.append(flux)
        previous = stamp
    attacks = []
    for index, stamp in enumerate(times):
        left = bisect.bisect_left(times, stamp - CONSTANTS["attack_context_s"])
        context = energies[left:index]
        if not context:
            continue
        prior = max(statistics.median(context), CONSTANTS["energy_floor_rms"])
        ratio = energies[index] / prior
        evidence = (
            fluxes[index] >= CONSTANTS["attack_flux"] and ratio >= CONSTANTS["attack_energy_ratio"]
        ) or (
            fluxes[index] >= CONSTANTS["strong_flux"] and ratio >= CONSTANTS["strong_flux_energy_ratio"]
        )
        # Keep one local flux maximum, not each rising-energy analysis frame.
        before = fluxes[index - 1] if index else -1
        after = fluxes[index + 1] if index + 1 < len(times) else -1
        if evidence and fluxes[index] > before and fluxes[index] >= after:
            attacks.append(stamp)
    return times, energies, attacks


def decode_notes(frames, features, duration_s, mode):
    """Decode notes without altering any frame F0 or consulting score labels.

    Attack mode independently closes on sustained unvoicing/energy loss and
    splits on energy-supported spectral attacks or persistent raw-pitch changes.
    Duration mode explicitly traverses attack/sustain/release: a 30-ms attack
    prior and 35-ms release grace are soft, overridden by new attacks, pitch
    changes, or strong silence. Even one supported frame can form a short note.
    Both modes ignore sub-threshold pitch excursions (including ordinary
    vibrato), bridge only short unsupported dropouts, and backdate confirmed
    releases/pitch transitions instead of adding confirmation latency.
    """
    decoder_metadata(mode)
    frames_validated(frames)
    if not math.isfinite(duration_s) or duration_s <= 0:
        raise ValueError("Positive finite source duration required")
    if any(frame["time_s"] > duration_s for frame in frames):
        raise ValueError("Frame outside source duration")
    times, energies, attacks = _feature_evidence(features, duration_s)
    if not frames or not times:
        return []
    spacings = [b["time_s"] - a["time_s"] for a, b in zip(frames, frames[1:])]
    hop = min(statistics.median(spacings), CONSTANTS["maximum_frame_gap_s"]) if spacings else CONSTANTS["feature_step_s"]
    floor = max(CONSTANTS["energy_floor_rms"], max(energies) * CONSTANTS["relative_energy_floor"])
    release_hold = CONSTANTS["duration_release_s" if mode == "duration" else "attack_release_s"]
    notes = []
    current = None
    pending = []
    release_start = None
    release_from = "rest"
    state = "rest"
    previous_stamp = None
    last_attack = -math.inf

    def emit(end):
        if current is None:
            return
        end = min(duration_s, end)
        if current["start"] < end and current["support"]:
            notes.append({"onset_s": max(0.0, current["start"]), "offset_s": end,
                          "hz": statistics.median(point["hz"] for point in current["support"])})

    for index, frame in enumerate(frames):
        stamp = frame["time_s"]
        left = max(0.0, stamp - hop / 2)
        right = min(duration_s, stamp + hop / 2)
        if index and stamp - frames[index - 1]["time_s"] <= CONSTANTS["maximum_frame_gap_s"]:
            left = (stamp + frames[index - 1]["time_s"]) / 2
        if index + 1 < len(frames) and frames[index + 1]["time_s"] - stamp <= CONSTANTS["maximum_frame_gap_s"]:
            right = min(duration_s, (stamp + frames[index + 1]["time_s"]) / 2)
        feature_index = bisect.bisect_left(times, stamp)
        if feature_index == len(times) or (feature_index and stamp - times[feature_index - 1] <= times[feature_index] - stamp):
            feature_index -= 1
        rms = energies[feature_index]
        support = frame["hz"] is not None and rms > floor and right > left
        # A gap in the provided frame clock is unknown, not sustained voicing.
        if current is not None and previous_stamp is not None and stamp - previous_stamp > CONSTANTS["maximum_frame_gap_s"]:
            emit(current["end"])
            current, pending, release_start, state = None, [], None, "rest"
        previous_stamp = stamp
        attack_index = bisect.bisect_left(attacks, left)
        attack_time = attacks[attack_index] if attack_index < len(attacks) and attacks[attack_index] < right else None
        fresh_attack = attack_time is not None and attack_time - last_attack >= CONSTANTS["reattack_refractory_s"]
        if current is not None:
            recent_energy = statistics.median(point["rms"] for point in current["support"][-7:])
            strong_release = rms <= max(floor, recent_energy * CONSTANTS["release_energy_ratio"])
        else:
            strong_release = False
        if not support or strong_release:
            if current is not None:
                if release_start is None:
                    release_start = left
                    release_from = state
                state = "release"
                # Interrupted attacks get less grace than established sustain,
                # but neither state rejects a short event. Silence overrides both.
                hold = release_hold
                if mode == "duration" and release_from == "attack":
                    hold = CONSTANTS["attack_release_s"]
                if strong_release or right - release_start >= hold - 1e-9:
                    emit(release_start)
                    current, pending, release_start, state = None, [], None, "rest"
            continue
        point = {"hz": frame["hz"], "rms": rms, "left": left, "right": right}
        if current is None:
            current = {"start": left, "end": right, "support": [point]}
            pending, release_start, state = [], None, "attack"
            last_attack = attack_time if fresh_attack else left
            continue
        # An energetic attack after a dropout is a new event, not a bridged rest.
        if release_start is not None and fresh_attack:
            emit(release_start)
            current = {"start": left, "end": right, "support": [point]}
            pending, release_start, state = [], None, "attack"
            last_attack = attack_time
            continue
        release_start = None
        if state == "release":
            state = "sustain"
        context_start = bisect.bisect_left(
            current["support"], stamp - CONSTANTS["pitch_context_s"], key=lambda item: item["right"]
        )
        baseline = statistics.median(item["hz"] for item in current["support"][context_start:])
        changed = abs(1200 * math.log2(frame["hz"] / baseline)) >= CONSTANTS["pitch_change_cents"]
        if changed:
            # Opposite-direction excursions are not a consistent new pitch.
            if pending and (pending[0]["hz"] - baseline) * (frame["hz"] - baseline) <= 0:
                current["support"].extend(pending)
                pending = []
            pending.append(point)
        elif pending:
            current["support"].extend(pending)
            pending = []
        confirmed_pitch = bool(pending) and right - pending[0]["left"] >= CONSTANTS["pitch_confirmation_s"] - 1e-9
        # Independent attacks and pitch changes may interrupt the attack prior.
        if fresh_attack or confirmed_pitch:
            boundary = pending[0]["left"] if confirmed_pitch else max(current["start"], attack_time)
            emit(boundary)
            new_support = pending if confirmed_pitch else [point]
            current = {"start": boundary, "end": right, "support": new_support}
            pending, state = [], "attack"
            last_attack = attack_time if fresh_attack else boundary
        else:
            if not changed:
                current["support"].append(point)
            current["end"] = right
            attack_prior = CONSTANTS["duration_attack_s"] if mode == "duration" else 0.0
            if right - current["start"] >= attack_prior:
                state = "sustain"
    if current is not None:
        current["support"].extend(pending)
        emit(release_start if release_start is not None else current["end"])
    notes_validated(notes)
    return notes


def attach_notes(manifest, predictions, mode):
    """Hash-check audio, retain frozen F0, and measure this added processing stage."""
    import soundfile as sf

    decoder_metadata(mode)
    records = jsonl(manifest)
    observed = {row["id"]: row for row in jsonl(predictions)}
    if not records or set(observed) != {record["id"] for record in records}:
        raise ValueError("Predictions must cover a nonempty frozen manifest exactly")
    results = []
    for record in records:
        start = time.perf_counter()
        prediction = observed[record["id"]]
        audio_path = Path(record["audio"])
        if not audio_path.is_absolute():
            raise ValueError("Manifest audio paths must be absolute")
        if prediction["audio_sha256"] != record["audio_sha256"] or sha256(audio_path) != record["audio_sha256"]:
            raise ValueError(f"Audio hash mismatch for {record['id']}")
        samples, sample_rate = sf.read(audio_path, dtype="float64", always_2d=True)
        duration_s = len(samples) / sample_rate
        if (prediction["sample_rate"] != sample_rate
                or not math.isfinite(prediction["duration_s"])
                or abs(prediction["duration_s"] - duration_s) > 1 / sample_rate):
            raise ValueError("Prediction and decoded audio source clocks differ")
        runtime = prediction["runtime_s"]
        if not math.isfinite(runtime) or runtime < 0:
            raise ValueError("Finite nonnegative prediction runtime required")
        notes = decode_notes(prediction["frames"], extract_features(samples, sample_rate), duration_s, mode)
        added = time.perf_counter() - start
        peak = process_peak_rss_bytes()
        result = dict(prediction)
        result.update(notes=notes, runtime_s=runtime + added, boundary_decoder={
            **decoder_metadata(mode), "runtime_s": added,
            "runtime_scope": "per-record hash verification, audio decoding, feature extraction and boundary decoding, including first-use feature dependency initialization; excludes JSONL I/O and soundfile import",
            "peak_rss_bytes": peak,
            "peak_rss_scope": "Linux current-exec VmHWM, including prior records/dependencies; unavailable elsewhere, not inherited pre-exec ru_maxrss or incremental stage allocation",
        })
        results.append(result)
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--predictions", required=True, type=Path)
    parser.add_argument("--mode", required=True, choices=("attack", "duration"))
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    output = args.output.resolve()
    repo = Path(__file__).resolve().parents[1]
    if output.is_relative_to(repo):
        raise ValueError("Private predictions must be outside the repository")
    if output.exists():
        raise FileExistsError(output)
    results = attach_notes(args.manifest, args.predictions, args.mode)
    output.parent.mkdir(parents=True, exist_ok=True)
    # JSONL rather than save_inventory's JSON object, with the same private,
    # exclusive-create convention. Never overwrite another frozen experiment.
    descriptor = os.open(output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
        for result in results:
            stream.write(json.dumps(result, allow_nan=False, sort_keys=True) + "\n")
    print(json.dumps({"records": len(results), "mode": args.mode, "output": str(output)}))


if __name__ == "__main__":
    main()
