#!/usr/bin/env python3
"""Prepare private acoustic-reference JSONL for permission-gated datasets.

No downloads, pitch inference, score alignment, or shakuhachi mapping are performed.
Restricted datasets require an explicit frozen composer/family split map; see --help.
"""

import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import re
import subprocess
import sys
import wave


SPLITS = ("train", "validation", "test")
REPO = Path(__file__).resolve().parents[1]


def sha256(path):
    with Path(path).open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def load_json(path):
    def pairs(items):
        result = {}
        for key, value in items:
            if key in result:
                raise ValueError(f"{path}: duplicate JSON key {key!r}")
            result[key] = value
        return result

    with Path(path).open(encoding="utf-8") as stream:
        return json.load(stream, object_pairs_hook=pairs)


def number(value, label, minimum=0):
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise ValueError(f"{label}: expected a finite number")
    value = float(value)
    if not math.isfinite(value) or value < minimum:
        raise ValueError(f"{label}: expected a finite number >= {minimum}")
    return value


def midi_hz(value):
    pitch = number(value, "MIDI pitch")
    if pitch > 127:
        raise ValueError("MIDI pitch outside [0, 127]")
    return 440.0 * 2.0 ** ((pitch - 69.0) / 12.0)


def require_file(path):
    path = Path(path).resolve()
    if not path.is_file():
        raise ValueError(f"Missing required input: {path}")
    return path


def private_path(path):
    path = Path(path).expanduser().resolve()
    if path == REPO or REPO in path.parents:
        raise ValueError(f"Private output/cache must be outside repository: {path}")
    return path


def audio_info(path, channels=None):
    require_file(path)
    try:
        with wave.open(str(path), "rb") as stream:
            count, rate, samples = stream.getnchannels(), stream.getframerate(), stream.getnframes()
    except (wave.Error, EOFError):
        result = subprocess.run(
            ["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries",
             "stream=channels,sample_rate,duration", "-of", "json", str(path)],
            check=True, capture_output=True, text=True,
        )
        streams = json.loads(result.stdout).get("streams", [])
        if len(streams) != 1:
            raise ValueError(f"{path}: missing/ambiguous audio stream")
        stream = streams[0]
        count, rate = int(stream["channels"]), int(stream["sample_rate"])
        samples = float(stream["duration"]) * rate
    if rate <= 0 or samples <= 0 or count <= 0:
        raise ValueError(f"{path}: invalid/empty audio header")
    if channels is not None and count != channels:
        raise ValueError(f"{path}: expected {channels} channels, got {count}")
    return {"sample_rate": rate, "duration_s": samples / rate, "channels": count}


def reference(frames, notes, timing, duration):
    previous = -1.0
    if frames is not None:
        for frame in frames:
            time = number(frame["time_s"], "frame time")
            if time <= previous or time > duration + 0.05:
                raise ValueError("Reference frame timestamps must increase and fit audio")
            previous = time
            if frame["hz"] is not None and number(frame["hz"], "frame Hz") <= 0:
                raise ValueError("Voiced frame Hz must be positive")
    if notes is not None:
        notes.sort(key=lambda event: (event["onset_s"], event["offset_s"]))
        for note in notes:
            onset = number(note["onset_s"], "note onset")
            offset = number(note["offset_s"], "note offset")
            if offset <= onset or offset > duration + 0.05 or number(note["hz"], "note Hz") <= 0:
                raise ValueError("Invalid note interval/frequency or interval beyond audio")
    return {"frames": frames, "notes": notes, "note_timing": timing}


def record(dataset, identity, split, group, audio, refs, args, source, version, license_name):
    info = audio_info(audio, channels=1)
    return {
        "id": f"{dataset}:{identity}", "dataset": dataset, "version": version,
        "license": license_name, "split": split, "group": group,
        "audio": str(Path(audio).resolve()), "audio_sha256": sha256(audio),
        "source": source, "sample_rate": info["sample_rate"], "duration_s": info["duration_s"],
        "reference": refs, "exploratory_subset": args.max_recordings is not None,
    }


def select_recordings(candidates, args):
    candidates = sorted((item for item in candidates if item["split"] in args.split), key=lambda item: item["id"])
    if args.max_recordings is not None:
        candidates = candidates[:args.max_recordings]
    if not candidates:
        raise ValueError("No eligible recordings after split, grouping, and defect exclusions")
    return candidates


def provenance(paths):
    return [
        {"path": str(require_file(path)), "sha256": sha256(path)}
        for path in paths
    ]


def text_rows(path, columns):
    result = []
    with require_file(path).open(encoding="utf-8-sig") as stream:
        for line_number, line in enumerate(stream, 1):
            if not line.strip():
                continue
            fields = line.split()
            if len(fields) != columns:
                raise ValueError(f"{path}:{line_number}: expected {columns} numeric columns")
            try:
                row = [float(value) for value in fields]
            except ValueError as error:
                raise ValueError(f"{path}:{line_number}: nonnumeric reference/header") from error
            if any(not math.isfinite(value) or value < 0 for value in row):
                raise ValueError(f"{path}:{line_number}: invalid numeric reference")
            result.append(row)
    if not result:
        raise ValueError(f"{path}: empty reference is not a silence annotation")
    return result


def urmp_references(f0_path, notes_path, duration):
    frames = [{"time_s": time, "hz": hz if hz > 0 else None} for time, hz in text_rows(f0_path, 2)]
    notes = [{"onset_s": onset, "offset_s": onset + length, "hz": hz}
             for onset, hz, length in text_rows(notes_path, 3)]
    return reference(frames, notes, "dataset_audio_annotation; onset+duration, not MIDI command", duration)


def frozen_groups(path):
    if path is None:
        raise ValueError("URMP/Bach10 require --groups JSON: {piece: {composer, family, split}}")
    groups = load_json(require_file(path))
    if not isinstance(groups, dict) or not groups:
        raise ValueError("Frozen groups must be a nonempty JSON object")
    ownership = {}
    for piece, item in groups.items():
        if not isinstance(item, dict) or item.get("split") not in SPLITS:
            raise ValueError(f"{piece}: invalid frozen split")
        for kind in ("composer", "family"):
            value = item.get(kind)
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"{piece}: missing {kind}")
            canonical = re.sub(r"\W+", "", value.casefold())
            if not canonical:
                raise ValueError(f"{piece}: invalid {kind}")
            if ownership.setdefault((kind, canonical), item["split"]) != item["split"]:
                raise ValueError(f"Frozen {kind} crosses splits: {value}")
    return groups


def restricted_metadata(args):
    if not args.permission_confirmed or not args.version or not args.source or not args.license:
        raise ValueError("URMP/Bach10 require --permission-confirmed --version --source --license (actual applicable terms)")
    return frozen_groups(args.groups)


def urmp(args):
    groups = restricted_metadata(args)
    audio_root = args.audio_root or args.root
    reference_root = args.annotations_root or args.root
    paths = sorted(audio_root.rglob("AuSep_*.wav"))
    if not paths:
        raise ValueError(f"{audio_root}: no URMP AuSep WAV files found")
    references = {}
    for path in reference_root.rglob("*.txt"):
        references.setdefault(path.name, []).append(path)
    candidates = []
    for path in paths:
        match = re.fullmatch(r"AuSep_(\d+)_([a-z]+)_(\d+)_(.+)", path.stem)
        if not match:
            raise ValueError(f"{path}: malformed URMP AuSep filename")
        piece = match[4]
        if piece not in groups:
            raise ValueError(f"Missing frozen composer/family group for URMP piece {piece}")
        candidates.append({"id": path.stem, "audio": path, "piece": piece, "split": groups[piece]["split"]})
    output = []
    for item in select_recordings(candidates, args):
        suffix = item["id"][len("AuSep_"):]
        paths = []
        for prefix in ("F0s_", "Notes_"):
            matches = references.get(prefix + suffix + ".txt", [])
            if len(matches) != 1:
                raise ValueError(f"{item['id']}: require exactly one {prefix} reference")
            paths.append(matches[0])
        info = audio_info(item["audio"], 1)
        refs = urmp_references(*paths, info["duration_s"])
        group = groups[item["piece"]]
        row = record("urmp", item["id"], item["split"], f"composer:{group['composer']}", item["audio"],
                     refs, args, args.source, args.version, args.license)
        row.update(piece=item["piece"], grouping_keys=[f"composer:{group['composer']}", f"piece-family:{group['family']}"],
                   annotations=provenance(paths + [args.groups]), permission_confirmed=True,
                   label_limitations=["Public audio-derived F0/note references; 46ms windows, 10ms hop.",
                                      "F0 timestamps are supplied frame centers, preserved without an extra 23ms shift."])
        output.append(row)
    return output, []


def bach_references(f0_path, notes_path, duration):
    try:
        import numpy as np
        from scipy.io import loadmat
    except ImportError as error:
        raise ValueError("Bach10 adapter requires optional scipy and numpy") from error
    f0_data, note_data = loadmat(f0_path), loadmat(notes_path)
    # Released MATLAB files use plural names; the original v1.0 documentation
    # also describes singular names. Accept only one explicit variant per file.
    f0_keys = [key for key in ("GTF0s", "GTF0") if key in f0_data]
    note_keys = [key for key in ("GTNotes", "GTNote") if key in note_data]
    if len(f0_keys) != 1 or len(note_keys) != 1:
        raise ValueError("Bach10 MAT files require unambiguous GTF0s/GTF0 and GTNotes/GTNote")
    f0 = np.asarray(f0_data[f0_keys[0]])
    cells = np.asarray(note_data[note_keys[0]], dtype=object)
    if f0.ndim != 2 or f0.shape[0] != 4 or f0.shape[1] == 0 or cells.size != 4:
        raise ValueError("Bach10 expected 4xframes GTF0 and four GTNote part cells")
    output = []
    for channel in range(4):
        frames = []
        for index, value in enumerate(f0[channel]):
            pitch = number(float(value), "Bach10 MIDI F0")
            frames.append({"time_s": 0.023 + index * 0.01, "hz": midi_hz(pitch) if pitch > 0 else None})
        notes = []
        part = cells.ravel()[channel]
        if not isinstance(part, np.ndarray) or part.dtype != object:
            raise ValueError("Bach10 GTNote part must be a MATLAB cell array")
        for note in part.ravel():
            note = np.asarray(note)
            if note.ndim != 2 or note.shape[0] != 2 or note.shape[1] < 2:
                raise ValueError("Bach10 note must be a 2xN frame-index/MIDI trajectory (N>=2)")
            indices = [number(float(value), "Bach10 frame index", 1) for value in note[0]]
            if any(value != int(value) for value in indices) or any(right - left != 1 for left, right in zip(indices, indices[1:])):
                raise ValueError("Bach10 note frame indices must be contiguous, one-based integers")
            if indices[-1] > f0.shape[1]:
                raise ValueError("Bach10 note extends beyond F0 frame grid")
            pitches = sorted(number(float(value), "Bach10 note pitch", 0) for value in note[1])
            if pitches[0] <= 0:
                raise ValueError("Bach10 note includes unvoiced/nonpositive pitch")
            middle = len(pitches) // 2
            pitch = pitches[middle] if len(pitches) % 2 else (pitches[middle - 1] + pitches[middle]) / 2
            notes.append({"onset_s": 0.023 + (indices[0] - 1) * 0.01,
                          "offset_s": 0.023 + (indices[-1] - 1) * 0.01, "hz": midi_hz(pitch)})
        output.append(reference(frames, notes, "first/last annotated frame centers; median MIDI trajectory pitch", duration))
    return output


def bach10(args):
    groups = restricted_metadata(args)
    audio_root = args.audio_root or args.root
    annotation_root = args.annotations_root or args.root
    f0_paths = sorted(annotation_root.rglob("*GTF0s*.mat"))
    if not f0_paths:
        raise ValueError(f"{annotation_root}: no Bach10 GTF0s MAT files found")
    candidates = []
    for f0 in f0_paths:
        match = re.fullmatch(r"(?:(.+)-GTF0s|GTF0s_(.+))", f0.stem)
        if not match:
            raise ValueError(f"{f0}: unrecognized Bach10 MAT filename")
        piece = match[1] or match[2]
        if piece not in groups:
            raise ValueError(f"Missing frozen composer/family group for Bach10 piece {piece}")
        candidates.append({"id": piece, "piece": piece, "f0": f0, "split": groups[piece]["split"]})
    output = []
    instruments = ("violin", "clarinet", "saxphone", "bassoon")
    for item in select_recordings(candidates, args):
        piece, f0 = item["piece"], item["f0"]
        note_name = f"{piece}-GTNotes.mat" if f0.stem.endswith("-GTF0s") else f"GTNotes_{piece}.mat"
        note_matches = list(annotation_root.rglob(note_name))
        if len(note_matches) != 1:
            raise ValueError(f"{piece}: missing/ambiguous GTNotes MAT")
        audio = []
        for instrument in instruments:
            matches = list(audio_root.rglob(f"{piece}-{instrument}.wav"))
            if instrument == "saxphone" and not matches:
                matches = list(audio_root.rglob(f"{piece}-saxophone.wav"))
            if len(matches) != 1:
                raise ValueError(f"{piece}: missing/ambiguous isolated {instrument} audio; mixture is not accepted")
            audio.append(matches[0])
        infos = [audio_info(path, 1) for path in audio]
        refs = bach_references(f0, note_matches[0], min(info["duration_s"] for info in infos))
        group = groups[piece]
        for channel, path in enumerate(audio):
            row = record("bach10", f"{piece}:{instruments[channel]}", item["split"], f"composer:{group['composer']}",
                         path, refs[channel], args, args.source, args.version, args.license)
            row.update(piece=piece, channel_index=channel, instrument=instruments[channel],
                       grouping_keys=[f"composer:{group['composer']}", f"piece-family:{group['family']}"],
                       annotations=provenance([f0, note_matches[0], args.groups]), permission_confirmed=True,
                       label_limitations=["YIN-derived F0 with manual corrections; mixture-RMS gate may mask quiet isolated parts.",
                                          "Notes use first/last 10ms-grid frame centers, not sample-accurate attacks/releases.",
                                          "Note Hz is median annotated continuous MIDI trajectory, not score pitch."])
            output.append(row)
    return output, []


def save_manifest(records, output):
    output = private_path(output)
    output.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    if len({row["id"] for row in records}) != len(records):
        raise ValueError("Duplicate normalized record IDs")
    with output.open("x", encoding="utf-8") as stream:
        os.chmod(output, 0o600)
        for row in records:
            stream.write(json.dumps(row, sort_keys=True, allow_nan=False) + "\n")


def parser():
    result = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="Frozen --groups format: {\"piece ID\": {\"composer\": \"canonical name\", \"family\": \"composition family\", \"split\": \"test\"}}.\n"
               "URMP keys are piece abbreviations (e.g. Jupiter); Bach10 keys are full piece IDs.\n"
               "A composer or piece family cannot cross splits. Use one canonical composer name across datasets.\n"
               "--max-recordings selects sorted locally available eligible source recordings (4 parts/Bach10),\n"
               "marks every record exploratory_subset=true, and never changes frozen group ownership.")
    result.add_argument("--dataset", required=True, choices=("urmp", "bach10"))
    result.add_argument("--root", required=True, type=Path, help="Already extracted dataset root; no acquisition is performed")
    result.add_argument("--audio-root", type=Path, help="Optional separate audio root; defaults to --root")
    result.add_argument("--annotations-root", type=Path, help="Optional separate reference root; defaults to --root")
    result.add_argument("--split", nargs="+", choices=SPLITS, default=list(SPLITS))
    result.add_argument("--output", required=True, type=Path, help="New private JSONL outside repository; refuses overwrite")
    result.add_argument("--max-recordings", type=int, help="Optional deterministic exploratory source-recording limit")
    result.add_argument("--permission-confirmed", action="store_true", help="Required for URMP/Bach10; does not infer a license")
    result.add_argument("--version", help="Required exact URMP/Bach10 version")
    result.add_argument("--source", help="Required URMP/Bach10 source/terms URL")
    result.add_argument("--license", help="Required applicable URMP/Bach10 license/permission description")
    result.add_argument("--groups", type=Path, help="Required URMP/Bach10 frozen composer/family split JSON")
    return result


def main(argv=None):
    cli = parser()
    args = cli.parse_args(argv)
    try:
        args.root = args.root.expanduser().resolve()
        if not args.root.is_dir():
            raise ValueError(f"Missing dataset root: {args.root}")
        output = private_path(args.output)
        if output.exists():
            raise ValueError(f"Refusing to overwrite manifest: {output}")
        if args.max_recordings is not None and args.max_recordings <= 0:
            raise ValueError("--max-recordings must be positive")
        records, exclusions = {"urmp": urmp, "bach10": bach10}[args.dataset](args)
        for row in records:
            if args.max_recordings is not None:
                row["subset_selection"] = {"policy": "sorted locally available eligible source-recording ID", "max_recordings": args.max_recordings}
        save_manifest(records, output)
        print(json.dumps({"records": len(records), "output": str(output), "manifest_sha256": sha256(output),
                          "exploratory_subset": args.max_recordings is not None, "exclusions": exclusions}, sort_keys=True), file=sys.stderr)
    except (ValueError, KeyError, TypeError, OSError, subprocess.CalledProcessError) as error:
        cli.exit(2, f"Dataset preparation failed: {error}\n")


if __name__ == "__main__":
    main()
