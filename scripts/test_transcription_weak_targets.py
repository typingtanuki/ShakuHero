import unittest
from unittest.mock import patch

import numpy as np

from transcription_weak_targets import align_pitch_only_score, audit_targets, make_targets


def method(accepted=True, shift=0, eligible=True):
    return {"method": "repeat_edit_score_graph", "paths": [
        {"cost": 0.1, "accepted": accepted, "transposition_semitones": shift,
         "rejection_reasons": [] if accepted else ["globally_ambiguous_path"],
         "intervals": [{"onset_s": 0.2, "offset_s": 0.8, "midi_pitch": 69,
                        "operation": "match", "weak_target_eligible": eligible}]}]}


def frames(hz=440.0, amplitude=0.1, confidence=0.9):
    return [{"time_s": index / 100, "hz": hz, "source_rms": amplitude,
             "raw_confidence": confidence} for index in range(100)]


def at(rows, time):
    return next(row for row in rows if abs(row["time_s"] - time) < 1e-9)


class WeakTargetTest(unittest.TestCase):
    def test_pitch_only_proxy_discards_timing_and_keeps_repeated_identities(self):
        samples = np.zeros(100)
        with patch("transcription_weak_targets.align_audio_score", return_value={}) as align:
            align_pitch_only_score(samples, 100, [69, 69, 71])
        score = align.call_args.args[2]
        self.assertEqual(score, [
            {"midi_pitch": 69, "onset_s": 0.0, "offset_s": 1.0},
            {"midi_pitch": 69, "onset_s": 1.0, "offset_s": 2.0},
            {"midi_pitch": 71, "onset_s": 2.0, "offset_s": 3.0},
        ])
        with self.assertRaises(ValueError):
            align_pitch_only_score(samples, 100, [{"midi_pitch": 69, "onset_s": 0.4, "offset_s": 0.7}])

    def test_boundaries_are_unknown_and_core_requires_both_teachers(self):
        pyin, teacher = frames(), frames()
        teacher[45]["hz"] = None
        rows, metadata = make_targets(method(), pyin, teacher, np.ones(1000) * 0.1, 1000)
        for time in (0.12, 0.2, 0.28, 0.72, 0.8, 0.88):
            self.assertIsNone(at(rows, time)["target"])
            self.assertEqual(at(rows, time)["weight"], 0.0)
        self.assertEqual(at(rows, 0.4)["target"], 1)
        self.assertIsNone(at(rows, 0.45)["target"])
        self.assertFalse(metadata["reference_timing_consulted"])

    def test_deviation_and_octave_ambiguity_are_not_snapped(self):
        for pitch in (880.0, 440 * 2 ** (40 / 1200)):
            rows, _ = make_targets(method(), frames(pitch), frames(pitch), np.ones(1000) * 0.1, 1000)
            self.assertIsNone(at(rows, 0.5)["target"])
            self.assertEqual(at(rows, 0.5)["pitch_hz"], pitch)
            self.assertEqual(at(rows, 0.5)["reason"], "pitch_identity_or_deviation_unknown")
        rows, _ = make_targets(method(), frames(), frames(880), np.ones(1000) * 0.1, 1000)
        self.assertIsNone(at(rows, 0.5)["target"])

    def test_rejected_transposed_and_ineligible_paths_never_make_positives(self):
        for alignment in (method(accepted=False), method(shift=12), method(eligible=False)):
            rows, _ = make_targets(alignment, frames(), frames(), np.ones(1000) * 0.1, 1000)
            self.assertTrue(all(row["target"] is None for row in rows))

    def test_no_cherry_picking_a_more_convenient_alternative(self):
        alignment = method(accepted=False)
        alternate = method()["paths"][0]
        alternate["cost"] = 0.2
        alignment["paths"].append(alternate)
        rows, _ = make_targets(alignment, frames(), frames(), np.ones(1000) * 0.1, 1000)
        self.assertTrue(all(row["target"] is None for row in rows))

    def test_sustained_independent_silence_can_label_without_accepted_score(self):
        alignment = method(accepted=False)
        alignment["paths"][0]["intervals"] = []
        rows, metadata = make_targets(alignment, frames(None, 0, 0), frames(None, 0, 0), np.zeros(1000), 1000)
        self.assertEqual(at(rows, 0.5)["target"], 0)
        self.assertIsNone(at(rows, 0.07)["target"])
        self.assertIsNone(at(rows, 0.92)["target"])
        self.assertEqual(metadata["counts"]["1"], 0)

    def test_quiet_energy_alone_and_brief_silence_are_not_negatives(self):
        alignment = method(accepted=False)
        alignment["paths"][0]["intervals"] = []
        for pyin, teacher in ((frames(), frames(None, 0, 0)), (frames(None, 0, 0), frames(None, 0.1, 0))):
            rows, _ = make_targets(alignment, pyin, teacher, np.zeros(1000), 1000)
            self.assertTrue(all(row["target"] is None for row in rows))
        pyin, teacher = frames(), frames()
        for index in range(40, 60):
            pyin[index]["hz"] = None
            teacher[index].update(hz=None, source_rms=0, raw_confidence=0)
        rows, _ = make_targets(alignment, pyin, teacher, np.zeros(1000), 1000)
        self.assertTrue(all(row["target"] is None for row in rows))

    def test_missing_teacher_clock_and_clock_holes_are_unknown(self):
        teacher = [row for row in frames() if not 0.4 <= row["time_s"] <= 0.6]
        rows, _ = make_targets(method(), frames(), teacher, np.ones(1000) * 0.1, 1000)
        self.assertIsNone(at(rows, 0.5)["target"])
        self.assertEqual(at(rows, 0.5)["reason"], "missing_teacher_clock")
        pyin = [row for row in frames(None, 0, 0) if row["time_s"] in (0.0, 0.1, 0.2, 0.5, 0.6, 0.7)]
        alignment = method(accepted=False)
        alignment["paths"][0]["intervals"] = []
        rows, _ = make_targets(alignment, pyin, frames(None, 0, 0), np.zeros(1000), 1000)
        self.assertTrue(all(row["target"] is None for row in rows))

    def test_ordinary_dtw_and_invalid_clock_are_rejected(self):
        alignment = method()
        alignment["method"] = "ordinary_dtw"
        with self.assertRaises(ValueError):
            make_targets(alignment, frames(), frames(), np.zeros(1000), 1000)
        pyin = frames()
        pyin[1]["time_s"] = 0
        with self.assertRaises(ValueError):
            make_targets(method(), pyin, frames(), np.zeros(1000), 1000)


class WeakTargetAuditTest(unittest.TestCase):
    def test_sparse_unknowns_explicit_unvoiced_and_pitch_are_separate(self):
        targets = [
            {"time_s": 0.1, "target": 1, "weight": 1, "pitch_hz": 880},
            {"time_s": 0.2, "target": 0, "weight": 1, "pitch_hz": None},
            {"time_s": 0.3, "target": None, "weight": 0, "pitch_hz": 440},
            {"time_s": 0.4, "target": 0, "weight": 1, "pitch_hz": None},
        ]
        references = [{"time_s": 0.105, "hz": 440}, {"time_s": 0.2, "hz": None},
                      {"time_s": 0.3, "hz": 440}]
        report = audit_targets(targets, references)
        self.assertEqual(report["positive_voicing_precision"], 1)
        self.assertEqual(report["positive_pitch_precision_50c_given_voiced"], 0)
        self.assertEqual(report["negative_voicing_precision"], 1)
        self.assertEqual(report["counts"]["labelled_without_reference"], 1)
        self.assertEqual(report["counts"]["matched_unknown_target_frames"], 1)
        self.assertEqual(report["reference_label_coverage"], 2 / 3)

    def test_no_reference_is_unavailable_not_silence(self):
        report = audit_targets([{"time_s": 0.1, "target": 0, "weight": 1, "pitch_hz": None}], None)
        self.assertIsNone(report["negative_voicing_precision"])
        self.assertIsNone(report["reference_label_coverage"])
        self.assertEqual(report["counts"]["unmatched_reference_target_frames"], 1)

    def test_ten_ms_clock_tolerance_is_not_twenty_ms(self):
        report = audit_targets([{"time_s": 0.1, "target": 1, "weight": 1, "pitch_hz": 440}],
                               [{"time_s": 0.111, "hz": 440}])
        self.assertEqual(report["counts"]["positive_audited"], 0)
        self.assertEqual(report["reference_label_coverage"], 0)


if __name__ == "__main__":
    unittest.main()
