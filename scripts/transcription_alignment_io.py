"""Private source-clock decoding, MIDI voices and weak-pair qualifications."""
import bisect
from collections import defaultdict, deque
import json
import math
import os
from pathlib import Path
import subprocess
import tempfile

from transcription_inventory import save_inventory, sha256

REPO = Path(__file__).resolve().parents[1]


def midi_voices(path):
    import mido

    midi = mido.MidiFile(path)
    if midi.type == 2 or midi.ticks_per_beat <= 0:
        raise ValueError("Independent-track/SMPTE MIDI clocks require an explicit score conversion")
    tempos = {}
    events = []
    for index, track in enumerate(midi.tracks):
        tick = 0
        for message in track:
            tick += message.time
            if message.type == "set_tempo":
                tempos[tick] = message.tempo
            events.append((tick, index, message))
    tempos.setdefault(0, 500000)
    starts = sorted(tempos)
    seconds = [0.0]
    for index in range(1, len(starts)):
        seconds.append(seconds[-1] + mido.tick2second(starts[index] - starts[index - 1], midi.ticks_per_beat, tempos[starts[index - 1]]))
    def source_time(tick):
        index = bisect.bisect_right(starts, tick) - 1
        return seconds[index] + mido.tick2second(tick - starts[index], midi.ticks_per_beat, tempos[starts[index]])
    active = defaultdict(deque)
    voices = {}
    for tick, track_index, message in sorted(events, key=lambda event: (event[0], event[1])):
        if not hasattr(message, "channel"):
            continue
        key = (track_index, message.channel)
        voice = voices.setdefault(key, {"track_index": track_index, "channel": message.channel,
                                       "name": midi.tracks[track_index].name.rstrip("\0"), "program": None, "notes": []})
        if message.type == "program_change":
            voice["program"] = message.program
        if message.type == "note_on" and message.velocity > 0:
            active[(track_index, message.channel, message.note)].append((tick, message.velocity))
        elif message.type == "note_off" or (message.type == "note_on" and message.velocity == 0):
            pending = active[(track_index, message.channel, message.note)]
            if not pending:
                continue
            start, velocity = pending.popleft()
            onset, offset = source_time(start), source_time(tick)
            if offset <= onset:
                raise ValueError("Zero/negative-duration MIDI note cannot be an alignment event")
            voice["notes"].append({"onset_s": onset, "offset_s": offset, "midi_pitch": message.note, "velocity": velocity})
    if any(active.values()):
        raise ValueError("MIDI contains unterminated notes; refusing invented offsets")
    result = []
    for voice in voices.values():
        notes = sorted(voice["notes"], key=lambda note: (note["onset_s"], note["midi_pitch"]))
        if not notes:
            continue
        end = -math.inf
        overlaps = 0
        for note in notes:
            overlaps += note["onset_s"] < end - 1e-9
            end = max(end, note["offset_s"])
        result.append(dict(voice, notes=notes, monophonic=not overlaps, overlap_events=overlaps,
                           percussion=voice["channel"] == 9, ticks_per_beat=midi.ticks_per_beat,
                           tempo_policy="stable merged track/message order; last tempo at a tick governs following ticks"))
    return result


def qualified_pairs(inventory_path):
    inventory_path = Path(inventory_path)
    inventory = json.loads(inventory_path.read_text())
    assets = {asset["id"]: asset for asset in inventory["assets"]}
    aliases = defaultdict(set)
    for asset in assets.values():
        if asset["kind"] == "audio" and asset.get("label"):
            for token in (asset.get("upload_token"), asset["sha256"]):
                if token:
                    aliases[token].add(asset["label"])
    results = []
    inventory_file_sha256 = sha256(inventory_path)
    for pair in inventory["pairs"]:
        audio, score = assets.get(pair["audio_id"]), assets.get(pair["score_id"])
        reasons = list(pair.get("missing", []))
        if audio is None or score is None:
            reasons.append("missing_inventory_asset")
        else:
            if audio.get("label") != "shakuhachi solo":
                reasons.append("not_solo_labeled")
            for token in (audio.get("upload_token"), audio["sha256"]):
                if token and "shakuhachi solo" in aliases[token] and len(aliases[token]) > 1:
                    reasons.append("conflicting_solo_alias_labels")
            if score["provenance"]["origin"] == "automatic_transcription":
                reasons.append("automatic_score_is_not_independent_weak_supervision")
        results.append({"pair": pair, "audio": audio, "score": score, "eligible": not reasons,
                        "exclusions": sorted(set(reasons)), "inventory_file_sha256": inventory_file_sha256,
                        "inventory_sha256": inventory["inventory_sha256"], "reference_status": "weak_not_gold"})
    return results


def decode_private_audio(source, expected_sha256, cache):
    import soundfile as sf

    source, cache = Path(source).resolve(), Path(cache).resolve()
    if cache.is_relative_to(REPO):
        raise ValueError("Decoded private audio must stay outside repository")
    if sha256(source) != expected_sha256:
        raise ValueError("Original audio no longer matches frozen source hash")
    cache.mkdir(mode=0o700, parents=True, exist_ok=True)
    output, metadata_path = cache / (expected_sha256 + ".wav"), cache / (expected_sha256 + ".json")
    policy = "mono-native-rate-f32-v1"
    if output.exists() or metadata_path.exists():
        metadata = json.loads(metadata_path.read_text())
        if (metadata["source_sha256"] != expected_sha256 or metadata["policy"] != policy
                or metadata["decoded_sha256"] != sha256(output)):
            raise ValueError("Decoded cache identity/content mismatch")
    else:
        probe = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries",
                                "stream=sample_rate,channels,start_time,duration", "-of", "json", str(source)],
                               check=True, capture_output=True, text=True)
        streams = json.loads(probe.stdout)["streams"]
        if len(streams) != 1:
            raise ValueError("One explicit source audio stream required")
        with tempfile.TemporaryDirectory(dir=cache) as temporary:
            decoded = Path(temporary) / "decoded.wav"
            subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-i", str(source), "-map", "0:a:0",
                            "-vn", "-ac", "1", "-c:a", "pcm_f32le", str(decoded)], check=True, capture_output=True)
            info = sf.info(decoded)
            if info.samplerate != int(streams[0]["sample_rate"]) or info.channels != 1 or info.frames <= 0:
                raise ValueError("Decoder changed source sample rate or returned empty audio")
            if sha256(source) != expected_sha256:
                raise ValueError("Original audio changed during decoding")
            metadata = {"policy": policy, "source": str(source), "source_sha256": expected_sha256,
                        "decoded_sha256": sha256(decoded), "sample_rate": info.samplerate,
                        "duration_s": info.frames / info.samplerate, "source_stream": streams[0],
                        "time_mapping": "decoded playback clock, no crop/stretch/resample; FFmpeg codec-delay handling",
                        "ffmpeg": subprocess.run(["ffmpeg", "-version"], check=True, capture_output=True, text=True).stdout.splitlines()[0]}
            os.chmod(decoded, 0o600)
            os.link(decoded, output)
            save_inventory(metadata, metadata_path, REPO)
    samples, sample_rate = sf.read(output, dtype="float64")
    return samples, sample_rate, dict(metadata, decoded_path=str(output))
