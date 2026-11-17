#!/usr/bin/env python3
"""Train the local shakuhachi solo-vs-mixed recording classifier."""

import argparse
import csv
import hashlib
import json
import math
import random
import shutil
import subprocess
import tempfile
from pathlib import Path

FEATURE_KEYS = (
    "wind",
    "flute",
    "voice",
    "plucked_strings",
    "percussion",
    "ensemble",
    "multiple_pitch_ratio",
)
FEATURE_THRESHOLDS = (0.05, 0.05, 0.05, 0.05, 0.05, 0.05, 0.25)
FEATURE_NAMES = [f"{key}.{stat}" for key in FEATURE_KEYS for stat in ("mean", "p90", "above_threshold", "max")]
SEED = 20260615


def label_class(label):
    normalized = " ".join(label.casefold().split())
    if normalized == "shakuhachi solo":
        return 1
    if "shakuhachi" in normalized or normalized == "multiple shakuhachi":
        return 0
    raise ValueError(f"Not a supported shakuhachi-containing label: {label!r}")


def report_features(report):
    windows = [window for window in report["windows"] if window["active"]]
    if not windows:
        raise ValueError(f"No active analysis windows in report {report['path']!r}")
    features = []
    for key, threshold in zip(FEATURE_KEYS, FEATURE_THRESHOLDS):
        if key == "multiple_pitch_ratio":
            values = [float(window["multiplePitchRatio"] or 0.0) for window in windows]
        else:
            values = [float(window["eventScores"].get(key, 0.0)) for window in windows]
        values.sort()
        features.extend((
            sum(values) / len(values),
            values[max(0, math.ceil(len(values) * 0.9) - 1)],
            sum(value >= threshold for value in values) / len(values),
            values[-1],
        ))
    return features


def sigmoid(value):
    if value >= 0:
        return 1.0 / (1.0 + math.exp(-value))
    exponential = math.exp(value)
    return exponential / (1.0 + exponential)


def train(rows):
    feature_count = len(FEATURE_NAMES)
    means = [sum(row[0][i] for row in rows) / len(rows) for i in range(feature_count)]
    scales = []
    for index, mean in enumerate(means):
        variance = sum((row[0][index] - mean) ** 2 for row in rows) / len(rows)
        scales.append(math.sqrt(variance) or 1.0)
    normalized = [[(value - means[i]) / scales[i] for i, value in enumerate(row[0])] for row in rows]
    labels = [row[1] for row in rows]
    weights = [0.0] * feature_count
    bias = 0.0
    learning_rate = 0.05
    regularization = 0.001
    for _ in range(2_000):
        weight_gradient = [regularization * weight for weight in weights]
        bias_gradient = 0.0
        for features, label in zip(normalized, labels):
            error = sigmoid(sum(weight * value for weight, value in zip(weights, features)) + bias) - label
            bias_gradient += error
            for index, value in enumerate(features):
                weight_gradient[index] += error * value
        divisor = len(rows)
        weights = [weight - learning_rate * gradient / divisor for weight, gradient in zip(weights, weight_gradient)]
        bias -= learning_rate * bias_gradient / divisor
    return means, scales, weights, bias


def probabilities(rows, model):
    means, scales, weights, bias = model
    return [
        sigmoid(bias + sum(weight * ((value - means[i]) / scales[i]) for i, (weight, value) in enumerate(zip(weights, features))))
        for features, _ in rows
    ]


def choose_thresholds(labels, scores):
    candidates = sorted(set(scores) | {0.0, 1.0})
    best = None
    for mixed_threshold in candidates:
        mixed_predictions = [score <= mixed_threshold for score in scores]
        mixed_count = sum(mixed_predictions)
        mixed_true = sum(predicted and label == 0 for predicted, label in zip(mixed_predictions, labels))
        if mixed_count < 3 or mixed_true / mixed_count < 0.9:
            continue
        for solo_threshold in candidates:
            if mixed_threshold >= solo_threshold:
                continue
            solo_predictions = [score >= solo_threshold for score in scores]
            solo_count = sum(solo_predictions)
            solo_true = sum(predicted and label == 1 for predicted, label in zip(solo_predictions, labels))
            if solo_count < 3 or solo_true / solo_count < 0.9:
                continue
            mixed_recall = mixed_true / sum(label == 0 for label in labels)
            solo_recall = solo_true / sum(label == 1 for label in labels)
            objective = (mixed_recall + solo_recall, min(mixed_true / mixed_count, solo_true / solo_count), mixed_recall, solo_recall)
            if best is None or objective > best[0]:
                best = (objective, mixed_threshold, solo_threshold)
    if best is None:
        raise ValueError("Development split has no non-overlapping thresholds with >=90% precision and >=3 predictions per class")
    return best[1], best[2]


def auc(labels, scores):
    positives = [score for label, score in zip(labels, scores) if label == 1]
    negatives = [score for label, score in zip(labels, scores) if label == 0]
    if not positives or not negatives:
        return None
    wins = sum(1.0 if positive > negative else 0.5 if positive == negative else 0.0 for positive in positives for negative in negatives)
    return wins / (len(positives) * len(negatives))


def summarize(rows, scores, mixed_threshold, solo_threshold):
    labels = [row[1] for row in rows]
    predictions = [0 if score <= mixed_threshold else 1 if score >= solo_threshold else None for score in scores]
    output = {}
    for label, name in ((0, "mixed"), (1, "solo")):
        predicted = [prediction == label for prediction in predictions]
        true_positive = sum(is_predicted and actual == label for is_predicted, actual in zip(predicted, labels))
        predicted_count = sum(predicted)
        actual_count = sum(actual == label for actual in labels)
        output[name] = {
            "precision": true_positive / predicted_count if predicted_count else None,
            "recall": true_positive / actual_count if actual_count else None,
            "predicted": predicted_count,
            "actual": actual_count,
        }
    covered = sum(prediction is not None for prediction in predictions)
    correct = sum(prediction == label for prediction, label in zip(predictions, labels))
    output.update({
        "recordings": len(rows),
        "coverage": covered / len(rows),
        "selective_accuracy": correct / covered if covered else None,
        "uncertain": len(rows) - covered,
        "auc": auc(labels, scores),
    })
    return output


def file_sha256(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        while chunk := stream.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def load_dataset(labels_path):
    labels_file = Path(labels_path).expanduser().resolve()
    with labels_file.open(newline="", encoding="utf-8-sig") as stream:
        reader = csv.DictReader(stream)
        if not {"file", "label"}.issubset(reader.fieldnames or []):
            raise ValueError("Label CSV must contain 'file' and 'label' columns")
        unique = {}
        for row in reader:
            path = Path(row["file"]).expanduser()
            if not path.is_absolute():
                path = labels_file.parent / path
            path = path.resolve()
            if not path.is_file():
                raise FileNotFoundError(f"Missing local recording: {path}")
            label = label_class(row["label"])
            digest = file_sha256(path)
            prior = unique.get(digest)
            if prior is not None and prior[1] != label:
                raise ValueError("Identical recordings have conflicting solo/mixed labels")
            unique.setdefault(digest, (path, label))
    if not unique:
        raise ValueError("Label CSV contains no recordings")
    return list(unique.values())


def split_recordings(samples):
    randomizer = random.Random(SEED)
    splits = {"train": [], "development": [], "heldout": []}
    for label in (0, 1):
        group = [sample for sample in samples if sample[1] == label]
        randomizer.shuffle(group)
        train_end = int(len(group) * 0.70)
        development_end = train_end + int(len(group) * 0.15)
        splits["train"].extend(group[:train_end])
        splits["development"].extend(group[train_end:development_end])
        splits["heldout"].extend(group[development_end:])
    if any(not any(sample[1] == label for sample in splits["train"]) for label in (0, 1)):
        raise ValueError("Both classes must have training recordings")
    if any(not any(sample[1] == label for sample in splits["development"]) for label in (0, 1)):
        raise ValueError("Both classes must have development recordings")
    if any(not any(sample[1] == label for sample in splits["heldout"]) for label in (0, 1)):
        raise ValueError("Both classes must have held-out recordings")
    return splits


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--labels", required=True, help="Owner-authorized local CSV with file,label columns")
    parser.add_argument("--output", required=True, help="External path for the learned JSON model; do not commit it")
    args = parser.parse_args()
    samples = load_dataset(args.labels)
    splits = split_recordings(samples)
    repository = Path(__file__).resolve().parents[1]
    output_path = Path(args.output).expanduser().resolve()
    try:
        output_path.relative_to(repository)
    except ValueError:
        pass
    else:
        raise ValueError("Keep learned classifier artifacts outside the repository; redistribution rights are not confirmed")
    if shutil.which("ffmpeg") is None:
        raise FileNotFoundError("ffmpeg is required to decode the local Opus/M4A recordings")
    gradle = repository / "gradlew"
    with tempfile.TemporaryDirectory(prefix="shaku-screening-train-") as temporary:
        temporary = Path(temporary)
        audio_dir = temporary / "audio"
        audio_dir.mkdir()
        paths_by_name = {}
        for index, (path, label) in enumerate(samples):
            name = f"recording-{index:04d}.wav"
            destination = audio_dir / name
            result = subprocess.run(
                ["ffmpeg", "-v", "error", "-nostdin", "-y", "-i", str(path), "-map", "0:a:0", "-ac", "1", "-ar", "16000", "-sample_fmt", "s16", "-f", "wav", str(destination)],
                check=False,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.PIPE,
                text=True,
            )
            if result.returncode:
                raise RuntimeError(f"ffmpeg failed to decode one local recording: {result.stderr[-1_000:]}")
            paths_by_name[name] = (path, label)
        report_path = temporary / "screening.jsonl"
        result = subprocess.run(
            [str(gradle), ":composeApp:screenAudio", "--no-daemon", "--console=plain", f"-PscreeningInput={audio_dir}", f"-PscreeningReport={report_path}"],
            cwd=repository,
            check=False,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.PIPE,
            text=True,
        )
        if result.returncode:
            raise RuntimeError(f"Audio screening failed:\n{result.stdout[-2_000:]}{result.stderr[-2_000:]}")
        report_by_name = {}
        for line in report_path.read_text(encoding="utf-8").splitlines():
            report = json.loads(line)
            report_by_name[Path(report["path"]).name] = report
        if set(report_by_name) != set(paths_by_name):
            raise ValueError("Screening reports do not match the converted corpus recordings")
        features_by_path = {
            source_path: report_features(report_by_name[name])
            for name, (source_path, _) in paths_by_name.items()
        }
    rows_by_path = {path: (features_by_path[path], label) for path, label in samples}
    split_rows = {name: [rows_by_path[path] for path, _ in values] for name, values in splits.items()}
    fitted_model = train(split_rows["train"])
    development_scores = probabilities(split_rows["development"], fitted_model)
    mixed_threshold, solo_threshold = choose_thresholds(
        [row[1] for row in split_rows["development"]], development_scores
    )
    heldout_scores = probabilities(split_rows["heldout"], fitted_model)
    evaluation = summarize(split_rows["heldout"], heldout_scores, mixed_threshold, solo_threshold)
    artifact = {
        "version": "shakuhachi-solo-mixed-logistic-v1",
        "featureNames": FEATURE_NAMES,
        "means": fitted_model[0],
        "scales": fitted_model[1],
        "weights": fitted_model[2],
        "bias": fitted_model[3],
        "soloThreshold": solo_threshold,
        "mixedThreshold": mixed_threshold,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(artifact, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "recordings": len(samples),
        "splitSizes": {name: len(values) for name, values in split_rows.items()},
        "seed": SEED,
        "thresholds": {"mixed": mixed_threshold, "solo": solo_threshold},
        "heldout": evaluation,
        "model": str(output_path),
    }, indent=2))


if __name__ == "__main__":
    main()
