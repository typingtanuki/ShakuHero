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

## Reproduction

From the repository root, with the ignored GOT WAV fixtures present under `media/test_data/`:

```bash
./gradlew :composeApp:desktopTest --tests "com.shaku.hero.audio.AzumaRecordingTranscriptionTest.gotTranscriptionSixteenthGridFeatureDiagnostic" --no-daemon --rerun --info
```

The diagnostic passed on 2026-11-10. The aligned offsets and error counts above are its observed output; no transcription algorithm changed for this report.
