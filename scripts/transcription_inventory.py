#!/usr/bin/env python3
"""Freeze a private, provenance-qualified inventory for transcription experiments."""

import argparse
import csv
import hashlib
import json
import os
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

AUDIO_EXTENSIONS = {".wav", ".wave", ".opus", ".m4a", ".mp3", ".flac", ".ogg"}
MIDI_EXTENSIONS = {".mid", ".midi"}
PROVENANCE_FIELDS = {
    "composition", "performer", "instrument", "session", "recording_family",
    "derived_from", "school", "edition", "melody_track", "length", "tuning_hz",
    "repeats", "origin", "rights",
}
ORIGINS = {"unknown", "automatic_transcription", "independent_score", "owner_recording", "licensed_public_reference"}


def read_csv(path, required):
    with Path(path).open(newline="", encoding="utf-8-sig") as stream:
        reader = csv.DictReader(stream)
        if not set(required) <= set(reader.fieldnames or []):
            raise ValueError(f"{path}: expected columns {required}")
        return list(reader)


def sha256(path):
    with Path(path).open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def family_name(value):
    value = unicodedata.normalize("NFKD", value).casefold()
    value = "".join(char for char in value if not unicodedata.combining(char))
    value = re.sub(r"_\d+$", "", value)
    return re.sub(r"[^a-z0-9]", "", value)


def source_token(path):
    # A shared upload identifier is a duplicate clue, not original-source provenance.
    match = re.search(r"__(youtube|archive)-(.+)$", path.stem)
    return f"{match[1]}:{match[2]}" if match else None


def split_for(group_id, seed):
    bucket = int(hashlib.sha256(f"{seed}:{group_id}".encode()).hexdigest()[:8], 16) % 10
    return "test" if bucket == 0 else "validation" if bucket == 1 else "train"


def freeze_groups(assets, pairs, seed):
    parent = {asset["id"]: asset["id"] for asset in assets}

    def find(key):
        while parent[key] != key:
            parent[key] = parent[parent[key]]
            key = parent[key]
        return key

    def join(first, second):
        first, second = find(first), find(second)
        if first != second:
            parent[max(first, second)] = min(first, second)

    keys = {}
    by_path = {asset["path"]: asset for asset in assets}
    for asset in assets:
        identities = [("content", asset["sha256"])]
        if asset["upload_token"]:
            identities.append(("upload", asset["upload_token"]))
        for composition in asset["compositions"]:
            identities.append(("composition", family_name(composition)))
        provenance = asset["provenance"]
        for field in ("performer", "instrument", "session", "recording_family"):
            if provenance.get(field):
                identities.append((field, str(provenance[field])))
        if provenance.get("derived_from"):
            original = by_path.get(str(Path(provenance["derived_from"]).resolve()))
            if original is None:
                raise ValueError(f"Unknown derived_from path: {provenance['derived_from']}")
            join(asset["id"], original["id"])
        for identity in identities:
            if identity[1]:
                if identity in keys:
                    join(asset["id"], keys[identity])
                keys[identity] = asset["id"]
    for pair in pairs:
        if pair["audio_id"] and pair["score_id"]:
            join(pair["audio_id"], pair["score_id"])
    groups = defaultdict(list)
    for asset in assets:
        groups[find(asset["id"])].append(asset)
    for members in groups.values():
        identities = sorted({asset["sha256"] for asset in members})
        group_id = hashlib.sha256("\n".join(identities).encode()).hexdigest()
        # Missing original-recording provenance cannot justify a local holdout.
        unresolved = any(
            asset["provenance"].get("origin") in {"unknown", "automatic_transcription"} or (
                asset["kind"] == "audio" and not all(
                    asset["provenance"].get(field)
                    for field in ("performer", "instrument", "session", "recording_family")
                )
            ) for asset in members
        )
        split = "train" if unresolved else split_for(group_id, seed)
        for asset in members:
            asset.update(group_id=group_id, split=split, holdout_qualified=not unresolved)
    by_id = {asset["id"]: asset for asset in assets}
    for pair in pairs:
        audio = by_id.get(pair["audio_id"])
        pair["group_id"] = audio["group_id"] if audio else None
        pair["split"] = audio["split"] if audio else "excluded"


def build_inventory(repo, finder, correlations, labels, overrides=None, seed="shaku-transcription-v1"):
    repo, finder = Path(repo).resolve(), Path(finder).resolve()
    overrides = overrides or {}
    resources = repo / "composeApp/src/commonMain/resources/midi"
    correlation_rows = read_csv(correlations, ("midi", "audio"))
    label_rows = read_csv(labels, ("file", "label"))
    label_map = {}
    for row in label_rows:
        key = str(Path(row["file"]).resolve())
        label = row["label"].strip()
        if key in label_map and label_map[key] != label:
            raise ValueError(f"Conflicting labels: {key}")
        label_map[key] = label
    metadata = defaultdict(list)
    manifest = finder / "resource-downloads/download-manifest.csv"
    if manifest.exists():
        for row in read_csv(manifest, ("local file", "song (english)", "school")):
            if row["local file"]:
                metadata[str(Path(row["local file"]).resolve())].append(row)
    paths = set()
    for root in (resources, repo / "media", finder / "resource-downloads", finder / "midi-downloads"):
        if root.is_dir():
            paths.update(path.resolve() for path in root.rglob("*") if path.is_file() and
                         path.suffix.lower() in AUDIO_EXTENSIONS | MIDI_EXTENSIONS | {".txt"})
    pairs = []
    exclusions = []
    for index, row in enumerate(correlation_rows, 2):
        audio, original = Path(row["audio"]).resolve(), Path(row["midi"]).resolve()
        canonical = resources / original.name
        resolution = "as_supplied"
        if "processedResources" in original.parts and canonical.is_file():
            if original.is_file() and sha256(original) != sha256(canonical):
                raise ValueError(f"Build MIDI differs from source: {original}")
            resolution = "source_hash_verified" if original.is_file() else "source_path_resolved_build_absent"
            original = canonical
        missing = [str(path) for path in (audio, original) if not path.is_file()]
        if missing:
            exclusions.append({"correlation_row": index, "reason": "missing_file", "paths": missing})
        for path in (audio, original):
            if path.is_file():
                paths.add(path)
        pairs.append({
            "row": index, "audio_path": str(audio), "score_path": str(original),
            "supplied_midi_path": row["midi"], "midi_resolution": resolution,
            "composition": original.stem, "missing": missing,
        })
    unknown_overrides = set(overrides) - {str(path) for path in paths}
    if unknown_overrides:
        raise ValueError(f"Provenance overrides do not match inventoried paths: {sorted(unknown_overrides)}")
    assets = []
    for path in sorted(paths):
        kind = "audio" if path.suffix.lower() in AUDIO_EXTENSIONS else "midi" if path.suffix.lower() in MIDI_EXTENSIONS else "notation"
        digest = sha256(path)
        provenance = dict(overrides.get(str(path), {}))
        if set(provenance) - PROVENANCE_FIELDS:
            raise ValueError(f"Unknown provenance fields for {path}")
        records = metadata[str(path)]
        titles = [row["song (english)"] for row in records if row["song (english)"]]
        if provenance.get("composition"):
            titles.append(provenance["composition"])
        if not titles and kind != "audio":
            titles = [re.sub(r"_\d+$", "", path.stem)]
        if kind == "notation":
            text = path.read_text(encoding="utf-8")
            if text.startswith("---"):
                for line in text.split("---", 2)[1].splitlines():
                    if line.startswith("song (english):"):
                        titles.append(line.split(":", 1)[1].strip())
                    if line.startswith("school:"):
                        provenance.setdefault("school", line.split(":", 1)[1].strip())
        provenance.setdefault("origin", "unknown")
        if provenance["origin"] not in ORIGINS:
            raise ValueError(f"Unrecognized provenance origin for {path}: {provenance['origin']!r}")
        provenance.setdefault("rights", "local_research_only_no_redistribution")
        for field in ("school", "edition", "melody_track", "length", "tuning_hz", "repeats"):
            provenance.setdefault(field, None)
        if provenance["school"] is None and records:
            provenance["school"] = sorted({row["school"] for row in records})
        assets.append({
            "id": hashlib.sha256(str(path).encode()).hexdigest(), "path": str(path),
            "kind": kind, "sha256": digest, "bytes": path.stat().st_size,
            "upload_token": source_token(path), "compositions": sorted(set(titles)),
            "label": label_map.get(str(path)), "provenance": provenance,
            "reference_status": "not_gold",
        })
    by_path = {asset["path"]: asset for asset in assets}
    for pair in pairs:
        audio, score = by_path.get(pair["audio_path"]), by_path.get(pair["score_path"])
        pair["audio_id"] = audio["id"] if audio else None
        pair["score_id"] = score["id"] if score else None
        if audio:
            audio["compositions"] = sorted(set(audio["compositions"] + [pair["composition"]]))
        reasons = []
        if pair["missing"]:
            reasons.append("missing_file")
        if not audio or audio["label"] != "shakuhachi solo":
            reasons.append("solo_not_verified")
        if score and score["provenance"]["origin"] == "unknown":
            reasons.append("score_origin_unknown")
        pair["qualification"] = reasons
        pair["use"] = "weak_alignment_candidate" if not pair["missing"] else "excluded"
        pair["training_target_status"] = "not_a_target_until_acoustically_validated"
    freeze_groups(assets, pairs, seed)
    result = {
        "schema_version": 1, "seed": seed,
        "policy": {
            "private": True, "gold_labels": False,
            "unknown_recording_provenance": "train_only_not_a_qualified_holdout",
            "split_unit": "connected_composition_content_upload_and_declared_provenance_group",
            "undeclared_crop_or_transcode": "cannot_certify_independence_without_recording_provenance",
        },
        "inputs": {str(Path(path).resolve()): sha256(path) for path in (correlations, labels)},
        "assets": assets, "pairs": pairs, "exclusions": exclusions,
        "summary": {
            "assets": dict(Counter(asset["kind"] for asset in assets)),
            "asset_splits": dict(Counter(asset["split"] for asset in assets)),
            "correlation_pairs": len(pairs), "missing_pairs": sum(bool(pair["missing"]) for pair in pairs),
            "solo_pairs": sum(by_path.get(pair["audio_path"], {}).get("label") == "shakuhachi solo" for pair in pairs),
            "groups": len({asset["group_id"] for asset in assets}),
            "qualified_audio_holdouts": sum(asset["kind"] == "audio" and asset["holdout_qualified"] and asset["split"] != "train" for asset in assets),
        },
    }
    result["inventory_sha256"] = hashlib.sha256(json.dumps(result, sort_keys=True, ensure_ascii=False).encode()).hexdigest()
    return result


def save_inventory(inventory, output, repo):
    output, repo = Path(output).resolve(), Path(repo).resolve()
    if output.is_relative_to(repo):
        raise ValueError("Private inventory must be outside the repository")
    output.parent.mkdir(parents=True, exist_ok=True)
    # Exclusive creation prevents silently changing an experiment's frozen split.
    descriptor = os.open(output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
        json.dump(inventory, stream, indent=2, ensure_ascii=False, sort_keys=True)
        stream.write("\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--finder", type=Path, required=True)
    parser.add_argument("--repo", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--correlations", type=Path)
    parser.add_argument("--labels", type=Path)
    parser.add_argument("--provenance", type=Path, help="JSON object keyed by absolute asset path")
    parser.add_argument("--seed", default="shaku-transcription-v1")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    overrides = json.loads(args.provenance.read_text()) if args.provenance else None
    result = build_inventory(
        args.repo, args.finder, args.correlations or args.finder / "midi-audio-correlations.csv",
        args.labels or args.finder / "resource-downloads/audio-labels.csv", overrides, args.seed,
    )
    save_inventory(result, args.output, args.repo)
    print(json.dumps({"inventory_sha256": result["inventory_sha256"], **result["summary"]}, sort_keys=True))


if __name__ == "__main__":
    main()
