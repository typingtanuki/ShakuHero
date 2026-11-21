"""Deterministic exporter consumer tests; no teacher imports or model downloads."""

import hashlib
import json
import math
from pathlib import Path
import stat
import tempfile
import unittest

from transcription_teachers import (
    centered_times, export_frames, private_output, read_audio, source_rms, verify_audio,
)


class SourceClockTests(unittest.TestCase):
    def test_trim_endpoint_without_stretching(self):
        self.assertEqual(centered_times(4, 160, 16000, 0.03), [0.0, 0.01, 0.02])
        self.assertEqual(centered_times(4, 160, 16000, 0.031), [0.0, 0.01, 0.02, 0.03])

    def test_native_pesto_integer_hop_not_nominal_milliseconds(self):
        times = centered_times(4, 221, 22050, 0.031)
        self.assertEqual(times[3], 663 / 22050)
        self.assertNotEqual(times[3], 0.03)

    def test_missing_tail_cannot_masquerade_as_abstention(self):
        for count, duration in [(2, 0.031), (0, 0.03), (10, 0.02)]:
            with self.subTest(count=count), self.assertRaises(ValueError):
                centered_times(count, 160, 16000, duration)

    def test_invalid_duration_and_clock(self):
        for hop, rate, duration in [(0, 16000, 1), (160, 0, 1),
                                    (160, 16000, float("nan")), (160, 16000, 0)]:
            with self.subTest(duration=duration), self.assertRaises(ValueError):
                centered_times(1, hop, rate, duration)


class AbstentionTests(unittest.TestCase):
    def test_mask_preserves_raw_pitch_and_confidence(self):
        frames = export_frames([220, 221, 222], [0.9, 0.2, 0.1],
                               [0.0, 0.01, 0.02], [0.0, 0.1, 0.0], 0.21)
        self.assertEqual([f["hz"] for f in frames], [None, None, None])
        self.assertEqual(frames[0]["abstention"], ["silence"])
        self.assertEqual(frames[1]["abstention"], ["low_confidence"])
        self.assertEqual(frames[2]["abstention"], ["silence", "low_confidence"])
        self.assertEqual(frames[2]["raw_hz"], 222)
        self.assertEqual(frames[2]["raw_confidence"], 0.1)
        json.dumps(frames, allow_nan=False)

    def test_exact_predeclared_boundaries_remain_voiced(self):
        frame = export_frames([440], [0.21], [0], [0.001], 0.21)[0]
        self.assertEqual(frame["hz"], 440)
        self.assertEqual(frame["abstention"], [])

    def test_invalid_values_fail_instead_of_silent_masking(self):
        for pitch, confidence in [(float("nan"), 0.9), (440, float("inf")),
                                  (0, 0.9), (-1, 0.9), (440, 1.1), (440, -0.1)]:
            with self.subTest(pitch=pitch, confidence=confidence), self.assertRaises(ValueError):
                export_frames([pitch], [confidence], [0], [0.1], 0.21)
        with self.assertRaises(ValueError):
            export_frames([440, 440], [0.9], [0], [0.1], 0.21)
        with self.assertRaises(ValueError):
            export_frames([440, 440], [0.9, 0.9], [0.01, 0.01], [0.1, 0.1], 0.21)

    def test_centered_rms_uses_source_edges_not_padded_silence(self):
        import numpy as np
        audio = np.full(100, 0.25, dtype=np.float32)
        self.assertEqual(source_rms(audio, 1000, [0, 0.05, 0.099]), [0.25] * 3)
        audio[:50] = 0
        self.assertEqual(source_rms(audio, 1000, [0]), [0])
        self.assertAlmostEqual(source_rms(audio, 1000, [0.05])[0], 0.25 / math.sqrt(2))


class AudioAndOutputTests(unittest.TestCase):
    def test_hash_is_checked_against_actual_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "audio.wav"
            path.write_bytes(b"original source")
            record = {"id": "x", "audio": str(path),
                      "audio_sha256": hashlib.sha256(path.read_bytes()).hexdigest()}
            self.assertEqual(verify_audio(record), path)
            path.write_bytes(b"changed source")
            with self.assertRaisesRegex(ValueError, "SHA256 mismatch"):
                read_audio(record)
            record["audio"] = "relative.wav"
            with self.assertRaisesRegex(ValueError, "absolute"):
                verify_audio(record)

    def test_mono_average_and_exact_native_duration(self):
        import numpy as np
        import soundfile as sf
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "stereo.wav"
            samples = np.column_stack((np.full(223, 0.25), np.full(223, -0.125)))
            sf.write(path, samples, 22050, subtype="FLOAT")
            record = {"id": "stereo", "audio": str(path),
                      "audio_sha256": hashlib.sha256(path.read_bytes()).hexdigest()}
            audio, rate = read_audio(record)
            self.assertEqual(rate, 22050)
            self.assertEqual(len(audio) / rate, 223 / 22050)
            np.testing.assert_array_equal(audio, np.full(223, 0.0625))

    def test_nonfinite_and_empty_audio_are_not_valid_coverage(self):
        import numpy as np
        import soundfile as sf
        with tempfile.TemporaryDirectory() as directory:
            for index, samples in enumerate([np.array([float("nan")]), np.array([])]):
                path = Path(directory) / f"invalid{index}.wav"
                sf.write(path, samples, 16000, subtype="FLOAT")
                record = {"id": "invalid", "audio": str(path),
                          "audio_sha256": hashlib.sha256(path.read_bytes()).hexdigest()}
                with self.assertRaises(ValueError):
                    read_audio(record)

    def test_private_output_is_exclusive_and_owner_only(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "predictions.jsonl"
            with private_output(path) as stream:
                stream.write("frozen\n")
            self.assertEqual(stat.S_IMODE(path.stat().st_mode), 0o600)
            with self.assertRaises(FileExistsError):
                private_output(path)
            self.assertEqual(path.read_text(), "frozen\n")


if __name__ == "__main__":
    unittest.main()
