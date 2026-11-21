#!/usr/bin/env python3
"""Independent source-clock acoustics and bounded multiscale subsequence DTW.

No performed annotations, emitted notes, pitch tracker or learned model enter
these APIs. Score seconds define a nominal raster, not source-time labels.
"""

import math
from fractions import Fraction

import numpy as np


FEATURE_CONFIG = {
    "version": 1, "analysis_rate_hz": 16000, "pitch_window_s": 0.192,
    "attack_window_s": 0.030, "fft_size": 4096, "midi_min": 24,
    "midi_max": 107, "pitch_sigma_semitones": 0.42,
    "harmonic_weights": [1.0, 0.45, 0.30, 0.20, 0.15],
    "noise_flatness_cutoff": 0.45,
}
DTW_CONFIG = {
    "version": 1, "coarse_max_frames": 768, "fine_band_half_frames": 128,
    "moves": [[1, 1], [1, 2], [2, 1], [1, 3], [3, 1]],
    "local_tempo_ratio_bounds": [1 / 3, 3.0],
    "weights": {"chroma": 0.35, "absolute_pitch": 0.45, "onset": 0.20},
    "unsupported_pitch_floor": 0.08, "substitution_support_floor": 0.32,
    "unmatched_cost": "0.08 + 0.60 * normalized source energy per frame",
}


def extract_alignment_features(samples, sample_rate, step_s=0.02):
    """Return independent centered features on integer *source* sample centers.

    Mono or sample-major channels are accepted. Resampling is rational,
    delay-compensated polyphase; centers and duration are always calculated
    before resampling. Chroma is L2-normalized then reliability-weighted;
    salience is max-normalized then reliability-weighted (neither fabricates
    evidence in silence/noise). Onset and energy are in [0, 1]. A 42-cent
    Gaussian profile and finite FFT-bin width provide fixed tuning tolerance.
    """
    from scipy.ndimage import median_filter
    from scipy.signal import resample_poly
    from scipy.sparse import csr_matrix

    if not math.isfinite(sample_rate) or sample_rate <= 0:
        raise ValueError("A finite positive sample rate is required")
    if not math.isfinite(step_s) or step_s <= 0:
        raise ValueError("A finite positive feature step is required")
    audio = np.asarray(samples, dtype=np.float64)
    if audio.ndim == 2 and audio.shape[1]:
        audio = audio.mean(axis=1)
    if audio.ndim != 1 or not np.isfinite(audio).all():
        raise ValueError("Finite mono or sample-major multichannel audio required")
    duration = len(audio) / sample_rate
    centers = np.arange(0, len(audio), max(1, round(sample_rate * step_s)), dtype=np.int64)
    times = centers / sample_rate
    result = {"time_s": times, "chroma": np.zeros((len(times), 12)),
              "onset": np.zeros(len(times)), "energy": np.zeros(len(times)),
              "pitch_salience": np.zeros((len(times), 84)), "duration_s": duration,
              "config": dict(FEATURE_CONFIG, requested_step_s=float(step_s),
                             source_sample_rate_hz=float(sample_rate),
                             source_sample_count=len(audio),
                             source_hop_samples=max(1, round(sample_rate * step_s)),
                             clock="integer source sample centers, no analysis delay")}
    if not len(audio):
        return result
    rate = FEATURE_CONFIG["analysis_rate_hz"]
    ratio = Fraction(rate / sample_rate).limit_denominator(100000)
    if ratio.numerator != ratio.denominator:
        audio = resample_poly(audio, ratio.numerator, ratio.denominator)
    actual_rate = sample_rate * ratio.numerator / ratio.denominator
    result["config"].update(resample_up=ratio.numerator, resample_down=ratio.denominator,
                            actual_analysis_rate_hz=float(actual_rate))
    analysis_centers = np.rint(times * actual_rate).astype(np.int64)
    pitch_half = round(actual_rate * FEATURE_CONFIG["pitch_window_s"] / 2)
    attack_half = max(1, round(actual_rate * FEATURE_CONFIG["attack_window_s"] / 2))
    pitch_width, attack_width = 2 * pitch_half + 1, 2 * attack_half + 1
    nfft = max(FEATURE_CONFIG["fft_size"], 1 << (pitch_width - 1).bit_length())
    frequencies = np.fft.rfftfreq(nfft, 1 / actual_rate)
    # Sparse harmonic templates keep extraction linear in recording duration.
    rows, columns, values = [], [], []
    for harmonic, weight in enumerate(FEATURE_CONFIG["harmonic_weights"], 1):
        for pitch in range(24, 108):
            hz = 440 * 2 ** ((pitch - 69) / 12) * harmonic
            if hz >= actual_rate / 2:
                continue
            sigma_hz = max(hz * (2 ** (0.42 / 12) - 1), actual_rate / nfft * 0.75)
            bins = np.flatnonzero(np.abs(frequencies - hz) <= 3 * sigma_hz)
            kernel = np.exp(-0.5 * ((frequencies[bins] - hz) / sigma_hz) ** 2)
            kernel /= max(float(kernel.sum()), 1e-12)
            rows.extend([((harmonic - 1) * 84 + pitch - 24)] * len(bins))
            columns.extend(bins.tolist())
            values.extend((kernel * weight).tolist())
    template = csr_matrix((values, (rows, columns)), shape=(5 * 84, len(frequencies)))
    padded = np.pad(audio, (pitch_half, pitch_half + 1))
    short_padded = np.pad(audio, (attack_half, attack_half + 1))
    pitch_window, attack_window = np.hanning(pitch_width), np.hanning(attack_width)
    previous = None
    rms = np.zeros(len(times))
    flux = np.zeros(len(times))
    tonal = np.zeros(len(times))
    for start in range(0, len(times), 256):
        stop = min(len(times), start + 256)
        index = analysis_centers[start:stop]
        long_frames = padded[index[:, None] + np.arange(pitch_width)]
        spectrum = np.abs(np.fft.rfft(long_frames * pitch_window, n=nfft, axis=1))
        power = spectrum[:, (frequencies >= 60) & (frequencies <= 6000)] ** 2
        flatness = np.exp(np.mean(np.log(power + 1e-20), axis=1)) / (power.mean(axis=1) + 1e-20)
        tonal[start:stop] = np.clip((0.45 - flatness) / 0.45, 0, 1)
        excess = np.maximum(spectrum - 1.5 * median_filter(spectrum, size=(1, 31)), 0)
        harmonics = np.asarray(template.dot(excess.T).T).reshape(-1, 5, 84)
        raw = harmonics.sum(axis=1)
        fundamental = harmonics[:, 0, :]
        raw *= 0.25 + 0.75 * fundamental / np.maximum(fundamental.max(axis=1, keepdims=True), 1e-12)
        result["pitch_salience"][start:stop] = raw / np.maximum(raw.max(axis=1, keepdims=True), 1e-12)
        short_frames = short_padded[index[:, None] + np.arange(attack_width)]
        rms[start:stop] = np.sqrt(np.mean(short_frames ** 2, axis=1))
        attacks = np.abs(np.fft.rfft(short_frames * attack_window, axis=1))
        for offset, current in enumerate(attacks):
            prior = np.zeros_like(current) if previous is None else previous
            flux[start + offset] = np.maximum(current - prior, 0).sum() / max(float(current.sum()), 1e-12)
            previous = current
    scale = max(float(np.percentile(rms, 95)), 1e-7)
    energy = np.clip(rms / scale, 0, 1)
    # The absolute floor prevents normalization of digital silence into pitch.
    reliability = tonal * np.clip(rms / max(scale * 0.025, 1e-7), 0, 1)
    result["pitch_salience"] *= reliability[:, None]
    for index in range(84):
        result["chroma"][:, (index + 24) % 12] += result["pitch_salience"][:, index]
    norm = np.linalg.norm(result["chroma"], axis=1, keepdims=True)
    result["chroma"] /= np.maximum(norm, 1e-12)
    result["chroma"] *= reliability[:, None]
    result["energy"] = energy
    result["onset"] = np.clip(flux / max(float(np.percentile(flux, 95)), 0.15), 0, 1) * energy
    return result


def _validated(features, score):
    times = np.asarray(features["time_s"], dtype=float)
    duration = float(features["duration_s"])
    if (times.ndim != 1 or not np.isfinite(times).all() or np.any(np.diff(times) <= 0)
            or np.any(times < 0) or not math.isfinite(duration) or duration < 0
            or (len(times) and times[-1] >= duration)):
        raise ValueError("Features require increasing source times within finite duration")
    arrays = {"time_s": times, "duration_s": duration}
    for key, shape in (("chroma", (len(times), 12)), ("pitch_salience", (len(times), 84)),
                       ("onset", (len(times),)), ("energy", (len(times),))):
        value = np.asarray(features[key], dtype=float)
        if value.shape != shape or not np.isfinite(value).all() or np.any(value < 0):
            raise ValueError("Invalid feature array: " + key)
        arrays[key] = value
    notes = []
    previous = -math.inf
    for note in score:
        start, end, pitch = float(note["onset_s"]), float(note["offset_s"]), note["midi_pitch"]
        if (not math.isfinite(start) or not math.isfinite(end) or start < 0 or end <= start
                or start < previous or isinstance(pitch, bool) or not isinstance(pitch, (int, np.integer))
                or not 0 <= pitch <= 127):
            raise ValueError("Score requires ordered positive-duration MIDI events")
        notes.append({"onset_s": start, "offset_s": end, "midi_pitch": int(pitch)})
        previous = start
    return arrays, notes


def _pool(features, step):
    times = np.arange(0, features["duration_s"], step)
    pooled = {"time_s": times, "duration_s": features["duration_s"]}
    edges = np.searchsorted(features["time_s"], np.r_[0, times[1:] - step / 2, features["duration_s"]])
    for key in ("chroma", "pitch_salience", "onset", "energy"):
        source = features[key]
        values = np.zeros((len(times),) + source.shape[1:])
        for index, (left, right) in enumerate(zip(edges[:-1], edges[1:])):
            if right > left:
                values[index] = source[left:right].max(axis=0) if key == "onset" else source[left:right].mean(axis=0)
        pooled[key] = values
    return pooled


def _score_raster(score, step):
    origin = score[0]["onset_s"]
    duration = max(note["offset_s"] for note in score) - origin
    count = max(2, math.ceil(duration / step))
    chroma = np.zeros((count, 12))
    absolute = np.zeros((count, 84))
    identity = np.full(count, -1, dtype=np.int32)
    onset = np.zeros(count)
    largest = np.zeros(count)
    for index, note in enumerate(score):
        start, stop = (note["onset_s"] - origin) / step, (note["offset_s"] - origin) / step
        left, right = max(0, math.floor(start)), min(count, math.ceil(stop))
        bins = np.arange(left, right)
        overlap = np.maximum(0, np.minimum(bins + 1, stop) - np.maximum(bins, start))
        chroma[bins, note["midi_pitch"] % 12] += overlap
        if 24 <= note["midi_pitch"] <= 107:
            absolute[bins, note["midi_pitch"] - 24] += overlap
        wins = overlap > largest[bins]
        identity[bins[wins]], largest[bins[wins]] = index, overlap[wins]
        center = min(count - 1, max(0, round(start)))
        onset[center] = 1
    chroma /= np.maximum(chroma.sum(axis=1, keepdims=True), 1)
    absolute /= np.maximum(absolute.sum(axis=1, keepdims=True), 1)
    return {"chroma": chroma, "pitch_salience": absolute, "onset": onset,
            "identity": identity, "step_s": step, "origin_s": origin}


def _shift_absolute(values, shift):
    result = np.zeros_like(values)
    if abs(shift) < 84:
        if shift >= 0:
            result[:, shift:] = values[:, :84 - shift]
        else:
            result[:, :shift] = values[:, -shift:]
    return result


def _dtw(observed, raster, shift, centers=None, half_width=None):
    """Vectorized bounded-row DP; no dense fine-resolution all-pairs matrix.

    Steps consume at least one observed and one nominal cell. A long-axis
    step has an explicit small deformation penalty; tempo is locally 1/3..3.
    Source-only prefix/suffix cells are charged, never silently discarded.
    """
    length, size = len(observed["time_s"]), len(raster["identity"])
    target_chroma = np.roll(raster["chroma"], shift, axis=1)
    target_absolute = _shift_absolute(raster["pitch_salience"], shift)
    unmatched = 0.08 + 0.60 * observed["energy"]
    prefix = np.r_[0, np.cumsum(unmatched)]
    history, pointers, ends = [], [], []
    moves = ((1, 1), (1, 2), (2, 1), (1, 3), (3, 1))
    for i in range(length):
        left, right = 0, size
        if centers is not None:
            left = max(0, int(math.floor(centers[i])) - half_width)
            right = min(size, int(math.ceil(centers[i])) + half_width + 1)
        js = np.arange(left, right)
        if not len(js):
            pointers.append((left, np.empty(0, dtype=np.uint8)))
            history.append((left, np.empty(0), np.empty(0)))
            history = history[-3:]
            continue
        pitched = raster["chroma"][left:right].sum(axis=1) > 0
        chromatic = np.einsum("ij,j->i", target_chroma[left:right], observed["chroma"][i])
        absolute = np.einsum("ij,j->i", target_absolute[left:right], observed["pitch_salience"][i])
        local = (0.35 * (1 - np.clip(chromatic, 0, 1))
                 + 0.45 * (1 - np.clip(absolute, 0, 1))
                 + 0.20 * np.abs(observed["onset"][i] - raster["onset"][js]))
        local[~pitched] = 0.15 + 0.65 * observed["energy"][i]
        best, codes = np.full(len(js), np.inf), np.zeros(len(js), dtype=np.uint8)
        for code, (di, dj) in enumerate(moves, 1):
            if i < di or len(history) < di:
                continue
            old_left, old_cost, _ = history[-di]
            indices = js - dj - old_left
            valid = (indices >= 0) & (indices < len(old_cost))
            candidate = np.full(len(js), np.inf)
            candidate[valid] = old_cost[indices[valid]] + local[valid] + 0.025 * (di + dj - 2)
            for ago in range(1, di):
                prior_left, _, prior_local = history[-ago]
                prior_index = js - prior_left
                usable = (prior_index >= 0) & (prior_index < len(prior_local))
                candidate[~usable] = np.inf
                candidate[usable] += prior_local[prior_index[usable]]
            wins = candidate < best
            best[wins], codes[wins] = candidate[wins], code
        if left == 0:
            start = prefix[i] + local[0]
            if start < best[0]:
                best[0], codes[0] = start, 6
        if right == size and np.isfinite(best[-1]):
            ends.append((float(best[-1] + prefix[-1] - prefix[i + 1]) / max(1, length), i))
        pointers.append((left, codes))
        history.append((left, best, local))
        history = history[-3:]
    candidates = []
    # Endpoint separation generates alternate subsequences, not duplicate ranks.
    for cost, finish in sorted(ends):
        if any(abs(finish - candidate["finish"]) < max(3, length // 40) for candidate in candidates):
            continue
        i, j, path = finish, size - 1, []
        while i >= 0 and j >= 0:
            left, codes = pointers[i]
            if not left <= j < left + len(codes):
                break
            code = int(codes[j - left])
            path.append((i, j))
            if code == 6:
                break
            if code == 0:
                path = []
                break
            di, dj = moves[code - 1]
            for between in range(1, di):
                path.append((i - between, j))
            i, j = i - di, j - dj
        if path:
            candidates.append({"cost": cost, "path": sorted(path), "finish": finish,
                               "transposition_semitones": shift})
        if len(candidates) == 3:
            break
    return candidates


def _decoded(candidate, observed, raster, score):
    shift = candidate["transposition_semitones"]
    mapping = dict(candidate["path"])
    frames, visited, support = [], set(), []
    for index in range(len(observed["time_s"])):
        cell = mapping.get(index)
        note_index = int(raster["identity"][cell]) if cell is not None else -1
        operation, evidence = "insert", 0.0
        if note_index >= 0:
            pitch = score[note_index]["midi_pitch"] + shift
            absolute = observed["pitch_salience"][index, pitch - 24] if 24 <= pitch <= 107 else 0.0
            evidence = float(0.55 * absolute + 0.45 * observed["chroma"][index, pitch % 12])
            if observed["pitch_salience"][index].max() >= DTW_CONFIG["unsupported_pitch_floor"]:
                operation = "match" if evidence >= DTW_CONFIG["substitution_support_floor"] else "substitute"
                visited.add(note_index)
            else:
                note_index = -1
        frames.append({"frame_index": index, "score_index": note_index if note_index >= 0 else None,
                       "visit": 0, "operation": operation})
        support.append(evidence)
    return {"cost": float(candidate["cost"]), "transposition_semitones": int(shift),
            "frames": frames, "skipped_score_indices": [i for i in range(len(score)) if i not in visited],
            "diagnostics": {"pitch_support_mean": float(np.mean(support)) if support else 0.0,
                            "matched_frames": sum(frame["operation"] == "match" for frame in frames),
                            "substituted_frames": sum(frame["operation"] == "substitute" for frame in frames),
                            "unmatched_frames": sum(frame["score_index"] is None for frame in frames),
                            "nominal_score_step_s": raster["step_s"]}}


def align_dtw(features, score, top_k=3, transpositions=range(-12, 13)):
    """Rank complete source-clock weak paths using two independent DTW scales.

    Coarse DP searches the full recording for each predeclared transposition.
    Fine DP follows candidate-dependent nonlinear bands, not a fixed offset or
    global time scaling. Tempo steps preserve same-pitch score events and use
    independent attacks. This monotone baseline does not model repeat jumps;
    missing raster events and acoustic substitutions are explicitly exposed.
    Costs include unmatched prefix/suffix and are per original observed frame.
    Low support is evidence for rejection by the caller, never a gold label.
    """
    observed, notes = _validated(features, score)
    if isinstance(top_k, bool) or not isinstance(top_k, int) or top_k <= 0:
        raise ValueError("top_k must be a positive integer")
    shifts = list(dict.fromkeys(transpositions))
    if not shifts or any(isinstance(value, bool) or not isinstance(value, (int, np.integer)) for value in shifts):
        raise ValueError("Transpositions must be a nonempty collection of integer semitones")
    config = dict(DTW_CONFIG, transpositions_semitones=[int(value) for value in shifts], top_k=top_k,
                  score_clock="nominal only", acoustic_input="independent spectral chroma, absolute salience, onset")
    result = {"method": "chroma_onset_multiscale_dtw", "config": config, "paths": []}
    if not len(observed["time_s"]) or not notes:
        result["paths"] = [{"cost": float(np.mean(0.08 + 0.60 * observed["energy"])) if len(observed["time_s"]) else 0.0,
                            "transposition_semitones": 0,
                            "frames": [{"frame_index": i, "score_index": None, "visit": 0, "operation": "insert"}
                                       for i in range(len(observed["time_s"]))],
                            "skipped_score_indices": list(range(len(notes)))}]
        return result
    fine_step = float(np.median(np.diff(observed["time_s"]))) if len(observed["time_s"]) > 1 else 0.02
    nominal_duration = max(note["offset_s"] for note in notes) - notes[0]["onset_s"]
    coarse_step = max(fine_step * 4, max(observed["duration_s"], nominal_duration) / DTW_CONFIG["coarse_max_frames"])
    coarse_observed = _pool(observed, coarse_step)
    coarse_score = _score_raster(notes, coarse_step)
    fine_score = _score_raster(notes, fine_step)
    coarse = []
    for shift in shifts:
        coarse.extend(_dtw(coarse_observed, coarse_score, int(shift)))
    # Include different keys before secondary same-key subsequences so genuine
    # transposition ambiguity cannot be crowded out by adjacent end frames.
    ranked = sorted(coarse, key=lambda candidate: candidate["cost"])
    chosen, used = [], set()
    for candidate in ranked:
        if candidate["transposition_semitones"] not in used:
            chosen.append(candidate)
            used.add(candidate["transposition_semitones"])
        if len(chosen) >= max(top_k, 6):
            break
    for candidate in ranked:
        if len(chosen) >= max(top_k * 3, 6):
            break
        if not any(candidate is other for other in chosen):
            chosen.append(candidate)
    refined = []
    for candidate in chosen:
        coarse_path = np.asarray(candidate["path"], dtype=float)
        source_times = coarse_observed["time_s"][coarse_path[:, 0].astype(int)]
        nominal_times = coarse_path[:, 1] * coarse_step
        centers = np.interp(observed["time_s"], source_times, nominal_times) / fine_step
        half = DTW_CONFIG["fine_band_half_frames"]
        for fine in _dtw(observed, fine_score, candidate["transposition_semitones"], centers, half):
            refined.append(fine)
    for candidate in sorted(refined, key=lambda candidate: candidate["cost"]):
        path = _decoded(candidate, observed, fine_score, notes)
        identities = [(frame["score_index"], frame["operation"]) for frame in path["frames"]]
        distinct = True
        for previous in result["paths"]:
            if previous["transposition_semitones"] != path["transposition_semitones"]:
                continue
            other = [(frame["score_index"], frame["operation"]) for frame in previous["frames"]]
            if sum(left != right for left, right in zip(identities, other)) < max(2, len(identities) * 0.03):
                distinct = False
                break
        if distinct:
            result["paths"].append(path)
        if len(result["paths"]) == top_k:
            break
    if not result["paths"]:
        # An impossible duration ratio is a reported complete unmatched path,
        # not a fabricated straight-line score alignment.
        result["paths"] = [{"cost": float(np.mean(0.08 + 0.60 * observed["energy"])),
                            "transposition_semitones": int(shifts[0]),
                            "frames": [{"frame_index": i, "score_index": None, "visit": 0, "operation": "insert"}
                                       for i in range(len(observed["time_s"]))],
                            "skipped_score_indices": list(range(len(notes))),
                            "diagnostics": {"reason": "no bounded-tempo full-score path"}}]
    config.update(coarse_step_s=coarse_step, fine_score_step_s=fine_step,
                  fine_band_half_frames=DTW_CONFIG["fine_band_half_frames"])
    return result
