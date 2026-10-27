# Data models

ShakuHero uses shared Kotlin models in `composeApp/src/commonMain/kotlin/com/shaku/hero/data` and related packages. There is no relational database schema or network API schema; app data is stored through platform adapters.

## Songs

`ShakuhachiSong` contains an identifier, title, note events, difficulty, time signature and optional tempo/time-signature changes. Optional source timing (`KinkoScoreTiming`) is separate from note durations. Printed-score imports may store a `sourceScoreImageRef` for their app-local source image and `scoreAudioAlignment` entries mapping score event indexes to audio event indexes, confidence, and manual-correction status. Note events carry pitch/register and playback properties. See [notation conversion](notation-conversion.md), [MIDI technical details](midi-technical-details.md), and [time signatures](time-signatures.md).

## Practice history

A `PracticeSession` stores a song title, completion timestamp, duration, tempo, and optional per-note accuracy values. A `PracticeGoal` stores a target number of minutes and a daily or weekly period. History is local and does not contain microphone audio. See [advanced practice features](../how-to/use-advanced-practice-features.md).

## Learner performance takes

A `PerformanceTake` stores mono PCM samples as 16-bit values, the sample rate, the song identifier, and the note index and within-note progress where recording began. Android and desktop store one take per song in app-local storage; each recording is limited to five minutes. The take is independent of `PracticeSession` history and remains in app storage until deleted or replaced. Android system backup may retain a copy according to the device's backup settings. See [record and replay](../how-to/record-and-replay-take.md).

## Preferences and local songs

Preferences use shared interfaces with platform-specific implementations. User-saved songs are stored as song models by the Android and desktop adapters. See [configuration](configuration.md) and [MIDI technical details](midi-technical-details.md) for related model behavior.

`InstrumentPitchCalibration` stores a measured pitch center and accepted range as cents relative to the existing target, keyed by note, shakuhachi length, and register. It applies only to that exact combination; uncalibrated combinations retain equal-tempered or existing school-specific fallbacks. Android DataStore and desktop preferences persist the calibration.
