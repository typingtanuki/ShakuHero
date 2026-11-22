---

id: "data-models"
title: "Data models"
revision: 6
trailingNewlines: 1
description: "Shared song, provenance, temporary review-trial, performance-take, preference and calibration models with storage boundaries."
quadrant: reference
---

# Data models

ShakuHero uses shared Kotlin models in `composeApp/src/commonMain/kotlin/com/shaku/hero/data` and related packages. There is no relational database schema or network API schema; app data is stored through platform adapters.

## Songs

`ShakuhachiSong` contains an identifier, title, note events, difficulty, time signature, and optional tempo/time-signature changes. Optional source timing (`KinkoScoreTiming`) is separate from note durations. Note events carry pitch/register and playback properties. See [notation conversion](notation-conversion.md), [MIDI technical details](midi-technical-details.md), and [time signatures](time-signatures.md).

### Transcription provenance

Optional `transcriptionDiagnostics` is a generation-time snapshot retained by lossless song exports. It records source and packaged-generator hashes, normalized options, raw tempo and length ambiguity, source offset, playability shift and untransposed pitch intervals. Structural event flags remain separate from detector-support metrics and do not represent human votes or calibrated accuracy. Subsequent song edits do not recompute that snapshot. Note events separately retain measured milliseconds and per-event support. See [lossless CLI exports](audio-to-notation-conversion.md#lossless-cli-exports-and-review-diagnostics).

### Song catalog metadata

The song model also carries optional catalog and version metadata:

| Field | Meaning |
|---|---|
| `versionLabel` | Track or instrument label used to distinguish versions with the same title. Repeated labels for one title receive a numeric suffix in the bundled catalog. |
| `japaneseTitle` | Japanese title when supplied by the catalog; included in song-list search. |
| `catalog` | Source collection or repertoire catalog when known. |
| `school` | School label when identified from the catalog metadata. |
| `century` | Historical period or date supplied by the catalog. |
| `artist` | Composer, arranger, or attribution when known. |
| `history` | Optional historical or descriptive context. |

Bundled MIDI metadata is read at build time from the repository file `shakuhachi_and_catalog_tunes_v2.csv` by `generateBundledSongs`. The generated runtime catalog includes English and Japanese titles, catalog, century, and artist/composer values. Blank or `Unknown` artist values are omitted. A school label is derived only when the catalog name begins with `Kinko-ryū`; the app does not infer other schools. The UI shows available school, catalog, artist, and century values on song rows and uses metadata for search and catalog/school filters. See [UI reference](ui-reference.md).

`SongSource` distinguishes bundled catalog songs from imported notation-catalog songs. User-saved songs are stored separately through the platform adapters. Bundled titles with multiple versions appear as one title row with the lowest version difficulty; the version selector retains each selected version model and its metadata.

## Learner performance takes

`PerformanceTake` stores mono PCM samples as 16-bit values, the sample rate, the song identifier, and the note index and within-note progress where recording began. Android and desktop store one take per song in app-local storage; each recording is limited to five minutes. It remains in app storage until deleted or replaced. Android system backup may retain a copy according to the device backup settings. See [record and replay](../how-tos/record-and-replay-take.md).

## Preferences and local songs

Preferences use shared interfaces with platform-specific implementations. User-saved songs are stored as song models by the Android and desktop adapters. See [configuration](configuration.md) and [MIDI technical details](midi-technical-details.md) for related model behavior.

`InstrumentPitchCalibration` stores a measured pitch center and accepted range as cents relative to the existing target, keyed by note, shakuhachi length, and register. It applies only to that exact combination; uncalibrated combinations retain equal-tempered or existing school-specific fallbacks. Android DataStore and desktop preferences persist the calibration.

## Temporary review-trial state

`ReviewTrialState` and `ReviewTrialResult` hold the same-build synthetic review protocol, run order, monotonic active-time segments, recorded touch count, correction/undo verdicts and boundary-error diagnostics. `AnnotationViewModel.reviewTrialState` exposes the current in-memory session. Three packaged audio clips and immutable seed/reference timelines are separate from user drafts. Sessions pause on backgrounding and require explicit resume; CSV copying is the only result export. They are not persisted across process death and are not human transcription labels. See [the on-device review trial](got-audio-annotation.md#temporary-on-device-review-trial).
