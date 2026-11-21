import json
import tempfile
import unittest
from pathlib import Path

import transcription_compare as compare


class PairedComparisonTest(unittest.TestCase):
    def test_pitch_ablation_cannot_move_baseline_boundaries_to_fit_reference(self):
        notes = [{"onset_s": 0.1, "offset_s": 0.3, "hz": 440.0}, {"onset_s": 0.4, "offset_s": 0.7, "hz": 440.0}]
        frames = [{"time_s": 0.2, "hz": 880.0}, {"time_s": 0.5, "hz": None}]
        result = compare.fixed_boundary_pitches(notes, frames)
        self.assertEqual(result, [{"onset_s": 0.1, "offset_s": 0.3, "hz": 880.0}])
        self.assertEqual(notes[0]["hz"], 440.0)

    def test_channels_do_not_create_false_independent_uncertainty(self):
        result = compare.uncertainty([{"raw_pitch_accuracy": 0.2, "notes_onset_f1": 0.1, "notes_onset_offset_f1": -0.1}])
        self.assertIsNone(result["raw_pitch_accuracy"]["interval_95"])
        self.assertEqual(result["notes_onset_f1"]["groups"], 1)


    def test_procedural_cases_do_not_produce_real_population_confidence_intervals(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            records, predictions = [], []
            for name in ("vibrato", "breath"):
                records.append({"id": name, "audio_sha256": "hash", "dataset": "procedural-diagnostic", "group": name,
                                "split": "test", "reference": {"frames": [{"time_s": 0.1, "hz": 440.0}],
                                                              "notes": None, "note_timing": "generated"}})
                predictions.append({"id": name, "audio_sha256": "hash", "duration_s": 1.0, "runtime_s": 0.1,
                                    "frames": [{"time_s": 0.1, "hz": 440.0}]})
            (root / "manifest").write_text("".join(json.dumps(row) + "\n" for row in records))
            (root / "predictions").write_text("".join(json.dumps(row) + "\n" for row in predictions))
            result = compare.compare(root / "manifest", root / "predictions", root / "predictions", "pitch")
            self.assertIsNone(result["uncertainty"]["raw_pitch_accuracy"]["interval_95"])
            self.assertEqual(result["uncertainty"]["raw_pitch_accuracy"]["groups"], 0)

    def test_boundary_ablation_rejects_changed_pitch_even_if_metrics_would_improve(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            record = {"id": "one", "audio_sha256": "hash", "dataset": "probe", "group": "one", "split": "test",
                      "reference": {"frames": None, "notes": [], "note_timing": "generated"}}
            baseline = {"id": "one", "audio_sha256": "hash", "duration_s": 1.0, "runtime_s": 0.1,
                        "frames": [{"time_s": 0.1, "hz": 440.0}], "notes": []}
            candidate = dict(baseline, frames=[{"time_s": 0.1, "hz": 880.0}])
            for name, value in (("manifest", record), ("baseline", baseline), ("candidate", candidate)):
                (root / name).write_text(json.dumps(value) + "\n")
            with self.assertRaisesRegex(ValueError, "pitch frame fixed"):
                compare.compare(root / "manifest", root / "baseline", root / "candidate", "boundary")

    def test_same_pitch_reattack_is_scored_separately_from_first_note(self):
        first = {"onset_s": 0.1, "offset_s": 0.3, "hz": 440.0}
        second = {"onset_s": 0.34, "offset_s": 0.6, "hz": 440.0}
        result = compare.subsets({"notes": [first, second]}, [first])
        self.assertEqual(result["same_pitch_reattack"], {"matches": 0, "reference": 1, "recall": 0.0})


if __name__ == "__main__":
    unittest.main()
