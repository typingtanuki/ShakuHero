"""Private sample-based voices and seeded effects with an explicit source clock."""
from functools import lru_cache
import math
from pathlib import Path
import subprocess
import tempfile

import numpy as np
import soundfile as sf
from scipy.signal import butter, fftconvolve, sosfilt

from transcription_inventory import sha256


def render_sample(events, sample_rate, duration_s, sample_record, seed):
    path = Path(sample_record["audio"])
    if sha256(path) != sample_record["audio_sha256"]:
        raise ValueError("Sample source no longer matches frozen hash")
    source, source_rate = sf.read(path, dtype="float64", always_2d=True)
    source = source.mean(axis=1)
    if not len(source) or not np.isfinite(source).all() or np.max(np.abs(source)) < 1e-7:
        raise ValueError("Sample source must contain finite audible audio")
    nominal_hz = 440 * 2 ** ((sample_record["pitch"] - 69) / 12)
    result = np.zeros(round(duration_s * sample_rate))
    source_positions = np.arange(len(source))
    for event in events:
        onset, offset = event["onset_s"], event["offset_s"]
        if not 0 <= onset < offset <= duration_s or not math.isfinite(event["hz"]) or event["hz"] <= 0:
            raise ValueError("Sample event has invalid source bounds or pitch")
        begin = round(onset * sample_rate)
        end = min(len(result), round((offset + 0.15) * sample_rate))
        local = np.arange(end - begin) / sample_rate
        progress = np.minimum(local / (offset - onset), 1)
        cents = event.get("bend_start_cents", 0) + progress * (event.get("bend_end_cents", 0) - event.get("bend_start_cents", 0))
        cents += event.get("vibrato_cents", 0) * np.sin(2 * math.pi * event.get("vibrato_rate_hz", 5) * local)
        increments = event["hz"] / nominal_hz * np.exp2(cents / 1200) * source_rate / sample_rate
        positions = np.r_[0.0, np.cumsum(increments[:-1])]
        # NSynth's nominal 3-s command is not acoustic sustain truth. A declared
        # body loop extends source material without inventing measured labels.
        loop_start = min(round(0.45 * source_rate), len(source) // 3)
        loop_end = min(round(2.4 * source_rate), len(source) - 1)
        if loop_end - loop_start < 4:
            raise ValueError("Sample is too short for the declared body-loop policy")
        fade = min(round(0.016 * source_rate), (loop_end - loop_start) // 4)
        period = loop_end - loop_start - fade
        beyond = positions >= loop_end - fade
        positions[beyond] = loop_start + fade + np.remainder(positions[beyond] - loop_start - fade, period)
        voice = np.interp(positions, source_positions, source)
        joins = beyond & (positions >= loop_end - fade)
        progress = (positions[joins] - loop_end + fade) / fade
        blend = (1 - np.cos(math.pi * progress)) / 2
        head = np.interp(loop_start + positions[joins] - loop_end + fade, source_positions, source)
        voice[joins] = (1 - blend) * voice[joins] + blend * head
        gate = np.minimum(local / 0.012, 1).clip(0, 1)
        gate *= np.minimum((offset - onset + 0.15 - local) / 0.15, 1).clip(0, 1)
        result[begin:end] += voice * gate * event.get("volume", 0.5)
    return result


def _opus(samples, sample_rate, bitrate):
    with tempfile.TemporaryDirectory(prefix="shaku-opus-") as temporary:
        root = Path(temporary)
        source, encoded, decoded = root / "source.wav", root / "encoded.opus", root / "decoded.wav"
        sf.write(source, samples, sample_rate, subtype="FLOAT")
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-i", str(source), "-map_metadata", "-1",
                        "-c:a", "libopus", "-b:a", f"{bitrate}k", "-threads", "1", str(encoded)],
                       check=True, capture_output=True, timeout=30)
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-i", str(encoded), "-ac", "1", "-ar", str(sample_rate),
                        "-c:a", "pcm_f32le", str(decoded)], check=True, capture_output=True, timeout=30)
        output, rate = sf.read(decoded, dtype="float64")
        if rate != sample_rate:
            raise ValueError("Codec changed the declared output clock")
        return output


@lru_cache(maxsize=16)
def codec_delay_samples(sample_rate, bitrate):
    probe = np.zeros(sample_rate // 2)
    location = sample_rate // 4
    probe[location] = 0.7
    decoded = _opus(probe, sample_rate, bitrate)
    delay = int(np.argmax(np.abs(decoded))) - location
    if abs(delay) > round(sample_rate * 0.02):
        raise ValueError("Codec probe exceeded bounded delay compensation")
    return delay


def apply_effects(dry, sample_rate, parameters):
    dry = np.asarray(dry, dtype=np.float64)
    if dry.ndim != 1 or not len(dry) or not np.isfinite(dry).all() or sample_rate <= 0:
        raise ValueError("Finite nonempty mono dry samples and positive rate required")
    random = np.random.default_rng(parameters["seed"])
    gain_db = float(parameters.get("gain_db", 0))
    wet_fraction = float(parameters.get("room_wet", 0))
    decay = float(parameters.get("room_decay_s", 0.2))
    snr = float(parameters.get("noise_snr_db", 40))
    breath = float(parameters.get("breath_level", 0))
    if not all(math.isfinite(value) for value in (gain_db, wet_fraction, decay, snr, breath)) or not 0 <= wet_fraction <= 1 or decay <= 0 or breath < 0:
        raise ValueError("Invalid seeded effect parameters")
    room_tail_s = min(3.0, 5 * decay) if wet_fraction else 0.0
    wet = dry.copy()
    if wet_fraction:
        length = max(2, round(room_tail_s * sample_rate))
        impulse = random.normal(size=length) * np.exp(-np.arange(length) / (sample_rate * decay))
        impulse[0] = 0
        impulse /= max(np.sum(np.abs(impulse)), 1e-12)
        impulse[round(min(0.017 * sample_rate, length - 1))] += 0.35
        reflected = fftconvolve(dry, impulse)
        direct = np.pad(dry, (0, len(reflected) - len(dry)))
        wet = (1 - wet_fraction) * direct + wet_fraction * reflected
    dry_rms = float(np.sqrt(np.mean(dry ** 2)))
    noise_scale = dry_rms * 10 ** (-snr / 20)
    wet += random.normal(0, noise_scale, len(wet))
    if breath:
        noise = sosfilt(butter(2, min(1200, sample_rate * 0.2), btype="highpass", fs=sample_rate, output="sos"), random.normal(size=len(wet)))
        envelope = np.zeros(len(wet))
        for start in random.integers(0, max(1, len(wet) - 1), size=max(1, round(len(wet) / sample_rate))):
            stop = min(len(wet), int(start) + round(random.uniform(0.05, 0.2) * sample_rate))
            envelope[start:stop] += np.sin(np.linspace(0, math.pi, stop - start))
        wet += breath * noise * envelope
    wet *= 10 ** (gain_db / 20)
    clipped = int(np.count_nonzero(np.abs(wet) > 1))
    wet = wet.clip(-1, 1)
    codec = parameters.get("codec", "none")
    delay = 0
    if codec == "opus":
        bitrate = int(parameters.get("codec_bitrate_kbps", 64))
        if not 6 <= bitrate <= 256:
            raise ValueError("Opus bitrate outside declared 6..256 kbps range")
        delay = codec_delay_samples(sample_rate, bitrate)
        decoded = _opus(wet, sample_rate, bitrate)
        if delay > 0:
            decoded = decoded[delay:]
        elif delay < 0:
            decoded = np.pad(decoded, (-delay, 0))
        if abs(len(decoded) - len(wet)) > max(2, round(sample_rate * 0.001)):
            raise ValueError("Codec changed duration beyond resampling/compensation rounding")
        wet = np.pad(decoded[:len(wet)], (0, max(0, len(wet) - len(decoded))))
    elif codec != "none":
        raise ValueError("Unsupported codec; no simulated lossy fallback")
    metadata = {"parameters": dict(parameters), "source_mapping": {"kind": "identity", "scale": 1.0, "offset_s": 0.0},
                "dry_duration_s": len(dry) / sample_rate, "wet_duration_s": len(wet) / sample_rate,
                "room_tail_s": room_tail_s, "codec_measured_delay_samples": delay,
                "codec_clock_policy": "FFmpeg codec delay plus bounded impulse-calibrated sample shift; output length preserved",
                "noise_snr_reference": "whole dry-clip RMS before gain", "clipped_samples_before_codec": clipped,
                "reference_semantics": "transformed dry source component, not independent measured wet-mixture F0 or acoustic boundaries",
                "release_tail_policy": "command release and dry acoustic labels unchanged; room/noise/codec tails are separate uncertain observations"}
    return wet, metadata
