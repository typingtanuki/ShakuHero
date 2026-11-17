---

id: "solo-audio-screening"
title: "Solo-audio screening"
revision: 2
trailingNewlines: 0
description: "Explains the experimental generic event/pitch evidence, local model use, output fields, and validation limits of the desktop solo-audio screening component."
quadrant: explanation
---

# Solo-audio screening

This is an experimental offline screening aid, not an instrument-identification or performance-evaluation system. It combines generic AudioSet event scores with local pitch evidence and returns `solo-likely`, `mixed`, or `uncertain`; the thresholds and outcomes have not been validated on a held-out shakuhachi corpus.

## Model limits and privacy

The YAMNet model recognizes 521 generic AudioSet classes, including `Flute`, `Wind instrument, woodwind instrument`, `Plucked string instrument`, `Singing`, and `Percussion`. AudioSet has no Shakuhachi or Koto labels, so these class scores cannot establish the instrument identity, number of performers, unison, or solo status. Model scores are uncalibrated scores, not probabilities. See the [YAMNet model documentation](https://www.tensorflow.org/hub/tutorials/yamnet) and [model card](https://github.com/tensorflow/tfhub.dev/blob/master/assets/docs/google/models/yamnet/1.md).

The desktop screening module downloads a pinned ONNX conversion of YAMNet on first use, verifies its SHA-256, and caches it under the user's home cache directory. The model is not bundled in the app. Audio samples are analyzed locally and are not sent to the model host. The ONNX conversion is [pinned to repository revision `f25b741c`](https://huggingface.co/audiomagic/yamnet-onnx/tree/f25b741c2f0bdc6d7e6db24b5fddda23347dbafd); this is a third-party export, not an official TensorFlow distribution. Check that model card's license and source before redistribution.

## Evidence and outcomes

The analyzer accepts mono audio normalized and resampled to 16 kHz, then uses overlapping 0.96-second windows at 0.48-second hops. It records the selected event-class scores for every window, active windows and spans, pYIN periodic-pitch support, repeated independent spectral-peak evidence, mean active-window scores, reason codes, and the input SHA-256. Each result records the model and screening-policy versions.

`solo-likely` requires strong generic wind/flute evidence, stable periodic pitch, low multi-pitch evidence, and no strong accompaniment-class score. `mixed` requires multi-pitch evidence corroborated by a wind/music event score, or wind evidence accompanied by a strong voice, plucked-string, or percussion score. Other and conflicting cases remain `uncertain`. These are conservative, provisional rules; a `solo-likely` result is not proof of one performer or an unaccompanied shakuhachi recording.

The screening module does not consume pYIN note sequences, inferred shakuhachi notation, or transcription decisions. Its pitch analysis is independent acoustic evidence only. It does not modify its input audio.

## Validation boundary

Window size, active-audio RMS, event-score cutoffs, pitch thresholds, and harmonic filtering are engineering defaults, not calibrated operating points. Validate on labeled solo, ensemble, non-shakuhachi, speech, silence, and noisy recordings before using the outcome for automated acceptance or user-facing claims.
