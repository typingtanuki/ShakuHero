import unittest

import train_solo_screening as trainer


class SoloScreeningTrainerTest(unittest.TestCase):
    def test_features_use_active_windows_and_documented_statistics(self):
        report = {
            "path": "recording.wav",
            "windows": [
                {"active": True, "eventScores": {"wind": 0.02}, "multiplePitchRatio": 0.1},
                {"active": False, "eventScores": {"wind": 1.0}, "multiplePitchRatio": 1.0},
                {"active": True, "eventScores": {"wind": 0.3}, "multiplePitchRatio": 0.4},
            ],
        }

        features = trainer.report_features(report)

        self.assertEqual(len(trainer.FEATURE_NAMES), 28)
        self.assertEqual(features[:4], [0.16, 0.3, 0.5, 0.3])
        self.assertEqual(features[24:], [0.25, 0.4, 0.5, 0.4])

    def test_only_solo_shakuhachi_label_is_positive(self):
        self.assertEqual(trainer.label_class("shakuhachi solo"), 1)
        self.assertEqual(trainer.label_class("shakuhachi and sanshin"), 0)
        with self.assertRaises(ValueError):
            trainer.label_class("sanshin only")

    def test_recording_split_is_repeatable_and_disjoint(self):
        samples = [(f"recording-{label}-{index}", label) for label in (0, 1) for index in range(20)]

        first = trainer.split_recordings(samples)
        second = trainer.split_recordings(samples)

        self.assertEqual(first, second)
        sets = [{sample[0] for sample in split} for split in first.values()]
        self.assertFalse(sets[0] & sets[1])
        self.assertFalse(sets[0] & sets[2])
        self.assertFalse(sets[1] & sets[2])

    def test_development_thresholds_separate_high_confidence_classes(self):
        labels = [0] * 5 + [1] * 5
        scores = [0.1, 0.2, 0.3, 0.4, 0.45, 0.55, 0.6, 0.7, 0.8, 0.9]

        mixed, solo = trainer.choose_thresholds(labels, scores)

        self.assertEqual(mixed, 0.45)
        self.assertEqual(solo, 0.55)


if __name__ == "__main__":
    unittest.main()
