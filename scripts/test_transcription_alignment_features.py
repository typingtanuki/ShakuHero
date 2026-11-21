import unittest

import numpy as np

from transcription_alignment_features import align_dtw, extract_alignment_features


def synthesize(events, duration, rate=16000, detuning_cents=0, seed=23):
    """Finite attacks, a quiet room floor and harmonics, not rendered features."""
    rng = np.random.default_rng(seed)
    samples = rng.normal(0, 0.00002, round(duration * rate))
    for onset, offset, pitch in events:
        left, right = round(onset * rate), round(offset * rate)
        times = np.arange(right - left) / rate
        hz = 440 * 2 ** ((pitch - 69 + detuning_cents / 100) / 12)
        envelope = np.minimum(times / 0.012, 1) * np.minimum((offset - onset - times) / 0.025, 1)
        signal = sum(weight * np.sin(2 * np.pi * hz * harmonic * times)
                     for harmonic, weight in ((1, 1), (2, 0.3), (3, 0.15)))
        samples[left:right] += 0.3 * envelope * signal
    return samples


def score_for(pitches, duration=0.5):
    return [{"onset_s": i * duration, "offset_s": (i + 1) * duration,
             "midi_pitch": pitch} for i, pitch in enumerate(pitches)]


def event_bounds(path, features, index):
    times = [features["time_s"][frame["frame_index"]] for frame in path["frames"]
             if frame["score_index"] == index and frame["operation"] == "match"]
    return (min(times), max(times)) if times else (None, None)


class IndependentAcousticFeatureTest(unittest.TestCase):
    def test_resampling_preserves_source_centers_and_tolerates_detuning(self):
        rate = 44100
        duration = 1.237
        audio = synthesize([(0.17, 1.08, 69)], duration, rate, detuning_cents=37)
        features = extract_alignment_features(np.column_stack([audio, audio]), rate)
        self.assertAlmostEqual(features["duration_s"], len(audio) / rate, places=12)
        expected = np.arange(0, len(audio), round(rate * 0.02)) / rate
        np.testing.assert_array_equal(features["time_s"], expected)
        middle = (features["time_s"] > 0.35) & (features["time_s"] < 0.9)
        pitches = features["pitch_salience"][middle].mean(axis=0)
        self.assertEqual(int(pitches.argmax()) + 24, 69)
        self.assertGreater(pitches[69 - 24], 0.7)
        self.assertGreater(pitches[70 - 24], 0.1)
        self.assertGreater(features["chroma"][middle, 9].mean(), 0.4)

    def test_silence_and_uniform_noise_have_weak_pitch_despite_energy(self):
        rate = 16000
        silence = extract_alignment_features(np.zeros(rate), rate)
        self.assertEqual(float(silence["pitch_salience"].max()), 0)
        self.assertEqual(float(silence["chroma"].max()), 0)
        noise = np.random.default_rng(71).normal(0, 0.15, rate * 2)
        features = extract_alignment_features(noise, rate)
        interior = features["pitch_salience"][10:-10]
        self.assertLess(float(np.quantile(interior.max(axis=1), 0.95)), 0.15)
        self.assertGreater(float(features["energy"].mean()), 0.8)

    def test_same_pitch_attacks_are_independent_of_long_window_pitch(self):
        events = [(0.2, 0.65, 67), (0.75, 1.2, 67), (1.3, 1.75, 67)]
        features = extract_alignment_features(synthesize(events, 2.0), 16000)
        times, onsets = features["time_s"], features["onset"]
        for attack, _, _ in events:
            near = np.abs(times - attack) <= 0.04
            sustain = (times >= attack + 0.12) & (times < attack + 0.3)
            self.assertGreater(float(onsets[near].max()), float(np.median(onsets[sustain])) + 0.2)

    def test_empty_audio_and_invalid_inputs_have_explicit_semantics(self):
        empty = extract_alignment_features([], 48000)
        self.assertEqual(empty["pitch_salience"].shape, (0, 84))
        self.assertEqual(empty["chroma"].shape, (0, 12))
        self.assertEqual(empty["duration_s"], 0)
        for audio, rate, step in (([float("nan")], 16000, 0.02), ([0], 0, 0.02), ([0], 16000, 0)):
            with self.assertRaises(ValueError):
                extract_alignment_features(audio, rate, step)


class MultiscaleDtwConsumerTest(unittest.TestCase):
    def assert_complete(self, output, features):
        self.assertTrue(output["paths"])
        for path in output["paths"]:
            self.assertEqual([frame["frame_index"] for frame in path["frames"]],
                             list(range(len(features["time_s"]))))
            self.assertTrue(np.isfinite(path["cost"]))
            self.assertGreaterEqual(path["cost"], 0)
            for frame in path["frames"]:
                self.assertIn(frame["operation"], ("match", "insert", "substitute"))
                if frame["operation"] == "insert":
                    self.assertIsNone(frame["score_index"])

    def test_delayed_intro_and_nonlinear_tempo_recover_note_regions(self):
        pitches = [60, 64, 67, 65, 72, 69]
        boundaries = [0.9, 1.27, 1.97, 2.29, 2.91, 3.32, 4.05]
        events = [(boundaries[i], boundaries[i + 1] - 0.035, pitch)
                  for i, pitch in enumerate(pitches)]
        features = extract_alignment_features(synthesize(events, 4.7, detuning_cents=-28), 16000)
        output = align_dtw(features, score_for(pitches), transpositions=range(-2, 3))
        self.assert_complete(output, features)
        best = output["paths"][0]
        self.assertEqual(best["transposition_semitones"], 0)
        for index, (onset, offset, _) in enumerate(events):
            left, right = event_bounds(best, features, index)
            self.assertIsNotNone(left)
            self.assertLess(abs(left - onset), 0.16)
            self.assertLess(abs(right - offset), 0.16)
        for frame in best["frames"]:
            time = features["time_s"][frame["frame_index"]]
            if time < 0.7 or time > 4.25:
                self.assertIsNone(frame["score_index"])
        # Deliberately non-affine durations: matching must not erase rubato.
        durations = [event_bounds(best, features, i)[1] - event_bounds(best, features, i)[0]
                     for i in range(len(pitches))]
        self.assertGreater(max(durations) / min(durations), 1.5)

    def test_same_pitch_repetitions_keep_separate_attack_anchored_score_ids(self):
        pitches = [67, 67, 67, 72]
        boundaries = [0.4, 0.82, 1.52, 1.91, 2.5]
        events = [(boundaries[i], boundaries[i + 1] - 0.06, pitch)
                  for i, pitch in enumerate(pitches)]
        features = extract_alignment_features(synthesize(events, 2.9), 16000)
        output = align_dtw(features, score_for(pitches), transpositions=[0])
        self.assert_complete(output, features)
        for index in range(3):
            left, _ = event_bounds(output["paths"][0], features, index)
            self.assertIsNotNone(left)
            self.assertLess(abs(left - boundaries[index]), 0.16)

    def test_unrelated_audio_exposes_mismatches_and_cost_not_confident_labels(self):
        score = score_for([60, 64, 67, 72])
        matched = extract_alignment_features(synthesize([(0.3 + i * 0.5, 0.77 + i * 0.5, p)
                                                         for i, p in enumerate([60, 64, 67, 72])], 2.7), 16000)
        unrelated = extract_alignment_features(synthesize([(0.3, 2.3, 66)], 2.7), 16000)
        good = align_dtw(matched, score, transpositions=[0])["paths"][0]
        bad_output = align_dtw(unrelated, score, transpositions=[0])
        self.assert_complete(bad_output, unrelated)
        bad = bad_output["paths"][0]
        self.assertGreater(bad["cost"], good["cost"] + 0.12)
        self.assertGreater(sum(frame["operation"] == "substitute" for frame in bad["frames"]), 20)
        noise = extract_alignment_features(np.random.default_rng(19).normal(0, 0.1, 16000 * 3), 16000)
        noise_output = align_dtw(noise, score, transpositions=[0])
        self.assert_complete(noise_output, noise)
        self.assertGreater(sum(frame["score_index"] is None for frame in noise_output["paths"][0]["frames"]),
                           len(noise["time_s"]) * 0.85)

    def test_transposition_candidates_are_distinct_and_full_clock(self):
        pitches = [64, 69, 67, 72]
        events = [(0.2 + i * 0.5, 0.67 + i * 0.5, pitch + 2) for i, pitch in enumerate(pitches)]
        features = extract_alignment_features(synthesize(events, 2.6), 16000)
        output = align_dtw(features, score_for(pitches), transpositions=range(-3, 4))
        self.assert_complete(output, features)
        self.assertEqual(output["paths"][0]["transposition_semitones"], 2)
        self.assertEqual(len(output["paths"]), 3)
        signatures = {(path["transposition_semitones"],
                       tuple((frame["score_index"], frame["operation"]) for frame in path["frames"]))
                      for path in output["paths"]}
        self.assertEqual(len(signatures), 3)

    def test_empty_score_exposes_every_source_frame_as_unmatched(self):
        features = extract_alignment_features(np.zeros(800), 16000)
        output = align_dtw(features, [])
        self.assert_complete(output, features)
        self.assertTrue(all(frame["score_index"] is None for frame in output["paths"][0]["frames"]))


if __name__ == "__main__":
    unittest.main()
