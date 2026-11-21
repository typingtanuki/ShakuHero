import hashlib
from pathlib import Path
import shutil
import tempfile
import unittest

import numpy as np
import soundfile as sf

from transcription_synthetic_audio import apply_effects, render_sample


class SyntheticAudioTest(unittest.TestCase):
    def test_sustain_loop_does_not_add_a_click_at_noninteger_phase_join(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "source.wav"
            clock = np.arange(16000 * 4) / 16000
            sf.write(path, 0.5 * np.sin(2 * np.pi * 442.0 * clock), 16000)
            sample = {"audio": str(path), "audio_sha256": hashlib.sha256(path.read_bytes()).hexdigest(), "pitch": 69}
            output = render_sample([{"onset_s": 0.0, "offset_s": 5.0, "hz": 440, "volume": 1}], 16000, 5.3, sample, 1)
            body = output[round(2.35 * 16000):round(2.45 * 16000)]
            self.assertLess(np.max(np.abs(np.diff(body))), 0.12)

    def test_sample_pitch_shift_and_command_release_have_real_waveform_effect(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "source.wav"
            clock = np.arange(16000 * 4) / 16000
            sf.write(path, 0.5 * np.sin(2 * np.pi * 440 * clock), 16000)
            sample = {"audio": str(path), "audio_sha256": hashlib.sha256(path.read_bytes()).hexdigest(), "pitch": 69}
            output = render_sample([{"onset_s": 0.1, "offset_s": 0.4, "hz": 880, "volume": 0.5}], 22050, 1, sample, 1)
            stable = output[round(0.2 * 22050):round(0.35 * 22050)]
            frequencies = np.fft.rfftfreq(len(stable), 1 / 22050)
            peak = frequencies[np.argmax(np.abs(np.fft.rfft(stable * np.hanning(len(stable)))))]
            self.assertAlmostEqual(peak, 880, delta=8)
            self.assertGreater(np.sqrt(np.mean(output[round(0.41 * 22050):round(0.49 * 22050)] ** 2)), 0.01)
            self.assertEqual(np.max(np.abs(output[round(0.56 * 22050):])), 0)

    def test_seeded_effects_preserve_input_and_distinguish_room_tail_clock(self):
        dry = 0.2 * np.sin(2 * np.pi * 440 * np.arange(16000) / 16000)
        original = dry.copy()
        parameters = {"seed": 37, "gain_db": -2, "room_wet": 0.2, "room_decay_s": 0.1,
                      "noise_snr_db": 40, "breath_level": 0.002, "codec": "none"}
        first, first_metadata = apply_effects(dry, 16000, parameters)
        second, second_metadata = apply_effects(dry, 16000, parameters)
        np.testing.assert_array_equal(first, second)
        np.testing.assert_array_equal(dry, original)
        self.assertEqual(first_metadata, second_metadata)
        self.assertGreater(len(first), len(dry))
        self.assertEqual(first_metadata["source_mapping"], {"kind": "identity", "scale": 1.0, "offset_s": 0.0})
        self.assertEqual(first_metadata["dry_duration_s"], 1)
        self.assertGreater(first_metadata["wet_duration_s"], 1)

    def test_changed_sample_bytes_are_not_accepted_under_old_provenance(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "changed.wav"
            path.write_bytes(b"changed")
            with self.assertRaisesRegex(ValueError, "frozen hash"):
                render_sample([], 16000, 1, {"audio": str(path), "audio_sha256": "old", "pitch": 69}, 1)

    @unittest.skipUnless(shutil.which("ffmpeg"), "FFmpeg is the declared external codec dependency")
    def test_real_opus_roundtrip_keeps_impulse_on_source_clock(self):
        dry = np.zeros(16000)
        dry[4000] = 0.7
        wet, metadata = apply_effects(dry, 16000, {"seed": 1, "room_wet": 0, "noise_snr_db": 300,
                                                  "codec": "opus", "codec_bitrate_kbps": 64})
        self.assertEqual(len(wet), len(dry))
        self.assertLessEqual(abs(int(np.argmax(np.abs(wet))) - 4000), 1)
        self.assertEqual(metadata["source_mapping"]["offset_s"], 0)


if __name__ == "__main__":
    unittest.main()
