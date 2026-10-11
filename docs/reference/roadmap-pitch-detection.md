# Audio transcription pitch-detection roadmap

This document tracks work to improve pitch and note detection for imported WAV/MP3 recordings. It is a development plan, not a promise that planned behavior is already implemented. For the app's general YIN tuner and expected-note matcher, see the [tone detection roadmap](../tasks/tone-detection-roadmap.md).

## Current transcription path

1. `AudioFileReader` streams an audio file once through `TempoDetector`. The detector analyzes a 10 ms RMS-onset envelope and autocorrelation over 40–240 BPM. Estimates with confidence below 0.2 use 80 BPM. The CLI's explicit `--bpm` skips tempo detection.
2. The file is streamed again through `FluteTranscriptionEngine`. YIN analyzes 2048-sample windows with a 512-sample hop. At 44.1 kHz, that is about 46 ms per window and 11.6 ms between frames. The selected shakuhachi length and tone mapping constrain the search range; the default classifier requires YIN confidence of at least 0.35 and a detected pitch within 80 cents of a supported pitch.
3. Each accepted frame votes in the sixteenth-note time block containing its center. The most frequent pitch label wins each block; adjacent equal labels are merged. The resulting `noteDuration` values are integer sixteenth-note units.
4. The detected BPM is used to assign transcription durations. Playback still uses the app's selected BPM, rather than a tempo stored on each imported song.

The frame hop is not the same as note-boundary resolution: voting in BPM-sized blocks can hide a brief pitch transition even when several frames observe it. At 80 BPM, one sixteenth-note block is 187.5 ms. The output model also cannot express a duration shorter than one sixteenth-note unit.

## Roadmap

### 1. Establish event-level accuracy baselines

- Keep synthetic checks for clean/noisy YIN detection, low-register and rapid-transition transcription, and event timing. The clean round-trip test checks each event's onset and offset within one analysis frame. Repeated-same-pitch onset timing still needs a ground-truth fixture because the current transcriber merges adjacent equal pitches.
- Evaluate note onsets and offsets with timing-tolerant matching, alongside pitch sequence, missed-note, extra-note, and substitution metrics. A pitch sequence that ignores event timing is not enough to validate segmentation.
- Separate detector accuracy from tempo estimation accuracy; the 0.2 tempo confidence cutoff is provisional and needs evaluation on recordings with known or reviewed pulse annotations.

### 2. Decouple note boundaries from the beat grid

- Detect stable pitch transitions in sample time rather than assigning frames directly to sixteenth-note blocks.
- Preserve measured event durations until the notation or playback layer chooses a quantization. Consider a duration representation that can retain sub-sixteenth timing without changing the existing notation conventions.
- Use brief transition confirmation or hysteresis to suppress isolated pitch errors, but measure its effect on real short notes. A naive frame-by-frame transition rule produced too many events in an earlier Kojo diagnostic, so do not treat less smoothing as automatically more accurate.

### 3. Improve short-note and re-articulation detection

- Evaluate a coarse-to-fine path: use a short window to locate a possible onset, then confirm its pitch with a window long enough for the low shakuhachi register.
- Add onset evidence from amplitude or spectral change so two articulated notes at the same pitch can be separated; pitch change alone cannot detect that boundary.
- Implemented a narrow heuristic that merges a one-unit pitch blip between sustained repetitions of the same pitch and register. Rendered-audio tests verify that it merges a one-unit excursion but preserves a two-unit passing pitch. It is only a candidate Atari/transient heuristic: a genuine one-unit passing note could have the same pattern, and the current sixteenth-note duration model cannot distinguish sub-sixteenth sounds.
- A desktop synthetic diagnostic sweeps minimum, middle, and maximum 1.8 frequencies at 22.05/44.1 kHz with 0%/5% deterministic noise. In this fixture, the low and middle pitches become consistently detectable at 40 ms and 60 ms respectively; the 1760 Hz maximum fails at 44.1 kHz with 5% noise even at 300 ms. These limited fixtures are not a general reliability guarantee. Retain enough waveform cycles for low notes rather than shortening every analysis window uniformly.

### 4. Keep tempo and playback timing coherent

- Validate the tempo estimate against human-reviewed beat timing on more than one recording, including legato passages and half-/double-tempo ambiguities.
- Decide how imported tempo should affect playback. Currently the engine uses detected BPM to encode sixteenth-note durations, while playback uses the global selected BPM; storing tempo with an imported song or explicitly applying the detected value would avoid an implicit mismatch.

### 5. Profile before optimizing the hot path

- Measure detection latency and CPU use on representative Android devices as well as desktop.
- The YIN difference calculation scales with frame size and searched lag count. Consider a faster autocorrelation approach only if profiling shows it is a bottleneck and pitch accuracy remains acceptable.
- Avoid rebuilding the pitch target list for every analyzed frame; cache targets per transcription session if allocation profiling confirms the repeated lookup is costly.

## Acceptance checks

- Synthetic tests report pitch and onset/offset error separately, including notes shorter than one sixteenth and repeated notes at the same pitch.
- Real-recording checks report missed, extra, and substituted events with timing tolerance, not only collapsed pitch-sequence similarity.
- BPM changes do not silently change pitch labels; BPM-specific duration conversion is tested separately.
- Android measurements cover first-note latency and sustained processing cost, with low shakuhachi pitches included.
