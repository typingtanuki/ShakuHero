---

id: "data-models"
title: "Data models"
revision: 1
trailingNewlines: 0
quadrant: reference
---

# Data models

ShakuHero uses shared Kotlin models in `composeApp/src/commonMain/kotlin/com/shaku/hero/data` and related packages. There is no relational database schema or network API schema; app data is stored through platform adapters.

## Songs

`ShakuhachiSong` contains an identifier, title, note events, difficulty, time signature, and optional tempo/time-signature changes. Optional source timing (`KinkoScoreTiming`) is separate from note durations. Printed-score imports may store a `sourceScoreImageRef` for their app-local source image and `scoreAudioAlignment` entries mapping score event indexes to audio event indexes, confidence, and manual-correction status. Note events carry pitch/register and playback properties. See [notation conversion](notation-conversion.md), [MIDI technical details](midi-technical-details.md), and [time signatures](time-signatures.md).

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
