#!/usr/bin/env python3
"""Offline weak voicing targets; timed public references are audit-only inputs."""
import argparse
from collections import Counter
import json
import math
from pathlib import Path

import numpy as np

from transcription_align import align_audio_score
from transcription_teachers import private_output, read_audio, source_rms

BOUNDARY_GUARD_S = 0.08
MATCH_TOLERANCE_S = 0.01
PITCH_AGREEMENT_CENTS = 35.0
QUIET_RMS = 0.001
MINIMUM_QUIET_RUN_S = 0.24


def align_pitch_only_score(samples, sample_rate, midi_pitches):
    """Align ordered identities using uniform dummy durations, never label times.

    Repeated identities remain separate events. For public-label-derived pitches,
    this is score-pitch assistance, not an independent written-score evaluation.
    """
    if any(isinstance(pitch, bool) or not isinstance(pitch, int) or not 0 <= pitch <= 127
           for pitch in midi_pitches):
        raise ValueError("Pitch-only score requires integer MIDI identities, not timed note rows")
    score = [{"midi_pitch": pitch, "onset_s": float(index), "offset_s": float(index + 1)}
             for index, pitch in enumerate(midi_pitches)]
    return align_audio_score(samples, sample_rate, score)


def _clock(rows, label):
    times = np.asarray([row["time_s"] for row in rows], dtype=float)
    if (not np.all(np.isfinite(times)) or np.any(times < 0)
            or (len(times) > 1 and np.any(np.diff(times) <= 0))):
        raise ValueError(f"{label} requires a finite increasing source clock")
    for row in rows:
        hz = row["hz"]
        if hz is not None and (not math.isfinite(hz) or hz <= 0):
            raise ValueError(f"{label} frequency must be positive or explicit null")
    return times


def _nearest(times, time):
    index = int(np.searchsorted(times, time))
    candidates = [i for i in (index - 1, index) if 0 <= i < len(times)]
    if not candidates:
        return None
    index = min(candidates, key=lambda i: (abs(times[i] - time), i))
    return index if abs(times[index] - time) <= MATCH_TOLERANCE_S + 1e-12 else None


def _cents(left, right):
    return abs(1200.0 * math.log2(left / right))


def make_targets(alignment_method, pyin_frames, teacher_frames, samples, sample_rate):
    """Return (rows, metadata) on untouched pYIN centers, without reference timing.

    alignment_method is the complete repeat_edit_score_graph method from
    align_audio_score. Only its best path is considered; a rejected or transposed
    best path cannot be rescued by choosing a more convenient alternative.
    pitch_hz always retains source pYIN, even for unknown targets.
    """
    if alignment_method.get("method") != "repeat_edit_score_graph":
        raise ValueError("Weak positives require repeat/edit alignment, not ordinary DTW")
    samples = np.asarray(samples)
    if (samples.ndim != 1 or sample_rate <= 0 or not math.isfinite(sample_rate)
            or not np.all(np.isfinite(samples))):
        raise ValueError("Expected finite mono source samples and positive sample rate")
    times = _clock(pyin_frames, "pYIN")
    teacher_times = _clock(teacher_frames, "teacher")
    duration = len(samples) / sample_rate
    if (len(times) and times[-1] >= duration) or (len(teacher_times) and teacher_times[-1] >= duration):
        raise ValueError("Frame centers must be inside source audio")
    paths = alignment_method.get("paths", [])
    path = min(paths, key=lambda candidate: candidate["cost"]) if paths else None
    intervals = path.get("intervals", []) if path else []
    boundaries = sorted({float(interval[key]) for interval in intervals for key in ("onset_s", "offset_s")})
    for interval in intervals:
        if not 0 <= interval["onset_s"] < interval["offset_s"] <= duration + 1e-9:
            raise ValueError("Alignment interval lies outside source audio")
    usable = bool(path and path.get("accepted") and path.get("transposition_semitones") == 0)
    rms = source_rms(samples, sample_rate, times) if len(times) else []
    rows, quiet_candidates = [], []
    for index, (frame, time, amplitude) in enumerate(zip(pyin_frames, times, rms)):
        time = float(time)
        row = {"time_s": time, "target": None, "weight": 0.0,
               "reason": "unqualified_or_unmatched_alignment", "pitch_hz": frame["hz"]}
        rows.append(row)
        teacher_index = _nearest(teacher_times, time)
        boundary_index = int(np.searchsorted(boundaries, time))
        near_boundary = any(abs(time - boundaries[i]) <= BOUNDARY_GUARD_S + 1e-12
                            for i in (boundary_index - 1, boundary_index) if 0 <= i < len(boundaries))
        if near_boundary:
            row["reason"] = "alignment_boundary_unknown"
            quiet_candidates.append(False)
            continue
        if teacher_index is None:
            row["reason"] = "missing_teacher_clock"
            quiet_candidates.append(False)
            continue
        teacher = teacher_frames[teacher_index]
        # Silence requires independent acoustic quiet AND both unvoiced estimates.
        # Score omissions/rejections alone never create negative labels.
        quiet_candidates.append(frame["hz"] is None and teacher["hz"] is None
                                and amplitude < QUIET_RMS
                                and teacher.get("source_rms", math.inf) < QUIET_RMS
                                and teacher.get("raw_confidence", teacher.get("confidence", 1.0)) < 0.21)
        if not usable:
            row["reason"] = "rejected_or_transposed_alignment"
            continue
        eligible = [interval for interval in intervals
                    if interval.get("weak_target_eligible") and interval.get("operation") == "match"
                    and interval["onset_s"] + BOUNDARY_GUARD_S < time
                    and time < interval["offset_s"] - BOUNDARY_GUARD_S]
        if len(eligible) != 1:
            row["reason"] = "ambiguous_or_unqualified_interval"
            continue
        if frame["hz"] is None or teacher["hz"] is None:
            row["reason"] = "teacher_voicing_disagreement_or_abstention"
            continue
        score_hz = 440.0 * 2.0 ** ((eligible[0]["midi_pitch"] - 69.0) / 12.0)
        if (_cents(frame["hz"], teacher["hz"]) > PITCH_AGREEMENT_CENTS
                or _cents(frame["hz"], score_hz) > PITCH_AGREEMENT_CENTS
                or _cents(teacher["hz"], score_hz) > PITCH_AGREEMENT_CENTS):
            row["reason"] = "pitch_identity_or_deviation_unknown"
            continue
        row.update(target=1, weight=1.0, reason="qualified_core_two_teacher_pitch_agreement")
    start = 0
    while start < len(rows):
        if not quiet_candidates[start]:
            start += 1
            continue
        end = start + 1
        while (end < len(rows) and quiet_candidates[end]
               and times[end] - times[end - 1] <= 2 * MATCH_TOLERANCE_S + 1e-12):
            end += 1
        if times[end - 1] - times[start] >= MINIMUM_QUIET_RUN_S - 1e-12:
            for index in range(start, end):
                if (times[index] - times[start] >= BOUNDARY_GUARD_S - 1e-12
                        and times[end - 1] - times[index] >= BOUNDARY_GUARD_S - 1e-12):
                    rows[index].update(target=0, weight=1.0, reason="sustained_quiet_two_unvoiced_teachers")
        start = end
    counts = Counter("unknown" if row["target"] is None else str(row["target"]) for row in rows)
    metadata = {"schema_version": 1, "task": "weak_voicing_only", "reference_timing_consulted": False,
                "clock": "original pYIN source centers; nearest teacher within10ms; no warping",
                "pitch_policy": "pitch_hz is untouched pYIN; never score snapped or transposed",
                "boundary_guard_s": BOUNDARY_GUARD_S, "pitch_agreement_cents": PITCH_AGREEMENT_CENTS,
                "minimum_quiet_run_s": MINIMUM_QUIET_RUN_S, "quiet_rms": QUIET_RMS,
                "best_path_accepted": bool(path and path.get("accepted")),
                "best_path_transposition_semitones": path.get("transposition_semitones") if path else None,
                "alignment_rejection_reasons": path.get("rejection_reasons", []) if path else ["no_path"],
                "counts": {key: counts[key] for key in ("0", "1", "unknown")},
                "reason_counts": dict(Counter(row["reason"] for row in rows)),
                "labelled_frame_fraction": sum(row["target"] is not None for row in rows) / len(rows) if rows else None,
                "weights": "unit engineering confidence masks, not calibrated probabilities"}
    return rows, metadata


def audit_targets(targets, reference_frames):
    """Audit after generation; sparse omissions are unknown, explicit null Hz unvoiced.

    Target-grid precision and reference-grid coverage have separate denominators.
    Both match nearest original source centers within 10ms, without score warping.
    Pitch correctness (50 cents) is distinct from positive voicing correctness.
    """
    target_times = _clock([{"time_s": row["time_s"], "hz": row["pitch_hz"]} for row in targets], "targets")
    references = reference_frames if reference_frames is not None else []
    ref_times = _clock(references, "references")
    counts = Counter()
    for row in targets:
        if row["target"] not in (None, 0, 1) or (row["target"] is None and row["weight"] != 0):
            raise ValueError("Unknown target requires zero weight; labels must be0/1/null")
        counts["target_frames"] += 1
        counts["unknown_target_frames"] += row["target"] is None
        index = _nearest(ref_times, row["time_s"])
        if index is None:
            counts["unmatched_reference_target_frames"] += 1
            counts["labelled_without_reference"] += row["target"] is not None
            continue
        counts["matched_target_frames"] += 1
        if row["target"] is None:
            counts["matched_unknown_target_frames"] += 1
            continue
        voiced = references[index]["hz"] is not None
        label = "positive" if row["target"] == 1 else "negative"
        counts[label + "_audited"] += 1
        counts[label + "_voicing_correct"] += voiced == bool(row["target"])
        if row["target"] == 1 and voiced:
            counts["positive_voiced_pitch_denominator"] += 1
            counts["positive_pitch_correct_50c"] += (row["pitch_hz"] is not None
                                                    and _cents(row["pitch_hz"], references[index]["hz"]) <= 50)
    for reference in references:
        counts["reference_frames"] += 1
        counts["voiced_reference_frames"] += reference["hz"] is not None
        index = _nearest(target_times, reference["time_s"])
        if index is not None:
            counts["reference_frames_with_target_clock"] += 1
            if targets[index]["target"] is not None:
                counts["labelled_reference_frames"] += 1
                counts["labelled_voiced_reference_frames"] += reference["hz"] is not None
    def ratio(numerator, denominator):
        return counts[numerator] / counts[denominator] if counts[denominator] else None
    names = ("target_frames", "unknown_target_frames", "unmatched_reference_target_frames", "labelled_without_reference",
             "matched_target_frames", "matched_unknown_target_frames", "positive_audited", "negative_audited",
             "positive_voicing_correct", "negative_voicing_correct", "positive_voiced_pitch_denominator",
             "positive_pitch_correct_50c", "reference_frames", "voiced_reference_frames",
             "reference_frames_with_target_clock", "labelled_reference_frames", "labelled_voiced_reference_frames")
    return {"schema_version": 1, "matching": "nearest10ms original source clocks; omissions unknown; no time warping",
            "counts": {name: counts[name] for name in names},
            "positive_voicing_precision": ratio("positive_voicing_correct", "positive_audited"),
            "negative_voicing_precision": ratio("negative_voicing_correct", "negative_audited"),
            "positive_pitch_precision_50c_given_voiced": ratio("positive_pitch_correct_50c", "positive_voiced_pitch_denominator"),
            "reference_label_coverage": ratio("labelled_reference_frames", "reference_frames"),
            "voiced_reference_label_coverage": ratio("labelled_voiced_reference_frames", "voiced_reference_frames"),
            "label_limitations": "public audio-derived references, not new manual truth; sparse unvoiced coverage is unavailable"}


def _records(path):
    with Path(path).open(encoding="utf-8") as stream:
        rows = [json.loads(line) for line in stream if line.strip()]
    if not rows or len({row["id"] for row in rows}) != len(rows):
        raise ValueError("Expected nonempty unique record IDs")
    return {row["id"]: row for row in rows}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    generate = commands.add_parser("generate", help="Reference timing is forbidden here")
    for name in ("requests", "alignments", "pyin", "teacher", "output"):
        generate.add_argument("--" + name, required=True, type=Path)
    audit = commands.add_parser("audit", help="Separate post-generation reference audit")
    for name in ("targets", "reference-manifest", "output"):
        audit.add_argument("--" + name, required=True, type=Path)
    args = parser.parse_args()
    if args.command == "generate":
        requests, alignments, pyin, teacher = (_records(getattr(args, name))
                                               for name in ("requests", "alignments", "pyin", "teacher"))
        if not (requests.keys() == alignments.keys() == pyin.keys() == teacher.keys()):
            raise ValueError("Generation inputs must have identical IDs")
        with private_output(args.output) as stream:
            for identity, request in requests.items():
                if set(request) - {"id", "audio", "audio_sha256"}:
                    raise ValueError("Generation requests must contain only id/audio/audio_sha256, never timed references")
                if any(rows[identity]["audio_sha256"] != request["audio_sha256"] for rows in (alignments, pyin, teacher)):
                    raise ValueError("Generation source hashes disagree")
                samples, rate = read_audio(request)
                methods = alignments[identity]["alignment"]["methods"]
                method = next(row for row in methods if row["method"] == "repeat_edit_score_graph")
                targets, metadata = make_targets(method, pyin[identity]["frames"], teacher[identity]["frames"], samples, rate)
                for field in ("score_provenance", "usage"):
                    if field in alignments[identity]:
                        metadata[field] = alignments[identity][field]
                stream.write(json.dumps({"id": identity, "audio_sha256": request["audio_sha256"],
                                         "targets": targets, "metadata": metadata}, allow_nan=False) + "\n")
    else:
        targets, references = _records(args.targets), _records(args.reference_manifest)
        if targets.keys() != references.keys():
            raise ValueError("Audit identities must match references")
        reports = []
        for identity, row in targets.items():
            if row["audio_sha256"] != references[identity]["audio_sha256"]:
                raise ValueError("Audit source hashes disagree")
            reports.append({"id": identity, "audit": audit_targets(row["targets"], references[identity]["reference"]["frames"])})
        with private_output(args.output) as stream:
            json.dump({"schema_version": 1, "records": reports}, stream, allow_nan=False, indent=2)


if __name__ == "__main__":
    main()
