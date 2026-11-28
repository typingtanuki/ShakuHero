# Audio transcription pitch-detection roadmap

This document tracks remaining work to improve pitch and note detection for imported WAV/MP3 recordings and records the current pipeline. For the app's real-time YIN tuner and expected-note matcher, see the [tone detection roadmap](../tasks/tone-detection-roadmap.md).

## Current transcription path

1. `AudioFileTranscriber` scans and buffers the complete file in one pass while feeding samples to `TempoDetector`. The detector analyzes a 10 ms RMS-onset envelope and autocorrelation over 40–240 BPM. Estimates with confidence below 0.2 use 80 BPM. An explicit CLI `--bpm` skips tempo estimation.
2. Offline `PyinPitchDetector` analyzes the complete sample array with frames and hops equivalent to 4096/512 samples at 44.1 kHz, scaled to the source sample rate. Window and hop durations therefore remain approximately constant across recording sample rates. It keeps multiple probabilistic pitch candidates per frame, applies a Viterbi path decode, and includes a final partial analysis frame. Quiet frames and weak minima can still carry a pitch hypothesis; real-time tuning continues to use `YinPitchDetector`.
3. The decoded candidate track is scored against each shakuhachi length's full pitch/register table, including meri pitches. Stable non-meri recording-tuning estimates are retained for diagnostics but are not applied to length scores or note classification. Lengths rank by supported-frame count and then mean absolute cents error. Automatic selection retains alternatives within a one-percent voiced-frame margin (minimum one frame) and 15 cents of the best score; if ambiguous, the requested length is only a display fallback when it is among those candidates, and the aggregate tuning estimate is withheld. The Tools > Import UI defaults to honoring the selected length and offers automatic detection; GOT annotation infers automatically until the user selects a fixed length. The CLI defaults to automatic detection, with `--length` fixing a known length and `--auto-length` overriding it. The engine groups labels after six consecutive frames agree and retains measured note durations.
4. `AudioFileTranscriber` restores a below-threshold internal gap only when it spans at most 100 ms, both bounding frames have supported pitches above the recovery threshold, and the pitch candidates throughout the gap agree with those anchors within 80 cents. Longer gaps, unsupported candidates, and pitch changes remain unvoiced. Default transcription preserves detected interior rests, pitch excursions, meri shifts, register changes, and short ornaments. `TranscriptionCleanupMode.AGGRESSIVE` explicitly opts into the short-event filters. Audio-derived notes retain mean detector support; the annotation workspace ranks source-timed review spans using detector support and selected-F0 contour evidence. These are heuristic review signals, not calibrated accuracy probabilities. The opt-in CLI `--continuous-melody` path additionally recovers supported pitch alternatives and neighboring notes through internal audible gaps, then merges remaining interior REST events into the preceding pitch.

Six-frame pYIN confirmation spans five hop intervals (about 58 ms); sample-rate-scaled windows and hops keep that duration approximately constant across recording rates. Grouped pYIN candidates use their actual analysis-window center timestamps, and final partial grouping frames are consumed. The quiet-gap recovery is a bounded heuristic: a genuine same-pitch re-articulation or a very short rest under 100 ms can be bridged when its candidates agree with both anchors. Frame centers and overlap still limit pitch-change boundary precision, and notation cannot express durations shorter than one sixteenth-note unit. Atari and ornaments are player-selected articulations; the aggressive 80 ms transition cutoff can still remove an extremely short genuine note when explicitly enabled. Continuous-gap filling also risks extending notes through genuine interior rests, so it remains opt-in.

## Audio candidate metrics and exit status

For audio input, the CLI reports the mean probability score of the best supported pYIN candidate across all frames above the recovery RMS threshold; a frame without a supported candidate contributes zero. It also reports the fraction of those frames with a supported pitch candidate and whether shakuhachi-length inference is ambiguous. These are detector-support diagnostics, not calibrated probabilities of note correctness. The 80% exit gate was removed because no independent held-out annotation set is available to calibrate it; audio with no detected notes still exits unsuccessfully.

## Continuous pitch contour and annotation review

`AudioTranscription` retains the pYIN-selected F0 at every analysis-window center before supported-note promotion and vibrato smoothing. The annotation editor overlays this raw, non-semitone-quantized contour on the source spectrogram while keeping automatic and human note labels in separate lanes; line opacity shows pYIN periodicity support, not correctness confidence. This makes bends, vibrato, attacks, and low-energy gaps inspectable without asserting gesture labels. Existing GOT scores do not annotate sub-note gestures, so they cannot validate automatic gesture segmentation.

For events with selected F0 frames, the transcription result retains median acoustic F0 and pitch-table identities within five cents of the closest table match. The annotation timeline marks multi-identity events with `?` and exposes candidates for manual review. The sequence mapper uses the shared MIDI pitch-fit, fingering/meri, register, and transition costs only to choose a representative among close matches; it does not infer fingerings or school-specific notation.

### Actionable source-time review queue

The annotation workspace prioritizes events with low detector support, ambiguous pitch-table identities, pitched evidence inside a REST, weak support near event boundaries, octave jumps in the selected acoustic F0 track, or a voicing gap that may hide a rest or same-pitch re-attack. Each item includes source millisecond bounds, the evidence that triggered it, and actions to play, open, edit, confirm, or defer the event. The “Show every event” view keeps unflagged spans navigable; no flag is not evidence of correctness.

Selected acoustic F0 and pitch-table identities are presented separately. Pitch-table alternatives are nearby notation matches, not alternate acoustic hypotheses or fingering recommendations. pYIN periodicity and mean detector support are support evidence, never a percentage chance that the note is correct. An F0 gap and return can suggest a missed re-attack or brief rest but cannot distinguish those by itself.

Event decisions are retained in local imported-audio drafts; edits to event content mark that span corrected. The review queue was evaluated as a non-blind pilot on generated-visible user annotations; the results below are a development comparison, not independent or held-out accuracy.

### Non-blind review-queue pilot

The desktop benchmark compares the top four event spans per manifest-backed excerpt in Reviews 11–15. A known-error target is a generated event paired within 200 ms of reference onset but with the wrong note/register or a release error over 200 ms, plus unmatched generated events; unmatched reference events are assigned to an overlapping generated event where possible. Targets are deduplicated by generated event span. No target was unrepresented. This measures candidate-span selection, not actual listening time or human review speed.

| Selection policy | Known-error spans selected | Candidate spans selected | Recall |
|---|---:|---:|---:|
| Reason-based review queue, top four | 7/12 | 19 | 58.3% |
| Existing low-support warnings (`<0.5`, source order, capped at four per clip) | 6/12 | 18 | 50.0% |
| Support-only top four (lowest support first, then source time) | 4/12 | 20 | 33.3% |

The five known targets missed by the reason-based queue:

- Review 11, generated event 2 (0.812–3.703 s): release is 212 ms early.
- Review 11, generated event 7 (11.133–14.000 s): unmatched `TSU_DM`; the user reference ends with `RO` then `RO_M`.
- Review 13, generated event 8 (8.997–9.148 s): release is 2,322 ms early.
- Review 13, generated event 14 (13.305–13.386 s): predicted `REST` where the reference has `RO`; release is 614 ms early.
- Review 13, generated event 15 (13.386–14.000 s): unmatched generated `RO_M`.

All 12 targets map to an event reachable through “Show every event”; this is navigation coverage, not an observed exhaustive human audit. Reviews 01–02 lack manifest source/hash rows and are excluded from this fixed-span score. Review 03 has an unresolved user-note versus acoustically favored F0 identity and is excluded. Suggestions were visible during every included annotation, and no active review-time data exists; do not interpret these figures as independent recall or a speedup.

## Multi-recording diagnostics

- The current desktop suite reports diagnostic metrics for eight non-Azuma recordings through the pYIN file-transcription path. Earlier ten-recording YIN metrics are retained as historical data in the [audio transcription diagnostics](../explanations/audio-transcription-diagnostics.md); they are not current acceptance results or human-reviewed ground truth. Current quality checks use human-validated GOT passages and deterministic MIDI-to-tone roundtrips. Audio/score alignment is explored by the GOT passage and sixteenth-grid diagnostics; results remain sensitive to performance timing and recording conditions.
- The seeded ten-MIDI tone roundtrip records a baseline of event F1 77.8%, pitch-count absolute delta 96, relative-cents match 87.3%, mean duration error 40.9%, and mean onset error 352 ms. Separate regression allowances apply to all five metrics; the [held-out evaluation protocol](../explanations/audio-transcription-diagnostics/held-out-regression-protocol.md) describes how each is measured.
- The score-backed GOT passage tests are active for Lament, Shadows, and Sun. They compare one score-length passage in longer recordings with repeats/outros against the unchanged human-validated notation; Lament remains noise-contaminated by rain and thunder, so its score result is diagnostic rather than clean-source ground truth.
- The passage diagnostic renders at the pYIN-selected shakuhachi length, not a fixed 1.8 length. At the player default of 80 BPM, the current run selected 1.8 for Lament, 2.4 for Shadows, and 1.6 for Sun. The raw tempo confidence was 0.193 for Lament and 0.170 for Sun, below the 0.2 cutoff, so both used the 80 BPM default; Shadows estimated 80 BPM at 0.210 confidence.
- Current exact-pitch run alignment matched 17/20 Lament pitch-runs, 11/30 Shadows, and 41/50 Sun. The selected actual passages contained 30, 43, and 63 pitch-runs respectively; these counts collapse adjacent identical pitches, so they do not measure repeated same-pitch attacks or atari. Lament and Sun failed only the 1,000 ms source-pitched/rendered-unpitched gap gate (1,335 ms and 3,715 ms); Shadows passed its score-test gates with 11/30 matches and a 195 ms gap. This gap is not proof of a notation REST: the metric compares source pitch presence against whether the generated audio window is detected as pitched.
- Sixteenth-grid diagnostics found no note/rest state errors for Lament but 56.1% pitch-cell errors; Shadows had 23.0% state errors and 46.9% pitch errors, with all 18 sampled meri cells wrong; Sun had 6.4% state errors and 49.8% pitch errors, with all 48 sampled cells on the three annotated long-vibrato notes mismatched. In Sun, annotated note 2 is relatively stable (55.9-cent range) but about 204 cents below its expected target after global alignment; note 5 spans 1,988 cents and its selected pYIN pitch is 500 cents below target in 230/258 frames; note 8 spans 1,434 cents over 40 voiced frames but is near target in 33/40 YIN frames. These are correlations, not independent pitch ground truth.
- The event-level passage trace shows repeated high-register `DAI_KAN` extras in Lament and Sun, while Shadows contains a rapid sequence of mostly 188 ms alternating `RI_DM/OTSU` and `CHI/OTSU` events. The high-register events are compatible with a harmonic-selection problem, but current score alignment and Lament’s weather noise do not prove that cause. The first Sun run’s 3.7% pitch-match result was a test-rendering error: it rendered the selected 1.6-shaku transcription as 1.8; rendering at the selected length raised the comparison to 88.6% without changing the 3,715 ms gap.
- The CLI reports recording-tuning estimates only when at least three stable non-meri pitch classes (each within ±40 cents) agree within 15 cents. Existing frame-level synthetic tests estimate ±35-cent shifts within 2 cents across supported lengths; end-to-end pure-tone samples at 1.8 shaku estimate ±35 cents within 8 cents. Using per-length estimates in fit scoring increased Shadows from 26 to 44 events (outside the 24–40 gate). The Reviews 11–15 comparison below found no note-identity gain from tuning-aware length scores, so estimates remain diagnostic; note/meri identities are not shifted.
- Exploratory automatic-length comparison on the user-edited, generated-visible Reviews 11–15. Every automatic fit was ambiguous. Note-identity counts are against the 1.8-shaku reference labels; they do not establish the performers' physical flute lengths.

  | Review | No-tuning selected length | Tuning-aware selected length | Auto identity, either mode | Forced 1.8 identity |
  |---|---:|---:|---:|---:|
  | 11 | 2.3 | 2.4 | 0/7 | 5/5 |
  | 12 | 1.8 | 1.8 | 11/11 | 11/11 |
  | 13 | 2.1 | 1.9 | 2/12 | 11/13 |
  | 14 | 2.6 | 2.6 | 2/7 | 7/7 |
  | 15 | 2.8 | 2.8 | 3/15 | 15/15 |

  Tuning-aware scoring changed selected alternatives for Reviews 11 and 13 but did not change note-identity matches on any clip. The visible labels and selected 1.8 length are not independent physical-length or performer ground truth; retain automatic candidates as uncertain and do not use this pilot to claim length accuracy.

- Review 14 uses the user-labeled 6.4-second REIROH crop: 2.275 seconds of voice/music as leading REST, then RO, TSU, RE, CHI, RI, and a 43 ms trailing REST. The source timing targets are checked within 250 ms; tests that read the gitignored source WAV skip when it is absent, while the bundled annotation clip is covered separately.

## Roadmap

### 1. Establish event-level accuracy baselines

- Keep synthetic checks for clean/noisy YIN detection, low-register and rapid-transition transcription, and event timing. The clean round-trip and repeated-pitch-with-rest fixtures check event onsets and offsets within one analysis frame and report missed, extra, and substitution counts. Adjacent same-pitch re-articulation without silence remains undetectable because the current transcriber merges equal-pitch frames.
- The full-song Kojo MIDI event-timing comparison linearly scales the 37.8 s score span to the 57.3 s recording; only 8/35 pitch-matched events meet both 500 ms onset/offset tolerance. Without synchronized human timing, this remains diagnostic, not a gate. Review 15 checks the human-labeled excerpt's note path and distinguishable event boundaries within 200 ms. Its adjacent same-pitch RE labels merge to avoid unsupported ghost attacks; this conservatism can miss a real re-attack.
- The manifest-backed fixed-span benchmark for user-edited Reviews 11–15 reports 200 ms onset and onset-plus-release detection, residual, voicing/rest, and note-identity metrics; its visible-suggestion provenance and limits are documented in the [transcription review](../investigations/audio-transcription-review.md#fixed-span-benchmark).
- Tempo estimation is reported separately from pitch detection. The Kojo diagnostic compares the audio estimate to the MIDI tempo only as a proxy; this does not validate the 0.2 confidence cutoff, which still needs recordings with known or reviewed pulse annotations.
- The test-only `PyinEventUncertaintyDiagnosticTest` reports pYIN selected/runner-up candidates, emission margins, voiced-frame share, and RMS by emitted event. Scale target mass is omitted because no independent frequency annotations are available; GOT relative score-target evidence is reported only for provisional aligned events.
- Candidate restoration tracks weighted pYIN threshold acceptance separately from the absolute-minimum pitch prior. A candidate needs at least 50% threshold support or four consecutive above-noise frames within 35 cents; isolated prior-only candidates and broadband/breath-like noise remain unpitched. Review 14 no longer treats the voice/music lead-in as a shakuhachi RE_M pickup; breath-only recordings still need independent evaluation.
- Human-reviewed clips 01–03 enforce the acoustically supported note path, register, and full clip coverage. Repeated adjacent same-pitch events collapse for comparison because the audio has no consistent attack cue; short internal gaps without a supported pitch (≤650 ms) are omitted from note-path comparison but remain in coverage and timing diagnostics. Review 03 uses CHI_M, favored by measured audio F0 over the human RE label.
- The harmonic-candidate diagnostic found three harmonic-like GOT event pitches relative to provisional aligned score targets; only one had appreciable pYIN target-candidate mass. Alignment is not independent ground truth, so no candidate-ranking change is justified yet.
- A previous adaptive pYIN recovery experiment used 60% of the nonzero-frame 10th-percentile RMS, with a 0.001 floor; below-floor selected pitches were suppressed before length selection and gap recovery. Its then-current relative-cents F1 was Lament 68.18%, Shadows 65.57%, and Sun 81.55%; the 70% Lament/Shadows gates failed, so threshold adaptation alone was not accepted as an accuracy fix.
- The current 0.001-floor path now also bridges only short, stable low-RMS candidate gaps. Against the immediately preceding 0.001-floor run, Shadows remained 24/32 notes and 60.71% relative-cents F1, while Sun changed from 49/52 and 81.19% to 48/52 and 82.00%; both stay within existing count/F1 gates. Duration diagnostics remained within their current rest-count tolerance. Lament's full-recording event diagnostic stayed at 74 events before and after this bridge; because rain/thunder prevents a trustworthy false-event oracle there, this is a non-increase check rather than proof of event correctness. A fixed 0.005 floor with the bridge was rejected: Shadows fell to 59.65% F1 and Sun emitted four rests against one in the score.

- The raw-audio pYIN candidate-mass alignment now selects GOT passage offsets without using generated event timestamps and estimates a separate global pitch shift per tune. It yields only 2/23, 8/32, and 13/52 relative-pitch event matches for Lament, Shadows, and Sun; conditional matched long-note end errors remain 9.23, 12.32, and 3.39 sixteenths. This is enough to reject a global boundary correction, not enough to claim accurate onset/release timing. The 4-/5-frame and frame-center experiments remain rejected; no production boundary change is justified.
- Local pYIN transition-likelihood alignment orients 8/19 Lament, 17/30 Shadows, and 45/51 Sun score transitions, but matches only 2, 6, and 10 generated events. Conditional onset errors are 2.57/2.77/2.02 sixteenths; matched long-end errors are unavailable for Lament, 15.68 for Shadows (one note), and 4.68 for Sun (three notes). This did not beat direct candidate-mass alignment; no boundary correction is supported.


### 2. Decouple note boundaries from the beat grid — partially implemented

- Pitch transitions are confirmed from six consecutive frame labels and timestamped at the first confirming frame, rather than voted into BPM-sized blocks. Synthetic event timing is checked within one analysis frame; the Kojo pitch-sequence score remains at least 0.8 for the tested 1.8 length.
- Transcribed notes retain measured milliseconds in an optional serialized field and playback uses those durations, scaled by detected source tempo and the user's tempo control. The sixteenth-note value remains the notation approximation, so notation still cannot show sub-sixteenth timing.
- The transient filter uses measured durations and synthetic checks show the same pitch sequence at 40, 80, and 120 BPM. Its 80 ms / half-sixteenth cutoff is available only through explicit aggressive cleanup; default transcription retains the detected events. Short-event filter results are in the [controlled validation report](../explanations/audio-transcription-diagnostics/short-event-filter-validation.md).
- Six-frame confirmation suppresses unstable transitions while allowing the added 50 ms synthetic note fixture with clear articulation gaps. Validate the current threshold against more real recordings before reducing it further; do not treat less smoothing as automatically more accurate.

### 3. Improve short-note and re-articulation detection — partially implemented

- Each sample-rate-scaled hop checks a short RMS envelope for two quiet hops followed by an amplitude rebound; the grouping frame scales from 2048 samples at the 48 kHz reference rate and still confirms pitch. A rendered test verifies that two same-pitch notes separated by a 30 ms dip are split with accurate measured durations.
- This onset cue only detects re-articulation when the amplitude dip is clear. The 50 ms pitch-transition fixture does not establish real-instrument short-note reliability; onset-less legato repeats still require real-recording evaluation.
- The optional aggressive-cleanup heuristic merges brief pitch excursions up to the smaller of 80 ms and half a sixteenth between sustained repetitions of the same pitch and register. Controlled fixtures remove a 30 ms excursion while retaining a 125 ms score note; a genuine short passing note can still match the transient pattern, so the filter remains a heuristic rather than an instrument-independent rule. See the [short-event filter validation](../explanations/audio-transcription-diagnostics/short-event-filter-validation.md).
- Aggressive offline cleanup may merge notes of at most an eighth note into a following longer note when their pitch difference is only meri/dai-meri, and remove a short register excursion only when both surrounding notes share the other register. Default transcription preserves these detected events.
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
