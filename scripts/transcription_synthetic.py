#!/usr/bin/env python3
"""Generate private, grouped MIDI-derived synthetic pairs, not real-recording gold."""

import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import random
import statistics
import subprocess

from transcription_alignment_io import midi_voices
from transcription_evaluate import jsonl
from transcription_inventory import save_inventory, sha256

REPO = Path(__file__).resolve().parents[1]
SPLITS = ("train", "validation", "test")
RENDERER_SPLITS = {"guide": "train", "sample": "validation", "harmonic": "test"}


def stable_seed(seed, *parts):
    payload = json.dumps([str(seed), *parts], sort_keys=True, separators=(",", ":"))
    return int(hashlib.sha256(payload.encode()).hexdigest()[:16], 16)


def content_fingerprint(notes):
    """Collapse transposed/time-scaled copies as well as frozen inventory groups."""
    start = notes[0]["onset_s"]
    pitch = notes[0]["midi_pitch"]
    unit = statistics.median(note["offset_s"] - note["onset_s"] for note in notes)
    content = [[round((note["onset_s"] - start) / unit, 5),
                round((note["offset_s"] - start) / unit, 5), note["midi_pitch"] - pitch]
               for note in notes]
    return hashlib.sha256(json.dumps(content, separators=(",", ":")).encode()).hexdigest()


def load_sources(inventory, sample_rate=22050):
    sources, excluded = [], []
    for asset in sorted(inventory["assets"], key=lambda row: row["id"]):
        if asset["kind"] != "midi":
            continue
        path = Path(asset["path"])
        if sha256(path) != asset["sha256"]:
            raise ValueError(f"Frozen MIDI content changed: {path}")
        try:
            voices = midi_voices(path)
        except (ValueError, OSError, EOFError) as error:
            excluded.append({"source_id": asset["id"], "reason": str(error)})
            continue
        for voice in voices:
            if (voice["percussion"] or not voice["monophonic"] or len(voice["notes"]) < 8
                    or voice["notes"][7]["offset_s"] - voice["notes"][0]["onset_s"] > 30):
                excluded.append({"source_id": asset["id"], "track_index": voice["track_index"],
                                 "channel": voice["channel"], "reason": "requires >=8 nonpercussion monophonic notes within 30 seconds"})
                continue
            bounded = [note for note in voice["notes"][:32] if note["offset_s"] - voice["notes"][0]["onset_s"] <= 30]
            low = 440 * 2 ** ((min(note["midi_pitch"] for note in bounded) - 69 - 3) / 12)
            high = 440 * 2 ** ((max(note["midi_pitch"] for note in bounded) - 69 + 3) / 12)
            if low < 50 or high > sample_rate * 0.12:
                excluded.append({"source_id": asset["id"], "track_index": voice["track_index"],
                                 "channel": voice["channel"], "reason": "excerpt plus declared modulation exceeds renderer frequency band"})
                continue
            sources.append({"asset": asset, "voice": voice,
                            "content_fingerprint": content_fingerprint(voice["notes"]),
                            "excerpt_fingerprint": content_fingerprint(bounded)})
    return sources, excluded


def group_sources(sources):
    """Union every shared frozen group, file hash and normalized melodic content."""
    parents = list(range(len(sources)))

    def root(index):
        while parents[index] != index:
            parents[index] = parents[parents[index]]
            index = parents[index]
        return index

    seen = {}
    for index, source in enumerate(sources):
        asset = source["asset"]
        excerpt = source.get("excerpt_fingerprint") or content_fingerprint(excerpt_notes(source["voice"]["notes"]))
        for key in (("inventory", asset["group_id"]), ("sha256", asset["sha256"]),
                    ("content", source["content_fingerprint"]), ("excerpt", excerpt)):
            if key in seen:
                parents[root(index)] = root(seen[key])
            else:
                seen[key] = index
    grouped = {}
    for index, source in enumerate(sources):
        grouped.setdefault(root(index), []).append(source)
    result = {}
    for rows in grouped.values():
        identity = sorted({row["asset"]["group_id"] for row in rows})
        family = hashlib.sha256(json.dumps(identity).encode()).hexdigest()
        result[family] = sorted(rows, key=lambda row: (row["asset"]["id"], row["voice"]["track_index"], row["voice"]["channel"]))
    return result


def allocate_groups(groups, seed, namespace):
    ordered = sorted(groups, key=lambda key: (stable_seed(seed, namespace, str(key)), str(key)))
    return {key: SPLITS[index % len(SPLITS)] for index, key in enumerate(ordered)}


def excerpt_notes(notes, max_notes=32, max_seconds=30.0):
    start = notes[0]["onset_s"]
    selected = [dict(note, source_note_index=index) for index, note in enumerate(notes[:max_notes])
                if note["offset_s"] - start <= max_seconds]
    if len(selected) < 8:
        raise ValueError("Source has fewer than eight notes in the bounded excerpt")
    return selected


def performed_events(notes, seed):
    """Continuous monotone tempo warp followed by explicit, nonmerged event edits."""
    rng = random.Random(seed)
    origin = notes[0]["onset_s"]
    tempo = {"scale": rng.uniform(0.8, 1.2), "depth": rng.uniform(0.08, 0.22),
             "period_s": rng.uniform(5.0, 14.0), "phase": rng.uniform(0, 2 * math.pi)}
    initial_gap = rng.uniform(0.25, 1.1)
    long_gap = rng.uniform(1.0, 2.4)
    gap_index = len(notes) // 2
    tuning = rng.uniform(-28.0, 28.0)
    gain_db = rng.uniform(-9.0, -1.0)
    indices = rng.sample(range(len(notes)), 4)
    delete_index, substitute_index, reattack_index, ornament_index = indices

    def warp(time):
        time -= origin
        omega = 2 * math.pi / tempo["period_s"]
        return initial_gap + tempo["scale"] * (time + tempo["depth"] / omega *
            (math.sin(tempo["phase"] + omega * time) - math.sin(tempo["phase"])))

    events, edits = [], []

    def event(index, onset, offset, pitch, operation, velocity, suffix=""):
        return {"id": f"event-{index}{suffix}", "source_note_index": index if index < len(notes) else None,
                "onset_s": onset, "offset_s": offset, "midi_pitch": pitch,
                "hz": 440.0 * 2 ** ((pitch - 69 + tuning / 100) / 12),
                "velocity": velocity, "volume": min(0.8, velocity / 127 * 10 ** (gain_db / 20)),
                "operation": operation, "bend_start_cents": rng.uniform(-35, 15),
                "bend_end_cents": rng.uniform(-15, 35), "vibrato_cents": rng.uniform(4, 24),
                "vibrato_rate_hz": rng.uniform(4, 6.5)}

    for index, note in enumerate(notes):
        onset = warp(note["onset_s"]) + (long_gap if index >= gap_index else 0)
        end = warp(note["offset_s"]) + (long_gap if index >= gap_index else 0)
        offset = onset + (end - onset) * rng.uniform(0.78, 0.94)
        pitch, velocity = note["midi_pitch"], note["velocity"]
        if index == delete_index:
            edits.append({"operation": "delete", "source_note_index": index,
                          "warped_onset_s": onset, "warped_offset_s": offset})
            continue
        if index == substitute_index:
            pitch = rng.choice([pitch + step for step in (-2, -1, 1, 2) if 0 <= pitch + step <= 127])
            events.append(event(index, onset, offset, pitch, "substitute", velocity))
        elif index == reattack_index:
            midpoint = (onset + offset) / 2
            gap = min(0.035, (offset - onset) / 8)
            events.extend([event(index, onset, midpoint - gap / 2, pitch, "reattack", velocity, "a"),
                           event(index, midpoint + gap / 2, offset, pitch, "reattack", velocity, "b")])
        elif index == ornament_index:
            duration = min(0.075, (offset - onset) / 3)
            ornament_pitch = pitch + 2 if pitch <= 125 else pitch - 2
            events.extend([event(index, onset, onset + duration * 0.9, ornament_pitch, "ornament", velocity, "o"),
                           event(index, onset + duration, offset, pitch, "match", velocity)])
        else:
            events.append(event(index, onset, offset, pitch, "match", velocity))
    insertion_start = max(item["offset_s"] for item in events) + rng.uniform(0.12, 0.3)
    events.append(event(len(notes), insertion_start, insertion_start + rng.uniform(0.12, 0.3),
                        notes[-1]["midi_pitch"], "insert", 65))
    events.sort(key=lambda row: (row["onset_s"], row["id"]))
    trailing_gap = rng.uniform(1.0, 1.8)
    parameters = {"tempo_curve": dict(tempo, formula="scale*(t+depth/omega*(sin(phase+omega*t)-sin(phase)))"),
                  "source_origin_s": origin, "initial_gap_s": initial_gap, "long_gap_s": long_gap,
                  "long_gap_before_source_index": gap_index, "trailing_gap_s": trailing_gap,
                  "tuning_cents": tuning, "gain_db": gain_db}
    return events, edits, parameters, events[-1]["offset_s"] + trailing_gap


def build_plan(sources, samples, seed, families_per_split=3, variants=2, sample_rate=22050):
    if not 1 <= variants <= 8 or not 1 <= families_per_split <= 100 or not 8000 <= sample_rate <= 96000:
        raise ValueError("Require variants 1..8, families-per-split 1..100, sample-rate 8000..96000")
    grouped = group_sources(sources)
    family_splits = allocate_groups(grouped, seed, "score-family")
    instruments = {str(row["instrument"]) for row in samples}
    instrument_splits = allocate_groups(instruments, seed, "sample-instrument")
    # Start at validation so even a one-instrument donor set has an eligible group.
    rotation = {"train": "validation", "validation": "test", "test": "train"}
    instrument_splits = {key: rotation[value] for key, value in instrument_splits.items()}
    # Exact duplicate sample waveforms must not become a second instrument identity.
    sample_hash_instruments = {}
    for sample in samples:
        sample_hash_instruments.setdefault(sample["audio_sha256"], set()).add(str(sample["instrument"]))
    ambiguous = {instrument for values in sample_hash_instruments.values() if len(values) > 1 for instrument in values}
    clips, exclusions, memberships = [], [], []
    for split in SPLITS:
        families = sorted((key for key in grouped if family_splits[key] == split),
                          key=lambda key: stable_seed(seed, "selection", key))[:families_per_split]
        if len(families) != families_per_split:
            raise ValueError(f"Need {families_per_split} distinct eligible score families in {split}; found {len(families)}")
        for family in families:
            candidates = grouped[family]
            source = candidates[stable_seed(seed, "voice", family) % len(candidates)]
            try:
                intended = excerpt_notes(source["voice"]["notes"])
            except ValueError:
                eligible = [(row, excerpt_notes(row["voice"]["notes"])) for row in candidates
                            if sum(note["offset_s"] - row["voice"]["notes"][0]["onset_s"] <= 30
                                   for note in row["voice"]["notes"][:32]) >= 8]
                if not eligible:
                    raise ValueError(f"Family {family} has no bounded eight-note excerpt")
                source, intended = eligible[0]
            memberships.append({"score_family": family, "split": split,
                                "inventory_group_ids": sorted({row["asset"]["group_id"] for row in candidates}),
                                "source_sha256s": sorted({row["asset"]["sha256"] for row in candidates}),
                                "content_fingerprints": sorted({row["content_fingerprint"] for row in candidates})})
            for variant in range(variants):
                performance_seed = stable_seed(seed, family, variant, "performance")
                events, edits, parameters, duration = performed_events(intended, performance_seed)
                renderer_options = [(name, None) for name in ("guide", "harmonic")]
                renderer_options.extend(("sample", row) for row in sorted(samples, key=lambda row: row["id"]))
                for renderer, sample in renderer_options:
                    instrument = str(sample["instrument"]) if sample else None
                    reason = None
                    if RENDERER_SPLITS[renderer] != split:
                        reason = "renderer_family_split_conflict"
                    elif sample and instrument_splits[instrument] != split:
                        reason = "sample_instrument_split_conflict"
                    elif instrument in ambiguous:
                        reason = "duplicate_sample_content_across_instruments"
                    if reason:
                        exclusions.append({"score_family": family, "variant": variant, "split": split,
                                           "renderer_family": renderer, "sample_id": sample["id"] if sample else None,
                                           "reason": reason})
                        continue
                    clip_seed = stable_seed(seed, family, variant, renderer, sample["id"] if sample else "")
                    rng = random.Random(clip_seed)
                    clip_id = hashlib.sha256(f"{clip_seed}:{family}:{variant}".encode()).hexdigest()[:24]
                    effects = {"seed": clip_seed, "gain_db": rng.uniform(-3, 2),
                               "room_wet": rng.uniform(0.03, 0.25), "room_decay_s": rng.uniform(0.15, 0.65),
                               "noise_snr_db": rng.uniform(30, 48), "breath_level": rng.uniform(0, 0.008),
                               "codec": "opus" if variant % 2 else "none", "codec_bitrate_kbps": 64}
                    clips.append({"id": clip_id, "split": split, "score_family": family, "variant": variant,
                                  "seed": clip_seed, "performance_seed": performance_seed,
                                  "renderer_family": renderer, "sample_instrument": instrument,
                                  "sample": sample, "sample_rate": sample_rate, "duration_s": duration,
                                  "source": {"id": source["asset"]["id"], "sha256": source["asset"]["sha256"],
                                             "path": source["asset"]["path"], "group_id": source["asset"]["group_id"],
                                             "inventory_split": source["asset"].get("split"),
                                             "provenance": source["asset"].get("provenance", {}),
                                             "voice": {key: value for key, value in source["voice"].items() if key != "notes"},
                                             "original_nominal_events": source["voice"]["notes"]},
                                  "content_fingerprint": source["content_fingerprint"],
                                  "excerpt_fingerprint": content_fingerprint(intended),
                                  "intended_score": intended, "performed_events": events,
                                  "deleted_events": edits, "performance": parameters, "effects_parameters": effects})
    if not any(row["renderer_family"] == "sample" for row in clips):
        raise ValueError("Samples must include an unambiguous instrument allocated to validation")
    plan = {"schema": "shaku-synthetic-v1", "seed": seed, "clips": clips, "exclusions": exclusions,
            "score_memberships": memberships, "instrument_memberships": instrument_splits,
            "all_score_memberships": family_splits,
            "selection_policy": "seeded balanced family assignment independent of frozen inventory split; selected before performance transforms",
            "renderer_memberships": dict(RENDERER_SPLITS),
            "truth_policy": {"scope": "controlled synthetic only; no real-world or NSynth unseen-accuracy claim",
                             "source_scores": "unknown-origin allowed; not real-recording gold",
                             "sample_pitch_timing": "nominal MIDI pitch and command intervals, not independently verified acoustic F0/onsets/offsets",
                             "release": "command note-off is not dry acoustic release or reverberation-tail end",
                             "instrument_identity": "NSynth metadata only; no verified physical-instrument identity",
                             "generalization": "instrument shift is confounded with renderer shift; no isolated instrument-generalization claim",
                             "sparse_frames": "omitted dry centers are unknown/ambiguous; hz:null means known unvoiced, never fill omitted centers"}}
    validate_no_leaks(plan["clips"])
    return plan


def validate_no_leaks(clips):
    memberships = {}
    for clip in clips:
        keys = [("score_family", clip["score_family"]), ("renderer_family", clip["renderer_family"]),
                ("source_sha256", clip["source"]["sha256"]), ("inventory_group", clip["source"]["group_id"])]
        if clip.get("content_fingerprint"):
            keys.append(("melodic_content", clip["content_fingerprint"]))
        if clip.get("excerpt_fingerprint"):
            keys.append(("rendered_excerpt", clip["excerpt_fingerprint"]))
        if clip.get("sample"):
            keys.extend([("sample_instrument", str(clip["sample"]["instrument"])),
                         ("sample_audio_sha256", clip["sample"]["audio_sha256"])])
        for key in keys:
            if key in memberships and memberships[key] != clip["split"]:
                raise ValueError(f"Cross-split leakage for {key}")
            memberships[key] = clip["split"]


def save_jsonl(rows, path):
    path = Path(path).resolve()
    if path.is_relative_to(REPO):
        raise ValueError("Private JSONL must be outside repository")
    descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
        for row in rows:
            stream.write(json.dumps(row, sort_keys=True, allow_nan=False) + "\n")


def save_audio(samples, sample_rate, path):
    import soundfile as sf

    descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "wb") as stream:
        sf.write(stream, samples, sample_rate, format="WAV", subtype="PCM_16")


def generate(inventory_path, renderer_jar, samples_path, output_dir, seed, families_per_split=3, variants=2, sample_rate=22050):
    import numpy as np
    import soundfile as sf
    import transcription_synthetic_audio as audio_backend

    output = Path(output_dir).resolve()
    if output.is_relative_to(REPO):
        raise ValueError("Private corpus output must be outside repository")
    output.mkdir(parents=True, exist_ok=False, mode=0o700)
    inventory_path, renderer_jar = Path(inventory_path).resolve(), Path(renderer_jar).resolve()
    inventory = json.loads(inventory_path.read_text())
    samples = jsonl(samples_path)
    required = {"id", "instrument", "instrument_family_str", "instrument_source_str", "pitch", "audio", "audio_sha256", "license", "version"}
    for sample in samples:
        if not required <= sample.keys() or sha256(sample["audio"]) != sample["audio_sha256"]:
            raise ValueError(f"Incomplete/changed sample record: {sample.get('id')}")
    sources, source_exclusions = load_sources(inventory, sample_rate)
    plan = build_plan(sources, samples, seed, families_per_split, variants, sample_rate)
    plan.update(inventory={"path": str(inventory_path), "sha256": sha256(inventory_path)},
                renderer_jar={"path": str(renderer_jar), "sha256": sha256(renderer_jar)},
                samples_manifest={"path": str(Path(samples_path).resolve()), "sha256": sha256(samples_path)},
                implementation={"generator_sha256": sha256(__file__),
                                "audio_backend_sha256": sha256(audio_backend.__file__)},
                source_exclusions=source_exclusions)
    for clip in plan["clips"]:
        clip["dry_audio"] = str(output / f"{clip['id']}.dry.wav")
        clip["audio"] = str(output / f"{clip['id']}.wav")
        clip["provenance_hashes"] = {
            "inventory_sha256": plan["inventory"]["sha256"],
            "renderer_jar_sha256": plan["renderer_jar"]["sha256"] if clip["renderer_family"] != "sample" else None,
            "samples_manifest_sha256": plan["samples_manifest"]["sha256"] if clip["sample"] else None,
            **plan["implementation"]}
    save_inventory(plan, output / "plan.json", REPO)
    requests = [{"id": clip["id"], "renderer": clip["renderer_family"], "sample_rate": sample_rate,
                 "duration_s": clip["duration_s"],
                 "events": [{key: event[key] for key in ("onset_s", "offset_s", "hz", "volume", "bend_start_cents",
                             "bend_end_cents", "vibrato_cents", "vibrato_rate_hz") if key in event}
                            for event in clip["performed_events"]], "audio_output": clip["dry_audio"]}
                for clip in plan["clips"] if clip["renderer_family"] != "sample"]
    requests_path, response_path = output / "renderer-requests.jsonl", output / "renderer-results.jsonl"
    save_jsonl(requests, requests_path)
    subprocess.run(["java", "-jar", str(renderer_jar), "--requests", str(requests_path), "--output", str(response_path)], check=True)
    os.chmod(response_path, 0o600)
    responses = {row["id"]: row for row in jsonl(response_path)}
    if set(responses) != {row["id"] for row in requests}:
        raise ValueError("JVM renderer response IDs do not match requests")
    completed = []
    for clip in plan["clips"]:
        if clip["renderer_family"] == "sample":
            dry = audio_backend.render_sample(clip["performed_events"], sample_rate, clip["duration_s"], clip["sample"], clip["seed"])
            save_audio(dry, sample_rate, clip["dry_audio"])
            dry, actual_rate = sf.read(clip["dry_audio"], dtype="float64")
            reference = {"kind": "nominal_sample_commands_only", "frames": None,
                         "events": clip["performed_events"], "independent_acoustic_ground_truth": False}
            renderer_metadata = {"sample_id": clip["sample"]["id"], "sample_sha256": clip["sample"]["audio_sha256"]}
        else:
            rendered = responses[clip["id"]]
            if Path(rendered["audio"]).resolve() != Path(clip["dry_audio"]) or rendered["audio_sha256"] != sha256(clip["dry_audio"]):
                raise ValueError("JVM audio path/hash differs from request")
            if rendered["renderer"] != clip["renderer_family"] or rendered["sample_rate"] != sample_rate:
                raise ValueError("JVM renderer identity/sample rate differs from request")
            dry, actual_rate = sf.read(clip["dry_audio"], dtype="float64")
            reference = {"kind": "dry_oscillator_f0", "frames": rendered["frames"],
                         "events": rendered["events"], "independent_acoustic_ground_truth": False,
                         "scope": "known renderer oscillator trajectory, not perceptual/reverberant target"}
            reference["missing_centers"] = "unknown; retain omissions, do not interpolate or fill as unvoiced"
            renderer_metadata = rendered["metadata"]
        if actual_rate != sample_rate or dry.ndim != 1 or not np.isfinite(dry).all():
            raise ValueError("Renderer must produce finite mono audio at requested sample rate")
        os.chmod(clip["dry_audio"], 0o600)
        wet, effects_metadata = audio_backend.apply_effects(dry, sample_rate, clip["effects_parameters"])
        mapping = effects_metadata.get("source_mapping")
        if not mapping or mapping.get("kind") not in {"identity", "affine"}:
            raise ValueError("Effects backend must provide an explicit source clock mapping")
        scale, offset = float(mapping.get("scale", 1)), float(mapping.get("offset_s", 0))
        if not math.isfinite(scale) or scale <= 0 or not math.isfinite(offset):
            raise ValueError("Invalid effects source-clock mapping")
        wet = np.asarray(wet)
        if wet.ndim != 1 or not np.isfinite(wet).all():
            raise ValueError("Effects must produce finite mono audio")
        save_audio(wet, sample_rate, clip["audio"])
        reference["clock"] = "dry_source_seconds"
        reference["wet_clock_mapping"] = mapping
        clip.update(dry_sha256=sha256(clip["dry_audio"]), audio_sha256=sha256(clip["audio"]),
                    dry_reference=reference, renderer_metadata=renderer_metadata,
                    effects_metadata=effects_metadata, output_duration_s=len(wet) / sample_rate)
        completed.append(clip)
    validate_no_leaks(completed)
    save_jsonl(completed, output / "manifest.jsonl")
    summary = {"schema": plan["schema"], "seed": seed, "manifest_sha256": sha256(output / "manifest.jsonl"),
               "clips": len(completed), "counts": {split: sum(row["split"] == split for row in completed) for split in SPLITS},
               "plan_sha256": sha256(output / "plan.json"), "truth_policy": plan["truth_policy"]}
    save_inventory(summary, output / "summary.json", REPO)
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inventory", required=True, type=Path)
    parser.add_argument("--renderer-jar", required=True, type=Path)
    parser.add_argument("--samples", required=True, type=Path, help="NSynth sample records JSONL")
    parser.add_argument("--output-dir", required=True, type=Path, help="New private directory outside Git")
    parser.add_argument("--seed", default="shaku-synthetic-v1")
    parser.add_argument("--families-per-split", type=int, default=3)
    parser.add_argument("--variants", type=int, default=2)
    parser.add_argument("--sample-rate", type=int, default=22050)
    args = parser.parse_args()
    print(json.dumps(generate(args.inventory, args.renderer_jar, args.samples, args.output_dir,
                              args.seed, args.families_per_split, args.variants, args.sample_rate), sort_keys=True))


if __name__ == "__main__":
    main()
