#!/usr/bin/env python3
"""Offline score-free voicing gate; retained pYIN remains the only F0 source.

Acoustics use clipped 64-ms windows centered on supplied source timestamps.
FFT zero extension changes spectral resolution only, never the source clock.
No score, teacher, reference, recording-wide scaling or future fitted statistics
enter feature extraction. Model normalization uses only positive-weight labels.
"""

import math

import numpy as np
from scipy.optimize import minimize
from scipy.special import expit


FEATURE_NAMES = ["log_rms", "spectral_flatness", "zero_crossing_rate", "crest",
                 "spectral_peak_fraction", "spectral_flux", "pyin_available",
                 "pyin_confidence", "pyin_confidence_available"]
MODEL_SCHEMA = "offline-voicing-logistic-v1"


def _matrix(features):
    values = np.asarray(features, dtype=np.float64)
    if values.ndim != 2 or values.shape[1] == 0 or not np.isfinite(values).all():
        raise ValueError("Features must be a finite two-dimensional nonempty-width matrix")
    return values


def _frames(frames):
    times = []
    for frame in frames:
        time = float(frame["time_s"])
        hz = frame["hz"]
        confidence = frame.get("confidence")
        if (not math.isfinite(time) or time < 0
                or (times and time <= times[-1])
                or (hz is not None and (not math.isfinite(hz) or hz <= 0))
                or (confidence is not None and
                    (not math.isfinite(confidence) or not 0 <= confidence <= 1))):
            raise ValueError("Frames require increasing nonnegative times, positive Hz and bounded confidence")
        times.append(time)
    return times


def features_from_audio(samples, sample_rate, frames):
    """Return {times, values, feature_names} at unchanged pYIN source times.

    Audio must be finite mono PCM. Centers may include the source endpoint,
    but not precede/exceed the source. Empty audio accepts no frames. Windows
    are clipped to real samples (no artificial silent padding in RMS/ZCR).
    Missing pYIN confidence has value zero and its own missingness indicator.
    """
    audio = np.asarray(samples, dtype=np.float64)
    if (not math.isfinite(sample_rate) or sample_rate <= 0 or audio.ndim != 1
            or not np.isfinite(audio).all()):
        raise ValueError("Finite mono audio and positive finite sample rate required")
    times = _frames(frames)
    duration = len(audio) / sample_rate
    if times and (not len(audio) or times[-1] > duration):
        raise ValueError("Frame centers must lie within the source duration")
    width = max(3, round(0.064 * sample_rate))
    half = width // 2
    nfft = 1 << (width - 1).bit_length()
    values = np.empty((len(times), len(FEATURE_NAMES)), dtype=np.float64)

    def acoustics(time):
        center = min(len(audio) - 1, round(time * sample_rate))
        segment = audio[max(0, center - half):min(len(audio), center + width - half)]
        peak = float(np.max(np.abs(segment)))
        normalized = segment / peak if peak else np.zeros_like(segment)
        energy = float(np.mean(normalized ** 2))
        log_rms = max(math.log(peak) + 0.5 * math.log(energy), math.log(1e-12)) if peak else math.log(1e-12)
        crest = 1 / math.sqrt(energy) if energy else 0.0
        zcr = float(np.mean(np.signbit(segment[1:]) != np.signbit(segment[:-1]))) if len(segment) > 1 else 0.0
        window = np.hanning(len(segment)) if len(segment) > 2 else np.ones(len(segment))
        spectrum = np.abs(np.fft.rfft(normalized * window, n=nfft))
        total = float(spectrum.sum())
        spectrum /= max(total, 1e-20)
        power = spectrum ** 2
        flatness = float(np.exp(np.log(power + 1e-20).mean()) / (power.mean() + 1e-20))
        concentration = float(spectrum.max()) if total else 0.0
        return (log_rms, flatness, zcr, crest, concentration), spectrum

    for index, (time, frame) in enumerate(zip(times, frames)):
        acoustic, spectrum = acoustics(time)
        # Fixed source-time lag, not the previous supplied frame's spacing.
        _, prior = acoustics(max(0.0, time - 0.020))
        flux = float(np.maximum(spectrum - prior, 0).sum())
        confidence = frame.get("confidence")
        values[index] = (*acoustic, flux, float(frame["hz"] is not None),
                         float(confidence) if confidence is not None else 0.0,
                         float(confidence is not None))
    if not np.isfinite(values).all():
        raise ValueError("Audio feature calculation produced nonfinite values")
    return {"times": times, "values": values, "feature_names": list(FEATURE_NAMES)}


def fit_student(features, targets, weights=None, regularization=1.0):
    """Fit deterministic weighted logistic regression, returning plain JSON data.

    NaN targets and zero weights are excluded before weighted mean/variance or
    fitting. L2 penalizes coefficients AND intercept, permitting finite fits
    even with one labeled class. Objective: weighted mean log loss plus
    regularization/(2 * total labeled weight) * squared parameter norm.
    """
    values = _matrix(features)
    labels = np.asarray(targets, dtype=np.float64)
    weight = np.ones(len(values)) if weights is None else np.asarray(weights, dtype=np.float64)
    if (labels.shape != (len(values),) or weight.shape != labels.shape
            or not np.isfinite(weight).all() or np.any(weight < 0)
            or np.any(~(np.isnan(labels) | (labels == 0) | (labels == 1)))):
        raise ValueError("Targets must be 0, 1 or NaN; weights must be finite and nonnegative")
    if not math.isfinite(regularization) or regularization <= 0:
        raise ValueError("Regularization must be finite and positive")
    keep = np.isfinite(labels) & (weight > 0)
    if not np.any(keep):
        raise ValueError("At least one positive-weight known target is required")
    x, y, w = values[keep], labels[keep], weight[keep]
    total_weight = float(w.sum())
    if not math.isfinite(total_weight):
        raise ValueError("Total labeled weight must be finite")
    w = w / total_weight
    mean = np.sum(x * w[:, None], axis=0)
    variance = np.sum((x - mean) ** 2 * w[:, None], axis=0)
    scale = np.sqrt(variance)
    scale[scale < 1e-8] = 1.0
    x = (x - mean) / scale
    penalty = regularization / total_weight
    if not np.isfinite(x).all() or not np.isfinite(scale).all() or not math.isfinite(penalty):
        raise ValueError("Feature range or regularization exceeds numerical limits")

    def objective(parameters):
        logits = x @ parameters[:-1] + parameters[-1]
        residual = w * (expit(logits) - y)
        loss = float(np.dot(w, np.logaddexp(0, logits) - y * logits)
                     + 0.5 * penalty * np.dot(parameters, parameters))
        gradient = np.r_[x.T @ residual, residual.sum()] + penalty * parameters
        return loss, gradient

    fitted = minimize(objective, np.zeros(x.shape[1] + 1), jac=True, method="L-BFGS-B",
                      options={"maxiter": 1000, "ftol": 1e-12, "gtol": 1e-9})
    if not fitted.success or not np.isfinite(fitted.x).all():
        raise ValueError("Logistic optimization failed: " + str(fitted.message))
    return {"schema": MODEL_SCHEMA, "n_features": int(x.shape[1]),
            "mean": mean.tolist(), "scale": scale.tolist(),
            "coefficients": fitted.x[:-1].tolist(), "intercept": float(fitted.x[-1]),
            "regularization": float(regularization), "labeled_rows": int(keep.sum()),
            "labeled_weight": total_weight}


def predict_probabilities(model, features):
    """Apply frozen training-only normalization; return one voicing probability per row."""
    values = _matrix(features)
    try:
        count = model["n_features"]
        mean = np.asarray(model["mean"], dtype=np.float64)
        scale = np.asarray(model["scale"], dtype=np.float64)
        coefficients = np.asarray(model["coefficients"], dtype=np.float64)
        intercept = float(model["intercept"])
        valid = (model["schema"] == MODEL_SCHEMA and type(count) is int and count > 0
                 and values.shape[1] == count and mean.shape == scale.shape == coefficients.shape == (count,)
                 and np.isfinite(mean).all() and np.isfinite(scale).all()
                 and np.isfinite(coefficients).all() and np.all(scale > 0)
                 and math.isfinite(intercept)
                 and math.isfinite(model["regularization"]) and model["regularization"] > 0
                 and type(model["labeled_rows"]) is int and model["labeled_rows"] > 0
                 and math.isfinite(model["labeled_weight"]) and model["labeled_weight"] > 0)
    except (KeyError, TypeError, ValueError, OverflowError) as error:
        raise ValueError("Invalid voicing student model") from error
    if not valid:
        raise ValueError("Invalid voicing student model or feature width")
    normalized = (values - mean) / scale
    logits = normalized @ coefficients + intercept
    if not np.isfinite(logits).all():
        raise ValueError("Prediction exceeds finite numerical range")
    return expit(logits)


def gated_frames(frames, probabilities, threshold):
    """Copy frames, only nulling Hz below threshold; equality retains pYIN F0."""
    _frames(frames)
    probabilities = np.asarray(probabilities, dtype=np.float64)
    if (probabilities.shape != (len(frames),) or not np.isfinite(probabilities).all()
            or np.any((probabilities < 0) | (probabilities > 1))
            or not math.isfinite(threshold) or not 0 <= threshold <= 1):
        raise ValueError("One bounded probability per frame and bounded threshold required")
    return [dict(frame, hz=frame["hz"] if probability >= threshold else None)
            for frame, probability in zip(frames, probabilities)]
