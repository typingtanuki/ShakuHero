# Audio transcription pitch-detection roadmap

This document tracks work to improve pitch and note detection for imported WAV/MP3 recordings. It is a development plan, not a promise that planned behavior is already implemented. For the app's general YIN tuner and expected-note matcher, see the [tone detection roadmap](../tasks/tone-detection-roadmap.md).

## Current transcription path

1. `AudioFileReader` streams an audio file once through `TempoDetector`. The detector analyzes a 10 ms RMS-onset envelope and autocorrelation over 40–240 BPM. Estimates with confidence below 0.2 use 80 BPM. The CLI's explicit `--bpm` skips tempo detection.
2. The file is streamed again through `FluteTranscriptionEngine`. YIN analyzes 2048-sample windows with a 512-sample hop by default. At 44.1 kHz, that is about 46 ms per window and 11.6 ms between frames. The selected shakuhachi length determines the database pitch range; YIN expands both search bounds by the classifier tolerance of 80 cents before classification. The default classifier requires confidence of at least 0.35 and a detected pitch within 80 cents of a supported pitch.
3. Pitch labels are grouped by sample-time observations. A transition is accepted after five consecutive frames agree (about 46 ms across four hop intervals at 44.1 kHz), and its boundary is placed at the first frame in that stable run. Measured note durations are retained in milliseconds; the integer sixteenth-note duration remains a notation approximation.
4. The transient filter uses measured duration when available, merging pitch excursions up to 200 ms only when bracketed by the same sustained pitch. For audio-derived notes, playback scales measured durations from the detected source tempo using the user's tempo control. Other songs retain their sixteenth-note timing behavior.

At 44.1 kHz, five-frame confirmation spans about 46 ms across the four intervals between frame centers, balancing short-note detection against isolated pitch changes. A synthetic 50 ms note is recovered when clear 30 ms articulation gaps bracket it; this does not guarantee detection of equally short real-instrument notes. Frame centers and overlap still limit pitch-change boundary precision, and notation cannot express durations shorter than one sixteenth-note unit. The short-hop onset cue separates repeated same-pitch notes only when an amplitude dip and rebound are clear; attacks without that envelope change remain unresolved.

## Multi-recording diagnostics

The [audio transcription diagnostics](../explanations/audio-transcription-diagnostics.md) document the supported-range edge fix, synthetic ±18-cent acceptance and ±100-cent rejection checks, Fudaiji evidence, and results from ten recordings. The corpus metrics are diagnostic comparisons, not human-reviewed ground truth; the 85% goal across pitch coverage, pitch match, and whole-piece volume remains unmet. Five-frame stability is the current setting after a documented six-to-five-frame tradeoff. Audio/score alignment and recording limitations remain unreviewed.

- The local, gitignored REIROH basic-scale crop now checks the exact labeled event sequence RE_M, RO, TSU, RE, CHI, RI, selected length 1.8, and per-note onset/duration against provisional reference timings with a 250 ms tolerance. The note sequence includes the extra leading RE_M pickup. Timing targets were captured from the current transcription and are not independent audio annotations; the regression is skipped when the local WAV fixture is absent.

## Roadmap

### Temporary GOT timing annotation capture

- Provide a main-menu tool to select GOT scores with source recordings, replay original audio at half speed, and log source-audio elapsed time for manually marked note starts, between-note articulations, note ends, atari, and vibrato. Use the logs to establish independent onset/release references for boundary experiments; the feature is temporary and must not alter validated notation.

### 1. Establish event-level accuracy baselines

- Keep synthetic checks for clean/noisy YIN detection, low-register and rapid-transition transcription, and event timing. The clean round-trip and repeated-pitch-with-rest fixtures check event onsets and offsets within one analysis frame and report missed, extra, and substitution counts. Adjacent same-pitch re-articulation without silence remains undetectable because the current transcriber merges equal-pitch frames.
- The Kojo desktop diagnostic now reports event-level pitch edits and timing errors with a 500 ms tolerance after linear normalization of MIDI and transcription spans. This is explicitly provisional: it provides a comparable summary, not validated audio/MIDI synchronization or human-reviewed event ground truth.
- Tempo estimation is reported separately from pitch detection. The Kojo diagnostic compares the audio estimate to the MIDI tempo only as a proxy; this does not validate the 0.2 confidence cutoff, which still needs recordings with known or reviewed pulse annotations.
- The test-only `PyinEventUncertaintyDiagnosticTest` reports pYIN selected/runner-up candidates, emission margins, voiced-frame share, and RMS by emitted event. Scale target mass is omitted because no independent frequency annotations are available; GOT relative score-target evidence is reported only for provisional aligned events.
- The harmonic-candidate diagnostic found three harmonic-like GOT event pitches relative to provisional aligned score targets; only one had appreciable pYIN target-candidate mass. Alignment is not independent ground truth, so no candidate-ranking change is justified yet.

- The raw-audio pYIN candidate-mass alignment now selects GOT passage offsets without using generated event timestamps and estimates a separate global pitch shift per tune. It yields only 2/23, 8/32, and 13/52 relative-pitch event matches for Lament, Shadows, and Sun; conditional matched long-note end errors remain 9.23, 12.32, and 3.39 sixteenths. This is enough to reject a global boundary correction, not enough to claim accurate onset/release timing. The 4-/5-frame and frame-center experiments remain rejected; no production boundary change is justified.
- Local pYIN transition-likelihood alignment orients 8/19 Lament, 17/30 Shadows, and 45/51 Sun score transitions, but matches only 2, 6, and 10 generated events. Conditional onset errors are 2.57/2.77/2.02 sixteenths; matched long-end errors are unavailable for Lament, 15.68 for Shadows (one note), and 4.68 for Sun (three notes). This did not beat direct candidate-mass alignment; no boundary correction is supported.


### 2. Decouple note boundaries from the beat grid — partially implemented

- Pitch transitions are confirmed from five consecutive frame labels and timestamped at the first confirming frame, rather than voted into BPM-sized blocks. Synthetic event timing is checked within one analysis frame; the Kojo pitch-sequence score remains at least 0.8 for the tested 1.8 length.
- Transcribed notes retain measured milliseconds in an optional serialized field and playback uses those durations, scaled by detected source tempo and the user's tempo control. The sixteenth-note value remains the notation approximation, so notation still cannot show sub-sixteenth timing.
- The transient filter now uses measured durations and synthetic checks show the same pitch sequence at 40, 80, and 120 BPM. The 200 ms artifact cutoff remains heuristic.
- Five-frame confirmation suppresses unstable transitions while allowing the added 50 ms synthetic note fixture with clear articulation gaps. Validate the current threshold against more real recordings before reducing it further; do not treat less smoothing as automatically more accurate.

### 3. Improve short-note and re-articulation detection — partially implemented

- Each 512-sample hop checks a short RMS envelope for two quiet hops followed by an amplitude rebound; the 2048-sample YIN frame still confirms the pitch. A rendered test verifies that two same-pitch notes separated by a 30 ms dip are split with accurate measured durations.
- This onset cue only detects re-articulation when the amplitude dip is clear. The 50 ms pitch-transition fixture does not establish real-instrument short-note reliability; onset-less legato repeats still require real-recording evaluation.
- A narrow heuristic merges pitch excursions up to 200 ms between sustained repetitions of the same pitch and register. Rendered-audio tests verify that it merges a one-unit excursion but preserves a two-unit passing pitch. A genuine short passing note can have the same pattern, so this remains a transient heuristic, not an instrument-independent rule.
- A desktop synthetic diagnostic sweeps minimum, middle, and maximum 1.8 frequencies at 22.05/44.1 kHz with 0%/5% deterministic noise. In this fixture, the low and middle pitches become consistently detectable at 40 ms and 60 ms respectively; the 1760 Hz maximum fails at 44.1 kHz with 5% noise even at 300 ms. These limited fixtures are not a general reliability guarantee. Retain enough waveform cycles for low notes rather than shortening every analysis window uniformly.

### 4. Keep tempo and playback timing coherent — partially implemented

- Audio-derived songs now retain the detected source BPM and measured note durations. Playback uses those durations, scaled relative to the user's selected BPM, instead of re-quantizing measured event durations onto the BPM grid.
- Validate tempo estimates against human-reviewed beat timing on more than one recording, including legato passages and half-/double-tempo ambiguities. The Kojo MIDI tempo comparison remains an unreviewed proxy, not tempo ground truth.

### 5. Profile before optimizing the hot path — partially implemented

- A desktop streaming benchmark measures 512-sample transcription chunks on Linux/amd64 at 44.1 kHz: p50 0.153 ms and p95 0.606 ms (5.2% of the 11.6 ms hop budget). Android profiling remains in the separate external-validation issue.
- Measure detection latency and CPU use on representative Android devices as well as desktop.
- The YIN difference calculation scales with frame size and searched lag count. Consider a faster autocorrelation approach only if profiling shows it is a bottleneck and pitch accuracy remains acceptable.
- Avoid rebuilding the pitch target list for every analyzed frame; cache targets per transcription session if allocation profiling confirms the repeated lookup is costly.

## Acceptance checks

- Synthetic tests report pitch and onset/offset error separately, including notes shorter than one sixteenth and repeated notes at the same pitch.
- Real-recording checks report missed, extra, and substituted events with timing tolerance, not only collapsed pitch-sequence similarity.
- BPM changes do not silently change pitch labels; BPM-specific duration conversion is tested separately.
- Android measurements cover first-note latency and sustained processing cost, with low shakuhachi pitches included.
