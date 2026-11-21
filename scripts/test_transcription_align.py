import copy
import unittest

import numpy as np

from transcription_align import qualify_path


def fixture(indices, pitches=(69,), attack_index=None):
    count = len(indices)
    salience = np.zeros((count, 84))
    chroma = np.zeros((count, 12))
    for index, score_index in enumerate(indices):
        if score_index is not None:
            pitch = pitches[score_index]
            salience[index, pitch - 24] = 1
            chroma[index, pitch % 12] = 1
    onset = np.zeros(count)
    if attack_index is not None:
        onset[attack_index] = 1
    features = {"time_s": np.arange(count) * 0.02, "duration_s": count * 0.02,
                "pitch_salience": salience, "chroma": chroma, "energy": salience.max(axis=1), "onset": onset}
    score = [{"onset_s": index * 0.5, "offset_s": (index + 1) * 0.5, "midi_pitch": pitch} for index, pitch in enumerate(pitches)]
    path = {"cost": 0.1, "transposition_semitones": 0,
            "frames": [{"frame_index": index, "score_index": note, "visit": 1, "operation": "match" if note is not None else "insert"}
                       for index, note in enumerate(indices)], "skipped_score_indices": []}
    return features, score, path


class WeakQualificationTest(unittest.TestCase):
    def test_constant_tone_cannot_complete_same_pitch_score_without_reattack(self):
        features, score, path = fixture([0] * 25 + [1] * 25, (69, 69))
        result = qualify_path(features, score, path, [])
        self.assertFalse(result["accepted"])
        self.assertEqual(result["qualified_source_seconds"], 0)
        self.assertEqual(result["unmatched_or_unqualified_audio"], [{"onset_s": 0.0, "offset_s": 1.0, "status": "unknown_not_silence"}])

    def test_independent_same_pitch_attack_can_qualify_without_pitch_change(self):
        features, score, path = fixture([0] * 25 + [1] * 25, (69, 69), attack_index=25)
        result = qualify_path(features, score, path, [])
        self.assertTrue(result["accepted"])
        self.assertEqual(result["qualified_score_fraction"], 1)

    def test_partial_clock_cannot_hide_unmatched_audio(self):
        features, score, path = fixture([0] * 25)
        path["frames"] = path["frames"][:-1]
        with self.assertRaisesRegex(ValueError, "complete ordered source clock"):
            qualify_path(features, score, path, [])

    def test_competing_octave_paths_prevent_false_confident_register_labels(self):
        features, score, path = fixture([0] * 25)
        features["pitch_salience"][:, 81 - 24] = 1
        alternative = copy.deepcopy(path)
        alternative["transposition_semitones"] = 12
        result = qualify_path(features, score, path, [alternative])
        self.assertFalse(result["accepted"])
        self.assertIn("globally_ambiguous_path", result["rejection_reasons"])

    def test_unmatched_outro_remains_unknown_even_when_alignment_is_accepted(self):
        features, score, path = fixture([0] * 25 + [None] * 25)
        result = qualify_path(features, score, path, [])
        self.assertTrue(result["accepted"])
        unknown = result["unmatched_or_unqualified_audio"]
        self.assertEqual(unknown[-1]["offset_s"], 1.0)
        self.assertEqual(unknown[-1]["status"], "unknown_not_silence")
        self.assertLess(result["qualified_source_time_fraction"], 1)

    def test_return_from_acoustic_substitution_is_not_a_new_written_reattack(self):
        features, score, path = fixture([0] * 50)
        for frame in path["frames"][:10]:
            frame["operation"] = "substitute"
        result = qualify_path(features, score, path, [])
        self.assertTrue(result["accepted"])
        self.assertEqual(result["qualified_score_fraction"], 1)
        self.assertTrue(result["intervals"][-1]["weak_target_eligible"])


if __name__ == "__main__":
    unittest.main()
