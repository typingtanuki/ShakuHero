# Audio transcription accuracy and human validation

## Recommendation

For the original human-validation track, independently timed solo excerpts remain necessary before claiming precise real-shakuhachi timing accuracy; the diagnostic clock fix and persistent local review workspace are implemented. The project owner approved using the available Review 01–03 and 11–15 event reports as a small user-edited reference set. These labels were edited with generated transcription visible, so they are not blind or independent ground truth and cannot support unbiased accuracy or held-out claims. Boundary uncertainty, reviewer time, and disagreement were not recorded; the 200 ms regression tolerance is not an uncertainty estimate.

These reviewed excerpts are no longer prerequisites for all improvement experiments: [Transcription without hand-synchronized notation](weakly-supervised-transcription.md) describes a separate path using existing weak score/audio pairs, externally labeled public data, synthetic phrases, and acoustic teachers. Automatically aligned scores remain weak labels, not independent timing ground truth.

## Current workflow

```mermaid
flowchart LR
    Reviewer["Player or reviewer<br/>Person"]
    File["Local or bundled recording<br/>Audio input"]
    subgraph App["ShakuHero — Software system"]
        direction TB
        Transcriber["Offline transcription<br/>Component"]
        Import["Import notation review<br/>Component"]
        Editor["Bundled audio annotation<br/>Component"]
    end
    File -->|Decoded mono samples| Transcriber
    Reviewer -->|Edits notation text| Import
    Reviewer -->|Auditions and edits timeline| Editor
    Transcriber -->|Notes, tempo and length warning| Import
    Transcriber -->|Notes, measured timing and F0 evidence| Editor
    File -->|Source audio for audition| Editor
```

The [file transcriber](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/AudioFileTranscriber.kt#L216) uses whole-file pYIN to select a voiced/unvoiced F0 path, evaluates the selected or inferred flute length, then restores supported candidates and stabilizes vibrato before grouping notes. The frame and hop are about 93 and 11.6 ms, scaled for the source sample rate. The [grouping engine](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/FluteTranscriptionEngine.kt#L397) confirms changed labels with a run of frames; an equal-pitch repeat can split on an onset cue after quiet hops, but a continuous same-pitch re-attack without such a cue can merge. Pitch recovery and the shared boundary logic can also obscure short real gaps. Measured time and sixteenth-note duration are different outputs; changing the BPM or score grid does not identify a missed boundary.

The recording-level mean candidate score, per-note detector support, and `?` for multiple close pitch-table identities answer different questions. None estimates the probability that a note or its timing is correct. The [acoustic F0 median](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/AudioFileTranscriber.kt#L316) is computed from the pYIN contour over the inferred event span, before restoration/smoothing of the grouping track; it is not a measurement independent of segmentation. Close pitch-table identities are notation choices, not acoustic runner-up F0s, inferred fingerings, or proof of school-specific intent.

## Discoveries

| Finding | Evidence and consequence |
|---|---|
| **The event uncertainty diagnostic previously used two different clocks; the diagnostic now preserves source time.** | [`PyinEventUncertaintyDiagnosticTest`](../../composeApp/src/desktopTest/kotlin/com/shaku/hero/audio/PyinEventUncertaintyDiagnosticTest.kt#L100) now offsets trimmed events by the engine's leading-silence duration, selects frame centers with production-scaled window/hop geometry, and labels its evidence as raw pYIN before candidate restoration. A delayed-event regression exercises 44.1 and 48 kHz. The emitted-event/score mapping remains provisional and does not constitute ground truth; event evidence must not be read as post-recovery production candidates. |
| **Timing has no independent real-recording baseline.** | The [GOT alignment investigation](got-audio-score-alignment.md#raw-audio-pyin-alignment-experiment) compares score excerpts with longer recordings containing repeats. A historical search directly on the raw-audio pYIN path matched only 2/23 Lament, 8/32 Shadows, and 13/52 Sun events under its pitch/onset rule. These are conditional alignment counts, not measured transcription recall. Lament also contains rain and thunder. Neither score-window searches, transcriber-derived scale timestamps, nor synthesized roundtrips establish real onset/release accuracy. |
| **Pitch-only notation review still misses acoustic failure classes.** | [Import review](../../composeApp/src/commonMain/kotlin/com/shaku/hero/ui/screens/NotationEditorScreen.kt#L41) shows ambiguous length and low-support event numbers but cannot identify missed notes or timing errors from audio. MIDI and notation-string imports still hand off a song rather than source audio; WAV/MP3 imports now enter the annotation workspace with source timing and acoustic evidence. |
| **The existing annotation workspace is now used for local audio review.** | The editor retains the source audio, generated events, pitch contour, and a separate reviewed timeline for WAV/MP3 imports. Drafts persist locally and the latest resumes; the source fingerprint and review state appear in the version-1 text export. A source-duration mismatch protects the saved review. Imported recordings have no independent score lane, and the workspace does not yet provide event-range looping or reason-based triage. |
| **Human-edited labels are development references, not blind ground truth.** | The owner-approved Review 01–03 and 11–15 event reports were made with generated transcription visible. Review 11 has eight human-labeled events, while the transcriber emits seven and ends with `TSU_DM` instead of the reported `RO` then `RO_M`; its passing regression gates only the confirmed REST. This note-path mismatch is not a passing full-event baseline. Boundary uncertainty, reviewer time, and disagreement were not recorded. |

### Fixed-span benchmark

[`AnnotationReviewBenchmarkTest`](../../composeApp/src/desktopTest/kotlin/com/shaku/hero/audio/AnnotationReviewBenchmarkTest.kt) transcribes the fixed 1.8-shaku, 80 BPM clip windows from the [review manifest](../../media/annotation-review/manifest.csv); it does not search for a best passage or stretch clocks. Reviews 01–03 lack manifest source/hash rows, and Reviews 04–10 have selection metadata only, so neither set enters these metrics. Review 12 uses aggressive cleanup to match its existing regression. Reference labels were edited with the generated transcription visible, so the following is a small development comparison, not independent ground truth or held-out accuracy. The 200 ms onset and onset-plus-release tolerance is an evaluation rule, not a measured annotation-uncertainty bound. Precision/recall/F1 denominators are predicted/reference event counts; event pairing is one-to-one and does not require pitch agreement.

| Review | Source window | Reference/predicted events | Onset P/R/F1 | Onset+release P/R/F1 | Onset residual: signed/MAE/max ms | Release residual: signed/MAE/max ms |
|---|---|---:|---:|---:|---:|---:|
| 11 | Shadows, 76.805–90.805 s | 8/7 | 0.71/0.63/0.67 | 0.43/0.38/0.40 | +7.0/15.0/46 | −505.0/726.6/2,867 |
| 12 | Sun, 36.785–50.785 s | 13/11 | 1.00/0.85/0.92 | 0.91/0.77/0.83 | 0.0/0.0/0 | +61.4/61.4/675 |
| 13 | Shadows, 0.382–14.382 s | 14/15 | 0.87/0.93/0.90 | 0.80/0.86/0.83 | +18.2/18.2/88 | −30.1/421.6/2,322 |
| 14 | REIROH, 0–6.400 s | 7/7 | 1.00/1.00/1.00 | 1.00/1.00/1.00 | 0.0/0.0/0 | 0.0/0.0/0 |
| 15 | Kojo, 41.868–55.868 s | 15/15 | 1.00/1.00/1.00 | 1.00/1.00/1.00 | 0.0/0.0/0 | 0.0/0.0/0 |

| Review | Exact note+register / onset-matched pairs (reference coverage) | REST TP/FP/FN | False/missed voicing ms | Split/merge candidates |
|---|---:|---:|---:|---:|
| 11 | 5/5 (5/8) | 0/1/1 | 20/212 | 1/2 |
| 12 | 11/11 (11/13) | 3/0/0 | 0/0 | 0/1 |
| 13 | 11/13 (11/14) | 1/2/0 | 0/247 | 0/1 |
| 14 | 7/7 (7/7) | 2/0/0 | 0/0 | 0/0 |
| 15 | 15/15 (15/15) | 3/0/0 | 0/0 | 0/0 |

Source-grouped event scores (all clips use the known 1.8-shaku length):

| Source | Clips | Reference/predicted events | Onset P/R/F1 | Onset+release P/R/F1 | Exact note+register / onset matches (reference coverage) |
|---|---:|---:|---:|---:|---:|
| Shadows in the Fog | 2 | 22/22 | 0.82/0.82/0.82 | 0.68/0.68/0.68 | 16/18 (16/22) |
| The Sun's Warm Embrace | 1 | 13/11 | 1.00/0.85/0.92 | 0.91/0.77/0.83 | 11/11 (11/13) |
| REIROH lesson | 1 | 7/7 | 1.00/1.00/1.00 | 1.00/1.00/1.00 | 7/7 (7/7) |
| Kojo no Tsuki | 1 | 15/15 | 1.00/1.00/1.00 | 1.00/1.00/1.00 | 15/15 (15/15) |

Release residuals are measured on onset-matched pairs. The split/merge columns count intervals with more than 200 ms of overlap; these are timing-based candidates, not verified acoustic articulations. REST confusion is event-count based; voicing durations compare REST against non-REST spans. Review 15 merges the user-designated adjacent RE boundary at 9.224 s because the re-attack is unsupported. Review 14's voice/music lead-in is a REST. The report includes manifest clip hashes, but performer/session metadata are unavailable. The fixed 1.8-shaku level is known from these review reports; do not generalize across lengths or performers. No independently measured F0 labels exist, so cents/octave pitch accuracy is unavailable. Preserve the visible-suggestion provenance and keep this benchmark separate from synthetic tone roundtrips and provisional GOT score gates.

### Focused desktop check

The ignored 6.4-second mono 44.1 kHz WAV is an exact PCM-byte subsequence of `continuous-ro-tsu-re-chi-ha.wav`, beginning at 17,800 ms, and its SHA-256 matches the recorded crop (`5ad18e57ad19723176d4758e0ba86f5827de4b5ca439df97f0d67fdd23bf1364`). Automatic length selection was ambiguous both before and after restoring the historical pYIN window and hop (`L_2_8` and `L_2_6`, respectively), producing seven events in both runs. Forced `L_1_8` emits the six expected pitches (`RE_M/KAN`, `RO`, `TSU`, `RE`, `CHI`, `RI`) and passes the labeled regression. Automatic-mode output remains diagnostic. The fixture stays locally ignored and is not committed.

Restoring the historical offline pYIN timing while retaining sample-rate scaling restored the existing Azuma checks without changing the human scores or test thresholds. The selected Sun window contained 58 notes against 52 in the score, with 81.8% relative-cents F1. The selected Shadows window contained one REST, as expected, but was only 7.14 s against the score's 35.06 s. Passing these checks does not establish accurate passage alignment or timing.

## Improve accuracy without overfitting

1. **Start with a small independent pilot.** Use permission-cleared solo excerpts, preferably recordings made for the pilot with known instruments. Have two reviewers listen and label in source-relative milliseconds before showing automatic candidates. Record onset and release uncertainty, voice/breath/rest, repeated attacks, short notes, bends/meri, register, and unknowns. Acoustic F0 and intended notation need separate fields: if a label requires performer or score confirmation, record that provenance. A human-anchored GOT passage can be useful if access and permissions allow; never treat a suggested alignment or unresolved repeat as a verified timestamp. The [local screening corpus](../explanations/solo-audio-screening/local-corpus-validation.md) has recording-level solo/mixed labels, not this event ground truth.
2. **Separate failure classes in evaluation.** Freeze source spans before running the detector. Report one-to-one onset and onset-plus-offset precision/recall/F1 at declared tolerances, onset and release residuals with match counts, split/merge and short-note recall, voicing false positives and false negatives, rest preservation, F0 cents/octave error on comparable voiced spans, and notation-identity error separately. Report ambiguous labels and excluded spans. Split by performer/instrument/session before tuning. Keep deterministic tone roundtrips and provisional GOT comparisons as separate regression checks, not replacements for held-out real audio.
3. **Test onset/release evidence before moving global thresholds.** Compare short-time spectral change and multi-band energy/periodicity against the existing quiet-hop onset cue, especially for same-pitch re-attacks, soft attacks, breaths, and sustained bends. Use a controlled ablation: hold pitch candidates fixed for boundary experiments, then freeze boundaries when comparing candidate resolution. Reject any net improvement bought by losing real rests/short notes or adding ghost events. Prior threshold, smoothing and candidate-cap trials are recorded in `shaku-hero-g67`; do not repeat them without stronger evidence.
4. **Evaluate pitch refinements separately.** Once the corpus can distinguish missing candidates from wrong choices, compare soft tuning/length priors and harmonic-plus-temporal ranking against the baseline on held-out performers. Preserve alternatives when evidence is weak; do not force a lower octave or globally snap meri and bends to the table. Keep accompanied recordings outside the solo accuracy claim; screening is not source separation.

## Make human review faster

Use one source-timed editor for imports and the bundled catalog. WAV/MP3 imports now preserve the source, generated baseline, acoustic evidence, and reviewed edits in a local resumable draft; a source fingerprint is exported, while local results remain explicitly unverified. **Use reviewed result** creates an imported song with measured note/rest intervals retained. Text editing remains available for MIDI and notation. Persistent event/span identity and review decision history remain future needs; do not silently apply decisions to changed spans.

**Play span** auditions the selected event with up to 750 ms of context on each side; **Loop span** repeats that range without another play action for every listen. **Focus** zooms around the selected event. **Split at playhead** uses the selected millisecond on the playback slider. **Time (ms)** edits exact boundaries, **Rest** marks a pause, and **Undo/Redo** restores edits and selection. The previous generated-tone spectrogram remains visible while its replacement renders.

The review controls are accepted for normal use by the project owner. Formal usability trials are no longer required; feedback comes from live annotation work. The temporary trial UI, synthetic fixtures, and desktop preparation script have been retired. This acceptance does not establish a measured paired speedup or change previously recorded observations.

## Beads

Beads is the source of truth for status and dependencies; the existing accuracy epic is `shaku-hero-0yj`.

| Bead | Scope and ordering |
|---|---|
| `shaku-hero-0yj.15` | Completed: fix diagnostic source time and frame geometry. |
| `shaku-hero-0yj.16` | Completed as a limited user-edited reference pilot using available Review 01–03 and 11–15 event reports. Suggestions were visible during annotation; this is not blind/independent ground truth and does not replace corpus `.6` or support held-out claims. |
| `shaku-hero-0yj.17` | Completed: benchmark fixed manifest-backed Reviews 11–15 with one-to-one onset/interval, note/register, REST/voicing, residual, and split/merge diagnostics. User-visible suggestions remain a provenance limitation; no independent or held-out accuracy claim. See the [baseline](#fixed-span-benchmark); results can inform timing issue `shaku-hero-bfp.2` and gap/short-note issue `shaku-hero-g67`. |
| `shaku-hero-0yj.18` | Completed: route WAV/MP3 import to the existing annotation workspace with persistent, source-bound drafts. |
| `shaku-hero-0yj.19` | Completed: focused audition, looping, playhead splits, and reversible exact-time edits accepted by the owner; formal usability measurements waived in favor of live feedback. |
| `shaku-hero-0yj.20` | Add reason-based triage after `.17`, `.18`, and `.19`. Measure its value instead of assuming low detector support captures the mistakes. |
| `shaku-hero-0yj.21` | Completed investigation: hash-verified the REIROH fixture and isolated the bad automatic-length result from the correct forced-1.8 note sequence; no unvalidated production tuning change. |
| `shaku-hero-sl0` | Repeat the human annotation for the first two recording-specific GOT passes without altering the source audio. |

Tuning and octave resolution are already tracked in `shaku-hero-0yj.8` and `shaku-hero-0yj.9`; both depend on the broader corpus in `.6`. No new detector setting, score correction, or permission assumption follows from this review.
