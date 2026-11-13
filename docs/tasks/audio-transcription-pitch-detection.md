# Audio transcription pitch-detection roadmap

This document tracks remaining work to improve pitch and note detection for imported WAV/MP3 recordings and records the current pipeline. For the app's real-time YIN tuner and expected-note matcher, see the [tone detection roadmap](../tasks/tone-detection-roadmap.md).

## Current transcription path

1. `AudioFileTranscriber` scans and buffers the complete file in one pass while feeding samples to `TempoDetector`. The detector analyzes a 10 ms RMS-onset envelope and autocorrelation over 40–240 BPM. Estimates with confidence below 0.2 use 80 BPM. An explicit CLI `--bpm` skips tempo estimation.
2. Offline `PyinPitchDetector` analyzes the complete sample array in 4096-sample frames with 512-sample hops, keeps multiple probabilistic pitch candidates per frame, then applies a Viterbi path decode. Quiet frames and weak minima can still carry a pitch hypothesis; real-time tuning continues to use `YinPitchDetector`.
3. The decoded candidate track is compared with each shakuhachi length's non-meri pitch table; the selected length maximizes the count of frames within 80 cents of a non-meri target, preferring the requested length on ties. The engine groups labels after six consecutive frames agree and retains measured note durations.
4. `AudioFileTranscriber` restores a below-threshold internal gap only when it spans at most 100 ms, both bounding frames have supported pitches above the recovery threshold, and the pitch candidates throughout the gap agree with those anchors within 80 cents. Longer gaps, unsupported candidates, and pitch changes remain unvoiced. Normal transcription preserves interior REST events before filters; the opt-in CLI `--continuous-melody` path additionally recovers supported pitch alternatives and neighboring notes through internal audible gaps, then merges remaining interior REST events into the preceding pitch. Brief pitch excursions bracketed by the same sustained note are merged only up to the smaller of 80 ms and half a sixteenth at the selected BPM; different-pitch transition ornaments are removed only up to 80 ms. Duration-only sub-sixteenth filtering is disabled for file transcription.

At 44.1 kHz, six-frame confirmation spans about 58 ms across the five intervals between frame centers. The quiet-gap recovery is a bounded heuristic: a genuine same-pitch re-articulation or a very short rest under 100 ms can be bridged when its candidates agree with both anchors. Frame centers and overlap still limit pitch-change boundary precision, and notation cannot express durations shorter than one sixteenth-note unit. Atari and ornaments are player-selected articulations; the conservative 80 ms transition cutoff still risks removing an extremely short genuine note. Continuous-gap filling also risks extending notes through genuine interior rests, so it is opt-in.

## Multi-recording diagnostics

- The current desktop suite reports diagnostic metrics for eight non-Azuma recordings through the pYIN file-transcription path. Earlier ten-recording YIN metrics are retained as historical data in the [audio transcription diagnostics](../explanations/audio-transcription-diagnostics.md); they are not current acceptance results or human-reviewed ground truth. Current quality checks use human-validated GOT passages and deterministic MIDI-to-tone roundtrips. Audio/score alignment and recording limitations remain unreviewed.
- The seeded ten-MIDI tone roundtrip records a baseline of event F1 77.8%, pitch-count absolute delta 96, relative-cents match 87.3%, mean duration error 40.9%, and mean onset error 352 ms. Separate regression allowances apply to all five metrics; the [held-out evaluation protocol](../explanations/audio-transcription-diagnostics/held-out-regression-protocol.md) describes how each is measured.
- The shared test matrix also includes score-backed GOT passages, an optional REIROH scale (explicitly skipped when its ignored WAV is absent), synthetic short/rest/artifact cases, and the event evaluator's insertion/deletion/substitution tests. Lament remains explicitly ignored due to rain/thunder; tracked MIDI/GOT fixtures fail with a clear missing-file message.
- The three imported GOT `Audio Transcription` resources were regenerated with pYIN continuous-melody mode, bounded stable quiet-gap recovery, and the 80 BPM player default; the human-validated bundled score targets remain separate and unchanged. Lament transcription confidence is 76.55%, below the CLI's 80% gate, and its score comparison remains skipped because rain/thunder obscures the recording.
- The CLI reports a recording-tuning estimate only when at least three stable non-meri pitch classes (each within ±40 cents) agree within 15 cents. Synthetic shifts of ±35 cents across available lengths pass; using the estimate during length selection increased Shadows from 26 to 44 events (the gate is 24–40), so it remains diagnostic and is not applied. Note/meri pitch deviations are not altered by this estimate.

- The local, gitignored REIROH basic-scale crop now checks the exact labeled event sequence RE_M, RO, TSU, RE, CHI, RI, selected length 1.8, and per-note onset/duration against provisional reference timings with a 250 ms tolerance. The note sequence includes the extra leading RE_M pickup. Timing targets were captured from the current transcription and are not independent audio annotations; the regression is skipped when the local WAV fixture is absent.

## Roadmap

### GOT spectrogram annotation editor

- The main-menu GOT annotation editor provides a 12-second-row spectrogram and pYIN-generated note timeline, landscape Android layout, source play/pause and scrub controls, optional synchronized tone playback, boundary split/merge, and note/register editing. Edits are session-local and do not change validated or imported notation fixtures.

### 1. Establish event-level accuracy baselines

- Keep synthetic checks for clean/noisy YIN detection, low-register and rapid-transition transcription, and event timing. The clean round-trip and repeated-pitch-with-rest fixtures check event onsets and offsets within one analysis frame and report missed, extra, and substitution counts. Adjacent same-pitch re-articulation without silence remains undetectable because the current transcriber merges equal-pitch frames.
- The Kojo desktop diagnostic now reports event-level pitch edits and timing errors with a 500 ms tolerance after linear normalization of MIDI and transcription spans. This is explicitly provisional: it provides a comparable summary, not validated audio/MIDI synchronization or human-reviewed event ground truth.
- Tempo estimation is reported separately from pitch detection. The Kojo diagnostic compares the audio estimate to the MIDI tempo only as a proxy; this does not validate the 0.2 confidence cutoff, which still needs recordings with known or reviewed pulse annotations.
- The test-only `PyinEventUncertaintyDiagnosticTest` reports pYIN selected/runner-up candidates, emission margins, voiced-frame share, and RMS by emitted event. Scale target mass is omitted because no independent frequency annotations are available; GOT relative score-target evidence is reported only for provisional aligned events.
- The harmonic-candidate diagnostic found three harmonic-like GOT event pitches relative to provisional aligned score targets; only one had appreciable pYIN target-candidate mass. Alignment is not independent ground truth, so no candidate-ranking change is justified yet.
- A previous adaptive pYIN recovery experiment used 60% of the nonzero-frame 10th-percentile RMS, with a 0.001 floor; below-floor selected pitches were suppressed before length selection and gap recovery. Its then-current relative-cents F1 was Lament 68.18%, Shadows 65.57%, and Sun 81.55%; the 70% Lament/Shadows gates failed, so threshold adaptation alone was not accepted as an accuracy fix.
- The current 0.001-floor path now also bridges only short, stable low-RMS candidate gaps. Against the immediately preceding 0.001-floor run, Shadows remained 24/32 notes and 60.71% relative-cents F1, while Sun changed from 49/52 and 81.19% to 48/52 and 82.00%; both stay within existing count/F1 gates. Duration diagnostics remained within their current rest-count tolerance. Lament's full-recording event diagnostic stayed at 74 events before and after this bridge; because rain/thunder prevents a trustworthy false-event oracle there, this is a non-increase check rather than proof of event correctness. A fixed 0.005 floor with the bridge was rejected: Shadows fell to 59.65% F1 and Sun emitted four rests against one in the score.

- The raw-audio pYIN candidate-mass alignment now selects GOT passage offsets without using generated event timestamps and estimates a separate global pitch shift per tune. It yields only 2/23, 8/32, and 13/52 relative-pitch event matches for Lament, Shadows, and Sun; conditional matched long-note end errors remain 9.23, 12.32, and 3.39 sixteenths. This is enough to reject a global boundary correction, not enough to claim accurate onset/release timing. The 4-/5-frame and frame-center experiments remain rejected; no production boundary change is justified.
- Local pYIN transition-likelihood alignment orients 8/19 Lament, 17/30 Shadows, and 45/51 Sun score transitions, but matches only 2, 6, and 10 generated events. Conditional onset errors are 2.57/2.77/2.02 sixteenths; matched long-end errors are unavailable for Lament, 15.68 for Shadows (one note), and 4.68 for Sun (three notes). This did not beat direct candidate-mass alignment; no boundary correction is supported.


### 2. Decouple note boundaries from the beat grid — partially implemented

- Pitch transitions are confirmed from six consecutive frame labels and timestamped at the first confirming frame, rather than voted into BPM-sized blocks. Synthetic event timing is checked within one analysis frame; the Kojo pitch-sequence score remains at least 0.8 for the tested 1.8 length.
- Transcribed notes retain measured milliseconds in an optional serialized field and playback uses those durations, scaled by detected source tempo and the user's tempo control. The sixteenth-note value remains the notation approximation, so notation still cannot show sub-sixteenth timing.
- The transient filter now uses measured durations and synthetic checks show the same pitch sequence at 40, 80, and 120 BPM. The cutoff is the smaller of 80 ms and half a sixteenth at the selected BPM; short-event filter results are in the [controlled validation report](../explanations/audio-transcription-diagnostics/short-event-filter-validation.md).
- Six-frame confirmation suppresses unstable transitions while allowing the added 50 ms synthetic note fixture with clear articulation gaps. Validate the current threshold against more real recordings before reducing it further; do not treat less smoothing as automatically more accurate.

### 3. Improve short-note and re-articulation detection — partially implemented

- Each 512-sample hop checks a short RMS envelope for two quiet hops followed by an amplitude rebound; the 2048-sample YIN frame still confirms the pitch. A rendered test verifies that two same-pitch notes separated by a 30 ms dip are split with accurate measured durations.
- This onset cue only detects re-articulation when the amplitude dip is clear. The 50 ms pitch-transition fixture does not establish real-instrument short-note reliability; onset-less legato repeats still require real-recording evaluation.
- A narrow heuristic merges brief pitch excursions up to the smaller of 80 ms and half a sixteenth between sustained repetitions of the same pitch and register. Controlled fixtures remove a 30 ms excursion while retaining a 125 ms score note; a genuine short passing note can still match the transient pattern, so it remains a heuristic rather than an instrument-independent rule. See the [short-event filter validation](../explanations/audio-transcription-diagnostics/short-event-filter-validation.md).
- Offline transcription merges notes of at most an eighth note into a following longer note when their pitch difference is only meri/dai-meri, keeping the longer note's pitch. A similarly short register excursion is removed only when both surrounding notes share the other register; its duration is absorbed into the longer surrounding tone. These thresholds are heuristic and still need review against real-instrument examples.
- A desktop synthetic diagnostic sweeps minimum, middle, and maximum 1.8 frequencies at 22.05/44.1 kHz with 0%/5% deterministic noise. In this fixture, the low and middle pitches become consistently detectable at 40 ms and 60 ms respectively; the 1760 Hz maximum fails at 44.1 kHz with 5% noise even at 300 ms. These limited fixtures are not a general reliability guarantee. Retain enough waveform cycles for low notes rather than shortening every analysis window uniformly.

### 4. Keep tempo and playback timing coherent — partially implemented

- Audio-derived songs now retain the detected source BPM and measured note durations. Playback uses those durations, scaled relative to the user's selected BPM, instead of re-quantizing measured event durations onto the BPM grid.
- A deterministic beat-labeled 180 BPM fixture with every fourth burst accented exposed the strongest lag at 45 BPM (fourfold slow, confidence 0.772). TempoDetector now selects the faster 4x lag when its score is at least 75% of the strongest, yielding 182 BPM (+2). AudioFileTranscriber applies 120 BPM (−60 from 180) because its supported maximum is 120; the test reports raw and applied tempo separately. Synthetic 60/80/120 BPM cases also pass.
- Checked-in live recordings have no independent beat annotations. GOT diagnostics report raw 80 BPM, but cannot prove the performances' actual tempo; the Kojo MIDI/audio comparison and recording tempo metrics remain diagnostic until score events are human-aligned with audio.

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
