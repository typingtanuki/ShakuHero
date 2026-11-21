import json
from pathlib import Path
import tempfile
import unittest

import numpy as np
import soundfile as sf

from transcription_adaptation import freeze_splits, synthetic_targets, training_arrays
from transcription_inventory import sha256


class AdaptationSafetyTest(unittest.TestCase):
    def test_room_tail_and_boundaries_are_unknown_not_negative(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "dry.wav"
            rate = 16000
            times = np.arange(rate * 2) / rate
            active = ((times >= 0.5) & (times < 0.95)) | ((times >= 1.5) & (times < 1.95))
            sf.write(path, 0.2 * np.sin(2 * np.pi * 440 * times) * active, rate)
            reference = [{"time_s": float(now), "hz": 440.0 if 0.5 <= now < 0.95 or 1.5 <= now < 1.95 else None}
                         for now in np.arange(0.005, 2, 0.01)]
            clip = {"dry_audio": str(path), "dry_sha256": sha256(path),
                    "dry_reference": {"frames": reference},
                    "performed_events": [{"onset_s": 0.5, "offset_s": 0.8}, {"onset_s": 1.5, "offset_s": 1.8}],
                    "effects_parameters": {"room_wet": 0.25, "room_decay_s": 0.2}}
            frames = [{"time_s": now} for now in (0.2, 0.49, 0.52, 0.65, 0.81, 0.9, 1.1, 1.45, 1.65, 2.2)]
            labels = synthetic_targets(clip, frames)
            self.assertEqual(labels[0], 0)
            self.assertTrue(np.isnan(labels[[1, 2, 4, 6, 7, 9]]).all())
            np.testing.assert_array_equal(labels[[3, 5, 8]], [1, 1, 1])

    def test_nominal_sample_commands_never_become_gold_frames(self):
        labels = synthetic_targets({"dry_reference": {"frames": None}}, [{"time_s": 0.5}])
        self.assertTrue(np.isnan(labels).all())

    def test_unknown_density_does_not_change_training_domain_weight(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "source.wav"
            sf.write(path, np.zeros(16000), 16000)
            record = {"id": "source", "audio": str(path), "audio_sha256": sha256(path)}
            predictions = {"source": {"frames": [{"time_s": value, "hz": None} for value in (0.1, 0.2, 0.3, 0.4)]}}
            result = training_arrays([record], predictions,
                                     lambda record, prediction: (np.array([0, np.nan, 1, np.nan]), np.ones(4)))
            np.testing.assert_array_equal(result[2], [0.5, 0, 0.5, 0])
            self.assertEqual(result[2].sum(), 1.0)

    def test_public_audio_aliases_cannot_cross_splits(self):
        with tempfile.TemporaryDirectory() as directory:
            public = {}
            for split in ("train", "validation", "test"):
                path = Path(directory) / (split + ".jsonl")
                path.write_text(json.dumps({"id": split, "split": split, "group": split,
                                            "recording_id": split, "audio_sha256": "same-audio"}) + "\n")
                public[split] = {"references": str(path)}
            with self.assertRaisesRegex(ValueError, "leakage"):
                freeze_splits(public)


if __name__ == "__main__":
    unittest.main()
