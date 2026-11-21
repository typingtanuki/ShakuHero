import copy
import json
import unittest

import numpy as np

from transcription_voicing_student import (
    FEATURE_NAMES,
    features_from_audio,
    fit_student,
    gated_frames,
    predict_probabilities,
)


class MaskedStudentTest(unittest.TestCase):
    def test_unknown_and_zero_weight_rows_never_affect_normalization_or_fit(self):
        features = np.array([[-2.0, 0.0], [-1.0, 1.0], [1.0, 1.0], [2.0, 0.0]])
        targets = np.array([0.0, 0.0, 1.0, 1.0])
        weights = np.array([1.0, 2.0, 3.0, 1.0])
        original = fit_student(features, targets, weights)
        extended = fit_student(np.vstack([features, [1e100, -1e100], [-1e100, 1e100]]),
                               np.r_[targets, np.nan, 0.0], np.r_[weights, 100.0, 0.0])
        self.assertEqual(original, extended)
        np.testing.assert_allclose(original["mean"], np.average(features, axis=0, weights=weights))
        self.assertEqual(original["labeled_rows"], 4)
        self.assertEqual(original["labeled_weight"], 7.0)
        np.testing.assert_array_equal(predict_probabilities(original, features),
                                      predict_probabilities(extended, features))

    def test_weighted_training_generalizes_and_is_deterministic_json(self):
        features = np.array([[-2.0, 1.0], [-1.0, -1.0], [1.0, -1.0], [2.0, 1.0],
                             [-1.5, 0.0], [1.5, 0.0]])
        targets = np.array([0, 0, 1, 1, 1, 0])
        weights = np.array([10, 10, 10, 10, 0.05, 0.05])
        model = fit_student(features, targets, weights, regularization=0.1)
        self.assertEqual(model, fit_student(features, targets, weights, regularization=0.1))
        loaded = json.loads(json.dumps(model, allow_nan=False))
        heldout = np.array([[-1.7, 0.3], [-0.7, -0.4], [0.7, -0.4], [1.7, 0.3]])
        probabilities = predict_probabilities(loaded, heldout)
        self.assertTrue(np.all(probabilities[:2] < 0.2))
        self.assertTrue(np.all(probabilities[2:] > 0.8))
        # Giving the contradictory examples large weight must change learning.
        reversed_model = fit_student(features, targets, [0.05] * 4 + [10, 10], regularization=0.1)
        reversed_probabilities = predict_probabilities(reversed_model, heldout)
        self.assertTrue(np.all(reversed_probabilities[:2] > 0.8))
        self.assertTrue(np.all(reversed_probabilities[2:] < 0.2))

    def test_single_labeled_class_has_finite_regularized_solution(self):
        for target in (0, 1):
            model = fit_student([[0.0], [0.0]], [target, target])
            probability = predict_probabilities(model, [[0.0]])[0]
            self.assertTrue(0 < probability < 1)
            self.assertEqual(probability > 0.5, target == 1)

    def test_invalid_training_data_rejected(self):
        cases = [([[0.0]], [np.nan], None, 1),
                 ([[0.0]], [1.0], [0.0], 1),
                 ([[0.0]], [2.0], [0.0], 1),
                 ([[0.0]], [np.inf], None, 1),
                 ([[0.0]], [0.0], [-1.0], 1),
                 ([[0.0]], [0.0], [np.nan], 1),
                 ([[0.0]], [0.0], [np.inf], 1),
                 ([[0.0]], [0.0, 1.0], None, 1),
                 ([[0.0]], [0.0], [[1.0]], 1),
                 ([[np.nan]], [0.0], None, 1),
                 ([0.0], [0.0], None, 1),
                 (np.empty((0, 1)), [], None, 1),
                 (np.empty((1, 0)), [0.0], None, 1),
                 ([[0.0]], [0.0], None, 0),
                 ([[0.0]], [0.0], None, np.inf)]
        for features, labels, weights, regularization in cases:
            with self.subTest(features=features, labels=labels, weights=weights):
                with self.assertRaises(ValueError):
                    fit_student(features, labels, weights, regularization)

    def test_model_schema_and_prediction_shapes_are_validated(self):
        model = fit_student([[-1.0], [1.0]], [0, 1])
        for key, invalid in (("schema", "other"), ("n_features", 2), ("n_features", True),
                             ("mean", [np.nan]), ("scale", [0.0]), ("scale", [-1.0]),
                             ("coefficients", [np.inf]), ("coefficients", []),
                             ("intercept", np.nan), ("regularization", 0),
                             ("labeled_rows", 0), ("labeled_weight", np.inf)):
            malformed = dict(model, **{key: invalid})
            with self.subTest(key=key, invalid=invalid):
                with self.assertRaises(ValueError):
                    predict_probabilities(malformed, [[0.0]])
        with self.assertRaises(ValueError):
            predict_probabilities({}, [[0.0]])
        with self.assertRaises(ValueError):
            predict_probabilities(model, [[0.0, 1.0]])
        with self.assertRaises(ValueError):
            predict_probabilities(model, [[np.nan]])
        self.assertEqual(predict_probabilities(model, np.empty((0, 1))).shape, (0,))


class SourceAcousticsTest(unittest.TestCase):
    def test_silence_and_very_short_audio_are_finite(self):
        for audio in (np.zeros(160), np.zeros(1), np.array([0.3]), np.array([0.1, -0.1])):
            duration = len(audio) / 16000
            frames = [{"time_s": 0.0, "hz": None}, {"time_s": duration, "hz": None}]
            result = features_from_audio(audio, 16000, frames)
            self.assertEqual(result["times"], [0.0, duration])
            self.assertEqual(result["values"].shape, (2, len(FEATURE_NAMES)))
            self.assertTrue(np.isfinite(result["values"]).all())
        empty = features_from_audio([], 16000, [])
        self.assertEqual(empty["values"].shape, (0, len(FEATURE_NAMES)))
        self.assertEqual(empty["times"], [])

    def test_clipped_windows_do_not_dilute_source_edge_energy(self):
        rate = 16000
        frames = [{"time_s": time, "hz": None} for time in (0.0, 0.05, 0.1)]
        result = features_from_audio(np.full(1600, 0.25), rate, frames)
        log_rms = result["values"][:, FEATURE_NAMES.index("log_rms")]
        np.testing.assert_allclose(log_rms, np.log(0.25), atol=1e-12)
        self.assertEqual(result["times"], [frame["time_s"] for frame in frames])

    def test_features_are_source_local_and_independent_of_score_fields(self):
        rate = 16000
        times = np.arange(rate) / rate
        audio = 0.2 * np.sin(2 * np.pi * 443.7 * times)
        frame = {"time_s": 0.5, "hz": 443.7, "confidence": 0.83}
        baseline = features_from_audio(audio, rate, [frame])
        changed = audio.copy()
        changed[:rate // 4] = 0.9
        enriched = dict(frame, score_pitch=69, crepe_hz=100, reference_voiced=False)
        actual = features_from_audio(changed, rate, [enriched])
        np.testing.assert_array_equal(baseline["values"], actual["values"])
        self.assertEqual(actual["feature_names"], FEATURE_NAMES)
        self.assertEqual(actual["values"][0, FEATURE_NAMES.index("pyin_confidence")], 0.83)
        no_confidence = features_from_audio(audio, rate, [{"time_s": 0.5, "hz": None}])
        self.assertEqual(no_confidence["values"][0, FEATURE_NAMES.index("pyin_available")], 0)
        self.assertEqual(no_confidence["values"][0, FEATURE_NAMES.index("pyin_confidence_available")], 0)
        # Merely inserting earlier frame centers cannot change fixed-lag flux.
        dense = features_from_audio(audio, rate, [{"time_s": 0.1, "hz": None}, frame])
        np.testing.assert_array_equal(dense["values"][1], baseline["values"][0])

    def test_invalid_audio_and_source_centers_are_rejected(self):
        cases = [([], 16000, [{"time_s": 0.0, "hz": None}]),
                 ([0.0], 0, []), ([np.nan], 16000, []), ([[0.0]], 16000, []),
                 ([0.0], 16000, [{"time_s": 0.1, "hz": None}]),
                 ([0.0], 16000, [{"time_s": -0.1, "hz": None}]),
                 ([0.0], 16000, [{"time_s": 0.0, "hz": 0}]),
                 ([0.0], 16000, [{"time_s": 0.0, "hz": None, "confidence": 2}])]
        for audio, rate, frames in cases:
            with self.subTest(audio=audio, rate=rate, frames=frames):
                with self.assertRaises(ValueError):
                    features_from_audio(audio, rate, frames)


class PitchPreservingGateTest(unittest.TestCase):
    def test_gate_preserves_microtonal_f0_timestamps_metadata_and_nulls(self):
        frames = [{"time_s": 0.00173, "hz": 443.123456789, "confidence": 0.92},
                  {"time_s": 0.02181, "hz": None, "confidence": 0.8},
                  {"time_s": 0.04192, "hz": 438.7654321, "tag": "retain metadata"},
                  {"time_s": 0.06203, "hz": 441.0000001}]
        original = copy.deepcopy(frames)
        result = gated_frames(frames, [0.8, 1.0, 0.1, 0.5], 0.5)
        self.assertEqual(frames, original)
        self.assertEqual([row["time_s"] for row in result], [row["time_s"] for row in frames])
        self.assertEqual([row["hz"] for row in result], [443.123456789, None, None, 441.0000001])
        self.assertEqual(result[0], frames[0])
        self.assertEqual(result[2]["tag"], "retain metadata")
        self.assertIsNot(result[0], frames[0])
        self.assertEqual(gated_frames([], [], 0.5), [])

    def test_invalid_probabilities_and_thresholds_are_rejected(self):
        frames = [{"time_s": 0.0, "hz": 440.0}]
        for probabilities, threshold in (([], 0.5), ([np.nan], 0.5), ([1.1], 0.5),
                                         ([-0.1], 0.5), ([[0.5]], 0.5), ([0.5], np.nan),
                                         ([0.5], -0.1), ([0.5], 1.1)):
            with self.subTest(probabilities=probabilities, threshold=threshold):
                with self.assertRaises(ValueError):
                    gated_frames(frames, probabilities, threshold)


if __name__ == "__main__":
    unittest.main()
