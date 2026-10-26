# Data models

ShakuHero uses shared Kotlin models in `composeApp/src/commonMain/kotlin/com/shaku/hero/data` and related packages. There is no relational database schema or network API schema; app data is stored through platform adapters.

## Songs

`ShakuhachiSong` contains an identifier, title, note events, difficulty, time signature and optional tempo/time-signature changes. Optional source timing (`KinkoScoreTiming`) is separate from note durations. Note events carry pitch/register and playback properties. See [notation conversion](notation-conversion.md), [MIDI technical details](midi-technical-details.md), and [time signatures](time-signatures.md).

## Practice history

A `PracticeSession` stores a song title, completion timestamp, duration, tempo, and optional per-note accuracy values. A `PracticeGoal` stores a target number of minutes and a daily or weekly period. History is local and does not contain microphone audio. See [advanced practice features](../how-to/use-advanced-practice-features.md).

## Preferences and local songs

Preferences use shared interfaces with platform-specific implementations. User-saved songs are stored as song models by the Android and desktop adapters. See [configuration](configuration.md) and [MIDI technical details](midi-technical-details.md) for related model behavior.
