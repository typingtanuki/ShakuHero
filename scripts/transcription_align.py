#!/usr/bin/env python3
"""Known-score assistance with full-clock alternatives and weak-label abstention."""
import argparse
import json
from pathlib import Path
import time

import numpy as np

from transcription_alignment_features import align_dtw, extract_alignment_features
from transcription_alignment_graph import align_graph
from transcription_alignment_io import REPO, decode_private_audio, midi_voices, qualified_pairs
from transcription_inventory import save_inventory, sha256
from transcription_resources import process_peak_rss_bytes

QUALIFICATION = {"version": 1, "minimum_interval_support": 0.55, "minimum_score_coverage": 0.60,
                 "minimum_active_audio_coverage": 0.50, "competing_cost_gap": 0.03,
                 "minimum_path_agreement": 0.75, "maximum_ambiguous_fraction": 0.40,
                 "same_pitch_attack_floor": 0.30, "attack_context_s": 0.08}


def qualify_path(features, score, path, competing):
    times = features["time_s"]
    duration = features["duration_s"]
    frames = path["frames"]
    if [row["frame_index"] for row in frames] != list(range(len(times))):
        raise ValueError("Every alternative must expose the complete ordered source clock")
    for row in frames:
        index = row["score_index"]
        if index is not None and not 0 <= index < len(score):
            raise ValueError("Path addresses an absent score event")
    edges = np.r_[0.0, (times[:-1] + times[1:]) / 2, duration] if len(times) else np.array([0.0])
    shift = path["transposition_semitones"]
    active = (features["pitch_salience"].max(axis=1) >= 0.15) & (features["energy"] >= 0.055)
    agreement = np.ones(len(times))
    if competing:
        comparisons = []
        for alternative in competing:
            if len(alternative["frames"]) != len(frames):
                raise ValueError("Competing path lost source-clock coverage")
            comparisons.append([shift == alternative["transposition_semitones"]
                                and (left["score_index"], max(1, left["visit"])) ==
                                    (right["score_index"], max(1, right["visit"]))
                                for left, right in zip(frames, alternative["frames"])])
        agreement = np.mean(comparisons, axis=0)
    intervals = []
    raw_supported = np.zeros(len(times), dtype=bool)
    accepted_frames = np.zeros(len(times), dtype=bool)
    start = 0
    previous_pitch = None
    previous_event = None
    while start < len(frames):
        first = frames[start]
        identity = (first["score_index"], first["visit"], first["operation"])
        end = start + 1
        while end < len(frames) and (frames[end]["score_index"], frames[end]["visit"], frames[end]["operation"]) == identity:
            end += 1
        index = first["score_index"]
        if index is not None:
            pitch = score[index]["midi_pitch"] + shift
            salience = features["pitch_salience"][start:end, pitch - 24] if 24 <= pitch <= 107 else np.zeros(end - start)
            support = float(np.mean(0.72 * salience + 0.28 * features["chroma"][start:end, pitch % 12]))
            local = np.abs(times - edges[start]) <= QUALIFICATION["attack_context_s"]
            attack = float(features["onset"][local].max()) if np.any(local) else 0.0
            local_agreement = float(np.mean(agreement[start:end]))
            reasons = []
            if first["operation"] != "match":
                reasons.append("acoustic_substitution_not_a_target")
            if support < QUALIFICATION["minimum_interval_support"]:
                reasons.append("weak_acoustic_support")
            if previous_pitch == pitch and previous_event != (index, first["visit"]) and attack < QUALIFICATION["same_pitch_attack_floor"]:
                reasons.append("same_pitch_boundary_without_independent_attack")
            supported = not reasons
            if supported:
                raw_supported[start:end] = True
            if local_agreement < QUALIFICATION["minimum_path_agreement"]:
                reasons.append("competing_path_disagreement")
            if not reasons:
                accepted_frames[start:end] = True
            intervals.append({"score_index": index, "visit": max(1, first["visit"]), "operation": first["operation"],
                              "onset_s": float(edges[start]), "offset_s": float(edges[end]), "midi_pitch": pitch,
                              "acoustic_support": support, "attack_evidence": attack,
                              "competing_path_agreement": local_agreement, "qualification_reasons": reasons,
                              "weak_target_eligible": not reasons, "frame_start": start, "frame_end": end})
            previous_pitch = pitch
            previous_event = (index, first["visit"])
        start = end
    supported_events = {interval["score_index"] for interval in intervals
                        if not any(reason != "competing_path_disagreement" for reason in interval["qualification_reasons"])}
    score_coverage = len(supported_events) / len(score) if score else 0.0
    active_count = int(active.sum())
    explained = float(np.count_nonzero(raw_supported & active) / active_count) if active_count else 0.0
    ambiguous = float(np.mean(agreement[raw_supported] < QUALIFICATION["minimum_path_agreement"])) if raw_supported.any() else 1.0
    rejection = []
    if score_coverage < QUALIFICATION["minimum_score_coverage"]:
        rejection.append("insufficient_supported_score_coverage")
    if explained < QUALIFICATION["minimum_active_audio_coverage"]:
        rejection.append("insufficient_explained_active_audio")
    if ambiguous > QUALIFICATION["maximum_ambiguous_fraction"]:
        rejection.append("globally_ambiguous_path")
    if rejection:
        accepted_frames[:] = False
        for interval in intervals:
            interval["weak_target_eligible"] = False
            interval["qualification_reasons"] = interval["qualification_reasons"] + rejection
    accepted_events = {interval["score_index"] for interval in intervals if interval["weak_target_eligible"]}
    unknown = []
    begin = None
    for index in range(len(times) + 1):
        unqualified = index < len(times) and not accepted_frames[index]
        if unqualified and begin is None:
            begin = index
        elif not unqualified and begin is not None:
            unknown.append({"onset_s": float(edges[begin]), "offset_s": float(edges[index]), "status": "unknown_not_silence"})
            begin = None
    return {**path, "intervals": intervals, "unmatched_or_unqualified_audio": unknown,
            "accepted": not rejection, "rejection_reasons": rejection,
            "raw_supported_score_fraction": score_coverage, "raw_explained_active_audio_fraction": explained,
            "ambiguous_supported_frame_fraction": ambiguous,
            "qualified_score_fraction": len(accepted_events) / len(score) if score else 0.0,
            "qualified_source_time_fraction": float(np.mean(accepted_frames)) if len(times) else 0.0,
            "qualified_active_audio_fraction": float(np.count_nonzero(accepted_frames & active) / active_count) if active_count else 0.0,
            "qualified_source_seconds": float(np.sum(np.diff(edges)[accepted_frames])) if len(times) else 0.0,
            "unqualified_score_indices": [index for index in range(len(score)) if index not in accepted_events]}


def align_audio_score(samples, sample_rate, score, repeats=None, top_k=3, transpositions=range(-12, 13)):
    start = time.perf_counter()
    features = extract_alignment_features(samples, sample_rate)
    feature_runtime = time.perf_counter() - start
    methods = []
    shifts = tuple(transpositions)
    for aligner in (align_dtw, align_graph):
        start = time.perf_counter()
        kwargs = {"top_k": top_k, "transpositions": shifts}
        if aligner is align_graph:
            kwargs["repeats"] = repeats
        result = aligner(features, score, **kwargs)
        paths = sorted(result["paths"], key=lambda path: path["cost"])
        qualified = []
        for index, path in enumerate(paths):
            competing = [other for other_index, other in enumerate(paths)
                         if other_index != index and abs(other["cost"] - path["cost"]) <= QUALIFICATION["competing_cost_gap"]]
            qualified.append(qualify_path(features, score, path, competing))
        methods.append({**result, "paths": qualified, "runtime_s": time.perf_counter() - start})
    return {"schema_version": 1, "task": "known_score_assistance", "reference_status": "weak_not_gold",
            "source_duration_s": features["duration_s"], "feature_config": features["config"],
            "qualification": dict(QUALIFICATION, calibrated_probability=False, unknown_regions="never silence targets"),
            "feature_runtime_s": feature_runtime, "methods": methods, "score": score,
            "process_peak_rss_bytes": process_peak_rss_bytes()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inventory", required=True, type=Path)
    parser.add_argument("--recording-token", required=True, help="Exact frozen upload_token, e.g. youtube:8WTR8Mk9Qtk")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--track", type=int)
    parser.add_argument("--channel", type=int)
    parser.add_argument("--repeats", type=Path, help="JSON list of inclusive score-index bounds and max_visits; [] disables repeats")
    parser.add_argument("--transpose-min", type=int, default=-12)
    parser.add_argument("--transpose-max", type=int, default=12)
    arguments = parser.parse_args()
    pairs = [entry for entry in qualified_pairs(arguments.inventory)
             if entry["audio"] is not None and entry["audio"]["upload_token"] == arguments.recording_token]
    if len(pairs) != 1:
        raise ValueError("Recording token must identify exactly one frozen candidate pair")
    entry = pairs[0]
    if not entry["eligible"]:
        raise ValueError("Pair is excluded: " + ", ".join(entry["exclusions"]))
    if sha256(entry["score"]["path"]) != entry["score"]["sha256"]:
        raise ValueError("MIDI source no longer matches frozen hash")
    voices = midi_voices(entry["score"]["path"])
    selected = [voice for voice in voices if voice["monophonic"] and not voice["percussion"]
                and (arguments.track is None or voice["track_index"] == arguments.track)
                and (arguments.channel is None or voice["channel"] == arguments.channel)]
    if not selected:
        raise ValueError("No supported monophonic score voice; refusing highest-note reduction")
    if len(selected) > 8:
        raise ValueError("More than eight candidate voices; select --track/--channel explicitly")
    repeats = json.loads(arguments.repeats.read_text()) if arguments.repeats else None
    samples, sample_rate, decoded = decode_private_audio(entry["audio"]["path"], entry["audio"]["sha256"], arguments.cache)
    results = [{"voice": voice, "alignment": align_audio_score(samples, sample_rate, voice["notes"], repeats=repeats,
                transpositions=range(arguments.transpose_min, arguments.transpose_max + 1))} for voice in selected]
    output = {"schema_version": 1, "qualification": "candidate only; no human score overwritten or gold created",
              "frozen_pair": entry, "decoded": decoded, "all_voice_metadata": voices, "results": results}
    save_inventory(output, arguments.output, REPO)
    print(json.dumps({"recording": arguments.recording_token, "voices": len(results), "methods": [
        {"voice": row["voice"]["track_index"], "method": method["method"], "accepted": method["paths"][0]["accepted"],
         "score_coverage": method["paths"][0]["qualified_score_fraction"], "source_seconds": method["paths"][0]["qualified_source_seconds"],
         "reasons": method["paths"][0]["rejection_reasons"]} for row in results for method in row["alignment"]["methods"]]}))


if __name__ == "__main__":
    main()
