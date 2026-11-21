#!/usr/bin/env python3
"""Evaluate source-timed acoustic predictions without warping to a reference score."""

import argparse
import bisect
import json
import math
import statistics
from pathlib import Path

from transcription_inventory import save_inventory

FRAME_TOLERANCE_S = 0.020
ONSET_TOLERANCE_S = 0.050
PITCH_TOLERANCE_CENTS = 50.0
OFFSET_TOLERANCE_S = 0.050
OFFSET_DURATION_RATIO = 0.2


def cents(first, second):
    return 1200.0 * math.log2(first / second)


def frequency(value):
    if value is not None and (not isinstance(value, (float, int)) or not math.isfinite(value) or value <= 0):
        raise ValueError(f"Invalid voiced frequency: {value!r}")
    return value


def frames_validated(frames):
    previous = -1.0
    for frame in frames:
        time = frame["time_s"]
        if not math.isfinite(time) or time < 0 or time <= previous:
            raise ValueError("Frame timestamps must be finite, nonnegative and strictly increasing")
        frequency(frame["hz"])
        previous = time
    return frames


def notes_validated(notes):
    for note in notes:
        start, end = note["onset_s"], note["offset_s"]
        if not math.isfinite(start) or not math.isfinite(end) or not 0 <= start < end:
            raise ValueError("Note boundaries must be finite and 0 <= onset < offset")
        if frequency(note["hz"]) is None:
            raise ValueError("Note events require a voiced pitch")
    return notes


def counts_report(matches, reference, predicted):
    precision = matches / predicted if predicted else None
    recall = matches / reference if reference else None
    return {
        "matches": matches, "reference": reference, "predicted": predicted,
        "precision": precision, "recall": recall,
        "f1": 2 * matches / (reference + predicted) if reference + predicted else None,
    }


def frame_metrics(reference, predicted):
    frames_validated(reference)
    frames_validated(predicted)
    times = [frame["time_s"] for frame in predicted]
    correct_voicing = false_voicing = missed_voicing = aligned = 0
    pitch_errors = []
    pitch_matches = octave_errors = 0
    supported_predictions = set()
    for frame in reference:
        time = frame["time_s"]
        index = bisect.bisect_left(times, time)
        indices = [candidate for candidate in (index - 1, index) if 0 <= candidate < len(times)]
        nearest = min(indices, key=lambda candidate: abs(times[candidate] - time)) if indices else None
        observed = None
        if nearest is not None and abs(times[nearest] - time) <= FRAME_TOLERANCE_S:
            observed = predicted[nearest]["hz"]
            aligned += 1
            supported_predictions.add(nearest)
        target = frame["hz"]
        if target is not None:
            if observed is None:
                missed_voicing += 1
            else:
                correct_voicing += 1
                error = abs(cents(observed, target))
                pitch_errors.append(error)
                pitch_matches += error <= PITCH_TOLERANCE_CENTS
                octave_errors += abs(error - 1200) <= PITCH_TOLERANCE_CENTS
        elif observed is not None:
            false_voicing += 1
    voiced_reference = correct_voicing + missed_voicing
    known_unvoiced = sum(frame["hz"] is None for frame in reference)
    voicing = counts_report(correct_voicing, voiced_reference, correct_voicing + false_voicing)
    if not known_unvoiced:
        voicing["precision"] = voicing["f1"] = None
    return {
        "voicing": voicing,
        "reference_scope": "supplied_timestamps_only; omitted times unknown",
        "resampling": "nearest_prediction_within_20ms; different grids may reuse samples",
        "distinct_prediction_frames_supported": len(supported_predictions),
        "unvoiced_reference_frames": known_unvoiced,
        "reference_frames": len(reference), "time_supported_frames": aligned,
        "false_voiced_frames": false_voicing, "missed_voiced_frames": missed_voicing,
        "paired_voiced_frames": len(pitch_errors), "pitch_matches": pitch_matches,
        "raw_pitch_accuracy": pitch_matches / voiced_reference if voiced_reference else None,
        "conditional_mean_absolute_cents": statistics.mean(pitch_errors) if pitch_errors else None,
        "octave_error_frames": octave_errors,
    }


def note_metrics(reference, predicted, with_offsets):
    notes_validated(reference)
    notes_validated(predicted)
    candidates = []
    for target in reference:
        edges = []
        for index, observed in enumerate(predicted):
            if abs(cents(observed["hz"], target["hz"])) > PITCH_TOLERANCE_CENTS:
                continue
            if abs(observed["onset_s"] - target["onset_s"]) > ONSET_TOLERANCE_S + 1e-12:
                continue
            tolerance = max(OFFSET_TOLERANCE_S, OFFSET_DURATION_RATIO * (target["offset_s"] - target["onset_s"]))
            if with_offsets and abs(observed["offset_s"] - target["offset_s"]) > tolerance + 1e-12:
                continue
            edges.append(index)
        candidates.append(sorted(edges, key=lambda index: abs(predicted[index]["onset_s"] - target["onset_s"])))
    matched = {}

    def augment(target_index, visited):
        for predicted_index in candidates[target_index]:
            if predicted_index in visited:
                continue
            visited.add(predicted_index)
            if predicted_index not in matched or augment(matched[predicted_index], visited):
                matched[predicted_index] = target_index
                return True
        return False

    for index in range(len(reference)):
        augment(index, set())
    onset_residuals = [predicted[p]["onset_s"] - reference[r]["onset_s"] for p, r in matched.items()]
    offset_residuals = [predicted[p]["offset_s"] - reference[r]["offset_s"] for p, r in matched.items()]
    return {
        **counts_report(len(matched), len(reference), len(predicted)),
        "false_positives": len(predicted) - len(matched), "false_negatives": len(reference) - len(matched),
        "conditional_onset_mae_s": statistics.mean(map(abs, onset_residuals)) if matched else None,
        "conditional_offset_mae_s": statistics.mean(map(abs, offset_residuals)) if matched else None,
    }


def notes_from_frames(frames, duration_s, confirmation_frames=6):
    """A score-free semitone-run baseline, not the production shakuhachi mapper."""
    frames_validated(frames)
    if confirmation_frames < 1 or duration_s <= 0:
        raise ValueError("Positive duration and confirmation frame count required")
    boundaries = []
    current = pending = None
    run = 0
    pending_time = 0.0
    for frame in frames:
        hz = frame["hz"]
        key = round(69 + 12 * math.log2(hz / 440)) if hz else None
        if key == current:
            pending, run = None, 0
            continue
        if key != pending or run == 0:
            pending, run, pending_time = key, 1, frame["time_s"]
        else:
            run += 1
        if run >= confirmation_frames:
            boundaries.append((min(pending_time, duration_s), key))
            current, pending, run = key, None, 0
    notes = []
    for index, boundary in enumerate(boundaries):
        start, key = boundary
        end = boundaries[index + 1][0] if index + 1 < len(boundaries) else duration_s
        if key is None or end <= start:
            continue
        pitches = [frame["hz"] for frame in frames if start <= frame["time_s"] < end and frame["hz"] is not None]
        if pitches:
            notes.append({"onset_s": start, "offset_s": end, "hz": statistics.median(pitches)})
    return notes


def evaluate(record, prediction):
    if record["id"] != prediction["id"] or record["audio_sha256"] != prediction["audio_sha256"]:
        raise ValueError("Prediction identity/audio hash does not match the frozen reference")
    frames = frames_validated(prediction["frames"])
    if not math.isfinite(prediction["duration_s"]) or prediction["duration_s"] <= 0:
        raise ValueError("Prediction duration must be positive and finite")
    if not math.isfinite(prediction["runtime_s"]) or prediction["runtime_s"] < 0:
        raise ValueError("Prediction runtime must be nonnegative and finite")
    if frames and frames[-1]["time_s"] > prediction["duration_s"]:
        raise ValueError("Prediction frames extend beyond the decoded duration")
    notes = prediction.get("notes")
    if notes is None:
        notes = notes_from_frames(frames, prediction["duration_s"])
    notes_validated(notes)
    if any(note["offset_s"] > prediction["duration_s"] for note in notes):
        raise ValueError("Prediction notes extend beyond the decoded duration")
    reference = record["reference"]
    result = {
        "id": record["id"], "dataset": record["dataset"], "split": record["split"], "group": record["group"],
        "runtime_s": prediction["runtime_s"], "duration_s": prediction["duration_s"],
        "note_timing": reference["note_timing"],
        "decoder": prediction.get("decoder", "six_frame_semitone_runs"),
        "frame_metrics": frame_metrics(reference["frames"], frames) if reference["frames"] is not None else None,
        "notes_onset": note_metrics(reference["notes"], notes, False) if reference["notes"] is not None else None,
        "notes_onset_offset": note_metrics(reference["notes"], notes, True) if reference["notes"] is not None else None,
        "recording_id": record.get("recording_id", record["id"]),
        "exploratory_subset": record.get("exploratory_subset", False),
        "label_limitations": record.get("label_limitations", []),
    }
    nominal = record.get("nominal_pitch_hz")
    if nominal:
        interval = record.get("command_interval", {"onset_s": 0.0, "offset_s": 3.0})
        pitches = [frame["hz"] for frame in frames if interval["onset_s"] <= frame["time_s"] < interval["offset_s"] and frame["hz"]]
        result["nominal_pitch_diagnostic"] = {
            "median_cents_from_midi_command": cents(statistics.median(pitches), nominal) if pitches else None,
            "voiced_frames_in_command_interval": len(pitches), "is_acoustic_ground_truth": False,
        }
    return result


def jsonl(path):
    with Path(path).open(encoding="utf-8") as stream:
        rows = [json.loads(line) for line in stream if line.strip()]
    ids = [row["id"] for row in rows]
    if len(ids) != len(set(ids)):
        raise ValueError(f"Duplicate record IDs in {path}")
    return rows


def run(manifest, predictions):
    records = jsonl(manifest)
    observed = {row["id"]: row for row in jsonl(predictions)}
    if set(observed) != {row["id"] for row in records}:
        raise ValueError("Predictions must cover exactly the frozen manifest IDs")
    if not records:
        raise ValueError("Cannot evaluate an empty manifest")
    results = [evaluate(row, observed[row["id"]]) for row in records]
    aggregate = {}
    for field in ("notes_onset", "notes_onset_offset"):
        metrics = [row[field] for row in results if row[field] is not None]
        aggregate[field] = counts_report(sum(row["matches"] for row in metrics), sum(row["reference"] for row in metrics), sum(row["predicted"] for row in metrics))
    frame_rows = [row["frame_metrics"] for row in results if row["frame_metrics"] is not None]
    voiced_reference = sum(row["voicing"]["reference"] for row in frame_rows)
    paired_voiced = sum(row["paired_voiced_frames"] for row in frame_rows)
    aggregate["frames"] = {
        "reference_frames": sum(row["reference_frames"] for row in frame_rows),
        "voicing": counts_report(
            sum(row["voicing"]["matches"] for row in frame_rows),
            voiced_reference,
            sum(row["voicing"]["predicted"] for row in frame_rows),
        ),
        "paired_voiced_frames": paired_voiced,
        "raw_pitch_accuracy": sum(row["pitch_matches"] for row in frame_rows) / voiced_reference if voiced_reference else None,
        "conditional_mean_absolute_cents": (
            sum((row["conditional_mean_absolute_cents"] or 0) * row["paired_voiced_frames"] for row in frame_rows) / paired_voiced
            if paired_voiced else None
        ),
        "octave_error_frames": sum(row["octave_error_frames"] for row in frame_rows),
        "unvoiced_reference_frames": sum(row["unvoiced_reference_frames"] for row in frame_rows),
        "reference_scope": "supplied_timestamps_only; omitted times unknown",
    }
    if not aggregate["frames"]["unvoiced_reference_frames"]:
        aggregate["frames"]["voicing"]["precision"] = None
        aggregate["frames"]["voicing"]["f1"] = None
    return {
        "schema_version": 1, "alignment": "none_source_time_only", "records": results,
        "tolerances": {"frame_s": FRAME_TOLERANCE_S, "onset_s": ONSET_TOLERANCE_S, "pitch_cents": PITCH_TOLERANCE_CENTS, "offset_floor_s": OFFSET_TOLERANCE_S, "offset_duration_ratio": OFFSET_DURATION_RATIO},
        "aggregate": aggregate, "total_runtime_s": sum(row["runtime_s"] for row in results),
        "total_audio_s": sum(row["duration_s"] for row in results),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--predictions", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = run(args.manifest, args.predictions)
    save_inventory(result, args.output, Path(__file__).resolve().parents[1])
    print(json.dumps({"records": len(result["records"]), **result["aggregate"], "runtime_s": result["total_runtime_s"]}))


if __name__ == "__main__":
    main()
