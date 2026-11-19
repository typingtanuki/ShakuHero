#!/usr/bin/env python3
"""Create isolated, identical desktop drafts for a paired annotation workflow trial."""

import argparse
import hashlib
import json
import math
import struct
import wave
from pathlib import Path

RATE = 16000
DURATION_MS = 3000
PITCH_HZ = {"RO": 293.66, "TSU": 349.23, "RE": 392.0}
CASES = {
    "short-note": (
        [(650, 1100, "RO"), (1100, 1240, "TSU"), (1240, 1810, "RE")],
        [(650, 1240, "RO"), (1240, 1810, "RE")],
    ),
    "repeated-note": (
        [(650, 1210, "TSU"), (1210, 1810, "TSU")],
        [(650, 1810, "TSU")],
    ),
    "false-rest": (
        [(650, 1100, "RO"), (1100, 1460, "TSU"), (1460, 1810, "RE")],
        [(650, 1100, "RO"), (1100, 1460, None), (1460, 1810, "RE")],
    ),
}


def write_audio(path, reference):
    samples = bytearray(DURATION_MS * RATE // 1000 * 2)
    for start_ms, end_ms, label in reference:
        start = start_ms * RATE // 1000
        size = (end_ms - start_ms) * RATE // 1000
        for index in range(size):
            phase = math.tau * PITCH_HZ[label] * index / RATE
            envelope = min(1.0, index / (RATE * 0.015), (size - 1 - index) / (RATE * 0.025))
            sample = round(12000 * envelope * (math.sin(phase) + 0.15 * math.sin(2 * phase)))
            struct.pack_into("<h", samples, (start + index) * 2, sample)
    with wave.open(str(path), "wb") as output:
        output.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        output.writeframes(samples)


def draft_events(events):
    spans = [(0, events[0][0], None), *events, (events[-1][1], DURATION_MS, None)]
    return [
        {
            "startMs": start,
            "endMs": end,
            "note": None if label is None else {
                "note": label,
                "register": "OTSU",
                "noteDuration": max(1, ((end - start) * 80 + 7500) // 15000),
                "measuredDurationMs": end - start,
            },
        }
        for start, end, label in spans
    ]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="A new output directory, outside the repository")
    root = parser.parse_args().output.resolve()
    if root.is_relative_to(Path(__file__).resolve().parents[1]):
        parser.error("output must be outside the repository")
    root.mkdir(mode=0o700)
    with (root / "review-results.csv").open("w", encoding="utf-8") as results:
        results.write("reviewer,case,build,order,active_seconds,actions,correction_matches,undo_matches\n")
    for case, (reference, initial) in CASES.items():
        case_root = root / case
        case_root.mkdir()
        audio = case_root / "source.wav"
        write_audio(audio, reference)
        events = draft_events(initial)
        draft = {
            "id": "draft_review_trial",
            "title": f"Review trial: {case}",
            "audioPath": str(audio),
            "sourceFingerprint": hashlib.sha256(audio.read_bytes()).hexdigest(),
            "durationMs": DURATION_MS,
            "leadingSilenceMs": initial[0][0],
            "bpm": 80,
            "length": "L_1_8",
            "generatedEvents": events,
            "reviewedEvents": events,
            "pitchContour": [],
            "updatedAtEpochMs": 1,
        }
        (case_root / "reference.json").write_text(json.dumps(draft_events(reference), indent=2) + "\n", encoding="utf-8")
        for build in ("baseline", "revised"):
            home = case_root / build
            storage = home / ".shaku-hero" / "audio-annotation-drafts"
            storage.mkdir(parents=True)
            (storage / "draft_review_trial.json").write_text(json.dumps(draft) + "\n", encoding="utf-8")
            (home / "review.init.gradle").write_text(
                'gradle.projectsEvaluated {\n'
                '    rootProject.project(":composeApp").tasks.named("run", JavaExec) {\n'
                '        systemProperty("user.home", gradle.startParameter.initScripts[0].parent)\n'
                '    }\n'
                '}\n',
                encoding="utf-8",
            )
    print(root)


if __name__ == "__main__":
    main()
