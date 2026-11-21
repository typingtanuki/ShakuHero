# Audio transcription accuracy and human validation

## Recommendation

For the original human-validation track, independently timed solo excerpts remain necessary before claiming precise real-shakuhachi timing accuracy; the diagnostic clock fix and persistent local review workspace are implemented. They are no longer prerequisites for all improvement experiments: [Transcription without hand-synchronized notation](weakly-supervised-transcription.md) describes a separate path using existing weak score/audio pairs, externally labeled public data, synthetic phrases, and acoustic teachers. Automatically aligned scores remain weak labels, not independent timing ground truth.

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

**Play span** auditions the selected event with up to 750 ms of context on each side; **Loop span** repeats that range without another play action for every listen. **Focus** zooms within the event’s 12-second row. **Split at playhead** uses the selected millisecond on the playback slider, while **Add boundary** splits at a tapped position. **Time (ms)** edits exact boundaries, **Rest** marks a pause, and **Undo/Redo** restores edits and selection. The previous generated-tone spectrogram remains visible while its replacement renders.

Compare the revised workflow against current review on the same set of labeled clips. Record active review minutes per audio minute, corrections/actions, reviewer agreement, and errors left after review; for triage, compare errors found at the same listening budget, including an audit of unflagged spans. Faster review is not a win if it leaves more missed notes or short rests.

For a paired review trial, use separate copies of the same clips and the same starting drafts in the baseline and revised builds. Include a short note, a repeated note and a false rest. Count user actions from the first selection until the correction and undo verification are finished; record elapsed active review time including audition but excluding app preparation and interruptions. Compare the resulting millisecond boundaries and note identities against the same reference so a faster but incorrect edit does not count as an improvement.

Prepare the three paired desktop cases with `python3 scripts/prepare_annotation_review_trial.py /tmp/shaku-review-trial` (choose a new directory outside the repository). These are synthetic usability clips with deliberately seeded mistakes and exact reference boundaries, not real-recording transcription ground truth. Each case has identical starting drafts in separate `baseline` and `revised` homes so one run cannot change the other. The coordinator keeps `reference.json` out of view until scoring.

Use `2a2a0ca305` for the baseline and `ee12f09689` for the revised editor. From each matching checkout, run `./gradlew --init-script /tmp/shaku-review-trial/<case>/<build>/review.init.gradle :composeApp:run` and open the annotation screen; it loads that home’s only draft. Alternate the first build across cases or reviewers to reduce practice effects. For each run, locate and audition the error, make the correction, and verify undo. Record time and actions in `review-results.csv`; score the captured correction against `reference.json` and undo against the initial draft. Count each control activation, drag, or text-field edit as one action. Use a fresh output directory for each reviewer.

## Beads

Beads is the source of truth for status and dependencies; the existing accuracy epic is `shaku-hero-0yj`.

| Bead | Scope and ordering |
|---|---|
| `shaku-hero-0yj.15` | Completed: fix diagnostic source time and frame geometry. |
| `shaku-hero-0yj.16` | Independently label a permission-cleared pilot; can start with existing tools when audio and reviewers are available. Contributes to the existing corpus issue `shaku-hero-0yj.6`, but does not replace it. |
| `shaku-hero-0yj.17` | Build the fixed-span benchmark after `.15` and `.16`. Use it to inform the existing timing issue `shaku-hero-bfp.2` and gap/short-note issue `shaku-hero-g67`. |
| `shaku-hero-0yj.18` | Completed: route WAV/MP3 import to the existing annotation workspace with persistent, source-bound drafts. |
| `shaku-hero-0yj.19` | Implemented focused audition, looping, playhead splits, and reversible exact-time edits. Paired human review measurements remain unverified. |
| `shaku-hero-0yj.20` | Add reason-based triage after `.17`, `.18`, and `.19`. Measure its value instead of assuming low detector support captures the mistakes. |
| `shaku-hero-0yj.21` | Completed investigation: hash-verified the REIROH fixture and isolated the bad automatic-length result from the correct forced-1.8 note sequence; no unvalidated production tuning change. |
| `shaku-hero-sl0` | Repeat the human annotation for the first two recording-specific GOT passes without altering the source audio. |

Tuning and octave resolution are already tracked in `shaku-hero-0yj.8` and `shaku-hero-0yj.9`; both depend on the broader corpus in `.6`. No new detector setting, score correction, or permission assumption follows from this review.
