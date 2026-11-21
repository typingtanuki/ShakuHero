import contextlib
import io
import json
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import unittest
from unittest import mock
import wave

import transcription_datasets as datasets

try:
    import numpy as np
    from scipy.io import savemat
except ImportError:
    np = None
    savemat = None


class DatasetAdaptersTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)

    def args(self, dataset, **overrides):
        result = datasets.parser().parse_args([
            "--dataset", dataset, "--root", str(self.root),
            "--output", str(self.root / "manifest.jsonl"),
        ])
        for key, value in overrides.items():
            setattr(result, key, value)
        return result

    def json_file(self, path, value):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(value), encoding="utf-8")
        return path

    def wav(self, path, channels=1, rate=1000, duration=1):
        path.parent.mkdir(parents=True, exist_ok=True)
        with wave.open(str(path), "wb") as stream:
            stream.setnchannels(channels)
            stream.setsampwidth(2)
            stream.setframerate(rate)
            sample = struct.pack("<" + "h" * channels, *[1000 + index * 1000 for index in range(channels)])
            stream.writeframes(sample * int(rate * duration))
        return path

    def jams(self, path, columnar=False):
        annotations = []
        # Deliberately reverse annotations: channel identity comes from data_source,
        # not annotation order, contour event order, or consecutive note pitch.
        for channel in reversed(range(6)):
            frames = [{"time": 0.023, "duration": 0.01,
                       "value": {"frequency": 100.5 + channel, "voiced": True}},
                      {"time": 0.033, "duration": 0.01,
                       "value": {"frequency": 0, "voiced": False}}]
            notes = [{"time": 0.1, "duration": 0.2, "value": 60 + channel},
                     {"time": 0.4, "duration": 0.2, "value": 60 + channel}]
            for namespace, events in (("pitch_contour", frames), ("note_midi", notes)):
                if columnar:
                    events = {key: [event[key] for event in events] for key in ("time", "duration", "value")}
                annotations.append({"namespace": namespace, "annotation_metadata": {"data_source": str(channel)},
                                    "data": events})
        return self.json_file(path, {"annotations": annotations, "file_metadata": {"duration": 1}})

    def nsynth_fixture(self, split="test", instrument="flute_acoustic_001", pitch=69):
        directory = self.root / f"nsynth-{split}"
        identity = f"{instrument}-069-100"
        self.json_file(directory / "examples.json", {identity: {"instrument_str": instrument,
                       "pitch": pitch, "note_str": identity, "qualities_str": ["long_release"]}})
        self.wav(directory / "audio" / f"{identity}.wav", rate=16000, duration=4)
        return directory, identity

    def test_nsynth_nominal_pitch_and_command_interval_are_never_gold(self):
        directory, identity = self.nsynth_fixture()
        rows, excluded = datasets.nsynth(self.args("nsynth", root=directory))
        self.assertEqual(excluded, [])
        self.assertEqual(len(rows), 1)
        row = rows[0]
        self.assertEqual(row["id"], f"nsynth:{identity}")
        self.assertIsNone(row["reference"]["frames"])
        self.assertIsNone(row["reference"]["notes"])
        self.assertEqual(row["nominal_pitch_hz"], 440)
        self.assertEqual(row["command_interval"], {"onset_s": 0, "offset_s": 3,
                                                "timing": "synthesis_command_not_acoustic"})
        self.assertEqual(row["license"], "CC-BY-4.0")
        self.assertEqual(row["source"], datasets.NSYNTH_SOURCE)
        self.assertEqual(row["audio_sha256"], datasets.sha256(row["audio"]))
        self.assertEqual(row["annotations"][0]["sha256"], datasets.sha256(directory / "examples.json"))

    def test_nsynth_instrument_cannot_cross_official_splits_even_with_limit(self):
        self.nsynth_fixture("train")
        self.nsynth_fixture("test")
        with self.assertRaisesRegex(ValueError, "instrument crosses splits"):
            datasets.nsynth(self.args("nsynth", max_recordings=1))

    def test_nsynth_valid_directory_keeps_official_validation_split(self):
        self.nsynth_fixture("valid")
        rows, _ = datasets.nsynth(self.args("nsynth", split=["validation"]))
        self.assertEqual(rows[0]["split"], "validation")
        self.assertIn("instrument:flute_acoustic_001", rows[0]["group"])

    def test_missing_nsynth_audio_does_not_generate_nominal_reference(self):
        directory, _ = self.nsynth_fixture()
        next((directory / "audio").iterdir()).unlink()
        with self.assertRaisesRegex(ValueError, "Missing required input"):
            datasets.nsynth(self.args("nsynth"))

    def test_duplicate_json_metadata_keys_are_not_silently_overwritten(self):
        path = self.root / "duplicate.json"
        path.write_text('{"same": 1, "same": 2}')
        with self.assertRaisesRegex(ValueError, "duplicate JSON key"):
            datasets.load_json(path)

    def test_guitar_repeated_same_string_pitch_remains_two_notes(self):
        path = self.jams(self.root / "recording.jams")
        refs = datasets.guitar_references(path, 1)
        self.assertEqual(len(refs), 6)
        notes = refs[0]["notes"]
        self.assertEqual(len(notes), 2)
        self.assertEqual([note["onset_s"] for note in notes], [0.1, 0.4])
        self.assertEqual(notes[0]["hz"], notes[1]["hz"])
        self.assertAlmostEqual(notes[0]["offset_s"], 0.3)

    def test_guitar_timestamps_and_actual_f0_are_not_nominal_notes(self):
        path = self.jams(self.root / "recording.jams", columnar=True)
        refs = datasets.guitar_references(path, 1)
        self.assertEqual(refs[5]["frames"], [{"time_s": 0.023, "hz": 105.5}, {"time_s": 0.033, "hz": None}])
        self.assertNotAlmostEqual(refs[5]["frames"][0]["hz"], refs[5]["notes"][0]["hz"])
        self.assertEqual(len(refs[5]["frames"]), 2)  # No invented silence at omitted timestamps.

    def test_missing_guitar_string_reference_fails(self):
        path = self.jams(self.root / "recording.jams")
        jam = json.loads(path.read_text())
        jam["annotations"].pop()
        self.json_file(path, jam)
        with self.assertRaisesRegex(ValueError, "missing reference for string"):
            datasets.guitar_references(path, 1)

    def test_duplicate_guitar_string_annotation_fails(self):
        path = self.jams(self.root / "recording.jams")
        jam = json.loads(path.read_text())
        jam["annotations"].append(jam["annotations"][0])
        self.json_file(path, jam)
        with self.assertRaisesRegex(ValueError, "duplicate string annotation"):
            datasets.guitar_references(path, 1)

    def test_empty_contour_is_unknown_not_fabricated_silence(self):
        path = self.jams(self.root / "recording.jams")
        jam = json.loads(path.read_text())
        jam["annotations"][0]["data"] = []
        self.json_file(path, jam)
        self.assertIsNone(datasets.guitar_references(path, 1)[5]["frames"])

    def test_invalid_reference_times_and_nan_fail(self):
        for frames in ([{"time_s": 0.1, "hz": 100}, {"time_s": 0.1, "hz": None}],
                       [{"time_s": float("nan"), "hz": 100}], [{"time_s": 2, "hz": 100}]):
            with self.subTest(frames=frames), self.assertRaises(ValueError):
                datasets.reference(frames, [], "test", 1)

    def test_guitar_mix_is_not_accepted_as_monophonic_source(self):
        identity = "05_Funk1-114-Ab_solo"
        self.jams(self.root / f"{identity}.jams")
        self.wav(self.root / f"{identity}_mix.wav")
        with self.assertRaisesRegex(ValueError, "six-channel hex file, never mic/mix"):
            datasets.guitarset(self.args("guitarset", cache=self.root / "cache"))

    def test_guitar_hex_must_have_six_channels(self):
        identity = "05_Funk1-114-Ab_solo"
        self.jams(self.root / f"{identity}.jams")
        self.wav(self.root / f"{identity}_hex_cln.wav", channels=1)
        with self.assertRaisesRegex(ValueError, "expected 6 channels"):
            datasets.guitarset(self.args("guitarset", cache=self.root / "cache"))

    def test_guitar_group_quadrants_are_disjoint_and_conflicts_reported(self):
        accepted = ["00_Rock1-100-C_comp", "03_SS3-100-C_solo", "04_Jazz2-100-C_comp", "05_Funk1-100-C_solo"]
        conflicting = ["00_Funk1-100-C_comp", "04_Rock1-100-C_comp", "05_Jazz2-100-C_solo"]
        for identity in accepted + conflicting + ["04_BN3-154-E_comp", "02_Funk2-119-G_comp"]:
            self.jams(self.root / f"{identity}.jams")
        # Selection is intercepted before decoding; no fixture can hide mix acceptance.
        original = datasets.select_recordings
        selected = []

        def capture(candidates, args):
            selected.extend(original(candidates, args))
            return []

        with mock.patch.object(datasets, "select_recordings", side_effect=capture):
            rows, excluded = datasets.guitarset(self.args("guitarset", cache=self.root / "cache"))
        self.assertEqual(rows, [])
        self.assertEqual({item["id"] for item in selected}, set(accepted))
        self.assertEqual({item["id"] for item in excluded}, set(conflicting + ["04_BN3-154-E_comp", "02_Funk2-119-G_comp"]))
        for key in ("performer", "composition"):
            ownership = {}
            for item in selected:
                self.assertEqual(ownership.setdefault(item[key], item["split"]), item["split"])
        self.assertTrue(any("issues/5" in item["reason"] for item in excluded))
        self.assertTrue(any("issues/4" in item["reason"] for item in excluded))

    @unittest.skipUnless(shutil.which("ffmpeg"), "ffmpeg not installed")
    def test_guitar_real_channel_decode_preserves_channel_index_and_timestamp(self):
        identity = "05_Funk1-114-Ab_solo"
        self.jams(self.root / f"{identity}.jams")
        self.wav(self.root / f"{identity}_hex_cln.wav", channels=6)
        self.wav(self.root / f"{identity}_hex.wav", channels=6)
        rows, excluded = datasets.guitarset(self.args("guitarset", cache=self.root / "cache", split=["test"], max_recordings=1))
        self.assertEqual(excluded, [])
        self.assertEqual(len(rows), 6)
        for channel, row in enumerate(rows):
            decoded = subprocess.run(["ffmpeg", "-v", "error", "-i", row["audio"], "-f", "s16le", "-"],
                                     check=True, capture_output=True).stdout
            self.assertEqual(struct.unpack("<h", decoded[:2])[0], (channel + 1) * 1000)
            self.assertEqual(row["channel_index"], channel)
            self.assertEqual(row["audio_variant"], "debleeded_hex")
            self.assertEqual(row["reference"]["frames"][0]["time_s"], 0.023)
            self.assertEqual(row["reference"]["frames"][0]["hz"], 100.5 + channel)
            self.assertEqual(row["duration_s"], 1)
            self.assertEqual(row["sample_rate"], 1000)
            self.assertTrue(row["exploratory_subset"])
            self.assertEqual(Path(row["audio"]).stat().st_mode & 0o777, 0o600)
        with self.assertRaisesRegex(ValueError, "overwrite cached audio"):
            datasets.guitarset(self.args("guitarset", cache=self.root / "cache", split=["test"], max_recordings=1))

    def test_urmp_supplied_frame_centers_and_onset_duration_are_preserved(self):
        f0 = self.root / "F0s.txt"
        notes = self.root / "Notes.txt"
        f0.write_text("0.023 440.25\n0.033 0\n")
        notes.write_text("0.1 441 0.25\n0.4 441 0.2\n")
        refs = datasets.urmp_references(f0, notes, 1)
        self.assertEqual(refs["frames"], [{"time_s": 0.023, "hz": 440.25}, {"time_s": 0.033, "hz": None}])
        self.assertEqual(refs["notes"][0], {"onset_s": 0.1, "offset_s": 0.35, "hz": 441})
        self.assertEqual(len(refs["notes"]), 2)

    def test_missing_empty_and_malformed_text_references_fail_explicitly(self):
        with self.assertRaisesRegex(ValueError, "Missing required input"):
            datasets.text_rows(self.root / "missing.txt", 2)
        path = self.root / "invalid.txt"
        for content in ("", "time frequency\n", "0.023 440 extra\n", "0.023 nan\n", "0.023 -440\n"):
            path.write_text(content)
            with self.subTest(content=content), self.assertRaises(ValueError):
                datasets.text_rows(path, 2)

    def restricted_args(self, dataset="urmp", **overrides):
        groups = self.json_file(self.root / "groups.json", {
            "Jupiter": {"composer": "Holst", "family": "Jupiter", "split": "test"}})
        return self.args(dataset, permission_confirmed=True, version="explicit-fixture-version",
                         source="https://example.org/supplied-terms", license="explicit fixture permission",
                         groups=groups, **overrides)

    def test_restricted_rights_are_never_inferred(self):
        for dataset in ("urmp", "bach10"):
            with self.subTest(dataset=dataset), self.assertRaisesRegex(ValueError, "permission-confirmed"):
                datasets.restricted_metadata(self.args(dataset))
        for missing in ("permission_confirmed", "version", "source", "license"):
            args = self.restricted_args()
            setattr(args, missing, None)
            with self.subTest(missing=missing), self.assertRaises(ValueError):
                datasets.restricted_metadata(args)

    def test_frozen_composer_or_piece_family_cannot_cross_splits(self):
        for composer, family in (("Holst", "Different piece"), ("Other composer", "Jupiter")):
            groups = self.json_file(self.root / "groups.json", {
                "one": {"composer": "Holst", "family": "Jupiter", "split": "train"},
                "two": {"composer": composer, "family": family, "split": "test"}})
            with self.subTest(composer=composer), self.assertRaisesRegex(ValueError, "crosses splits"):
                datasets.frozen_groups(groups)

    def test_urmp_separated_tracks_share_frozen_group_and_reference_hashes(self):
        for track, instrument in ((1, "vn"), (2, "vc")):
            suffix = f"{track}_{instrument}_01_Jupiter"
            self.wav(self.root / f"AuSep_{suffix}.wav")
            (self.root / f"F0s_{suffix}.txt").write_text("0.023 440\n0.033 0\n")
            (self.root / f"Notes_{suffix}.txt").write_text("0.1 440 0.5\n")
        rows, _ = datasets.urmp(self.restricted_args())
        self.assertEqual(len(rows), 2)
        self.assertEqual(rows[0]["group"], rows[1]["group"])
        self.assertEqual({row["split"] for row in rows}, {"test"})
        self.assertTrue(all(row["version"] == "explicit-fixture-version" for row in rows))
        self.assertTrue(all(len(row["annotations"]) == 3 for row in rows))
        next(self.root.glob("Notes_*.txt")).unlink()
        with self.assertRaisesRegex(ValueError, "Notes_ reference"):
            datasets.urmp(self.restricted_args())

    def test_frozen_map_requires_every_discovered_piece(self):
        self.wav(self.root / "AuSep_1_fl_03_Dance.wav")
        with self.assertRaisesRegex(ValueError, "Missing frozen composer/family"):
            datasets.urmp(self.restricted_args())

    @unittest.skipUnless(savemat is not None, "optional scipy not installed")
    def test_bach_matlab_midi_trajectory_and_one_based_frame_centers(self):
        f0_path, notes_path = self.root / "GTF0s.mat", self.root / "GTNotes.mat"
        f0 = np.array([[69, 69.2, 0, 69], [60, 60, 0, 0], [50, 50, 0, 0], [40, 40, 0, 0]])
        parts = np.empty((4, 1), dtype=object)
        for index, pitch in enumerate((69, 60, 50, 40)):
            part = np.empty((1, 1), dtype=object)
            part[0, 0] = np.array([[1, 2], [pitch, pitch + 0.2]])
            parts[index, 0] = part
        savemat(f0_path, {"GTF0s": f0})
        savemat(notes_path, {"GTNotes": parts})
        refs = datasets.bach_references(f0_path, notes_path, 1)
        self.assertEqual(len(refs), 4)
        self.assertEqual(refs[0]["frames"][0], {"time_s": 0.023, "hz": 440})
        self.assertIsNone(refs[0]["frames"][2]["hz"])
        self.assertAlmostEqual(refs[0]["notes"][0]["onset_s"], 0.023)
        self.assertAlmostEqual(refs[0]["notes"][0]["offset_s"], 0.033)
        self.assertAlmostEqual(refs[0]["notes"][0]["hz"], datasets.midi_hz(69.1))
        savemat(f0_path, {"GTF0s": f0.T})
        with self.assertRaisesRegex(ValueError, "4xframes"):
            # Four-square would not prove orientation, so use a non-four-frame matrix.
            savemat(f0_path, {"GTF0s": np.ones((3, 4))})
            datasets.bach_references(f0_path, notes_path, 1)

    def test_private_output_refuses_repo_and_overwrite(self):
        with self.assertRaisesRegex(ValueError, "outside repository"):
            datasets.private_path(datasets.REPO / "manifest.jsonl")
        target = self.root / "manifest.jsonl"
        datasets.save_manifest([{"id": "one"}], target)
        self.assertEqual(target.stat().st_mode & 0o777, 0o600)
        with self.assertRaises(FileExistsError):
            datasets.save_manifest([{"id": "two"}], target)
        self.assertEqual(json.loads(target.read_text())["id"], "one")
        with self.assertRaisesRegex(ValueError, "Duplicate normalized"):
            datasets.save_manifest([{"id": "same"}, {"id": "same"}], self.root / "duplicate.jsonl")

    def test_subset_limit_is_deterministic_and_keeps_frozen_split(self):
        candidates = [{"id": identity, "split": split} for identity, split in
                      (("z", "test"), ("a", "train"), ("b", "test"))]
        args = self.args("nsynth", split=["test"], max_recordings=1)
        self.assertEqual(datasets.select_recordings(candidates, args), [{"id": "b", "split": "test"}])
        self.assertEqual(datasets.select_recordings(list(reversed(candidates)), args), [{"id": "b", "split": "test"}])

    def test_cli_writes_exploratory_marker_and_pinned_metadata(self):
        self.nsynth_fixture()
        target = self.root / "subset.jsonl"
        with contextlib.redirect_stderr(io.StringIO()) as stderr:
            datasets.main(["--dataset", "nsynth", "--root", str(self.root), "--split", "test",
                           "--max-recordings", "1", "--output", str(target)])
        row = json.loads(target.read_text())
        self.assertTrue(row["exploratory_subset"])
        self.assertEqual(row["subset_selection"]["max_recordings"], 1)
        self.assertEqual(row["split"], "test")
        self.assertEqual(row["version"], "2017-04-05-jsonwav")
        self.assertEqual(json.loads(stderr.getvalue())["manifest_sha256"], datasets.sha256(target))

    def test_exploratory_nsynth_subset_reports_undownloaded_audio(self):
        directory, identity = self.nsynth_fixture()
        metadata_path = directory / "examples.json"
        metadata = json.loads(metadata_path.read_text())
        metadata["bass_acoustic_000-060-100"] = {
            "instrument_str": "bass_acoustic_000", "pitch": 60}
        self.json_file(metadata_path, metadata)
        rows, excluded = datasets.nsynth(self.args("nsynth", max_recordings=1))
        self.assertEqual([row["id"] for row in rows], [f"nsynth:{identity}"])
        self.assertEqual(excluded[0]["id"], "bass_acoustic_000-060-100")
        self.assertIn("not downloaded", excluded[0]["reason"])
        with self.assertRaisesRegex(ValueError, "Missing required input"):
            datasets.nsynth(self.args("nsynth"))

    def test_exploratory_guitar_subset_selects_only_locally_available_hex(self):
        for identity in ("05_Funk1-100-C_comp", "05_Funk1-100-C_solo"):
            self.jams(self.root / f"{identity}.jams")
        self.wav(self.root / "05_Funk1-100-C_solo_hex_cln.wav", channels=6)
        selected = []
        original = datasets.select_recordings

        def capture(candidates, args):
            selected.extend(original(candidates, args))
            return []

        with mock.patch.object(datasets, "select_recordings", side_effect=capture):
            _, excluded = datasets.guitarset(self.args("guitarset", cache=self.root / "cache", max_recordings=1))
        self.assertEqual([item["id"] for item in selected], ["05_Funk1-100-C_solo"])
        self.assertEqual(excluded[0]["id"], "05_Funk1-100-C_comp")
        self.assertIn("not downloaded", excluded[0]["reason"])

    def test_cli_rejects_pinned_overrides_and_nonpositive_limit(self):
        for extra in (["--version", "different"], ["--max-recordings", "0"]):
            with self.subTest(extra=extra), contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as error:
                datasets.main(["--dataset", "nsynth", "--root", str(self.root),
                               "--output", str(self.root / "output.jsonl"), *extra])
            self.assertEqual(error.exception.code, 2)


if __name__ == "__main__":
    unittest.main()
