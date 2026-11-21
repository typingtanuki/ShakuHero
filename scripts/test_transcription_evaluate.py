import unittest

import transcription_evaluate as evaluation


class AcousticEvaluationTest(unittest.TestCase):
    def test_note_matching_is_one_to_one_and_does_not_hide_duplicate_predictions(self):
        target = {"onset_s": 1.0, "offset_s": 2.0, "hz": 440.0}
        result = evaluation.note_metrics([target], [target, dict(target)], True)
        self.assertEqual(result["matches"], 1)
        self.assertEqual(result["false_positives"], 1)
        self.assertAlmostEqual(result["f1"], 2 / 3)

    def test_pitch_or_onset_errors_cannot_be_warped_away(self):
        target = {"onset_s": 1.0, "offset_s": 2.0, "hz": 440.0}
        for changed in (dict(target, hz=880.0), dict(target, onset_s=1.2)):
            result = evaluation.note_metrics([target], [changed], False)
            self.assertEqual(result["matches"], 0)
            self.assertEqual(result["false_negatives"], 1)

    def test_offsets_have_duration_scaled_tolerance_separate_from_onsets(self):
        target = {"onset_s": 1.0, "offset_s": 2.0, "hz": 440.0}
        observed = dict(target, offset_s=2.3)
        self.assertEqual(evaluation.note_metrics([target], [observed], False)["matches"], 1)
        self.assertEqual(evaluation.note_metrics([target], [observed], True)["matches"], 0)
        observed["offset_s"] = 2.19
        self.assertEqual(evaluation.note_metrics([target], [observed], True)["matches"], 1)

    def test_bipartite_matching_reassigns_a_shared_candidate_to_maximize_cardinality(self):
        targets = [
            {"onset_s": 0.1, "offset_s": 0.2, "hz": 440.0},
            {"onset_s": 0.17, "offset_s": 0.3, "hz": 440.0},
        ]
        predictions = [
            {"onset_s": 0.13, "offset_s": 0.23, "hz": 440.0},
            {"onset_s": 0.06, "offset_s": 0.16, "hz": 440.0},
        ]
        self.assertEqual(evaluation.note_metrics(targets, predictions, False)["matches"], 2)

    def test_unvoiced_and_octave_errors_keep_their_denominators(self):
        target = [{"time_s": t, "hz": hz} for t, hz in [(0.1, 440.0), (0.2, 440.0), (0.3, None)]]
        predicted = [{"time_s": t, "hz": hz} for t, hz in [(0.1, 880.0), (0.2, None), (0.3, 440.0)]]
        result = evaluation.frame_metrics(target, predicted)
        self.assertEqual(result["octave_error_frames"], 1)
        self.assertEqual(result["missed_voiced_frames"], 1)
        self.assertEqual(result["false_voiced_frames"], 1)
        self.assertEqual(result["voicing"]["recall"], 0.5)
        self.assertEqual(result["raw_pitch_accuracy"], 0.0)
        self.assertAlmostEqual(result["conditional_mean_absolute_cents"], 1200.0)

    def test_missing_time_support_is_not_a_correct_pitch(self):
        result = evaluation.frame_metrics([{"time_s": 2.0, "hz": 440.0}], [{"time_s": 0.0, "hz": 440.0}])
        self.assertEqual(result["time_supported_frames"], 0)
        self.assertEqual(result["missed_voiced_frames"], 1)
        self.assertEqual(result["raw_pitch_accuracy"], 0.0)

    def test_run_decoder_keeps_a_real_unvoiced_gap_between_same_pitch_notes(self):
        frames = [{"time_s": i * 0.01, "hz": 440.0 if i < 10 or i >= 20 else None} for i in range(30)]
        notes = evaluation.notes_from_frames(frames, 0.3)
        self.assertEqual([(note["onset_s"], note["offset_s"]) for note in notes], [(0.0, 0.1), (0.2, 0.3)])

    def test_nominal_nsynth_label_is_not_treated_as_frame_or_note_truth(self):
        record = {"id": "sample", "audio_sha256": "hash", "dataset": "nsynth", "split": "test", "group": "instrument", "nominal_pitch_hz": 440.0, "reference": {"frames": None, "notes": None, "note_timing": "midi_command_only"}}
        prediction = {"id": "sample", "audio_sha256": "hash", "runtime_s": 0.1, "duration_s": 4.0, "frames": [{"time_s": 0.1, "hz": 440.0}]}
        result = evaluation.evaluate(record, prediction)
        self.assertIsNone(result["frame_metrics"])
        self.assertIsNone(result["notes_onset"])
        self.assertFalse(result["nominal_pitch_diagnostic"]["is_acoustic_ground_truth"])
        with self.assertRaisesRegex(ValueError, "hash"):
            evaluation.evaluate(record, dict(prediction, audio_sha256="wrong"))

    def test_invalid_pitch_and_unsorted_timestamps_are_rejected(self):
        for frames in ([{"time_s": 0.0, "hz": -1}], [{"time_s": 0.1, "hz": 440}, {"time_s": 0.0, "hz": 440}]):
            with self.assertRaises(ValueError):
                evaluation.frames_validated(frames)

    def test_sparse_pitch_labels_do_not_claim_whole_recording_voicing_precision(self):
        reference = [{"time_s": time, "hz": 440.0} for time in (0.1, 0.105)]
        predicted = [{"time_s": 0.1, "hz": 440.0}]
        result = evaluation.frame_metrics(reference, predicted)
        self.assertEqual(result["voicing"]["recall"], 1.0)
        self.assertIsNone(result["voicing"]["precision"])
        self.assertIsNone(result["voicing"]["f1"])
        self.assertEqual(result["distinct_prediction_frames_supported"], 1)
        self.assertEqual(result["unvoiced_reference_frames"], 0)

    def test_supplied_note_cannot_extend_past_decoded_audio(self):
        record = {"id": "sample", "audio_sha256": "hash", "dataset": "guitarset", "split": "test", "group": "piece",
                  "reference": {"frames": None, "notes": [], "note_timing": "audio_annotation"}}
        prediction = {"id": "sample", "audio_sha256": "hash", "runtime_s": 0.1, "duration_s": 1.0, "frames": [],
                      "notes": [{"onset_s": 0.5, "offset_s": 1.1, "hz": 440.0}]}
        with self.assertRaisesRegex(ValueError, "notes extend"):
            evaluation.evaluate(record, prediction)

    def test_nominal_pitch_diagnostic_excludes_frames_outside_command_interval(self):
        record = {"id": "sample", "audio_sha256": "hash", "dataset": "nsynth", "split": "test", "group": "instrument",
                  "nominal_pitch_hz": 440.0, "command_interval": {"onset_s": 0.5, "offset_s": 1.0},
                  "reference": {"frames": None, "notes": None, "note_timing": "midi_command_only"}}
        prediction = {"id": "sample", "audio_sha256": "hash", "runtime_s": 0.1, "duration_s": 1.0,
                      "frames": [{"time_s": 0.1, "hz": 440.0}, {"time_s": 0.6, "hz": 880.0}]}
        result = evaluation.evaluate(record, prediction)["nominal_pitch_diagnostic"]
        self.assertEqual(result["voiced_frames_in_command_interval"], 1)
        self.assertAlmostEqual(result["median_cents_from_midi_command"], 1200.0)


if __name__ == "__main__":
    unittest.main()
