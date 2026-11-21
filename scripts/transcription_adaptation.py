#!/usr/bin/env python3
"""Controlled voicing-gate ablation; no score or teacher enters student inference."""
import argparse
import bisect
import json
from pathlib import Path
import time

import numpy as np
import soundfile as sf

from transcription_evaluate import evaluate, jsonl, run as evaluate_manifest
from transcription_inventory import save_inventory, sha256
from transcription_synthetic import save_jsonl, validate_no_leaks
from transcription_voicing_student import features_from_audio, fit_student, gated_frames, predict_probabilities

REPO = Path(__file__).resolve().parents[1]
POLICY = {"schema": "weak-voicing-ablation-v1", "regularization": 0.01,
          "thresholds": [0.1, 0.25, 0.5, 0.75, 0.9], "fallback_threshold": 0.5,
          "minimum_validation_unvoiced": 25, "minimum_test_unvoiced": 25,
          "minimum_test_performances": 2, "maximum_pitch_accuracy_loss": 0.005,
          "synthetic_boundary_guard_s": 0.08, "synthetic_frame_match_s": 0.0051,
          "inference": "score-free pYIN F0 plus local acoustic voicing gate; never pitch correction",
          "synthetic_truth": "dry oscillator state, not independent wet acoustic truth"}


def prepare_synthetic(corpus_path, output):
    clips = jsonl(corpus_path)
    validate_no_leaks(clips)
    rows = []
    for clip in clips:
        info = sf.info(clip["audio"])
        if sha256(clip["audio"]) != clip["audio_sha256"]:
            raise ValueError("Changed synthetic waveform")
        rows.append({"id": "synthetic:" + clip["id"], "dataset": "synthetic-dry-model",
                     "split": clip["split"], "group": clip["score_family"], "recording_id": clip["id"],
                     "audio": clip["audio"], "audio_sha256": clip["audio_sha256"],
                     "duration_s": info.duration, "sample_rate": info.samplerate,
                     "reference": {"frames": clip["dry_reference"]["frames"], "notes": None,
                                   "note_timing": "unavailable; commands are not acoustic boundaries"},
                     "label_limitations": [POLICY["synthetic_truth"], "room tail is not note support"]})
    save_jsonl(rows, output)
    return rows


def load_audio(record):
    if sha256(record["audio"]) != record["audio_sha256"]:
        raise ValueError("Audio changed since freeze")
    samples, rate = sf.read(record["audio"], dtype="float32", always_2d=True)
    if samples.shape[1] != 1:
        raise ValueError("Student inputs must be explicitly mono")
    return samples[:, 0], rate


def synthetic_targets(clip, frames):
    """Keep dry component targets only where support/quiet is unambiguous."""
    reference = clip["dry_reference"]["frames"]
    if reference is None:
        return np.full(len(frames), np.nan)
    dry, rate = sf.read(clip["dry_audio"], dtype="float32")
    if sha256(clip["dry_audio"]) != clip["dry_sha256"]:
        raise ValueError("Changed dry reference audio")
    times = [row["time_s"] for row in reference]
    voiced_times = [row["time_s"] for row in reference if row["hz"] is not None]
    boundaries = sorted(value for event in clip["performed_events"] for value in (event["onset_s"], event["offset_s"]))
    room = clip["effects_parameters"]
    tail = min(3.0, room["room_decay_s"] * 5) if room["room_wet"] else 0.0
    targets = np.full(len(frames), np.nan)
    for index, frame in enumerate(frames):
        now = frame["time_s"]
        edge = bisect.bisect_left(boundaries, now)
        if any(abs(boundaries[item] - now) < POLICY["synthetic_boundary_guard_s"]
               for item in (edge - 1, edge) if 0 <= item < len(boundaries)):
            continue
        position = bisect.bisect_left(times, now)
        candidates = [item for item in (position - 1, position) if 0 <= item < len(times)]
        nearest = min(candidates, key=lambda item: abs(times[item] - now)) if candidates else None
        if nearest is None or abs(times[nearest] - now) > POLICY["synthetic_frame_match_s"]:
            continue
        if reference[nearest]["hz"] is not None:
            center, radius = round(now * rate), round(0.032 * rate)
            window = dry[max(0, center - radius):min(len(dry), center + radius)]
            if len(window) and float(np.sqrt(np.mean(window.astype(np.float64) ** 2))) >= 0.001:
                targets[index] = 1.0
        else:
            previous = bisect.bisect_right(voiced_times, now) - 1
            if previous < 0 or now - voiced_times[previous] > max(tail, POLICY["synthetic_boundary_guard_s"]):
                targets[index] = 0.0
    return targets


def freeze_splits(public):
    owners, frozen = {}, {}
    for split in ("train", "validation", "test"):
        rows = jsonl(public[split]["references"])
        if not rows or any(row["split"] != split for row in rows):
            raise ValueError("Missing or mismatched frozen split")
        for row in rows:
            for key in (("group", row["group"]), ("audio", row["audio_sha256"]),
                        ("performance", row.get("recording_id", row["id"]))):
                if key in owners and owners[key] != split:
                    raise ValueError("Public split leakage: " + str(key))
                owners[key] = split
        frozen[split] = {"manifest_sha256": sha256(public[split]["references"]),
                         "ids": [row["id"] for row in rows],
                         "performances": sorted({row.get("recording_id", row["id"]) for row in rows})}
    return frozen


def matching_predictions(records, path):
    predictions = {row["id"]: row for row in jsonl(path)}
    if set(predictions) != {row["id"] for row in records}:
        raise ValueError("Predictions must cover the exact frozen source IDs")
    for record in records:
        prediction = predictions[record["id"]]
        if prediction["audio_sha256"] != record["audio_sha256"]:
            raise ValueError("Prediction source hash mismatch")
    return predictions


def training_arrays(records, predictions, targets_for):
    features, labels, weights = [], [], []
    feature_names = None
    for record in records:
        prediction = predictions[record["id"]]
        samples, rate = load_audio(record)
        extracted = features_from_audio(samples, rate, prediction["frames"])
        feature_names = extracted["feature_names"]
        targets, confidence = targets_for(record, prediction)
        if len(targets) != len(prediction["frames"]) or len(confidence) != len(targets):
            raise ValueError("Target clock/shape mismatch")
        confidence = np.asarray(confidence, dtype=float)
        if not np.isfinite(confidence).all() or (confidence < 0).any():
            raise ValueError("Target confidence must be finite and nonnegative")
        known = np.isfinite(targets) & (confidence > 0)
        if known.any():
            features.append(extracted["values"])
            labels.append(targets)
            weights.append(np.where(known, confidence, 0.0) / confidence[known].sum())
    if not features:
        raise ValueError("No qualified training targets")
    return np.concatenate(features), np.concatenate(labels), np.concatenate(weights), feature_names


def infer(records, baseline, model, threshold):
    predictions = []
    for record in records:
        before = baseline[record["id"]]
        samples, rate = load_audio(record)
        start = time.perf_counter()
        features = features_from_audio(samples, rate, before["frames"])
        frames = gated_frames(before["frames"], predict_probabilities(model, features["values"]), threshold)
        row = {key: value for key, value in before.items() if key != "notes"}
        row.update(frames=frames, runtime_s=before["runtime_s"] + time.perf_counter() - start,
                   decoder="pYIN_F0_with_score_free_voicing_gate")
        predictions.append(row)
    return predictions


def select_threshold(records, baseline, model):
    count = sum(row["hz"] is None for record in records for row in (record["reference"]["frames"] or []))
    if count < POLICY["minimum_validation_unvoiced"]:
        return POLICY["fallback_threshold"], {"calibrated": False, "reason": "insufficient_known_unvoiced_validation", "known_unvoiced": count}
    prepared = []
    for record in records:
        before = baseline[record["id"]]
        samples, rate = load_audio(record)
        features = features_from_audio(samples, rate, before["frames"])
        prepared.append((record, before, predict_probabilities(model, features["values"])))
    candidates = []
    for threshold in POLICY["thresholds"]:
        stats = [evaluate(record, dict(row, frames=gated_frames(row["frames"], probabilities, threshold)))["frame_metrics"]
                 for record, row, probabilities in prepared]
        true = sum(item["voicing"]["matches"] for item in stats)
        reference = sum(item["voicing"]["reference"] for item in stats)
        predicted = sum(item["voicing"]["predicted"] for item in stats)
        score = 2 * true / (reference + predicted) if reference + predicted else 0.0
        candidates.append({"threshold": threshold, "voicing_f1": score})
    best = max(candidates, key=lambda row: (row["voicing_f1"], -abs(row["threshold"] - POLICY["fallback_threshold"])))
    return best["threshold"], {"calibrated": True, "candidates": candidates, "known_unvoiced": count}


def local_proxy(config, output, models, thresholds):
    if "local" not in config:
        return {"accuracy": None, "reason": "no qualified independent local timing gold"}
    records = jsonl(config["local"]["references"])
    baseline = matching_predictions(records, config["local"]["predictions"])
    report = {"accuracy": None, "scope": "unlabelled train-only source proxy; retention is not correctness",
              "known_score_assistance": config["local"].get("known_score_assistance"), "variants": {}}
    for name in ("no_adaptation", *models):
        rows = [baseline[row["id"]] for row in records] if name == "no_adaptation" else infer(records, baseline, models[name], thresholds[name][0])
        save_jsonl(rows, output / ("local-" + name + ".jsonl"))
        report["variants"][name] = []
        for record, row in zip(records, rows):
            raw_voiced = sum(frame["hz"] is not None for frame in baseline[record["id"]]["frames"])
            retained = sum(frame["hz"] is not None for frame in row["frames"])
            report["variants"][name].append({"id": record["id"], "source_duration_s": row["duration_s"],
                                            "raw_voiced_frames": raw_voiced, "retained_voiced_frames": retained,
                                            "voiced_retention": retained / raw_voiced if raw_voiced else None,
                                            "f0_policy": "retained original frequencies unchanged; no gold accuracy"})
    save_inventory(report, output / "local-proxy.json", REPO)
    return report


def run(config_path, output_dir):
    config = json.loads(Path(config_path).read_text())
    output = Path(output_dir).resolve()
    if output.is_relative_to(REPO):
        raise ValueError("Research output must stay outside Git")
    output.mkdir(mode=0o700, parents=True, exist_ok=False)
    frozen = freeze_splits(config["public"])
    save_inventory({"policy": POLICY, "public": frozen, "config_sha256": sha256(config_path),
                    "synthetic_manifest_sha256": sha256(config["synthetic"]["corpus"])}, output / "protocol.json", REPO)
    clips = jsonl(config["synthetic"]["corpus"])
    validate_no_leaks(clips)
    by_clip = {"synthetic:" + row["id"]: row for row in clips}
    synthetic = jsonl(config["synthetic"]["references"])
    syn_predictions = matching_predictions(synthetic, config["synthetic"]["predictions"])
    syn_train = [row for row in synthetic if row["split"] == "train"]
    sx, sy, sw, names = training_arrays(syn_train, syn_predictions,
                                      lambda record, prediction: (synthetic_targets(by_clip[record["id"]], prediction["frames"]),
                                                                  np.ones(len(prediction["frames"]))))
    public = {split: jsonl(config["public"][split]["references"]) for split in frozen}
    pyin = {split: matching_predictions(public[split], config["public"][split]["predictions"]) for split in frozen}
    artifacts = {f"public/{split}/{key}": sha256(value) for split, section in config["public"].items()
                 for key, value in section.items() if key in ("references", "predictions", "targets")}
    artifacts.update({f"synthetic/{key}": sha256(value) for key, value in config["synthetic"].items()
                      if key in ("corpus", "references", "predictions")})
    if "local" in config:
        artifacts.update({f"local/{key}": sha256(config["local"][key]) for key in ("references", "predictions")})
    save_inventory({"input_artifacts": artifacts, "orchestration_sha256": sha256(__file__)},
                   output / "input-artifacts.json", REPO)
    target_records = {row["id"]: row for row in jsonl(config["public"]["train"]["targets"])}

    def weak_targets(record, prediction):
        target = target_records[record["id"]]
        if target["audio_sha256"] != record["audio_sha256"]:
            raise ValueError("Weak target source mismatch")
        rows = target["targets"]
        if [row["time_s"] for row in rows] != [row["time_s"] for row in prediction["frames"]]:
            raise ValueError("Weak target timestamps differ from predictions")
        return np.asarray([np.nan if row["target"] is None else row["target"] for row in rows]), np.asarray([row["weight"] for row in rows])

    wx, wy, ww, weak_names = training_arrays(public["train"], pyin["train"], weak_targets)
    if weak_names != names:
        raise ValueError("Feature schema changed across domains")
    models = {"synthetic_only": fit_student(sx, sy, sw, POLICY["regularization"]),
              "weak_adapted": fit_student(np.concatenate([sx, wx]), np.concatenate([sy, wy]),
                                          np.concatenate([sw / sw.sum(), ww / ww.sum()]), POLICY["regularization"])}
    thresholds = {}
    for name, model in models.items():
        save_inventory(model, output / (name + "-model.json"), REPO)
        thresholds[name] = select_threshold(public["validation"], pyin["validation"], model)
    save_inventory({name: {"threshold": value[0], "validation": value[1]} for name, value in thresholds.items()}, output / "thresholds.json", REPO)
    reports = {}
    for domain, records, baseline in (("public_test", public["test"], pyin["test"]),
                                      ("synthetic_test", [row for row in synthetic if row["split"] == "test"], syn_predictions)):
        reference_path = output / (domain + "-references.jsonl")
        save_jsonl(records, reference_path)
        reports[domain] = {}
        for name in ("no_adaptation", *models):
            rows = [baseline[row["id"]] for row in records] if name == "no_adaptation" else infer(records, baseline, models[name], thresholds[name][0])
            prediction_path = output / (domain + "-" + name + ".jsonl")
            save_jsonl(rows, prediction_path)
            report = evaluate_manifest(reference_path, prediction_path)
            save_inventory(report, output / (domain + "-" + name + "-evaluation.json"), REPO)
            reports[domain][name] = report["aggregate"]
    baseline = reports["public_test"]["no_adaptation"]["frames"]
    candidate = reports["public_test"]["weak_adapted"]["frames"]
    reasons = []
    if len(frozen["test"]["performances"]) < POLICY["minimum_test_performances"]:
        reasons.append("insufficient_independent_public_test_performances")
    if baseline["unvoiced_reference_frames"] < POLICY["minimum_test_unvoiced"]:
        reasons.append("insufficient_known_unvoiced_test_frames")
    if candidate["raw_pitch_accuracy"] < baseline["raw_pitch_accuracy"] - POLICY["maximum_pitch_accuracy_loss"]:
        reasons.append("raw_pitch_accuracy_regression")
    control_f1 = [reports["public_test"][name]["frames"]["voicing"]["f1"] for name in ("no_adaptation", "synthetic_only")]
    if candidate["voicing"]["f1"] is None or any(value is None for value in control_f1):
        reasons.append("voicing_f1_unavailable")
    elif candidate["voicing"]["f1"] <= max(control_f1):
        reasons.append("no_voicing_gain_over_controls")
    if all(record["dataset"] in ("guitarset", "synthetic-dry-model") for record in public["test"]):
        reasons.append("no_independent_wind_test_audio; guitar_and_synthetic_are_proxies")
    summary = {"schema": POLICY["schema"], "reports": reports, "thresholds": thresholds,
               "training": {"synthetic_known": int(np.isfinite(sy).sum()), "weak_known": int(np.isfinite(wy).sum()),
                            "synthetic_positive": int(np.count_nonzero(sy == 1)), "weak_positive": int(np.count_nonzero(wy == 1)),
                            "unknowns_excluded": True, "weak_and_synthetic_total_weight": "equal domains; equal clips within domain"},
               "decision": {"adopt": not reasons, "reasons": reasons, "production_change": "none"},
               "local_proxy": local_proxy(config, output, models, thresholds)}
    save_inventory(summary, output / "summary.json", REPO)
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    prepare = commands.add_parser("prepare-synthetic")
    prepare.add_argument("--corpus", required=True)
    prepare.add_argument("--output", required=True)
    trial = commands.add_parser("run")
    trial.add_argument("--config", required=True)
    trial.add_argument("--output-dir", required=True)
    args = parser.parse_args()
    if args.command == "prepare-synthetic":
        print(json.dumps({"records": len(prepare_synthetic(args.corpus, args.output))}))
    else:
        result = run(args.config, args.output_dir)
        print(json.dumps({"training": result["training"], "decision": result["decision"]}))


if __name__ == "__main__":
    main()
