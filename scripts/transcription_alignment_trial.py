#!/usr/bin/env python3
"""Blind timing trials on exact procedural events and existing public references."""
import argparse
import json
import math
import os
from pathlib import Path

import numpy as np
import soundfile as sf

from transcription_align import align_audio_score
from transcription_evaluate import jsonl, note_metrics
from transcription_inventory import save_inventory, sha256
from transcription_alignment_io import REPO


def note_predictions(path, qualified):
    events = {}
    for interval in path["intervals"]:
        key = (interval["score_index"], interval["visit"])
        events.setdefault(key, []).append(interval)
    result = []
    for spans in events.values():
        if qualified and not all(span["weak_target_eligible"] for span in spans):
            continue
        result.append({"onset_s": min(span["onset_s"] for span in spans),
                       "offset_s": max(span["offset_s"] for span in spans),
                       "hz": 440 * 2 ** ((spans[0]["midi_pitch"] - 69) / 12)})
    return sorted(result, key=lambda note: note["onset_s"])


def grade(reference, alignment):
    result = []
    for method in alignment["methods"]:
        path = method["paths"][0]
        result.append({"method": method["method"], "accepted": path["accepted"],
                       "qualified_score_fraction": path["qualified_score_fraction"],
                       "qualified_active_audio_fraction": path["qualified_active_audio_fraction"],
                       "unqualified_source_seconds": alignment["source_duration_s"] - path["qualified_source_seconds"],
                       "transposition_semitones": path["transposition_semitones"], "reasons": path["rejection_reasons"],
                       "raw_onset": note_metrics(reference, note_predictions(path, False), False),
                       "raw_onset_offset": note_metrics(reference, note_predictions(path, False), True),
                       "qualified_onset": note_metrics(reference, note_predictions(path, True), False),
                       "qualified_onset_offset": note_metrics(reference, note_predictions(path, True), True),
                       "runtime_s": method["runtime_s"]})
    return result


def controls(root):
    pitches = [62, 65, 65, 69, 67, 64]
    score = [{"onset_s": index * 0.45, "offset_s": (index + 1) * 0.45, "midi_pitch": pitch} for index, pitch in enumerate(pitches)]
    cases = []
    for name in ("rubato_tuning", "double_pass_rest", "performance_edits", "unrelated_score", "noise"):
        events = []
        at = 0.24
        for visit in range(2 if name == "double_pass_rest" else 1):
            for index, pitch in enumerate(pitches):
                length = [0.32, 0.55, 0.23, 0.44, 0.63, 0.36][index]
                if name == "performance_edits" and index == 1:
                    continue
                if name == "performance_edits" and index == 3:
                    events.append({"onset_s": at, "offset_s": at + 0.17, "midi_pitch": 71, "score_index": None, "visit": visit + 1})
                    at += 0.23
                played = pitch + (3 if name == "rubato_tuning" else 0)
                if name == "performance_edits" and index == 4:
                    played += 1
                events.append({"onset_s": at, "offset_s": at + length, "midi_pitch": played, "score_index": index, "visit": visit + 1})
                at += length + 0.08
            if visit == 0 and name == "double_pass_rest":
                at = events[-1]["offset_s"] + 5.0
        duration = at + 0.2
        rate = 16000
        clock = np.arange(round(duration * rate)) / rate
        samples = np.zeros(len(clock))
        reference = []
        if name == "noise":
            samples = np.random.default_rng(3601).normal(0, 0.04, len(clock))
        else:
            for event in events:
                onset, offset = event["onset_s"], event["offset_s"]
                hz = 440 * 2 ** ((event["midi_pitch"] - 69) / 12) * (2 ** (25 / 1200) if name == "rubato_tuning" else 1)
                active = (clock >= onset) & (clock < offset)
                local = clock[active] - onset
                envelope = np.minimum(np.minimum(local / 0.012, (offset - onset - local) / 0.016), 1).clip(0, 1)
                phase = 2 * math.pi * hz * local
                samples[active] += 0.25 * envelope * (np.sin(phase) + 0.3 * np.sin(2 * phase) + 0.12 * np.sin(3 * phase))
                reference.append({"onset_s": onset, "offset_s": offset, "hz": hz})
        path = root / (name + ".wav")
        descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        os.close(descriptor)
        sf.write(path, samples, rate, subtype="PCM_16")
        used_score = score
        if name == "unrelated_score":
            used_score = [dict(note, midi_pitch=48 if index % 2 == 0 else 60) for index, note in enumerate(score)]
        cases.append({"id": name, "audio": path, "score": used_score, "reference": reference,
                      "injected_events_for_grading_only": events, "expected_rejection": name in ("noise", "unrelated_score")})
    return cases


def run(root, public_manifest=None):
    root = Path(root).resolve()
    if root.is_relative_to(REPO):
        raise ValueError("Trial audio/reports must stay outside repository")
    root.mkdir(mode=0o700, parents=True, exist_ok=False)
    summaries = []
    cases = controls(root)
    if public_manifest:
        for row in jsonl(public_manifest):
            if row["reference"]["notes"] is None or not row["reference"]["notes"]:
                continue
            reference = row["reference"]["notes"]
            # Content is supplied like a known score. All performed timing is hidden.
            score = [{"onset_s": index * 0.45, "offset_s": (index + 1) * 0.45,
                      "midi_pitch": round(69 + 12 * math.log2(note["hz"] / 440))} for index, note in enumerate(reference)]
            cases.append({"id": row["id"], "audio": Path(row["audio"]), "audio_sha256": row["audio_sha256"],
                          "score": score, "reference": reference, "public_reference": row,
                          "limit": "same-recording public annotation pitch-order proxy, uniform nominal score timing; not independent source MIDI"})
    for index, case in enumerate(cases):
        if case.get("audio_sha256") and sha256(case["audio"]) != case["audio_sha256"]:
            raise ValueError("Public audio no longer matches frozen hash")
        samples, rate = sf.read(case["audio"], dtype="float64", always_2d=True)
        # No reference times or injected paths are passed into either aligner.
        alignment = align_audio_score(samples, rate, case["score"])
        result = {"case": {**case, "audio": str(case["audio"])}, "alignment": alignment,
                  "metrics": grade(case["reference"], alignment)}
        save_inventory(result, root / f"case-{index:02d}.json", REPO)
        summaries.append({"id": case["id"], "expected_rejection": case.get("expected_rejection"), "metrics": result["metrics"]})
        print(json.dumps(summaries[-1]), flush=True)
    save_inventory({"schema_version": 1, "cases": summaries,
                    "grading": "full references, raw and qualified predictions separately; no evaluation warp",
                    "public_manifest_sha256": sha256(public_manifest) if public_manifest else None,
                    "limitations": "Controlled event commands are not human acoustic labels. Public proxy supplies pitch order, never performed timing. One public recording/six string channels is exploratory, not six independent performances."}, root / "summary.json", REPO)
    return summaries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output-dir", required=True, type=Path)
    parser.add_argument("--public-manifest", type=Path)
    arguments = parser.parse_args()
    run(arguments.output_dir, arguments.public_manifest)


if __name__ == "__main__":
    main()
