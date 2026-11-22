# GOT audio-to-score alignment candidates

## Scope

This report records provisional passage offsets for the three GOT recordings with human-validated score targets. The score files were not modified. The WAVs are 129.87 s (Lament), 177.91 s (Shadows), and 154.93 s (Sun), while the matched notation passages contain 164, 187, and 236 sixteenth-note cells respectively. The recordings therefore cannot be compared end-to-end against the shorter score excerpts.

## Candidate alignment results

The diagnostic `gotTranscriptionSixteenthGridFeatureDiagnostic` searched the generated transcription timeline in 0.25-sixteenth increments and selected the offset with the highest score-cell state/pitch agreement. These offsets are relative to the generated event timeline, not absolute timestamps into the source WAV.

| Recording | Candidate offset (sixteenths) | Score cells | Sounding/rest state errors | Pitch errors among paired cells | Global pitch shift |
|---|---:|---:|---:|---:|---:|
| Lament | 77.75 | 164 | 0/164 | 92/164 (56.1%) | 0 cents |
| Shadows | 398.00 | 187 | 53/187 (28.3%) | 60/133 (45.1%) | -200 cents |
| Sun | 351.75 | 236 | 16/236 (6.8%) | 103/220 (46.8%) | +200 cents |

The diagnostic also reports nearest-boundary errors. These remain confounded by note and pitch misalignment, so they are not reliable ground-truth onset/offset measurements:

| Recording | Mean start error (sixteenths) | Mean long-note-end error (sixteenths) | Median signed start/end error (sixteenths) |
|---|---:|---:|---:|
| Lament | 4.74 | 3.56 | -0.08 / -0.08 |
| Shadows | 2.67 | 3.77 | +0.28 / +0.46 |
| Sun | 1.74 | 1.23 | +0.11 / +0.14 |

## Interpretation and limits

- The selected offsets identify candidate matched regions in the current transcription output; they do not prove which source-audio repetition is the intended score passage.
- The offset search uses the transcription being evaluated, so using its result as independent ground truth would be circular. The user approved retaining these offsets as provisional candidates only.
- The high error counts mean these candidates do not establish accurate event-level annotations. Absolute source-audio timestamps and event correspondences remain unverified.
- Do not use these offsets to claim transcription accuracy or to modify the human-validated notation. Use them only to scope subsequent diagnostic experiments, and replace them if an independent alignment becomes available.

## Event-level metric experiment

The test-only `TranscriptionEventEvaluator` selected a transcription passage within ±10% of the score event count (minimum tolerance two events), then aligned events with dynamic programming. It ranks windows by matched event count, count difference, alignment cost, then earliest offset. A match requires the same sounding/rest state and, for notes, first-note-normalized pitch within 100 cents. The reported insertions, deletions, and substitutions describe this single alignment. Relative-cents error is computed for all aligned note pairs, including substitutions; duration error is mean absolute per-pair duration error divided by score-event duration. Passage-duration error compares total durations. Onset error removes the initial aligned offset and reports mean absolute residual.

| Recording | Score/transcribed events | Pitch-note count delta | Insertions / deletions / substitutions | Event F1 | Relative cents matched / compared (MAE) | Mean event duration error | Passage duration error | Relative onset MAE |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Lament | 23 / 23 | 0 | 2 / 2 / 6 | 65.2% | 15 / 21 (190.3c) | 222.6% | 36.0% | 7,564 ms |
| Shadows | 33 / 33 | +1 | 8 / 8 / 5 | 60.6% | 20 / 24 (187.5c) | 61.0% | 15.4% | 7,671 ms |
| Sun | 53 / 58 | +6 | 12 / 7 / 2 | 79.3% | 44 / 46 (41.6c) | 150.7% | 42.0% | 12,325 ms |

These are diagnostic metrics, not a quality pass. The offsets are event indices in the transcription, not source-audio timestamps; candidate selection and pitch-based matching can bias the alignment. Long onset residuals and duration errors show that event counts and pitch matches alone do not demonstrate timing accuracy. Relative-pitch F1 is not interchangeable with the earlier sixteenth-grid score-cell percentages.

The metric experiment used the existing transcriber at a fixed 1.8 length and the player's default BPM; it did not change transcription behavior or any human-validated score. The experiment test was temporary and removed after recording its output. The evaluator's synthetic tests remain under `TranscriptionEventEvaluatorTest`.

The event-level GOT report includes insertions, deletions, substitutions, note-count delta, first-note-relative cents, event-duration error, total passage-duration error, and relative onset error using one alignment.

## pYIN event-level uncertainty experiment

`PyinEventUncertaintyDiagnosticTest` associates pYIN frame results with emitted events and reports selected/runner-up candidates, emission probabilities and margins, relative score-target candidate mass for aligned note/event pairs with a score pitch target (including pitch substitutions), voiced-frame percentage, and RMS. This distinguishes candidate certainty from event correctness; `meanPitchConfidence` alone is not note accuracy. Event/frame overlap is based on the transcriber's measured durations, not independently labeled onset boundaries.

The REIROH 1.8 scale emits the six expected note/register labels, but this diagnostic has no independent per-note frequency annotations for that recording. It therefore reports no target-mass value for the scale and uses only the raw pYIN evidence: the first two events were decoded unvoiced in all overlapping frames despite nonzero RMS, TSU was selected voiced in 20% of its frames, and RE/CHI/RI were selected voiced in 90–100% of frames. These are candidate/path observations, not proof of pitch correctness.

For GOT, target-candidate mass is reported only for aligned events paired with a score note that has a pitch target, including pitch substitutions, and compares pYIN candidates to score intervals anchored at the transcription passage's first pitch. The search and alignment are provisional and partly pitch-driven, so these values are triage evidence rather than independent accuracy labels; unmatched events and aligned score rests show no target value. Audio and score timing are still not independently aligned.

The executed GOT run emitted 87/222/149 events for Lament/Shadows/Sun. The provisional alignments selected event ranges 1..24, 0..33, and 0..54. Relative score-target evidence was available for 21/22/46 aligned events; candidate mass was below 0.5 for 16/21, 15/22, and 35/46 respectively. No event had a selected-vs-runner-up margin below 0.05. The flagged score-target mismatches were not low emission-margin cases in this diagnostic, but pitch-driven passage selection and unverified score timing prevent attributing them conclusively to pYIN versus segmentation.

## Harmonic-candidate diagnostic

The test-only harmonic check compares the modal pYIN frequency in each emitted event (50-cent bins) with the provisional score pitch, after anchoring score-relative cents at the first aligned sounding score/event pair. It labels ratios within 100 cents of 2x–6x or 1/2x–1/6x as harmonic-like. This detects possible octave/partial confusion, not acoustic spectral harmonics: the pYIN candidate output does not provide a measured spectrum here.

The current run found one overtone-like event in Lament (event 6, 591.5 Hz at 2x; score-target candidate mass 0.002), one subharmonic-like event in Shadows (event 32, 383.6 Hz at 1/2x; target mass 0), and one in Sun (event 35, 497.4 Hz at 1/2x; target candidate mass 0.264, selected for 27% of overlapping frames). Only the Sun event had appreciable score-target candidate support. Since the GOT passage selection and alignment remain provisional and partly pitch-driven, these are candidate-level leads, not confirmed false notes. REIROH has no independent frequency labels, so the harmonic relation is unscored for that recording.

No candidate-promotion or pYIN-scoring change was made: one partly target-supported case on provisional alignments is insufficient held-out evidence, and choosing weaker candidates risks octave/subharmonic regressions. Next useful evidence: independently annotated pitch and onset targets for a sustained note with measured harmonics, plus aligned target notes from recordings not used to tune the rule.
## Raw-audio pYIN alignment experiment

To avoid deriving passage offsets from the transcription under evaluation, the desktop diagnostic now searches the complete source WAV against the human score's sixteenth-note pitch/rest cells at the default 80 BPM. For each candidate offset it sums pYIN posterior mass near score pitch targets (or unvoiced mass for rests), while a median global cents shift accommodates flute length and tuning. This aligns directly to pYIN frame centers and is independent of emitted transcription boundaries, but remains pitch-driven and is not a human-verified alignment.

| Recording | Raw-audio offset (sixteenths) | Global pitch shift | Mean target-candidate mass |
|---|---:|---:|---:|
| Lament | 77.52 | -6 cents | 0.263 |
| Shadows | 410.96 | -218 cents | 0.369 |
| Sun | 358.70 | +202 cents | 0.474 |

The offsets are within 0.25, 12.96, and 6.95 sixteenths of the prior transcription-timeline candidates for Lament, Shadows, and Sun. The pitch shifts differ by tune, consistent with not assuming a shared flute length or tuning. Candidate mass is alignment support, not an accuracy percentage; the score and audio can still disagree because of performance, meri, harmonics, and score simplification.

Using these offsets, the diagnostic makes a monotonic, one-to-one match of generated pitch events to score events when relative pitch is within 100 cents and onset is within four sixteenths. Only 2/23 Lament, 8/32 Shadows, and 13/52 Sun score pitch events matched. Their conditional mean absolute onset errors were 1.84, 1.71, and 1.50 sixteenths. Matched long-note end errors were 9.23 over 2 notes, 12.32 over 5 notes, and 3.39 over 5 notes respectively. Onset errors are conditioned on a generous four-sixteenth match window and therefore are not an unbiased accuracy estimate. Long-end residuals are conditioned on pitch/onset matches but compare a separate boundary.

This alignment removes the circular dependency on generated event timing for choosing a passage, but it does not make enough event correspondences to justify a global boundary correction. Prior 4-/5-frame confirmation trials increased event counts, and the 4096-frame/global-shift trials did not improve timing. No production timing change is supported; event identity and segmentation remain the dominant confounders. Human-validated score files remain unchanged.

## Local pYIN transition-likelihood experiment

After passage selection, a second diagnostic scans each distinct adjacent score pitch/rest transition within ±4 sixteenths of its 80 BPM grid time. It selects the pYIN frame boundary maximizing the log-posterior preference for the previous score target before the boundary and the next target after it, and retains only boundaries where that ordering beats the reversed ordering. The search uses the same raw pYIN candidates and per-tune global pitch shift as the passage aligner; these are audio-derived boundary estimates, not independently labeled ground truth.

| Recording | Ordered transitions / eligible | Median absolute grid displacement (sixteenths) | Generated-event matches | Conditional onset MAE | Long-end MAE (matched notes) |
|---|---:|---:|---:|---:|---:|
| Lament | 8/19 | 1.08 | 2 | 2.57 | — (0) |
| Shadows | 17/30 | 1.97 | 6 | 2.77 | 15.68 (1) |
| Sun | 45/51 | 1.38 | 10 | 2.02 | 4.68 (3) |

Generated-event matching again requires relative pitch within 100 cents and onset within four sixteenths of the selected transition; onset errors are conditional on that window. Compared with direct candidate-mass passage alignment, this method did not improve correspondence counts or timing errors. Its local boundary estimates shifted from the rigid grid by roughly 1–2 sixteenths, but that may reflect score/audio timing differences as well as detector boundaries. No production onset/release change is justified by these conditional pYIN estimates.

Reproduce the pYIN alignment diagnostic with the desktop test command under Reproduction; the three local GOT WAV fixtures are gitignored.



The local GOT recordings and REIROH crop are gitignored; tests skip when fixtures are absent. The diagnostic is test-only and does not alter transcription output or human-validated scores. Reproduce with:

```bash
./gradlew :composeApp:desktopTest --tests "com.shaku.hero.audio.PyinEventUncertaintyDiagnosticTest" --no-daemon --rerun
```

## Reproduction

From the repository root, with the ignored GOT WAV fixtures present under `media/test_data/`:

```bash
./gradlew :composeApp:desktopTest --tests "com.shaku.hero.audio.AzumaRecordingTranscriptionTest.gotTranscriptionSixteenthGridFeatureDiagnostic" --no-daemon --rerun --info
```

The diagnostic passed on 2026-11-10. The aligned offsets and error counts above are its observed output; no transcription algorithm changed for this report.

## Source-verified Sun corrections (2026-11-22)

User review identified sustained vibrato misread as alternating meri/dai-meri notes and a short false low-register note at a high-register transition. These checks use fixed source-time windows, not score alignment or output note numbers that change after correction.

| Source window | Observed fault | Verified correction |
|---|---|---|
| About 26.2–27.14 s | Alternating RI-meri/RI-dai-meri plus a false same-pitch onset during fading modulation | One Otsu RI-meri event, retaining the preceding CHI and following TSU-meri |
| About 43.3–43.5 s | A roughly 245 Hz common-period alias under simultaneous components near 730 and 980 Hz | Kan RI-meri transitions to Kan RE-meri without a low TSU or artificial rest |

Supported-anchor interpolation excludes brief low-periodicity recovery detours before bounded modulation is stabilized. Modulation evidence suppresses only same-pitch onset splitting inside a proven sustain; independent attacks, rests, held pitch steps and short grace notes retain separate boundaries. The raw pYIN contour and original candidate objects remain available.

The false low period is not simply an octave error: it can explain simultaneous third/fourth harmonics even when the fundamental and lower harmonics are absent. Recovery requires a short, high-flanked excursion, a strong coherent upper spectral component, very weak lower components and clear dominance over competing non-octave components. Ambiguous cases remain unchanged. A spectral-only replacement receives zero pYIN probability/periodicity rather than invented confidence.

`SunRecordingTranscriptionTest` checks the original private WAV with SHA-256 `8192d6a06d4b419c75be018a44ab3b766b00553ce6c489dc1aee029335dcf833`. All 89 relevant transcription/helper/window/roundtrip tests, including the full source regression, passed with no skips. New deterministic controls cover genuine short low notes, stronger upper harmonics, ambiguous mixtures, independent reattacks, nearby held pitches, grace notes and unvoiced gaps. No score-guided key shift or blanket meri/short-event filtering was added. This is a targeted user-reviewed regression, not a complete independently labelled performance corpus.

Reproduce with the private source present:

```bash
./gradlew :composeApp:desktopTest --tests "com.shaku.hero.audio.SunRecordingTranscriptionTest"
```
