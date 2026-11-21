#!/usr/bin/env python3
"""Prepare private acoustic-reference JSONL from already downloaded public datasets.

No downloads, pitch inference, score alignment, or shakuhachi mapping are performed.
GuitarSet emits six independent hex-pickup channels, never a microphone/mix track.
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
NSYNTH_SOURCE = "https://magenta.tensorflow.org/datasets/nsynth"
GUITARSET_SOURCE = "https://zenodo.org/records/3371780"
GUITARSET_DEFECTS = {
    "04_BN3-154-E_comp": "https://github.com/marl/GuitarSet/issues/5: +0.409s annotation delay",
    "04_Jazz1-200-B_comp": "https://github.com/marl/GuitarSet/issues/5: +0.309s annotation delay",
    "02_Funk2-119-G_comp": "https://github.com/marl/GuitarSet/issues/4: duplicated note",
}
STRINGS = ("E2", "A2", "D3", "G3", "B3", "E4")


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
    return [{"path": str(require_file(path)), "sha256": sha256(path)} for path in paths]


def nsynth(args):
    root = args.root
    directories = []
    for name, split in (("train", "train"), ("valid", "validation"), ("test", "test")):
        directory = root / f"nsynth-{name}"
        if directory.is_dir():
            directories.append((directory, split))
    if not directories:
        match = re.fullmatch(r"nsynth-(train|valid|test)", root.name)
        if not match:
            raise ValueError("NSynth root must contain nsynth-{train,valid,test}, or name one such directory")
        directories = [(root, "validation" if match[1] == "valid" else match[1])]
    candidates, instrument_splits, exclusions = [], {}, []
    for directory, split in directories:
        metadata_path = require_file(directory / "examples.json")
        metadata = load_json(metadata_path)
        if not isinstance(metadata, dict) or not metadata:
            raise ValueError(f"{metadata_path}: expected nonempty object keyed by note ID")
        metadata_hash = sha256(metadata_path)
        for identity, item in metadata.items():
            if not re.fullmatch(r"[A-Za-z0-9_#-]+", identity) or not isinstance(item, dict):
                raise ValueError(f"{metadata_path}: malformed note ID/metadata")
            instrument = item.get("instrument_str")
            if not isinstance(instrument, str) or not instrument:
                raise ValueError(f"{identity}: missing instrument_str")
            if instrument_splits.setdefault(instrument, split) != split:
                raise ValueError(f"NSynth official instrument crosses splits: {instrument}")
            if item.get("note_str", identity) != identity:
                raise ValueError(f"{identity}: note_str mismatch")
            pitch = midi_hz(item["pitch"])
            audio = directory / "audio" / f"{identity}.wav"
            if args.max_recordings is not None and not audio.is_file():
                exclusions.append({"id": identity, "reason": "exploratory subset: audio not downloaded", "path": str(audio)})
                continue
            candidates.append({"id": identity, "split": split, "instrument": instrument,
                               "audio": audio, "pitch": pitch,
                               "metadata": metadata_path, "metadata_hash": metadata_hash, "item": item})
    output = []
    for item in select_recordings(candidates, args):
        info = audio_info(item["audio"], 1)
        if info["sample_rate"] != 16000 or abs(info["duration_s"] - 4.0) > 1 / 16000:
            raise ValueError(f"{item['audio']}: expected official NSynth 4s/16kHz audio")
        refs = reference(None, None, "unavailable; synthesis command interval is diagnostic only", info["duration_s"])
        row = record("nsynth", item["id"], item["split"], f"nsynth:instrument:{item['instrument']}",
                     item["audio"], refs, args, NSYNTH_SOURCE, "2017-04-05-jsonwav", "CC-BY-4.0")
        row.update(nominal_pitch_hz=item["pitch"],
                   command_interval={"onset_s": 0.0, "offset_s": 3.0, "timing": "synthesis_command_not_acoustic"},
                   grouping_keys=[row["group"]],
                   annotations=[{"path": str(item["metadata"]), "sha256": item["metadata_hash"]}],
                   label_limitations=["No annotated acoustic F0, voicing, onset or release; nominal MIDI pitch is not gold.",
                                      "Sample-library tuning, multiphonics, duplicate velocities and release tails may differ from commands."],
                   qualities=item["item"].get("qualities_str"))
        output.append(row)
    return output, exclusions


def jams_events(annotation):
    data = annotation.get("data")
    if isinstance(data, list):
        return data
    if isinstance(data, dict) and all(key in data for key in ("time", "duration", "value")):
        lengths = {len(data[key]) for key in ("time", "duration", "value")}
        if len(lengths) != 1:
            raise ValueError("JAMS column lengths differ")
        return [dict(zip(("time", "duration", "value"), values))
                for values in zip(data["time"], data["duration"], data["value"])]
    raise ValueError("Malformed JAMS data (expected rows or column arrays)")


def guitar_references(path, duration):
    jam = load_json(path)
    annotations = jam.get("annotations")
    if not isinstance(annotations, list):
        raise ValueError(f"{path}: missing JAMS annotations")
    indexed = {}
    for annotation in annotations:
        namespace = annotation.get("namespace")
        if namespace not in ("pitch_contour", "note_midi"):
            continue
        source = str(annotation.get("annotation_metadata", {}).get("data_source"))
        if source not in {str(index) for index in range(6)}:
            raise ValueError(f"{path}: missing/invalid string data_source")
        key = (namespace, int(source))
        if key in indexed:
            raise ValueError(f"{path}: duplicate string annotation {key}")
        indexed[key] = jams_events(annotation)
    refs = []
    for channel in range(6):
        if ("pitch_contour", channel) not in indexed or ("note_midi", channel) not in indexed:
            raise ValueError(f"{path}: missing reference for string {channel}")
        frames = []
        for event in indexed[("pitch_contour", channel)]:
            value = event["value"]
            frequency = number(value["frequency"], "GuitarSet F0")
            voiced = value["voiced"]
            if voiced not in (True, False, 0, 1):
                raise ValueError("GuitarSet voiced must be boolean")
            frames.append({"time_s": number(event["time"], "GuitarSet timestamp"),
                           "hz": frequency if voiced and frequency > 0 else None})
        notes = []
        for event in indexed[("note_midi", channel)]:
            onset = number(event["time"], "GuitarSet onset")
            notes.append({"onset_s": onset, "offset_s": onset + number(event["duration"], "GuitarSet duration"),
                          "hz": midi_hz(event["value"])})
        # Sparse contour omissions are unknown, not manufactured unvoiced labels.
        refs.append(reference(frames if frames else None, notes, "dataset_audio_annotation", duration))
    return refs


def decode_channel(audio, destination, channel, ffmpeg="ffmpeg"):
    destination = private_path(destination)
    if destination.exists():
        raise ValueError(f"Refusing to overwrite cached audio: {destination}")
    destination.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    subprocess.run([ffmpeg, "-nostdin", "-v", "error", "-n", "-i", str(audio),
                    "-map", "0:a:0", "-af", f"pan=mono|c0=c{channel}", "-c:a", "pcm_s24le",
                    str(destination)], check=True, capture_output=True, text=True)
    os.chmod(destination, 0o600)
    return destination


def guitarset(args):
    annotation_root = args.annotations_root or args.root
    audio_root = args.audio_root or args.root
    paths = sorted(annotation_root.rglob("*.jams"))
    if not paths:
        raise ValueError(f"{annotation_root}: no GuitarSet JAMS found")
    if args.cache is None:
        raise ValueError("GuitarSet requires --cache outside the repository")
    cache = private_path(args.cache)
    candidates, exclusions, seen = [], [], set()
    for path in paths:
        identity = path.stem
        if identity in seen:
            raise ValueError(f"Duplicate GuitarSet recording {identity}")
        seen.add(identity)
        match = re.fullmatch(r"(0[0-5])_(BN|Jazz|Rock|SS|Funk)([123])-\d+-[^_]+_(comp|solo)", identity)
        if not match:
            raise ValueError(f"Unrecognized GuitarSet recording ID: {identity}")
        performer, style = match[1], match[2]
        split = "train" if performer in ("00", "01", "02", "03") else "validation" if performer == "04" else "test"
        # Freeze broad repertoire-family ownership before selecting any subset.
        # Pool progression, key, tempo and comp/solo variants within each style.
        composition_split = "test" if style == "Funk" else "validation" if style == "Jazz" else "train"
        if identity in GUITARSET_DEFECTS:
            exclusions.append({"id": identity, "reason": GUITARSET_DEFECTS[identity]})
            continue
        if split != composition_split:
            exclusions.append({"id": identity, "reason": "performer/composition split conflict", "performer_split": split,
                               "composition_split": composition_split})
            continue
        candidates.append({"id": identity, "split": split, "performer": performer,
                           "composition": style, "jams": path})
    audio_paths = {}
    for path in audio_root.rglob("*.wav"):
        audio_paths.setdefault(path.name, []).append(path)
    if args.max_recordings is not None:
        available = []
        for item in candidates:
            if any(audio_paths.get(item["id"] + suffix) for suffix in ("_hex_cln.wav", "_hex.wav")):
                available.append(item)
            else:
                exclusions.append({"id": item["id"], "reason": "exploratory subset: six-channel hex audio not downloaded"})
        candidates = available
    output = []
    for item in select_recordings(candidates, args):
        matches = audio_paths.get(item["id"] + "_hex_cln.wav", [])
        variant = "debleeded_hex"
        if not matches:
            matches = audio_paths.get(item["id"] + "_hex.wav", [])
            variant = "original_hex"
        if len(matches) != 1:
            raise ValueError(f"{item['id']}: require exactly one six-channel hex file, never mic/mix")
        audio = matches[0]
        info = audio_info(audio, 6)
        refs = guitar_references(item["jams"], info["duration_s"])
        origin = provenance([audio, item["jams"]])
        for channel in range(6):
            target = cache / f"{item['id']}-{origin[0]['sha256'][:16]}-string{channel}.wav"
            decoded = decode_channel(audio, target, channel, args.ffmpeg)
            decoded_info = audio_info(decoded, 1)
            if decoded_info["sample_rate"] != info["sample_rate"] or abs(decoded_info["duration_s"] - info["duration_s"]) > 1 / info["sample_rate"]:
                raise ValueError("Channel decoding changed sample rate or duration")
            group = f"guitarset:composition:{item['composition']}"
            row = record("guitarset", f"{item['id']}:string{channel}", item["split"], group, decoded,
                         refs[channel], args, GUITARSET_SOURCE, "1.1.0", "CC-BY-4.0")
            row.update(recording_id=item["id"], performer=item["performer"], composition=item["composition"],
                       grouping_keys=[group, f"guitarset:performer:{item['performer']}"],
                       channel_index=channel, string=STRINGS[channel], audio_variant=variant,
                       original_audio=str(audio.resolve()), annotations=origin,
                       label_limitations=["Audio-derived pitch/note annotations, not perfect manual labels; hex crosstalk remains possible.",
                                          "Only supplied contour timestamps scored; sparse omissions are unknown, not unvoiced.",
                                          "Known issue #4/#5 recordings excluded; no silent annotation shifts or note merging."],
                       split_policy="performer-v1; family Funk=test,Jazz=validation,BN/Rock/SS=train; conflicts excluded")
            output.append(row)
    return output, exclusions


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
               "GuitarSet retains performer 00..03/train,04/validation,05/test only when repertoire-family\n"
               "ownership agrees (BN/Rock/SS=train,Jazz=validation,Funk=test); conflicts/known defects excluded.\n"
               "--max-recordings selects sorted locally available eligible source recordings (6 strings/GuitarSet,4 parts/Bach10),\n"
               "marks every record exploratory_subset=true, and never changes frozen group ownership.")
    result.add_argument("--dataset", required=True, choices=("nsynth", "guitarset", "urmp", "bach10"))
    result.add_argument("--root", required=True, type=Path, help="Already extracted dataset root; no acquisition is performed")
    result.add_argument("--audio-root", type=Path, help="Optional separate audio root (not used by NSynth)")
    result.add_argument("--annotations-root", type=Path, help="Optional separate annotation root (not used by NSynth)")
    result.add_argument("--split", nargs="+", choices=SPLITS, default=list(SPLITS))
    result.add_argument("--output", required=True, type=Path, help="New private JSONL outside repository; refuses overwrite")
    result.add_argument("--cache", type=Path, help="Private GuitarSet channel cache outside repository; refuses existing channel files")
    result.add_argument("--max-recordings", type=int, help="Optional deterministic exploratory source-recording limit")
    result.add_argument("--ffmpeg", default="ffmpeg", help="Channel decoder executable")
    result.add_argument("--permission-confirmed", action="store_true", help="Required for URMP/Bach10; does not infer a license")
    result.add_argument("--version", help="Required exact URMP/Bach10 version; permissive versions are pinned")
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
        if args.dataset in ("nsynth", "guitarset") and (args.version or args.source or args.license):
            raise ValueError("NSynth/GuitarSet version, source and CC-BY-4.0 license are pinned; overrides are not accepted")
        records, exclusions = {"nsynth": nsynth, "guitarset": guitarset, "urmp": urmp, "bach10": bach10}[args.dataset](args)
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
