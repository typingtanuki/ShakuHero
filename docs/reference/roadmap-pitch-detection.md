# Audio transcription pitch-detection roadmap

This document tracks work to improve pitch and note detection for imported WAV/MP3 recordings. It is a development plan, not a promise that planned behavior is already implemented. For the app's general YIN tuner and expected-note matcher, see the [tone detection roadmap](../tasks/tone-detection-roadmap.md).

## Current transcription path

1. `AudioFileReader` streams an audio file once through `TempoDetector`. The detector analyzes a 10 ms RMS-onset envelope and autocorrelation over 40–240 BPM. Estimates with confidence below 0.2 use 80 BPM. The CLI's explicit `--bpm` skips tempo detection.
2. The file is streamed again through `FluteTranscriptionEngine`. YIN analyzes 2048-sample windows with a 512-sample hop. At 44.1 kHz, that is about 46 ms per window and 11.6 ms between frames. The selected shakuhachi length and tone mapping constrain the search range; the default classifier requires YIN confidence of at least 0.35 and a detected pitch within 80 cents of a supported pitch.
3. Pitch labels are grouped by sample-time observations. A transition is accepted after eight consecutive frames agree, and its boundary is placed at the first frame in that stable run. Durations are then rounded to integer sixteenth-note units using the selected BPM.
4. BPM controls sixteenth-note duration quantization; the transient filter also sees those quantized durations, so BPM-independence is covered by synthetic and Kojo regression fixtures rather than guaranteed for every input. Playback still uses the app's selected BPM, rather than a tempo stored on each imported song.

At 44.1 kHz, the eight-frame confirmation spans about 81 ms and reduces isolated pitch changes, but can suppress genuine events shorter than that. Frame centers and overlap still limit boundary precision, and the output model cannot express durations shorter than one sixteenth-note unit. Re-articulated notes at the same pitch are not separated by pitch transitions alone.

## Roadmap

### 1. Establish event-level accuracy baselines

- Keep synthetic checks for clean/noisy YIN detection, low-register and rapid-transition transcription, and event timing. The clean round-trip test checks each event's onset and offset within one analysis frame. Repeated-same-pitch onset timing still needs a ground-truth fixture because the current transcriber merges adjacent equal pitches.
- Evaluate note onsets and offsets with timing-tolerant matching, alongside pitch sequence, missed-note, extra-note, and substitution metrics. A pitch sequence that ignores event timing is not enough to validate segmentation.
- Separate detector accuracy from tempo estimation accuracy; the 0.2 tempo confidence cutoff is provisional and needs evaluation on recordings with known or reviewed pulse annotations.

### 2. Decouple note boundaries from the beat grid — partially implemented

- Pitch transitions are now confirmed from eight consecutive frame labels and timestamped at the first confirming frame, rather than voted into BPM-sized blocks. Synthetic event timing remains covered within one analysis frame, and the Kojo real-recording sequence score remains at 0.82 for the tested 1.8 length.
- Event durations are still rounded to integer sixteenth-note units immediately; preserving measured sample-time duration through to notation/playback needs a compatible duration representation.
- The eight-frame confirmation suppresses unstable transitions but can miss real short notes. Evaluate shorter confirmation with onset evidence and timing-tolerant real-recording metrics before changing this threshold; do not treat less smoothing as automatically more accurate.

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
