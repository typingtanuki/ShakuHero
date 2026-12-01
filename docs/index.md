# ShakuHero documentation

ShakuHero is a multiplatform shakuhachi practice app for Android and desktop. These documents are grouped using [Diátaxis](https://diataxis.fr/): tutorials teach by doing, how-to guides help complete a task, reference pages describe implemented behavior, and explanations discuss how or why the system works.

## Release notes

- [Release notes](RELEASE_NOTES.md) — user-facing changes in the latest development history.

## Tutorials

- [Get started](tutorials/getting-started.md) — tune a flute and practice a song for the first time.

## How-to guides

- [Import a file or notation string](how-tos/import-midi-songs.md) — choose a MIDI, WAV, or MP3 file, or load notation text.
- [Adjust a practice session](how-tos/use-advanced-practice-features.md) — use tempo, notation, filters, and Challenge mode.
- [Record and replay a performance](how-tos/record-and-replay-take.md) — capture, replay, mix, and remove a local take.
- [Build and test ShakuHero](how-tos/build-and-test.md) — build Android and desktop targets, run tests, check style, and install a debug build.
- [Maintain project documentation](how-tos/maintain-documentation.md) — review, audit, and regenerate Source Wiki pages safely.
- [Run the audio screening CLI in a test environment](how-tos/build-and-test/screen-audio-test-environment.md) — build the standalone JAR, process a local corpus, and review possible misses.
- [Play a notation file on desktop](how-tos/play-notation-file.md) — replay notation and choose the flute length.

## Reference

- [UI reference](reference/ui-reference.md) — screens, controls, and their purpose.
- [Selecting imported MIDI tracks](reference/ui-reference/midi-track-selection-and-audition.md) — compare ranked MIDI candidates, audition converted tracks, and choose a practice version.
- [Saving songs and audio drafts](reference/ui-reference/saving-songs-and-audio-drafts.md) — save notation to the local library independently of audio drafts.
- [Import and lesson navigation](reference/ui-reference/navigation-history.md) — return to the originating route and restore song payloads after activity recreation.
- [Custom preset and shared notation appearance](reference/ui-reference/notation-settings-scope.md) — separate Custom notation styles from font and size shared across presets.
- [Notation entry and preview](reference/ui-reference/notation-entry-preview.md) — shared text entry and non-interactive previews in import and review.
- [Shared instrument selectors](reference/ui-reference/shared-instrument-controls.md) — standard length, range, and notation preset choices across screens.
- [Labeled toggle controls](reference/ui-reference/labeled-toggle-controls.md) — one accessible target for annotation, course completion, and song setting toggles.
- [MIDI export](reference/ui-reference/midi-export.md) — export selected songs as MIDI; Android uses Music storage.
- [Playback action during countdown](reference/ui-reference/countdown-playback-action.md) — pause controls cancel a pending countdown in Play Along and Challenge.
- [Shared countdown and calibration dialogs](reference/ui-reference/shared-countdown-calibration.md) — countdown overlays and Tozan/KSK calibration controls.
- [Listen mode controls](reference/ui-reference/listen-mode-controls.md) — controls hidden in Listen mode and retained in practice modes.
- [Training mode controls](reference/ui-reference/training-mode-controls.md) — Piece Learning remains enabled while its toggle is hidden.
- [Desktop hover tooltips](reference/ui-reference/desktop-hover-tooltips.md) — hover help for icon-only and compact actions without changing touch behavior.
- [Play Along controls](reference/ui-reference/play-along-controls.md) — standard playback without take, loop, or Piece Learning controls.
- [Shared page headers](reference/ui-reference/shared-page-headers.md) — consistent arrow/title navigation with optional subtitles and actions.
- [Play and Tools action cards](reference/ui-reference/selection-action-cards.md) — large colorful icon buttons for mode and tool choices.
- [Annotation generation progress](reference/ui-reference/annotation-generation-progress.md) — percentage progress for source and generated spectrograms.
- [Responsive screen layouts](reference/ui-reference/responsive-layouts.md) — scrollable main menu, adaptive settings panes, and wrapping annotation actions.
- [Tuner notation selection](reference/ui-reference/tuner-notation-selection.md) — choose the note and register style displayed in tuner mode.
- [Audio annotation editor](reference/got-audio-annotation.md) — pYIN spectrogram/timeline controls and session-only editing.
- [Reviewing imported local audio](reference/got-audio-annotation/local-audio-drafts.md) — preparation provenance, saved drafts, and stereo analysis-channel selection.
- [Bad-transcription review samples](reference/got-audio-annotation/bad-transcription-review-samples.md) — ten source-timed low-detector-support candidate excerpts for manual annotation.
- [Android TalkBack validation](reference/got-audio-annotation/android-talkback-validation.md) — Android 16 accessibility labels and annotation actions checked on device.
- [Repository map](reference/repository-map.md) — module, source-set, and root-directory responsibilities.
- [Third-party assets](reference/third-party-assets.md) — attribution and usage terms for bundled assets.
- [Dependencies](reference/dependencies.md) — direct libraries and dependency-version source.
- [Configuration](reference/configuration.md) — user settings and build configuration locations.
- [Command-line interfaces](reference/cli.md) — desktop audio/MIDI transcription, notation playback, catalog generation, and prototype audio screening.
- [Audio channel selection](reference/cli/audio-channel-selection.md) — choose mix, left, or right channels for desktop transcription and cleaning.
- [Private transcription inventory](reference/cli/transcription-inventory.md) — hash local score/audio candidates, preserve provenance qualifications, and freeze grouped splits outside Git.
- [Public acoustic evaluation](reference/cli/public-acoustic-evaluation.md) — normalize licensed references, export raw pYIN evidence, and measure pitch and one-to-one note events without score timing.
- [Acoustic ablations](reference/cli/acoustic-transcription-ablations.md) — compare fixed-pitch boundary decoders and fixed-boundary pitch evidence with grouped, source-time metrics.
- [Weak audio-score alignment](reference/cli/weak-score-alignment.md) — compare multiscale DTW and bounded repeat/edit paths with explicit uncertainty, source-clock intervals, and retained coverage.
- [Synthetic paired corpus](reference/cli/synthetic-paired-corpus.md) — seeded score/performance edits, genuine app generators, licensed sample playback, held-out computed families, and explicit dry-versus-wet truth limits.
- [Confidence-masked adaptation](reference/cli/weak-voicing-adaptation.md) — audit weak labels separately from creation, fit a score-free voicing gate, and compare frozen public, synthetic and unlabelled local proxies.
- [Audio screening CLI](reference/cli/standalone-audio-screening.md) — batch screening options, JSONL results, local model behavior, and prototype limits.
- [Batch solo-audio screening CLI](reference/cli/batch-screening-cli.md) — use the desktop screening task for local WAV/WAVE/MP3 files; see the reference for model training and limits.
- [Offline audio transcription](reference/cli/offline-pyin-transcription.md) — pYIN file-analysis behavior, tuning diagnostics, and short-event handling.
- [Audio-to-notation conversion](reference/audio-to-notation-conversion.md) — pYIN candidates, flute-length fit, tempo, note grouping, and artifact filters.
- [WAV formats and stereo channel selection](reference/audio-to-notation-conversion/wav-formats-and-stereo-channels.md) — PCM24/extensible support and source-clock-preserving analysis.
- [Data models](reference/data-models.md) — song, recording, and preference data.
- [Architecture decision register](reference/adr.md) — recorded architecture decisions.
- [Shakuhachi notation](reference/shakuhachi-notation.md) — supported note vocabulary and text-input syntax.
- [Notation text formats and syntax variants](reference/shakuhachi-notation/notation-text-format-variants.md) — glyph-set tokens, expression marks, repeats, and serialization limits.
- [Kinko, Tozan, and KSK presets](reference/shakuhachi-notation/school-specific-presets.md) — school-specific note identities, register marks, and timing defaults.
- [Kinko-ryū notation](reference/kinko-notation.md) — reading conventions, approximate pitch vocabulary, register, rhythm, and edition-dependent marks.
- [Kinko-style notation exercises](reference/kinko-notation-exercises.md) — original test patterns and expected app behavior, separated from source-specific conventions.
- [Chikuho-ryū notation](reference/chikuho-notation.md) — core note vocabulary, register, timing, and edition-dependent marks.
- [Tozan-ryū notation](reference/tozan-notation.md) — core notes, registers, timing, rests, and articulation marks.
- [Myōan Taizan-ha notation](reference/ryouan-notation.md) — note vocabulary, registers, spatial timing, pauses, and honkyoku articulations.
- [KSK score materials](reference/ksk-notation.md) — evidence boundaries and KSK-only U, instrument-relative meri targets, and notation behavior.
- [KSK notation questions](reference/ksk-notation-questions.md) — remaining edition-specific source questions beyond the implemented KSK-specific subset.
- [Notation conversion](reference/notation-conversion.md) — what the notation displays encode.
- [Notation fidelity](reference/notation-fidelity.md) — known limits of the Kinko-style, Chikuho-style, and Western views.
- [Pitch guide](reference/pitch-guide.md) — instrument lengths, registers, and pitch model.
- [MIDI conversion procedure](reference/midi-technical-details.md) — track selection, pitch-to-note mapping, flute-length scoring, tempo, and duration conversion.
- [Time-signature reference](reference/time-signatures.md) — meter metadata and measure rendering.
- [Shakuhachi sound-model prototype](reference/shakuhachi-sound-model.md) — behavior and validation limits of the experimental shared sample generator.
- [Notation-to-audio generators](reference/notation-audio-generation.md) — default guide tone, optional desktop harmonic model, expression, Atari, and breath limits.

## Explanations

- [Audio transcription diagnostics](explanations/audio-transcription-diagnostics.md) — evidence, multi-recording measurements, and validation limits.
- [Tempo estimation validation](explanations/audio-transcription-diagnostics/tempo-estimation-validation.md) — raw detector estimates, applied BPM, accent aliases, and evidence limits.
- [Held-out regression protocol](explanations/audio-transcription-diagnostics/held-out-regression-protocol.md) — fixed-seed metrics and gates for MIDI, GOT, scale, and artifact cases.
- [GOT pYIN relative-pitch probe](explanations/audio-transcription-diagnostics/got-pyin-relative-pitch-probe.md) — exploratory pitch-candidate evidence and its limits.
- [GOT sixteenth-grid feature diagnostic](explanations/audio-transcription-diagnostics/got-sixteenth-grid-feature-diagnostic.md) — note-event feature comparisons against human-validated passages.
- [Short-event filter validation](explanations/audio-transcription-diagnostics/short-event-filter-validation.md) — controlled regression examples for transient filtering.
- [Accompanied-recording assessment](explanations/audio-transcription-diagnostics/accompanied-recording-assessment.md) — monophonic transcription scope and evidence required before considering source separation.
- [Offline transcription architecture](explanations/architecture/offline-audio-transcription.md) — pYIN candidate extraction and note grouping.
- [Architecture](explanations/architecture.md) — system boundaries, shared components, and data flows.
- [Playback logic](explanations/playback-logic.md) — how timed playback and pitch-following practice differ.
- [Time signatures and measures](explanations/time-signatures-and-measures.md) — how duration units relate to measure boundaries.
- [Current engineering limits](explanations/project-review.md) — known implementation constraints and validation gaps.
- [Feature list](explanations/feature-list.md) — verified shipped capabilities with detail pages.
- [Solo-audio screening](explanations/solo-audio-screening.md) — experimental event/pitch screening and evidence limits.

## Investigations

- [Audio transcription accuracy and human validation](investigations/audio-transcription-review.md) — diagnostic defects, independent evaluation, and a faster review workflow.
- [Transcription without hand-synchronized notation](investigations/weakly-supervised-transcription.md) — weak score/audio alignment, public datasets, pretrained teachers, and label-free evaluation limits.
- [GOT audio-to-score alignment candidates](investigations/got-audio-score-alignment.md) — provisional score-grid offsets and their validation limits.

## Work trackers

- [Project roadmap](ROADMAP.md) — future work, linked to detailed task scopes.
- [Release notes](RELEASE_NOTES.md) — shipped changes to the app.
- [Microphone pitch-detection task](tasks/tone-detection-roadmap.md) — current constraints, completed work, and validation criteria.
- [Playback synchronization task](tasks/playback-synchronization.md) — high-priority work to align visual progress, tones, and rhythm.
- [Audio transcription pitch-detection task](tasks/audio-transcription-pitch-detection.md) — current behavior and planned accuracy work.
- [Record/replay implementation scope](tasks/player-recording-replay.md) — completed scope and its timing/retention boundary.
- [Solo-audio screening CLI scope](tasks/solo-audio-screening.md) — prototype labels, evidence, thresholds, and review limits.
- [Solo-audio classifier training](tasks/solo-audio-classifier.md) — future shakuhachi-specific model and rights-cleared data scope.

## For contributors

See the repository [README](../README.md) for build prerequisites and commands. Keep documentation aligned with the implementation; contributor guidance is in [AGENTS.md](../AGENTS.md). Agent workflows are available for [Diátaxis documentation](../.agents/skills/diataxis-documentation/SKILL.md) and [roadmap execution](../.agents/skills/execution/SKILL.md).
