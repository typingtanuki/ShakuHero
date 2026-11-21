"""Independent acoustic, bounded repeat/edit score-position beam alignment.

Score times are duration priors, never source timestamps. The graph operates on
short acoustic blocks and expands its result onto every original input frame.
"""

from dataclasses import dataclass
import math

import numpy as np

EDIT_EVENT_COSTS = {"deletion_s": 0.19, "insertion_s": 0.12, "substitution_s": 0.11}


@dataclass(slots=True)
class _State:
    position: int
    loops: tuple
    dwell: float
    tempo: float
    inserting: bool
    cost: float


def _inputs(features, score, transpositions, repeats):
    time = np.asarray(features["time_s"], dtype=float)
    if time.ndim != 1 or not np.all(np.isfinite(time)):
        raise ValueError("time_s must be a finite one-dimensional clock")
    if len(time) > 1 and np.any(np.diff(time) <= 0):
        raise ValueError("time_s must be strictly increasing")
    arrays = {}
    for name, shape in (("chroma", (len(time), 12)),
                        ("pitch_salience", (len(time), 84)),
                        ("onset", (len(time),)), ("energy", (len(time),))):
        value = np.asarray(features[name], dtype=float)
        if value.shape != shape or not np.all(np.isfinite(value)) or np.any(value < 0):
            raise ValueError(f"{name} must have shape {shape} and finite nonnegative values")
        arrays[name] = value
    duration = float(features["duration_s"])
    if not math.isfinite(duration) or duration < 0 or (len(time) and (time[0] < 0 or duration < time[-1])):
        raise ValueError("duration_s must contain the input frame clock")
    pitches, durations = [], []
    for note in score:
        pitch = int(note["midi_pitch"])
        if pitch != note["midi_pitch"] or not 0 <= pitch <= 127:
            raise ValueError("midi_pitch must be an integer from 0 to 127")
        onset, offset = float(note["onset_s"]), float(note["offset_s"])
        if not math.isfinite(onset + offset) or offset <= onset:
            raise ValueError("score events must have finite positive durations")
        pitches.append(pitch)
        durations.append(offset - onset)
    shifts = tuple(dict.fromkeys(int(shift) for shift in transpositions))
    if not shifts:
        raise ValueError("transpositions cannot be empty")
    if repeats is None:
        repeats = ([{"start_index": 0, "end_index": len(score) - 1, "max_visits": 2}]
                   if score else [])
    bounds = []
    for repeat in repeats:
        start, end = int(repeat["start_index"]), int(repeat["end_index"])
        visits = int(repeat.get("max_visits", 2))
        if not 0 <= start <= end < len(score) or not 1 <= visits <= 8:
            raise ValueError("repeat bounds must address score events; max_visits must be 1..8")
        bounds.append((start, end, visits))
    if len(bounds) > 16:
        raise ValueError("at most 16 repeat edges are supported")
    return time, arrays, duration, np.asarray(pitches), np.asarray(durations), shifts, tuple(bounds)


def _blocks(time, arrays, duration):
    """Preserve attack boundaries while bounding ordinary search steps to 80 ms."""
    if not len(time):
        return [], np.zeros(1, dtype=int), np.empty(0)
    # Midpoint cells preserve the entire input clock, including first/last cells.
    edges = np.r_[0.0, (time[:-1] + time[1:]) * 0.5, duration]
    cuts = [0]
    last_attack = -math.inf
    for index in range(1, len(time)):
        attack = (arrays["onset"][index] >= 0.45
                  and arrays["onset"][index] > arrays["onset"][index - 1]
                  and time[index] - last_attack >= 0.06)
        if time[index] - time[cuts[-1]] >= 0.08 or attack:
            cuts.append(index)
        if attack:
            last_attack = time[index]
    cuts.append(len(time))
    blocks = []
    for start, end in zip(cuts[:-1], cuts[1:]):
        weights = np.diff(edges[start:end + 1])
        if weights.sum() <= 0:
            weights = np.ones(end - start)
        blocks.append((np.average(arrays["chroma"][start:end], axis=0, weights=weights),
                       np.average(arrays["pitch_salience"][start:end], axis=0, weights=weights),
                       float(np.max(arrays["onset"][start:end])),
                       float(np.average(arrays["energy"][start:end], weights=weights))))
    return blocks, np.asarray(cuts), np.diff(edges[np.asarray(cuts)])


def _contrast(values):
    mean = values.mean(axis=1, keepdims=True)
    peak = values.max(axis=1, keepdims=True)
    # Uniform noise must not acquire perfect support merely by normalization.
    concentration = np.maximum(peak - mean, 0) / np.maximum(peak, 1e-8)
    return np.clip((values - 0.75 * mean) / np.maximum(peak - 0.75 * mean, 0.12), 0, 1) * concentration


def _emissions(blocks, pitches, shift):
    chroma = _contrast(np.asarray([block[0] for block in blocks]))
    absolute = _contrast(np.asarray([block[1] for block in blocks]))
    target = pitches + shift - 24
    support = np.zeros((len(blocks), len(pitches)))
    absolute_support = np.zeros_like(support)
    for index, pitch in enumerate(target):
        if 0 <= pitch < 84:
            # Adjacent bins are soft tuning tolerance, not octave equivalence.
            absolute_support[:, index] = absolute[:, pitch]
            for neighbor in (pitch - 1, pitch + 1):
                if 0 <= neighbor < 84:
                    absolute_support[:, index] = np.maximum(
                        absolute_support[:, index], 0.35 * absolute[:, neighbor])
        support[:, index] = (0.72 * absolute_support[:, index]
                             + 0.28 * chroma[:, (int(pitches[index]) + shift) % 12])
    energy = np.asarray([block[3] for block in blocks])
    active = energy >= 0.055
    supported = ((absolute_support >= 0.24) & (support >= 0.42) & active[:, None])
    emission = 0.04 + 1.1 * (1 - support)
    emission[~active] = 1.45
    return emission, supported, active


def _prune(candidates, beam_width):
    """Keep state/dwell diversity and an always-available unmatched hypothesis."""
    candidates.sort(key=lambda candidate: candidate[0].cost)
    kept, seen = [], set()
    intro = next((item for item in candidates if item[0].position == -1), None)
    for candidate in candidates:
        state = candidate[0]
        key = (state.position, state.loops, state.inserting,
               min(int(state.dwell / 0.16), 100), round(state.tempo * 2))
        if key not in seen:
            seen.add(key)
            kept.append(candidate)
            if len(kept) == beam_width:
                break
    if intro is not None and not any(item[0].position == -1 for item in kept):
        kept[-1] = intro
    return kept


def _search(blocks, lengths, frame_counts, pitches, durations, bounds, shift, beam_width, top_k):
    count = len(pitches)
    observed_frames = max(int(np.sum(frame_counts)), 1)
    frame_rate = observed_frames / max(float(np.sum(lengths)), 1e-6)
    unique_pitches, pitch_columns = np.unique(pitches, return_inverse=True)
    emission, supported, active = _emissions(blocks, unique_pitches, shift)
    states = [_State(-1, (0,) * len(bounds), 0.0, 1.0, True, 0.0)]
    history = []
    for block_index, (block, length, weight) in enumerate(zip(blocks, lengths, frame_counts)):
        attack = block[2] >= 0.45
        candidates = []
        for parent, state in enumerate(states):
            # An insertion consumes real source time without advancing the score.
            insert_cost = (0.83 if active[block_index] else 0.015) * weight
            if active[block_index] and not state.inserting:
                insert_cost += EDIT_EVENT_COSTS["insertion_s"] * frame_rate
            candidates.append((_State(state.position, state.loops, state.dwell, state.tempo,
                                      True, state.cost + insert_cost),
                               (parent, -1, "insert", False, (), -1)))
            targets = []
            position = state.position
            if position >= 0:
                targets.append((position, state.loops, False, (), -1))
            # Two consecutive deleted events is the deliberately bounded edit edge.
            for target in range(max(0, position + 1), min(count, position + 4)):
                targets.append((target, state.loops, True,
                                tuple(range(position + 1, target)), -1))
            for loop_index, (start, end, visits) in enumerate(bounds):
                if position == end and state.loops[loop_index] < visits - 1:
                    loops = list(state.loops)
                    loops[loop_index] += 1
                    targets.append((start, tuple(loops), True, (), loop_index))
            for target, loops, entered, skipped, loop_index in targets:
                dwell = length if entered else state.dwell + length
                tempo = state.tempo
                transition = 0.0
                if entered:
                    transition = 0.018 + EDIT_EVENT_COSTS["deletion_s"] * len(skipped)
                    if position >= 0:
                        ratio = state.dwell / max(durations[position], 0.04)
                        transition += min(0.08, 0.025 * abs(math.log(max(ratio, 0.03) / tempo)))
                        if state.dwell < 0.045:
                            transition += 0.18
                        tempo = min(6.0, max(0.15, 0.7 * tempo + 0.3 * ratio))
                        if pitches[target] == pitches[position] and not attack:
                            transition += 0.14
                        elif not attack:
                            transition += 0.025
                    if loop_index >= 0:
                        transition += 0.12
                elif attack and not state.inserting:
                    # A new attack matters even if its pitch has not changed.
                    transition += 0.12
                expected = max(0.06, durations[target] * tempo)
                # A sustained match is possible, but never a cheap infinite loop.
                excess = max(0.0, dwell / max(0.6, expected * 3.5) - 1)
                duration_cost = weight * min(2.5, 0.45 * excess)
                column = pitch_columns[target]
                # Error priors apply per event as well as per acoustic frame.
                # Otherwise a brief unsupported visit costs less than deletion.
                if entered and not supported[block_index, column]:
                    transition += EDIT_EVENT_COSTS["substitution_s"]
                cost = (state.cost + emission[block_index, column] * weight
                        + transition * frame_rate + duration_cost)
                operation = "match" if supported[block_index, column] else "substitute"
                candidates.append((_State(target, loops, dwell, tempo, False, float(cost)),
                                   (parent, target, operation, entered, skipped, loop_index)))
        selected = _prune(candidates, beam_width)
        states = [item[0] for item in selected]
        history.append([item[1] for item in selected])
    endings = []
    for index, state in enumerate(states):
        remaining = tuple(range(state.position + 1, count))
        finish = min(1.2, 0.13 * len(remaining))
        # An unmatched source must never be forced to traverse an unrelated score.
        if state.position < 0:
            finish = 0.0
        endings.append(((state.cost + finish * frame_rate) / observed_frames,
                        index, remaining, state.loops))
    endings.sort()
    results, seen = [], set()
    for cost, index, remaining, loops in endings:
        trace = []
        for layer in reversed(history):
            cell = layer[index]
            trace.append(cell[1:])
            index = cell[0]
        trace.reverse()
        # Timing jitter does not constitute a genuinely competing structural path.
        signature = tuple((cell[0], cell[2], cell[4]) for cell in trace if cell[2])
        if signature in seen:
            continue
        seen.add(signature)
        results.append((cost, shift, trace, remaining, loops))
        if len(results) >= top_k:
            break
    return results


def _public_path(candidate, cuts, frame_count, score_count, bounds):
    cost, shift, trace, terminal_skips, loops = candidate
    frames, traversals, loop_edges = [], [], []
    visits = [0] * score_count
    skipped = list(terminal_skips)
    current_index, current_visit = None, 0
    counts = {"match": 0, "insert": 0, "substitute": 0}
    for block_index, (index, operation, entered, deleted, loop_index) in enumerate(trace):
        skipped.extend(deleted)
        if entered:
            visits[index] += 1
            current_index, current_visit = index, visits[index]
            traversals.append({"score_index": index, "visit": current_visit,
                               "frame_index": int(cuts[block_index])})
        if loop_index >= 0:
            loop_edges.append({"repeat_index": loop_index, "frame_index": int(cuts[block_index])})
        visit = current_visit if index == current_index else 0
        for frame_index in range(int(cuts[block_index]), int(cuts[block_index + 1])):
            frames.append({"frame_index": frame_index, "score_index": None if index < 0 else index,
                           "visit": visit, "operation": operation})
            counts[operation] += 1
    matched = {frame["score_index"] for frame in frames if frame["operation"] == "match"}
    traversed = {item["score_index"] for item in traversals}
    return {"cost": float(cost), "transposition_semitones": int(shift), "frames": frames,
            "skipped_score_indices": sorted(set(skipped)), "traversals": traversals,
            "repeat_traversals": loop_edges, "repeat_edge_uses": list(loops),
            "diagnostics": {"operation_frame_counts": counts,
                            "supported_frame_fraction": counts["match"] / max(frame_count, 1),
                            "matched_score_fraction": len(matched) / max(score_count, 1),
                            "traversed_score_fraction": len(traversed) / max(score_count, 1),
                            "deletion_occurrences": skipped,
                            "terminal_skipped_score_indices": list(terminal_skips),
                            "score_event_visits": visits,
                            "repeat_bounds": [list(bound) for bound in bounds]}}


def align_graph(features, score, top_k=3, transpositions=range(-12, 13), repeats=None):
    """Return competing whole-clock repeat/edit paths, not calibrated confidence.

    ``repeats=None`` permits one full-score backward edge, used at most once.
    ``repeats=[]`` prohibits backwards motion. Explicit repeat dictionaries use
    inclusive indices and ``max_visits`` (default two, maximum eight). Local
    insertions can be arbitrarily long; deletion edges skip at most two events.
    The final unvisited suffix is reported separately as terminal deletions.
    """
    if int(top_k) != top_k or not 1 <= top_k <= 16:
        raise ValueError("top_k must be an integer from 1 to 16")
    top_k = int(top_k)
    time, arrays, duration, pitches, durations, shifts, bounds = _inputs(
        features, score, transpositions, repeats)
    blocks, cuts, lengths = _blocks(time, arrays, duration)
    beam_width = max(48, top_k * 8)
    config = {"beam_width_per_transposition": beam_width, "search_step_s": 0.08,
              "transpositions": list(shifts), "repeats": [
                  {"start_index": start, "end_index": end, "max_visits": visits}
                  for start, end, visits in bounds],
              "max_interior_deleted_events_per_edge": 2,
              "soft_tuning_neighbor_weight": 0.35,
              "tempo_ratio_bounds": [0.15, 6.0],
              "source_feature_clock_preserved": True,
              "cost_normalization": "acoustic and edit costs / original observed frame count",
              "edit_event_costs": dict(EDIT_EVENT_COSTS),
              "score_duration_role": "soft local dwell prior only",
              "search_limitations": [
                  "Finite beam can prune the global optimum; costs are not probabilities.",
                  "Acoustic blocks quantize boundaries to at most 80 ms plus the input hop.",
                  "No undeclared backwards edges; repeat-edge budgets are global, not nested resets.",
                  "At most two interior deletions per edge; a final suffix may remain unvisited.",
                  "Monophonic register support; no polyphonic voice separation or learned timbre model.",
                  "Nominal durations are soft priors; extreme tempo changes can be pruned."]}
    if not blocks or not len(pitches):
        frames = [{"frame_index": index, "score_index": None, "visit": 0, "operation": "insert"}
                  for index in range(len(time))]
        paths = [{"cost": 0.0, "transposition_semitones": shift, "frames": frames,
                  "skipped_score_indices": list(range(len(pitches))), "traversals": [],
                  "repeat_traversals": [], "repeat_edge_uses": [0] * len(bounds),
                  "diagnostics": {"supported_frame_fraction": 0.0, "matched_score_fraction": 0.0,
                                  "traversed_score_fraction": 0.0,
                                  "operation_frame_counts": {"match": 0, "insert": len(time), "substitute": 0},
                                  "score_event_visits": [0] * len(pitches),
                                  "deletion_occurrences": list(range(len(pitches))),
                                  "terminal_skipped_score_indices": list(range(len(pitches))),
                                  "repeat_bounds": [list(bound) for bound in bounds]}}
                 for shift in shifts[:top_k]]
    else:
        candidates = []
        for shift in shifts:
            candidates.extend(_search(blocks, lengths, np.diff(cuts), pitches, durations, bounds,
                                      shift, beam_width, top_k))
            candidates.sort(key=lambda candidate: candidate[0])
            del candidates[max(top_k * 4, top_k):]
        paths = [_public_path(candidate, cuts, len(time), len(pitches), bounds)
                 for candidate in candidates[:top_k]]
    return {"method": "repeat_edit_score_graph", "config": config, "paths": paths}
