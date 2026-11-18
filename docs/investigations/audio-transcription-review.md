# Audio transcription accuracy and human validation

## Recommendation

Fix the diagnostic clock and collect independently timed solo excerpts before tuning pYIN or note grouping. In parallel, make the existing annotation editor the review surface for WAV/MP3 imports. A reviewer should be able to hear the suspect audio, fix it, and resume the draft without locating the same event in a text editor. This is a source review and improvement plan, not a new accuracy claim or a shipped UI.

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

The [file transcriber](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/AudioFileTranscriber.kt#L216) uses whole-file pYIN to select a voiced/unvoiced F0 path, evaluates the selected or inferred flute length, then restores supported candidates and stabilizes vibrato before grouping notes. Frame and hop durations are about 85 and 11 ms at the 48 kHz reference rate, scaled for the source sample rate. The [grouping engine](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/FluteTranscriptionEngine.kt#L397) confirms changed labels with a run of frames; an equal-pitch repeat can split on an onset cue after quiet hops, but a continuous same-pitch re-attack without such a cue can merge. Pitch recovery and the shared boundary logic can also obscure short real gaps. Measured time and sixteenth-note duration are different outputs; changing the BPM or score grid does not identify a missed boundary.

The recording-level mean candidate score, per-note detector support, and `?` for multiple close pitch-table identities answer different questions. None estimates the probability that a note or its timing is correct. The [acoustic F0 median](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/AudioFileTranscriber.kt#L316) is computed from the pYIN contour over the inferred event span, before restoration/smoothing of the grouping track; it is not a measurement independent of segmentation. Close pitch-table identities are notation choices, not acoustic runner-up F0s, inferred fingerings, or proof of school-specific intent.

## Discoveries

| Finding | Evidence and consequence |
|---|---|
| **The event uncertainty diagnostic previously used two different clocks; the diagnostic now preserves source time.** | [`PyinEventUncertaintyDiagnosticTest`](../../composeApp/src/desktopTest/kotlin/com/shaku/hero/audio/PyinEventUncertaintyDiagnosticTest.kt#L100) now offsets trimmed events by the engine's leading-silence duration, selects frame centers with production-scaled window/hop geometry, and labels its evidence as raw pYIN before candidate restoration. A delayed-event regression exercises 44.1 and 48 kHz. The emitted-event/score mapping remains provisional and does not constitute ground truth; event evidence must not be read as post-recovery production candidates. |
| **Timing has no independent real-recording baseline.** | The [GOT alignment investigation](got-audio-score-alignment.md#raw-audio-pyin-alignment-experiment) compares score excerpts with longer recordings containing repeats. A historical search directly on the raw-audio pYIN path matched only 2/23 Lament, 8/32 Shadows, and 13/52 Sun events under its pitch/onset rule. These are conditional alignment counts, not measured transcription recall. Lament also contains rain and thunder. Neither score-window searches, transcriber-derived scale timestamps, nor synthesized roundtrips establish real onset/release accuracy. |
| **Pitch-only review misses entire error classes.** | [Import review](../../composeApp/src/commonMain/kotlin/com/shaku/hero/ui/screens/NotationEditorScreen.kt#L41) shows ambiguous length and original note numbers whose support is below 0.5. The [rule](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/AudioFileTranscriber.kt#L74) excludes rests and cannot flag an absent note. [`HeroViewModel.importFile`](../../composeApp/src/commonMain/kotlin/com/shaku/hero/viewmodel/HeroViewModel.kt#L1755) hands off the song and warning, not the source audio, leading offset, contour, or event pitch alternatives. An index into the original draft is not a source-audio link and does not follow insertions/deletions in the text. |
| **The better review tools are separate from import.** | [Annotation](../reference/got-audio-annotation.md) already has the spectrogram/F0 overlay, source/generated audition, note editing, split/merge, and accessible event navigation, but uses a [fixed recording catalog](../../composeApp/src/commonMain/kotlin/com/shaku/hero/viewmodel/AnnotationViewModel.kt#L78). The human score lane is [anchored at the first sounding event in the editable timeline and drawn at 80 BPM](../../composeApp/src/commonMain/kotlin/com/shaku/hero/ui/screens/AnnotationScreen.kt#L109); it can shift when the draft changes. It is a score reference, not an independent time reference. |
| **Correction is possible, but resuming and auditing require manual work.** | Playback has source/generated/both and seeking but no event-range loop. Accessible split uses the midpoint; boundary nudges are 47 ms, with a 50 ms minimum segment when splitting. [`SHAKU_ANNOTATION` v1](../../composeApp/src/commonMain/kotlin/com/shaku/hero/viewmodel/AnnotationTextCodec.kt#L8) is a clipboard roundtrip of event timing and labels, not a persistent review session or a record of provenance/approval. Switching recordings reloads the workspace; a successful new length analysis can replace edited events. Edits request regeneration of the generated spectrogram, which is unnecessary for basic source audition. |

### Focused desktop check

The initial focused `PyinEventUncertaintyDiagnosticTest` plus `TranscriptionEventEvaluatorTest` run executed six tests: four evaluator tests and the GOT reporting test passed, but the REIROH scale sequence assertion failed. Expected `RE_M/KAN` then `RO`, `TSU`, `RE`, `CHI`, `RI` in OTSU; observed `RE/DAI_KAN`, `TSU_DM/OTSU`, `RI_DM/OTSU`, `HI_M/OTSU`, `TSU_DM/KAN`, `TSU/KAN`, `CHI_M/KAN`. The ignored fixture is 6.4 s at 44.1 kHz. That label assertion is independent of the diagnostic frame overlap and remains a separate open investigation (`shaku-hero-0yj.21`). After correcting the diagnostic clock, the delayed-event test, GOT reporting test, and four evaluator tests all passed in the targeted run. This does not resolve the REIROH sequence failure or validate GOT score alignment as ground truth.

## Improve accuracy without overfitting

1. **Start with a small independent pilot.** Use permission-cleared solo excerpts, preferably recordings made for the pilot with known instruments. Have two reviewers listen and label in source-relative milliseconds before showing automatic candidates. Record onset and release uncertainty, voice/breath/rest, repeated attacks, short notes, bends/meri, register, and unknowns. Acoustic F0 and intended notation need separate fields: if a label requires performer or score confirmation, record that provenance. A human-anchored GOT passage can be useful if access and permissions allow; never treat a suggested alignment or unresolved repeat as a verified timestamp. The [local screening corpus](../explanations/solo-audio-screening/local-corpus-validation.md) has recording-level solo/mixed labels, not this event ground truth.
2. **Separate failure classes in evaluation.** Freeze source spans before running the detector. Report one-to-one onset and onset-plus-offset precision/recall/F1 at declared tolerances, onset and release residuals with match counts, split/merge and short-note recall, voicing false positives and false negatives, rest preservation, F0 cents/octave error on comparable voiced spans, and notation-identity error separately. Report ambiguous labels and excluded spans. Split by performer/instrument/session before tuning. Keep deterministic tone roundtrips and provisional GOT comparisons as separate regression checks, not replacements for held-out real audio.
3. **Test onset/release evidence before moving global thresholds.** Compare short-time spectral change and multi-band energy/periodicity against the existing quiet-hop onset cue, especially for same-pitch re-attacks, soft attacks, breaths, and sustained bends. Use a controlled ablation: hold pitch candidates fixed for boundary experiments, then freeze boundaries when comparing candidate resolution. Reject any net improvement bought by losing real rests/short notes or adding ghost events. Prior threshold, smoothing and candidate-cap trials are recorded in `shaku-hero-g67`; do not repeat them without stronger evidence.
4. **Evaluate pitch refinements separately.** Once the corpus can distinguish missing candidates from wrong choices, compare soft tuning/length priors and harmonic-plus-temporal ranking against the baseline on held-out performers. Preserve alternatives when evidence is weak; do not force a lower octave or globally snap meri and bends to the table. Keep accompanied recordings outside the solo accuracy claim; screening is not source separation.

## Make human review faster

Use one source-timed editor for imports and the bundled catalog. Keep the original audio and generated draft available; store reviewed edits locally as a distinct, resumable session. Use audio fingerprint, source time, and persistent event/span identity rather than displayed note ordinals to tie review decisions to the recording. Do not silently apply reviewed decisions to changed spans after a split, merge, or new analysis. Keep text editing available for MIDI and notation; export reviewed events without losing unaffected measured timing. Preserve the existing v1 import path and label any draft export as such.

The shortest useful interaction is **jump to a flagged span → hear or loop with context → correct, confirm, or defer → advance**. Reuse the source/generated playback switch, add local zoom and split-at-playhead, exact boundary entry, an explicit rest action, and undo/redo. Expose each control through keyboard, touch, and TalkBack. Event playback and edits should not wait for synthesis of the whole comparison spectrogram. Show *why* a span is flagged (possible re-attack, weak voicing, conflicting boundary, or pitch alternative), not a correctness percentage. Unflagged spans must remain inspectable, and independent labeling must allow suggestions to be hidden.

Compare the revised workflow against current review on the same set of labeled clips. Record active review minutes per audio minute, corrections/actions, reviewer agreement, and errors left after review; for triage, compare errors found at the same listening budget, including an audit of unflagged spans. Faster review is not a win if it leaves more missed notes or short rests.

## Beads

Beads is the source of truth for status and dependencies; the existing accuracy epic is `shaku-hero-0yj`.

| Bead | Scope and ordering |
|---|---|
| `shaku-hero-0yj.15` | Fix diagnostic source time and frame geometry; can start immediately. |
| `shaku-hero-0yj.16` | Independently label a permission-cleared pilot; can start with existing tools when audio and reviewers are available. Contributes to the existing corpus issue `shaku-hero-0yj.6`, but does not replace it. |
| `shaku-hero-0yj.17` | Build the fixed-span benchmark after `.15` and `.16`. Use it to inform the existing timing issue `shaku-hero-bfp.2` and gap/short-note issue `shaku-hero-g67`. |
| `shaku-hero-0yj.18` | Route WAV/MP3 import to the existing annotation workspace with persistent, source-bound drafts. Can proceed independently of detector changes. |
| `shaku-hero-0yj.19` | Add local audition and reversible timing/pitch/rest edits to the existing editor; can be tested with bundled recordings. |
| `shaku-hero-0yj.20` | Add reason-based triage after `.17`, `.18`, and `.19`. Measure its value instead of assuming low detector support captures the mistakes. |
| `shaku-hero-0yj.21` | Investigate the observed REIROH scale failure; verify the local fixture and isolate length inference from pitch and grouping. |

Tuning and octave resolution are already tracked in `shaku-hero-0yj.8` and `shaku-hero-0yj.9`; both depend on the broader corpus in `.6`. No new detector setting, score correction, or permission assumption follows from this review.
