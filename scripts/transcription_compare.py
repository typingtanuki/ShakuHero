#!/usr/bin/env python3
"""Paired score-free teacher and fixed-pitch boundary comparisons."""
import argparse
import hashlib
import json
import math
import random
import statistics
from collections import defaultdict
from pathlib import Path

from transcription_evaluate import evaluate, jsonl, note_metrics, notes_from_frames
from transcription_inventory import save_inventory


def events(prediction):
    supplied = prediction.get("notes")
    return supplied if supplied is not None else notes_from_frames(prediction["frames"], prediction["duration_s"])


def fixed_boundary_pitches(boundaries, frames):
    """Missing teacher voicing abstains; all retained intervals remain unchanged."""
    result = []
    for note in boundaries:
        pitches = [frame["hz"] for frame in frames if note["onset_s"] <= frame["time_s"] < note["offset_s"] and frame["hz"] is not None]
        if pitches:
            result.append(dict(note, hz=statistics.median(pitches)))
    return result


def subsets(reference, predicted):
    if reference["notes"] is None:
        return None
    notes = reference["notes"]
    short = [note for note in notes if note["offset_s"] - note["onset_s"] < 0.15]
    repeated = []
    for index in range(1, len(notes)):
        before, note = notes[index - 1], notes[index]
        if 0 <= note["onset_s"] - before["offset_s"] <= 0.25 and abs(1200 * math.log2(note["hz"] / before["hz"])) <= 50:
            repeated.append(note)
    result = {"scope": "each target subset matched independently, one-to-one; no subset precision claim"}
    for name, targets in (("short_under_150ms", short), ("same_pitch_reattack", repeated)):
        metric = note_metrics(targets, predicted, False)
        result[name] = {"matches": metric["matches"], "reference": len(targets), "recall": metric["recall"]}
    return result


def score(record, prediction, notes=None):
    candidate = prediction if notes is None else dict(prediction, notes=notes)
    result = evaluate(record, candidate)
    result["event_subsets"] = subsets(record["reference"], events(candidate))
    reference_frames = record["reference"]["frames"]
    if reference_frames is not None:
        unvoiced = [frame for frame in reference_frames if frame["hz"] is None]
        event_notes = events(candidate)
        result["event_rest_coverage"] = {
            "annotated_unvoiced_frames": len(unvoiced),
            "falsely_covered_frames": sum(any(note["onset_s"] <= frame["time_s"] < note["offset_s"] for note in event_notes) for frame in unvoiced),
            "scope": "supplied unvoiced timestamps only",
        }
    frame = result["frame_metrics"]
    if frame is not None:
        denominator = frame["unvoiced_reference_frames"]
        result["annotated_unvoiced_specificity"] = 1 - frame["false_voiced_frames"] / denominator if denominator else None
    return result


def summary(rows):
    result = {}
    for name in ("notes_onset", "notes_onset_offset"):
        metrics = [row[name] for row in rows if row[name] is not None]
        matches = sum(row["matches"] for row in metrics)
        reference = sum(row["reference"] for row in metrics)
        predicted = sum(row["predicted"] for row in metrics)
        result[name + "_f1"] = 2 * matches / (reference + predicted) if reference + predicted else None
        result[name + "_counts"] = {"matches": matches, "reference": reference, "predicted": predicted}
    frames = [row["frame_metrics"] for row in rows if row["frame_metrics"] is not None]
    voiced = sum(row["voicing"]["reference"] for row in frames)
    result["raw_pitch_accuracy"] = sum(row["pitch_matches"] for row in frames) / voiced if voiced else None
    result["octave_error_frames"] = sum(row["octave_error_frames"] for row in frames)
    result["missed_voiced_frames"] = sum(row["missed_voiced_frames"] for row in frames)
    result["false_voiced_frames"] = sum(row["false_voiced_frames"] for row in frames)
    unvoiced = sum(row["unvoiced_reference_frames"] for row in frames)
    result["annotated_unvoiced_frames"] = unvoiced
    result["annotated_unvoiced_specificity"] = 1 - result["false_voiced_frames"] / unvoiced if unvoiced else None
    result["runtime_s"] = sum(row["runtime_s"] for row in rows)
    result["event_subsets"] = {}
    for name in ("short_under_150ms", "same_pitch_reattack"):
        subsets_ = [row["event_subsets"][name] for row in rows if row["event_subsets"] is not None]
        matches = sum(row["matches"] for row in subsets_)
        count = sum(row["reference"] for row in subsets_)
        result["event_subsets"][name] = {"matches": matches, "reference": count, "recall": matches / count if count else None}
    rest = [row["event_rest_coverage"] for row in rows if "event_rest_coverage" in row]
    rest_count = sum(row["annotated_unvoiced_frames"] for row in rest)
    falsely_covered = sum(row["falsely_covered_frames"] for row in rest)
    result["event_rest_coverage"] = {"annotated_unvoiced_frames": rest_count, "falsely_covered_frames": falsely_covered,
                                     "specificity": 1 - falsely_covered / rest_count if rest_count else None}
    return result


def delta(before, after):
    return {name: after[name] - before[name] if before[name] is not None and after[name] is not None else None
            for name in ("raw_pitch_accuracy", "notes_onset_f1", "notes_onset_offset_f1", "annotated_unvoiced_specificity", "runtime_s")}


def uncertainty(group_deltas):
    """Bootstrap connected groups, never individual channels/crops."""
    output = {}
    for metric in ("raw_pitch_accuracy", "notes_onset_f1", "notes_onset_offset_f1"):
        values = [row[metric] for row in group_deltas if row[metric] is not None]
        if len(values) < 2:
            output[metric] = {"groups": len(values), "interval_95": None, "reason": "fewer than two independent groups"}
            continue
        random_ = random.Random(3501)
        means = sorted(statistics.mean(random_.choices(values, k=len(values))) for _ in range(2000))
        output[metric] = {"groups": len(values), "mean_group_delta": statistics.mean(values), "interval_95": [means[49], means[1949]],
                          "scope": "exploratory percentile bootstrap of connected-group macro deltas"}
    return output


def compare(manifest, baseline_path, candidate_path, kind):
    references = jsonl(manifest)
    baseline = {row["id"]: row for row in jsonl(baseline_path)}
    candidate = {row["id"]: row for row in jsonl(candidate_path)}
    ids = {row["id"] for row in references}
    if set(baseline) != ids or set(candidate) != ids:
        raise ValueError("Comparison coverage must exactly match frozen manifest")
    before, after = [], []
    grouped = defaultdict(lambda: {"before": [], "after": []})
    recordings = defaultdict(lambda: {"before": [], "after": []})
    for record in references:
        old, new = baseline[record["id"]], candidate[record["id"]]
        if old["duration_s"] != new["duration_s"] or old["audio_sha256"] != new["audio_sha256"]:
            raise ValueError("Paired predictions differ in source hash or decoded duration")
        if kind == "boundary" and old["frames"] != new["frames"]:
            raise ValueError("Boundary ablation must hold every pitch frame fixed")
        old_score = score(record, old)
        # Frame metrics need no segmentation; event metrics use identical baseline intervals.
        new_notes = fixed_boundary_pitches(events(old), new["frames"]) if kind == "pitch" else None
        new_score = score(record, new, new_notes)
        before.append(old_score)
        after.append(new_score)
        for collection, key in ((grouped, record["group"]), (recordings, record["dataset"] + ":" + record.get("recording_id", record["id"]))):
            collection[key]["before"].append(old_score)
            collection[key]["after"].append(new_score)
    def paired(collection):
        return [{"id": key, "channels_or_variants": len(rows["before"]), "baseline": summary(rows["before"]),
                 "candidate": summary(rows["after"]), "delta": delta(summary(rows["before"]), summary(rows["after"]))}
                for key, rows in sorted(collection.items())]
    group_rows = paired(grouped)
    real_groups = {record["group"] for record in references if record["dataset"] != "procedural-diagnostic"}
    return {"kind": kind, "segmentation": "baseline_intervals_unchanged; unvoiced teacher intervals abstain" if kind == "pitch" else "candidate_events; baseline_F0_unchanged",
            "baseline": summary(before), "candidate": summary(after), "delta": delta(summary(before), summary(after)),
            "per_recording": paired(recordings), "per_group": group_rows,
            "uncertainty": uncertainty([row["delta"] for row in group_rows if row["id"] in real_groups]),
            "uncertainty_scope": "connected real-data groups only; procedural cases share a generator, not a sampled population",
            "records": [{"id": left["id"], "baseline": left, "candidate": right} for left, right in zip(before, after)],
            "candidate_provenance": [{"id": row["id"], **{key: value for key, value in row.items() if key not in ("frames", "notes", "id")}} for row in candidate.values()]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--baseline", required=True, type=Path)
    parser.add_argument("--candidate", required=True, type=Path)
    parser.add_argument("--kind", required=True, choices=("pitch", "boundary"))
    parser.add_argument("--output", required=True, type=Path)
    arguments = parser.parse_args()
    result = compare(arguments.manifest, arguments.baseline, arguments.candidate, arguments.kind)
    result["manifest_sha256"] = hashlib.sha256(arguments.manifest.read_bytes()).hexdigest()
    result["schema_version"] = 1
    result["adoption"] = "retain production baseline; exploratory experiment requires independent confirmation"
    save_inventory(result, arguments.output, Path(__file__).resolve().parents[1])
    print(json.dumps({"kind": result["kind"], "baseline": result["baseline"], "candidate": result["candidate"], "delta": result["delta"], "uncertainty": result["uncertainty"]}))


if __name__ == "__main__":
    main()
