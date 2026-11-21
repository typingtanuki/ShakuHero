import unittest

import numpy as np

from transcription_alignment_graph import align_graph


def make_score(pitches, duration=0.32):
    return [{"onset_s": index * duration, "offset_s": (index + 1) * duration,
             "midi_pitch": pitch} for index, pitch in enumerate(pitches)]


def make_features(events, step=0.02):
    """Synthesize acoustic evidence only; no score positions enter this fixture."""
    chroma, salience, onset, energy, spans = [], [], [], [], []
    cursor = 0
    for pitch, duration in events:
        count = max(1, round(duration / step))
        spans.append((cursor, cursor + count))
        for frame in range(count):
            c = np.zeros(12)
            p = np.zeros(84)
            if pitch is not None:
                c[pitch % 12] = 1.0
                p[pitch - 24] = 1.0
            chroma.append(c)
            salience.append(p)
            onset.append(1.0 if pitch is not None and frame == 0 else 0.0)
            energy.append(0.8 if pitch is not None else 0.0)
        cursor += count
    return {"time_s": np.arange(cursor) * step, "chroma": np.asarray(chroma).reshape(-1, 12),
            "pitch_salience": np.asarray(salience).reshape(-1, 84),
            "onset": np.asarray(onset), "energy": np.asarray(energy),
            "duration_s": cursor * step}, spans


def center_cell(path, span):
    return path["frames"][(span[0] + span[1]) // 2]


def visible_structure(path):
    result = []
    for cell in path["frames"]:
        if cell["score_index"] is None:
            continue
        value = (cell["score_index"], cell["visit"])
        if not result or result[-1] != value:
            result.append(value)
    return path["transposition_semitones"], tuple(result)


class RepeatEditGraphTest(unittest.TestCase):
    def assert_whole_clock(self, result, features):
        for path in result["paths"]:
            self.assertEqual([cell["frame_index"] for cell in path["frames"]],
                             list(range(len(features["time_s"]))))
            self.assertTrue(np.isfinite(path["cost"]))
            self.assertTrue(all(cell["operation"] in ("match", "insert", "substitute")
                                for cell in path["frames"]))
            self.assertTrue(all((cell["score_index"] is None) == (cell["operation"] == "insert")
                                for cell in path["frames"]))

    def test_doubled_sequence_across_five_second_rest(self):
        pitches = [60, 64, 62, 67]
        events = [(pitch, 0.32) for pitch in pitches]
        features, spans = make_features(events + [(None, 5.0)] + events)
        result = align_graph(features, make_score(pitches), transpositions=(0,))
        self.assert_whole_clock(result, features)
        path = result["paths"][0]
        for event_index in range(4):
            first = center_cell(path, spans[event_index])
            second = center_cell(path, spans[event_index + 5])
            self.assertEqual((first["score_index"], first["visit"], first["operation"]),
                             (event_index, 1, "match"))
            self.assertEqual((second["score_index"], second["visit"], second["operation"]),
                             (event_index, 2, "match"))
        rest = path["frames"][spans[4][0]:spans[4][1]]
        self.assertGreater(sum(cell["score_index"] is None for cell in rest) / len(rest), 0.95)
        self.assertEqual(path["repeat_edge_uses"], [1])

    def test_no_undeclared_backwards_edges(self):
        pitches = [60, 64, 62, 67]
        features, _ = make_features([(pitch, 0.32) for pitch in pitches * 2])
        result = align_graph(features, make_score(pitches), transpositions=(0,), repeats=[])
        for path in result["paths"]:
            positions = [cell["score_index"] for cell in path["frames"]
                         if cell["score_index"] is not None]
            self.assertEqual(positions, sorted(positions))

    def test_declared_subsection_repeat_has_bounded_visits(self):
        features, spans = make_features([(pitch, 0.32) for pitch in [60, 62, 64, 62, 64, 67]])
        result = align_graph(features, make_score([60, 62, 64, 67]), transpositions=(0,),
                             repeats=[{"start_index": 1, "end_index": 2, "max_visits": 2}])
        path = result["paths"][0]
        self.assertEqual([center_cell(path, span)["score_index"] for span in spans],
                         [0, 1, 2, 1, 2, 3])
        self.assertEqual([center_cell(path, span)["visit"] for span in spans], [1, 1, 1, 2, 2, 1])
        self.assertEqual(path["repeat_edge_uses"], [1])

    def test_missing_event_is_deleted_not_source_time_invented(self):
        features, spans = make_features([(pitch, 0.32) for pitch in [60, 62, 65, 67]])
        result = align_graph(features, make_score([60, 62, 64, 65, 67]),
                             transpositions=(0,), repeats=[])
        path = result["paths"][0]
        self.assertEqual([center_cell(path, span)["score_index"] for span in spans], [0, 1, 3, 4])
        self.assertIn(2, path["skipped_score_indices"])
        self.assert_whole_clock(result, features)

    def test_extra_event_stays_unmatched(self):
        features, spans = make_features([(pitch, 0.32) for pitch in [60, 62, 73, 64, 67]])
        path = align_graph(features, make_score([60, 62, 64, 67]),
                           transpositions=(0,), repeats=[])["paths"][0]
        self.assertIsNone(center_cell(path, spans[2])["score_index"])
        self.assertEqual(center_cell(path, spans[3])["score_index"], 2)
        self.assertEqual(center_cell(path, spans[4])["score_index"], 3)

    def test_substitution_remains_an_observed_pitch_mismatch(self):
        features, spans = make_features([(pitch, 0.28) for pitch in [60, 62, 66, 67]])
        result = align_graph(features, make_score([60, 62, 64, 67], duration=0.28),
                             transpositions=(0,), repeats=[])
        cell = center_cell(result["paths"][0], spans[2])
        self.assertEqual((cell["score_index"], cell["operation"]), (2, "substitute"))
        self.assertEqual(center_cell(result["paths"][0], spans[3])["score_index"], 3)

    def test_expressive_tempo_and_same_pitch_reattack(self):
        features, spans = make_features([(60, 0.16), (62, 0.72), (62, 0.24), (67, 0.48)])
        path = align_graph(features, make_score([60, 62, 62, 67]),
                           transpositions=(0,), repeats=[])["paths"][0]
        self.assertEqual([center_cell(path, span)["score_index"] for span in spans], [0, 1, 2, 3])
        for span in spans:
            self.assertEqual(center_cell(path, span)["operation"], "match")
        first_second_note = next(cell["frame_index"] for cell in path["frames"]
                                 if cell["score_index"] == 2)
        self.assertLessEqual(abs(first_second_note - spans[2][0]), 6)

    def test_pitch_change_without_attack_can_still_advance(self):
        features, spans = make_features([(60, 0.32), (64, 0.32), (67, 0.32)])
        features["onset"][:] = 0.0
        path = align_graph(features, make_score([60, 64, 67]),
                           transpositions=(0,), repeats=[])["paths"][0]
        self.assertEqual([center_cell(path, span)["score_index"] for span in spans], [0, 1, 2])

    def test_global_transposition_and_genuine_competitors(self):
        features, _ = make_features([(pitch, 0.32) for pitch in [65, 69, 67, 72]])
        result = align_graph(features, make_score([60, 64, 62, 67]), transpositions=(0, 5, -7))
        self.assertEqual(result["paths"][0]["transposition_semitones"], 5)
        self.assertEqual(len(result["paths"]), 3)
        structures = [visible_structure(path) for path in result["paths"]]
        self.assertEqual(len(set(structures)), 3)
        self.assert_whole_clock(result, features)

    def test_repeated_motif_keeps_ambiguous_structural_alternatives(self):
        features, _ = make_features([(60, 0.32), (64, 0.32)])
        result = align_graph(features, make_score([60, 64, 60, 64]),
                             transpositions=(0,), repeats=[])
        structures = [visible_structure(path) for path in result["paths"]]
        self.assertEqual(len(structures), 3)
        self.assertEqual(len(set(structures)), 3)

    def test_noise_silence_and_unrelated_pitch_do_not_look_fully_supported(self):
        for kind in ("noise", "silence", "unrelated"):
            with self.subTest(kind=kind):
                features, _ = make_features([(70 if kind == "unrelated" else None, 3.0)])
                if kind == "noise":
                    features["energy"][:] = 0.8
                    features["chroma"][:] = 1 / 12
                    features["pitch_salience"][:] = 1 / 84
                result = align_graph(features, make_score([60, 62, 64, 65]), transpositions=(0,))
                path = result["paths"][0]
                self.assertEqual(path["diagnostics"]["matched_score_fraction"], 0.0)
                self.assertEqual(path["diagnostics"]["supported_frame_fraction"], 0.0)
                self.assertTrue(all(cell["operation"] == "insert" for cell in path["frames"]))
                self.assert_whole_clock(result, features)

    def test_nominal_score_origin_is_not_a_source_alignment(self):
        features, _ = make_features([(None, 0.4), (60, 0.32), (64, 0.32), (None, 0.3)])
        score = make_score([60, 64])
        shifted = [{**note, "onset_s": note["onset_s"] + 100,
                    "offset_s": note["offset_s"] + 100} for note in score]
        first = align_graph(features, score, transpositions=(0,), repeats=[])["paths"][0]
        second = align_graph(features, shifted, transpositions=(0,), repeats=[])["paths"][0]
        self.assertEqual(first["frames"], second["frames"])

    def test_empty_source_and_empty_score_have_complete_return_values(self):
        for events, score in (([], make_score([60])), ([(60, 0.4)], [])):
            features, _ = make_features(events)
            result = align_graph(features, score, transpositions=(0,))
            self.assert_whole_clock(result, features)
            self.assertEqual(result["paths"][0]["diagnostics"]["matched_score_fraction"], 0.0)

    def test_invalid_repeat_budget_and_clock_are_rejected(self):
        features, _ = make_features([(60, 0.3)])
        with self.assertRaises(ValueError):
            align_graph(features, make_score([60]), repeats=[{"start_index": 0, "end_index": 0,
                                                              "max_visits": 9}])
        features["time_s"][2] = features["time_s"][1]
        with self.assertRaises(ValueError):
            align_graph(features, make_score([60]))


if __name__ == "__main__":
    unittest.main()
