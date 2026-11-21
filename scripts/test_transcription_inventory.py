import csv
import tempfile
import unittest
from pathlib import Path

import transcription_inventory as inventory


class TranscriptionInventoryTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.repo = self.root / "repo"
        self.finder = self.root / "finder"
        self.resources = self.repo / "composeApp/src/commonMain/resources/midi"
        self.resources.mkdir(parents=True)
        self.downloads = self.finder / "resource-downloads"
        self.downloads.mkdir(parents=True)
        self.correlations = self.finder / "midi-audio-correlations.csv"
        self.labels = self.downloads / "audio-labels.csv"
        self.write_csv(self.correlations, ["midi", "audio"], [])
        self.write_csv(self.labels, ["file", "label"], [])

    def write_csv(self, path, columns, rows):
        with path.open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(columns)
            writer.writerows(rows)

    def build(self, overrides=None):
        return inventory.build_inventory(self.repo, self.finder, self.correlations, self.labels, overrides)

    def asset(self, name, content):
        path = self.downloads / name
        path.write_bytes(content)
        return path

    def test_build_copy_is_canonicalized_without_losing_original_reference(self):
        source = self.resources / "Song.mid"
        source.write_bytes(b"symbolic")
        generated = self.repo / "composeApp/build/processedResources/metadata/commonMain/midi/Song.mid"
        generated.parent.mkdir(parents=True)
        generated.write_bytes(source.read_bytes())
        audio = self.asset("Song__youtube-identifier.opus", b"audio")
        self.write_csv(self.correlations, ["midi", "audio"], [[generated, audio]])
        self.write_csv(self.labels, ["file", "label"], [[audio, "shakuhachi solo"]])

        result = self.build()

        pair = result["pairs"][0]
        self.assertEqual(pair["score_path"], str(source))
        self.assertEqual(pair["supplied_midi_path"], str(generated))
        self.assertEqual(pair["midi_resolution"], "source_hash_verified")
        self.assertEqual(pair["qualification"], ["score_origin_unknown"])
        self.assertEqual(pair["training_target_status"], "not_a_target_until_acoustically_validated")
        self.assertEqual({asset["split"] for asset in result["assets"]}, {"train"})
        self.assertFalse(any(asset["holdout_qualified"] for asset in result["assets"]))
        self.assertEqual(result, self.build())

    def test_different_build_midi_is_not_silently_replaced(self):
        source = self.resources / "Song.mid"
        source.write_bytes(b"new score")
        generated = self.repo / "processedResources/Song.mid"
        generated.parent.mkdir()
        generated.write_bytes(b"old score")
        audio = self.asset("Song.wav", b"audio")
        self.write_csv(self.correlations, ["midi", "audio"], [[generated, audio]])
        with self.assertRaisesRegex(ValueError, "differs from source"):
            self.build()

    def test_missing_inputs_are_excluded_not_replaced_with_fake_assets(self):
        self.write_csv(self.correlations, ["midi", "audio"], [[self.root / "absent.mid", self.root / "absent.wav"]])
        result = self.build()
        self.assertEqual(result["pairs"][0]["use"], "excluded")
        self.assertEqual(result["pairs"][0]["split"], "excluded")
        self.assertEqual(result["assets"], [])
        self.assertEqual(result["exclusions"][0]["reason"], "missing_file")

    def test_conflicting_solo_labels_are_rejected(self):
        audio = self.asset("Song.wav", b"audio")
        self.write_csv(self.labels, ["file", "label"], [[audio, "shakuhachi solo"], [audio, "shakuhachi with singing"]])
        with self.assertRaisesRegex(ValueError, "Conflicting labels"):
            self.build()

    def test_duplicates_compositions_and_declared_derivatives_cannot_cross_splits(self):
        first = self.asset("first__youtube-shared.opus", b"first encoding")
        alias = self.asset("other__youtube-shared.m4a", b"other encoding")
        copy = self.asset("copy.wav", b"first encoding")
        crop = self.asset("crop.wav", b"different cropped content")
        other_take = self.asset("different-session.wav", b"different performance")
        common = {"origin": "owner_recording", "performer": "performer1", "instrument": "flute1", "session": "session1", "recording_family": "recording1"}
        overrides = {str(path): dict(common) for path in (first, alias, copy, crop, other_take)}
        overrides[str(crop)]["derived_from"] = str(first)
        overrides[str(other_take)].update(performer="performer2", instrument="flute2", session="session2", recording_family="recording2")
        overrides[str(first)]["composition"] = "Known Song"
        overrides[str(other_take)]["composition"] = "Known_Song_2"

        assets = self.build(overrides)["assets"]

        self.assertEqual(len({asset["group_id"] for asset in assets}), 1)
        self.assertEqual(len({asset["split"] for asset in assets}), 1)
        self.assertTrue(all(asset["holdout_qualified"] for asset in assets))

    def test_frozen_inventory_is_private_and_cannot_be_overwritten(self):
        result = self.build()
        with self.assertRaisesRegex(ValueError, "outside the repository"):
            inventory.save_inventory(result, self.repo / "private.json", self.repo)
        target = self.root / "private/inventory.json"
        inventory.save_inventory(result, target, self.repo)
        self.assertEqual(target.stat().st_mode & 0o777, 0o600)
        with self.assertRaises(FileExistsError):
            inventory.save_inventory(result, target, self.repo)

    def test_unknown_provenance_and_partial_downloads_do_not_become_test_references(self):
        self.asset("real.wav", b"audio")
        self.asset("unfinished.webm.part", b"partial")
        result = self.build()
        self.assertEqual([Path(asset["path"]).name for asset in result["assets"]], ["real.wav"])
        self.assertEqual(result["summary"]["qualified_audio_holdouts"], 0)
        self.assertEqual(result["assets"][0]["reference_status"], "not_gold")
        self.assertEqual(result["assets"][0]["split"], "train")

    def test_invalid_or_automatic_origin_cannot_qualify_a_holdout(self):
        audio = self.asset("real.wav", b"audio")
        known = {"performer": "p", "instrument": "i", "session": "s", "recording_family": "r"}
        for origin in ("", None, "unknwon", "invented_origin"):
            with self.subTest(origin=origin), self.assertRaisesRegex(ValueError, "Unrecognized provenance origin"):
                self.build({str(audio): {**known, "origin": origin}})
        result = self.build({str(audio): {**known, "origin": "automatic_transcription"}})
        self.assertFalse(result["assets"][0]["holdout_qualified"])
        self.assertEqual(result["assets"][0]["split"], "train")


if __name__ == "__main__":
    unittest.main()
