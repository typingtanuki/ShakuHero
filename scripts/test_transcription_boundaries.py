import copy
import math
import statistics
import unittest

import transcription_boundaries as boundaries


MODES = ("attack", "duration")


def fixture(pitches, energies=None, fluxes=None, step=0.01):
    energies = energies if energies is not None else [0.2] * len(pitches)
    fluxes = fluxes if fluxes is not None else [0.0] * len(pitches)
    frames = [{"time_s": index * step, "hz": hz, "confidence": 0.9 if hz else 0.0}
              for index, hz in enumerate(pitches)]
    features = [{"time_s": index * step, "rms": rms, "flux": flux}
                for index, (rms, flux) in enumerate(zip(energies, fluxes))]
    return frames, features


class AcousticBoundaryTest(unittest.TestCase):
    def test_same_pitch_reattack_survives_without_a_pitch_or_voicing_change(self):
        energies = [0.2] * 100
        energies[49], energies[50] = 0.05, 0.24
        fluxes = [0.0] * 100
        fluxes[50] = 0.8
        frames, features = fixture([443.0] * 100, energies, fluxes)
        original = copy.deepcopy(frames)
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 1.0, mode)
                self.assertEqual(len(notes), 2)
                self.assertAlmostEqual(notes[0]["offset_s"], 0.5)
                self.assertAlmostEqual(notes[1]["onset_s"], 0.5)
                self.assertEqual([note["hz"] for note in notes], [443.0, 443.0])
        self.assertEqual(frames, original)

    def test_vibrato_and_modest_flux_do_not_turn_sustain_into_semitone_runs(self):
        pitches = [441.7 * 2 ** (35 * math.sin(2 * math.pi * 5 * index * 0.01) / 1200)
                   for index in range(200)]
        frames, features = fixture(pitches, fluxes=[0.3] * len(pitches))
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 2.0, mode)
                self.assertEqual(len(notes), 1)
                self.assertAlmostEqual(notes[0]["hz"], statistics.median(pitches))
                # Raw detuning survives; no equal-temperament rewrite.
                self.assertNotAlmostEqual(notes[0]["hz"], 440.0, places=1)

    def test_breath_noise_cannot_fill_a_real_rest_or_generate_unpitched_notes(self):
        pitches = [440.0] * 30 + [None] * 20 + [440.0] * 30
        energies = [0.2] * 30 + [0.35] * 20 + [0.2] * 30
        fluxes = [0.0] * 30 + [1.0] * 20 + [0.0] * 30
        frames, features = fixture(pitches, energies, fluxes)
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 0.8, mode)
                self.assertEqual(len(notes), 2)
                self.assertAlmostEqual(notes[0]["offset_s"], 0.295)
                self.assertAlmostEqual(notes[1]["onset_s"], 0.495)
                unpitched = [dict(frame, hz=None) for frame in frames]
                self.assertEqual(boundaries.decode_notes(unpitched, features, 0.8, mode), [])

    def test_legato_thirty_ms_ornament_is_not_removed_by_duration_prior(self):
        frames, features = fixture([440.0] * 30 + [660.0] * 3 + [440.0] * 27)
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 0.6, mode)
                self.assertEqual([note["hz"] for note in notes], [440.0, 660.0, 440.0])
                self.assertAlmostEqual(notes[1]["offset_s"] - notes[1]["onset_s"], 0.03)

    def test_one_frame_ornament_with_independent_attack_is_retained(self):
        energies = [0.2] * 60
        energies[30] = 0.4
        fluxes = [0.0] * 60
        fluxes[30] = 1.0
        frames, features = fixture([440.0] * 30 + [660.0] + [None] * 5 + [440.0] * 24,
                                   energies, fluxes)
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 0.6, mode)
                ornament = [note for note in notes if note["hz"] == 660.0]
                self.assertEqual(len(ornament), 1)
                self.assertGreater(ornament[0]["offset_s"] - ornament[0]["onset_s"], 0.0)
                self.assertLessEqual(ornament[0]["offset_s"] - ornament[0]["onset_s"], 0.015)

    def test_missing_frame_clock_is_unknown_not_a_long_sustained_note(self):
        frames, features = fixture([440.0] * 10 + [None] * 40 + [440.0] * 10)
        sparse_frames = frames[:10] + frames[50:]
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(sparse_frames, features, 0.6, mode)
                self.assertEqual(len(notes), 2)
                self.assertLess(notes[0]["offset_s"], 0.11)
                self.assertGreater(notes[1]["onset_s"], 0.49)

    def test_strong_energy_release_ends_stale_voiced_f0_at_source_time(self):
        frames, features = fixture([440.0] * 60, energies=[0.2] * 30 + [0.0] * 30)
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 0.6, mode)
                self.assertEqual(len(notes), 1)
                self.assertAlmostEqual(notes[0]["offset_s"], 0.295)

    def test_duration_state_gives_established_sustain_more_dropout_grace(self):
        # A 30-ms unvoiced dropout without an energy release is too long for
        # the independent release decoder but inside the duration sustain prior.
        frames, features = fixture([440.0] * 30 + [None] * 3 + [440.0] * 27)
        self.assertEqual(len(boundaries.decode_notes(frames, features, 0.6, "attack")), 2)
        self.assertEqual(len(boundaries.decode_notes(frames, features, 0.6, "duration")), 1)
        # The same interruption in the initial attack must not be bridged.
        frames, features = fixture([440.0] + [None] * 3 + [440.0] * 26)
        self.assertEqual(len(boundaries.decode_notes(frames, features, 0.3, "duration")), 2)

    def test_feature_clock_uses_actual_sample_rate_and_centered_windows(self):
        import numpy as np

        for sample_rate in (22050, 48000):
            with self.subTest(sample_rate=sample_rate):
                duration = 0.413
                count = round(duration * sample_rate)
                clock = np.arange(count) / sample_rate
                samples = np.where(clock >= 0.2, 0.3 * np.sin(2 * np.pi * 440 * clock), 0.0)
                features = boundaries.extract_features(samples, sample_rate)
                hop = round(sample_rate * 0.01)
                self.assertEqual(features[0]["time_s"], 0.0)
                self.assertAlmostEqual(features[20]["time_s"], 20 * hop / sample_rate)
                self.assertLess(features[-1]["time_s"], count / sample_rate)
                strongest = max(features, key=lambda feature: feature["flux"])["time_s"]
                self.assertGreaterEqual(strongest, 0.18)
                self.assertLessEqual(strongest, 0.22)
                frames = [{"time_s": feature["time_s"], "hz": 440.0 if feature["time_s"] >= 0.2 else None}
                          for feature in features]
                for mode in MODES:
                    notes = boundaries.decode_notes(frames, features, count / sample_rate, mode)
                    self.assertEqual(len(notes), 1)
                    self.assertGreaterEqual(notes[0]["onset_s"], 0.18)
                    self.assertLessEqual(notes[0]["onset_s"], 0.22)
                    self.assertGreaterEqual(notes[0]["onset_s"], 0.0)
                    self.assertLessEqual(notes[0]["offset_s"], count / sample_rate)

    def test_supported_terminal_frame_never_extends_past_source_bounds(self):
        frames, features = fixture([440.0] * 11)
        for mode in MODES:
            with self.subTest(mode=mode):
                notes = boundaries.decode_notes(frames, features, 0.101, mode)
                self.assertEqual(len(notes), 1)
                self.assertEqual(notes[0]["onset_s"], 0.0)
                self.assertEqual(notes[0]["offset_s"], 0.101)


if __name__ == "__main__":
    unittest.main()
