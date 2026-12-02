# Tone detection roadmap

This is an engineering plan for improving microphone pitch detection in the tuner, play-along, and transcription paths. Bamboo overtones are part of the instrument tone, not noise to remove; the detector should use their harmonic relationships as evidence for the fundamental while rejecting unrelated broadband energy.

## Current pipeline and observed constraints

- The tuner requests 1024 samples at 44.1 kHz (about 23 ms), but Android may enlarge the capture block to meet its hardware minimum. Its YIN search now uses the selected length, register, and custom tuning range; 80–2500 Hz remains the fallback.
- Hero and Challenge use a target-frequency Goertzel matcher, followed by a YIN guard. The matcher uses a 45 ms window and 10 ms minimum hop by default, evaluates weighted energy at the target and its first three overtones, and requires harmonic concentration relative to input RMS. The guard searches around the expected pitch or calibrated accepted range. It resets its buffered window when the expected pitch changes. Actual cadence remains limited by microphone callback chunk sizes.
- Offline WAV/MP3 transcription uses full-file pYIN candidate extraction and temporal decoding, with frame and hop durations equivalent to 4096/512 samples at 44.1 kHz, scaled to the source sample rate; real-time tuning remains on YIN. A finer YIN pass is optional. Length selection uses supported non-meri pitch matches. See the [audio-to-notation reference](../reference/audio-to-notation-conversion.md).
- The decoder feeds 10 ms RMS-envelope chunks to `TempoDetector` while buffering decoded samples for full-file pYIN analysis; it is not a second decode pass. The tempo estimate favors 80 BPM within its score tolerance and falls back to 80 when confidence is below 0.2. Explicit CLI `--bpm` skips estimation.

## Phases

### 1. Reduce unnecessary work and improve short-note response — implemented

- Bound YIN lag search to the supported shakuhachi range.
- Request smaller tuner capture blocks so the tuner can publish results more frequently.
- Use a shorter expected-note window with harmonic-aware salience and a broadband-noise concentration gate.
- Add tests for the supported pitch envelope, a short harmonic-rich note, and broadband noise rejection.

### 2. Validate on target devices — partially complete

- Repeatable warmed microbenchmarks use 44.1 kHz harmonic-rich input. Linux/amd64: Goertzel+YIN p95 0.23 ms per 1024-sample callback, tuner YIN p95 0.07 ms, transcription YIN p95 0.14 ms per 2048-sample frame. On XQ-EC44 / Android 16 (API 36), AudioRecord reports a 1,776-frame minimum buffer (40.3 ms); expected-note recovery took one callback (40.3 ms). Goertzel+YIN p95 was 3.32 ms (8.2% of callback budget), tuner YIN p95 1.68 ms, and transcription YIN p95 1.78 ms per 2048/512 frame/hop (15.3% of hop budget).
- The available Android device is not a minimum-spec device; no API-24 emulator image is installed. Confirm or test on the intended lowest-supported device before closing this phase. Do not tune thresholds from these limited examples alone.

### 3. Improve very short-note handling — evaluated; no added onset detector

- Deterministic generated notes do not establish the prevalence or reliability of sub-45 ms notes in live shakuhachi performance, so no conditional coarse-to-fine detector is added.
- If a broader corpus establishes that such notes are common, preserve enough cycles for low shakuhachi pitches and evaluate transition contamination and detector resets before adding an early onset estimate.

### 4. Make pitch bounds instrument-aware — implemented

- Tuner pitch bounds are derived from selected length, register, and custom tuning range; transcription derives a range once per session from length. Expected-note YIN guarding searches near the target/accepted range.
- The detector API passes bounds as primitive values, reuses YIN scratch arrays, rejects estimates outside the selected range (with a 10-cent interpolation margin at edges), and avoids smoothing a stale out-of-range pitch into the new range.
- Keep the 80–2500 Hz fallback for calibration/unexpected input. Do not recompute pitch tables or allocate range objects in the audio hot path.

## Verification criteria

- Common tests cover pure notes, harmonic-rich notes, broadband noise, silence, pitch-range edges, and note transitions.
- Real-audio comparisons report pitch accuracy and note segmentation separately.
- Measure first-detection latency and CPU time at the smallest supported Android device, not only on desktop.
- Keep generated-note tests as deterministic regressions; validate live-microphone thresholds against independent reference frequencies.
