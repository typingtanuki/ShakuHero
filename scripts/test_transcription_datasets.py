import json
from pathlib import Path
import struct
import tempfile
import unittest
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

    def test_duplicate_json_metadata_keys_are_not_silently_overwritten(self):
        path = self.root / "duplicate.json"
        path.write_text('{"same": 1, "same": 2}')
        with self.assertRaisesRegex(ValueError, "duplicate JSON key"):
            datasets.load_json(path)

    def test_invalid_reference_times_and_nan_fail(self):
        for frames in ([{"time_s": 0.1, "hz": 100}, {"time_s": 0.1, "hz": None}],
                       [{"time_s": float("nan"), "hz": 100}], [{"time_s": 2, "hz": 100}]):
            with self.subTest(frames=frames), self.assertRaises(ValueError):
                datasets.reference(frames, [], "test", 1)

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





if __name__ == "__main__":
    unittest.main()
