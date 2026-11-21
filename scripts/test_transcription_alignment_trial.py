import unittest

from transcription_alignment_trial import note_predictions
from transcription_evaluate import note_metrics


def span(start, end, operation="match", eligible=True, visit=1):
    return {"score_index": 0, "visit": visit, "midi_pitch": 69, "onset_s": start, "offset_s": end,
            "operation": operation, "weak_target_eligible": eligible}


class AlignmentEventGradingTest(unittest.TestCase):
    def test_transient_acoustic_mismatch_does_not_invent_extra_written_attacks(self):
        path = {"intervals": [span(0.1, 0.3), span(0.3, 0.4, "substitute", False), span(0.4, 0.6)]}
        self.assertEqual(note_predictions(path, False), [{"onset_s": 0.1, "offset_s": 0.6, "hz": 440.0}])
        self.assertEqual(note_predictions(path, True), [])

    def test_repeat_visits_remain_distinct_events(self):
        path = {"intervals": [span(0.1, 0.5), span(5.5, 5.9, visit=2)]}
        predictions = note_predictions(path, True)
        self.assertEqual([note["onset_s"] for note in predictions], [0.1, 5.5])

    def test_raw_error_report_does_not_discard_substituted_score_events(self):
        path = {"intervals": [span(0.1, 0.6, "substitute", False)]}
        raw = note_predictions(path, False)
        reference = [{"onset_s": 0.1, "offset_s": 0.6, "hz": 440 * 2 ** (1 / 12)}]
        metric = note_metrics(reference, raw, False)
        self.assertEqual(metric["false_positives"], 1)
        self.assertEqual(metric["false_negatives"], 1)


if __name__ == "__main__":
    unittest.main()
