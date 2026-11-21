import copy
import json
import math
from pathlib import Path
import tempfile
import unittest

from transcription_inventory import sha256
from transcription_synthetic import (allocate_groups, build_plan, content_fingerprint,
                                     group_sources, load_sources, performed_events,
                                     save_audio, save_jsonl, validate_no_leaks)


def notes_for(family=0):
    # Different interval structures, not merely transposed copies.
    return [{"onset_s": index * 0.4, "offset_s": index * 0.4 + 0.3,
             "midi_pitch": 60 + (index * (family + 1) + index * index) % 13,
             "velocity": 90} for index in range(12)]


def source_for(family):
    notes = notes_for(family)
    return {"asset": {"id": f"source-{family}", "sha256": f"hash-{family}",
                      "group_id": f"group-{family}", "path": f"/private/{family}.mid", "split": "train"},
            "voice": {"track_index": 1, "channel": 0, "notes": notes,
                      "monophonic": True, "percussion": False},
            "content_fingerprint": content_fingerprint(notes)}


def samples_for_test():
    return [{"id": f"sample-{index}", "instrument": index, "audio_sha256": f"sample-hash-{index}",
             "audio": f"/private/{index}.wav", "pitch": 60, "license": "CC-BY-4.0", "version": "NSynth2017",
             "instrument_family_str": "flute", "instrument_source_str": "acoustic"}
            for index in range(6)]


class SyntheticEventsTest(unittest.TestCase):
    def test_deterministic_events_preserve_edits_and_reattacks(self):
        notes = notes_for()
        frozen = copy.deepcopy(notes)
        result = performed_events(notes, 37)
        self.assertEqual(result, performed_events(notes, 37))
        self.assertNotEqual(result, performed_events(notes, 38))
        self.assertEqual(notes, frozen)
        events, deleted, parameters, duration = result
        self.assertEqual(len(deleted), 1)
        deleted_index = deleted[0]["source_note_index"]
        self.assertNotIn(deleted_index, [event["source_note_index"] for event in events])
        self.assertEqual(sum(event["operation"] == "insert" for event in events), 1)
        self.assertEqual(sum(event["operation"] == "substitute" for event in events), 1)
        self.assertEqual(sum(event["operation"] == "ornament" for event in events), 1)
        substitution = next(event for event in events if event["operation"] == "substitute")
        self.assertNotEqual(substitution["midi_pitch"], notes[substitution["source_note_index"]]["midi_pitch"])
        ornament = next(event for event in events if event["operation"] == "ornament")
        self.assertLess(ornament["offset_s"] - ornament["onset_s"], 0.075)
        self.assertIsNone(next(event for event in events if event["operation"] == "insert")["source_note_index"])
        repeated = [event for event in events if event["operation"] == "reattack"]
        self.assertEqual(len(repeated), 2)
        self.assertEqual(repeated[0]["midi_pitch"], repeated[1]["midi_pitch"])
        self.assertEqual(repeated[0]["source_note_index"], repeated[1]["source_note_index"])
        self.assertLess(repeated[0]["offset_s"], repeated[1]["onset_s"])
        self.assertGreater(events[0]["onset_s"], 0)
        self.assertGreater(duration - events[-1]["offset_s"], 0.9)
        self.assertGreater(parameters["long_gap_s"], 0.9)
        self.assertGreater(parameters["tempo_curve"]["depth"], 0)
        for index, event in enumerate(events):
            self.assertLess(event["onset_s"], event["offset_s"])
            self.assertGreater(event["hz"], 0)
            self.assertTrue(math.isfinite(event["hz"]))
            if index:
                self.assertLessEqual(events[index - 1]["offset_s"], event["onset_s"])

    def test_same_pitch_original_notes_remain_distinct(self):
        notes = notes_for()
        for note in notes:
            note["midi_pitch"] = 69
        events = performed_events(notes, 3)[0]
        original_matches = [event for event in events if event["operation"] == "match"]
        self.assertGreater(len(original_matches), 5)
        self.assertEqual(len({event["source_note_index"] for event in original_matches}), len(original_matches))
        self.assertEqual(len({event["id"] for event in events}), len(events))

    def test_tempo_warp_is_continuous_positive_rate(self):
        parameters = performed_events(notes_for(), 4)[2]["tempo_curve"]
        for step in range(100):
            time = step / 10
            derivative = parameters["scale"] * (1 + parameters["depth"] *
                math.cos(parameters["phase"] + 2 * math.pi * time / parameters["period_s"]))
            self.assertGreater(derivative, 0)


class SyntheticSplitTest(unittest.TestCase):
    def test_identical_rendered_prefixes_cannot_leak_via_different_unused_suffixes(self):
        sources = [source_for(0), source_for(1)]
        prefix = [{"onset_s": index * 0.4, "offset_s": index * 0.4 + 0.3,
                   "midi_pitch": 60 + index % 5, "velocity": 90} for index in range(32)]
        for index, source in enumerate(sources):
            source["voice"]["notes"] = copy.deepcopy(prefix) + [
                {"onset_s": 13.0, "offset_s": 13.3, "midi_pitch": 76 + index, "velocity": 90}]
            source["content_fingerprint"] = content_fingerprint(source["voice"]["notes"])
        self.assertNotEqual(sources[0]["content_fingerprint"], sources[1]["content_fingerprint"])
        self.assertEqual(len(group_sources(sources)), 1)

    def plan(self):
        return build_plan([source_for(index) for index in range(9)], samples_for_test(), "test-seed",
                          families_per_split=2, variants=2)

    def test_reproducibility_without_input_order_dependence(self):
        first = self.plan()
        second = build_plan(list(reversed([source_for(index) for index in range(9)])),
                            list(reversed(samples_for_test())), "test-seed", families_per_split=2, variants=2)
        self.assertEqual(first, second)
        self.assertEqual(json.dumps(first, sort_keys=True), json.dumps(self.plan(), sort_keys=True))

    def test_actual_manifest_groups_are_disjoint(self):
        plan = self.plan()
        validate_no_leaks(plan["clips"])
        self.assertEqual({row["split"] for row in plan["clips"]}, {"train", "validation", "test"})
        self.assertEqual({row["renderer_family"] for row in plan["clips"]}, {"guide", "sample", "harmonic"})
        for field in ("score_family", "renderer_family", "sample_instrument"):
            owners = {}
            for clip in plan["clips"]:
                if clip[field] is not None:
                    owners.setdefault(clip[field], set()).add(clip["split"])
            self.assertTrue(all(len(splits) == 1 for splits in owners.values()))
        self.assertIn("renderer_family_split_conflict", {row["reason"] for row in plan["exclusions"]})
        self.assertIn("sample_instrument_split_conflict", {row["reason"] for row in plan["exclusions"]})
        for membership in plan["score_memberships"]:
            variants = {row["variant"] for row in plan["clips"] if row["score_family"] == membership["score_family"]}
            self.assertEqual(variants, {0, 1})

    def test_validator_rejects_each_actual_leak_dimension(self):
        clips = self.plan()["clips"]
        for field in ("score_family", "renderer_family", "content_fingerprint"):
            corrupted = copy.deepcopy(clips)
            a = corrupted[0]
            b = next(row for row in corrupted if row["split"] != a["split"])
            b[field] = a[field]
            with self.assertRaisesRegex(ValueError, "Cross-split leakage"):
                validate_no_leaks(corrupted)
        for field in ("sha256", "group_id"):
            corrupted = copy.deepcopy(clips)
            a = corrupted[0]
            b = next(row for row in corrupted if row["split"] != a["split"])
            b["source"][field] = a["source"][field]
            with self.assertRaisesRegex(ValueError, "Cross-split leakage"):
                validate_no_leaks(corrupted)
        sample = next(row for row in clips if row["sample"])
        for field in ("instrument", "audio_sha256"):
            corrupted = copy.deepcopy(clips)
            non_sample = next(row for row in corrupted if row["split"] != sample["split"])
            non_sample["sample"] = {"instrument": "different", "audio_sha256": "different"}
            non_sample["sample"][field] = sample["sample"][field]
            with self.assertRaisesRegex(ValueError, "Cross-split leakage"):
                validate_no_leaks(corrupted)

    def test_duplicate_transposed_and_rescaled_content_is_one_family(self):
        a, b, c = source_for(0), source_for(1), source_for(2)
        b["asset"]["group_id"] = a["asset"]["group_id"]
        c["voice"]["notes"] = [dict(note, onset_s=note["onset_s"] * 2 + 3,
                                         offset_s=note["offset_s"] * 2 + 3,
                                         midi_pitch=note["midi_pitch"] + 5) for note in a["voice"]["notes"]]
        c["content_fingerprint"] = content_fingerprint(c["voice"]["notes"])
        grouped = group_sources([a, b, c])
        self.assertEqual(len(grouped), 1)
        self.assertEqual(len(next(iter(grouped.values()))), 3)

    def test_too_few_families_and_unbounded_variants_fail(self):
        with self.assertRaisesRegex(ValueError, "distinct eligible score families"):
            build_plan([source_for(0)], samples_for_test(), "seed")
        for variants in (0, 9):
            with self.assertRaises(ValueError):
                build_plan([source_for(0)], samples_for_test(), "seed", variants=variants)

    def test_allocation_stable_under_group_order(self):
        self.assertEqual(allocate_groups(["a", "b", "c"], 7, "groups"),
                         allocate_groups(["c", "a", "b"], 7, "groups"))


class SyntheticPrivateIOTest(unittest.TestCase):
    def test_actual_midi_voice_provenance_and_frozen_hash(self):
        import mido

        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "source.mid"
            midi = mido.MidiFile()
            track = mido.MidiTrack()
            midi.tracks.append(track)
            for index in range(12):
                track.append(mido.Message("note_on", channel=0, note=60 + index % 3, velocity=90, time=0))
                track.append(mido.Message("note_off", channel=0, note=60 + index % 3, velocity=0, time=240))
            midi.save(path)
            asset = {"id": "original", "sha256": sha256(path), "path": str(path), "kind": "midi", "group_id": "family"}
            sources, exclusions = load_sources({"assets": [asset]})
            self.assertFalse(exclusions)
            self.assertEqual(len(sources), 1)
            self.assertEqual(sources[0]["asset"], asset)
            self.assertEqual(len(sources[0]["voice"]["notes"]), 12)
            asset["sha256"] = "wrong"
            with self.assertRaisesRegex(ValueError, "Frozen MIDI content changed"):
                load_sources({"assets": [asset]})

    def test_private_exclusive_jsonl_and_wav(self):
        import numpy as np

        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "rows.jsonl"
            save_jsonl([{"id": "one"}], path)
            self.assertEqual(path.stat().st_mode & 0o777, 0o600)
            with self.assertRaises(FileExistsError):
                save_jsonl([], path)
            audio = Path(directory) / "audio.wav"
            save_audio(np.zeros(20), 8000, audio)
            self.assertEqual(audio.stat().st_mode & 0o777, 0o600)
            with self.assertRaises(FileExistsError):
                save_audio(np.zeros(20), 8000, audio)


if __name__ == "__main__":
    unittest.main()
