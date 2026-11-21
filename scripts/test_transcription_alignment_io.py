import json
from pathlib import Path
import tempfile
import unittest

import mido

from transcription_alignment_io import midi_voices, qualified_pairs


class WeakAlignmentInputTest(unittest.TestCase):
    def test_sequential_tempo_updates_at_same_tick_follow_midi_playback_order(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "tempo.mid"
            midi = mido.MidiFile(ticks_per_beat=480)
            track = mido.MidiTrack()
            track.extend([mido.MetaMessage("set_tempo", tempo=681818), mido.MetaMessage("set_tempo", tempo=652173),
                          mido.Message("note_on", note=69, velocity=80), mido.Message("note_off", note=69, time=480)])
            midi.tracks.append(track)
            midi.save(path)
            self.assertAlmostEqual(midi_voices(path)[0]["notes"][0]["offset_s"], 0.652173)

    def test_global_tempo_map_and_same_pitch_reattacks_keep_separate_intervals(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "score.mid"
            midi = mido.MidiFile(type=1, ticks_per_beat=480)
            tempo = mido.MidiTrack()
            tempo.extend([mido.MetaMessage("set_tempo", tempo=500000), mido.MetaMessage("set_tempo", tempo=1000000, time=480)])
            notes = mido.MidiTrack()
            notes.extend([mido.Message("note_on", note=69, velocity=80), mido.Message("note_off", note=69, time=480),
                          mido.Message("note_on", note=69, velocity=80), mido.Message("note_off", note=69, time=480)])
            midi.tracks.extend([tempo, notes])
            midi.save(path)
            voice = midi_voices(path)[0]
            self.assertTrue(voice["monophonic"])
            self.assertEqual([(note["onset_s"], note["offset_s"]) for note in voice["notes"]], [(0.0, 0.5), (0.5, 1.5)])

    def test_polyphonic_score_is_reported_not_silently_reduced_to_highest_pitch(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "chord.mid"
            midi = mido.MidiFile()
            track = mido.MidiTrack()
            track.extend([mido.Message("note_on", note=60, velocity=80), mido.Message("note_on", note=67, velocity=80),
                          mido.Message("note_off", note=60, time=480), mido.Message("note_off", note=67)])
            midi.tracks.append(track)
            midi.save(path)
            voice = midi_voices(path)[0]
            self.assertFalse(voice["monophonic"])
            self.assertEqual([note["midi_pitch"] for note in voice["notes"]], [60, 67])

    def test_unterminated_score_note_does_not_get_an_invented_release(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "incomplete.mid"
            midi = mido.MidiFile()
            track = mido.MidiTrack()
            track.append(mido.Message("note_on", note=69, velocity=80))
            midi.tracks.append(track)
            midi.save(path)
            with self.assertRaisesRegex(ValueError, "unterminated"):
                midi_voices(path)

    def test_conflicting_source_alias_cannot_enter_solo_weak_training(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "inventory.json"
            solo = {"id": "solo", "kind": "audio", "sha256": "audio", "label": "shakuhachi solo", "upload_token": "youtube:same"}
            alias = dict(solo, id="alias", sha256="another_encoding", label="shakuhachi with singing")
            score = {"id": "score", "kind": "midi", "provenance": {"origin": "independent_score"}}
            pair = {"audio_id": "solo", "score_id": "score", "missing": []}
            path.write_text(json.dumps({"assets": [solo, alias, score], "pairs": [pair], "inventory_sha256": "freeze"}))
            result = qualified_pairs(path)[0]
            self.assertFalse(result["eligible"])
            self.assertIn("conflicting_solo_alias_labels", result["exclusions"])

    def test_unknown_score_is_weak_but_automatic_transcription_is_not_independent(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "inventory.json"
            audio = {"id": "audio", "kind": "audio", "sha256": "hash", "label": "shakuhachi solo", "upload_token": None}
            score = {"id": "score", "kind": "midi", "provenance": {"origin": "unknown"}}
            for origin, eligible in (("unknown", True), ("automatic_transcription", False)):
                score["provenance"]["origin"] = origin
                path.write_text(json.dumps({"assets": [audio, score], "pairs": [{"audio_id": "audio", "score_id": "score", "missing": []}], "inventory_sha256": "freeze"}))
                result = qualified_pairs(path)[0]
                self.assertEqual(result["eligible"], eligible)
                self.assertEqual(result["reference_status"], "weak_not_gold")


if __name__ == "__main__":
    unittest.main()
