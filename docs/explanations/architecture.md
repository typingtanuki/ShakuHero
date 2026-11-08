---

id: "architecture"
title: "ShakuHero architecture"
revision: 2
trailingNewlines: 0
quadrant: explanation
---

# ShakuHero architecture

## System context

```mermaid
C4Context
  title ShakuHero system context
  Person(player, "Player", "Tunes a shakuhachi and practices songs")
  System(shakuHero, "ShakuHero", "Android and desktop practice application")
  System_Ext(microphone, "Device microphone", "Audio input for tuner and pitch matching")
  System_Ext(files, "Local files", "MIDI, WAV, MP3, or printed score images selected for import")
  System_Ext(shareTargets, "Share targets", "Android apps or the desktop clipboard")
  Rel(player, shakuHero, "Uses")
  Rel(shakuHero, microphone, "Captures audio with permission")
  Rel(player, files, "Selects a song, recording, or score image")
  Rel(shakuHero, files, "Reads selected file")
  Rel(shakuHero, shareTargets, "Exports portable song text")
```

ShakuHero is a Kotlin Multiplatform practice app targeting Android and JVM desktop. Its practice workflows do not require a network service. iOS is not a current target.

## Application containers

```mermaid
C4Container
  title ShakuHero application containers
  Person(player, "Player", "Uses the app")
  System_Boundary(app, "ShakuHero application") {
    Container(ui, "Compose UI", "Kotlin Multiplatform Compose", "Screens, song cards, tuner, and notation displays")
    Container(vm, "ViewModels", "Kotlin, StateFlow, coroutines", "Owns screen state, selection, playback, and listening workflows")
    Container(shared, "Shared domain and data", "Kotlin", "Song/pitch models, parsers, MIDI conversion, notation, and audio analysis")
    Container(platform, "Platform adapters", "Android and JVM", "Microphone capture, tone output, file/resource readers, preferences, saved-song storage, and sharing")
  }
  System_Ext(microphone, "Device microphone", "Audio input")
  System_Ext(localFiles, "Local files and app storage", "Selected imports, bundled MIDI, saved songs, score images, and learner takes")
  System_Ext(shareTargets, "Share targets", "Android apps or the desktop clipboard")
  Rel(player, ui, "Interacts with")
  Rel(ui, vm, "Sends actions and observes StateFlow")
  Rel(vm, shared, "Uses")
  Rel(vm, platform, "Uses injected interfaces")
  Rel(platform, microphone, "Captures samples")
  Rel(platform, localFiles, "Reads imports/resources and stores songs, score images, and takes")
  Rel(platform, shareTargets, "Shares portable song text")
  Rel(shared, platform, "Uses shared interfaces implemented by platform adapters")
```

The platform boundary is implemented in `androidMain` and `jvmMain`; Koin combines platform bindings with the common module. `androidApp` hosts Android and `composeApp` contains the shared application module.

## Main data flows

### Tuner

1. `TunerViewModel` starts the injected `AudioCapture` and receives sample buffers.
2. `YinPitchDetector` estimates pitch and confidence over an 80–2500 Hz search range; the tuner requests 1024-sample capture blocks and analyzes each block.
3. `ShakuhachiPitchDatabase` finds a nearby target for the selected length and register.
4. The ViewModel publishes state through `StateFlow`, which the Compose screen renders.

General tuner targets are theoretical equal-tempered pitches. Meri and dai-meri use shared one- and two-semitone shifts across notation presets. A separate Tozan calibration profile stores optional measured pitch centers and observed ranges by base note, modifier, and register; Hero and Challenge use saved targets to override those defaults. Kari still requires a Tozan calibration. Profiles are persisted through platform preference adapters.

### Hero and Challenge practice

`HeroViewModel` and `ChallengeViewModel` own song selection, playback, microphone matching, and progress. `TonePlayer` produces guide tones. Expected-note matching uses `GoertzelNoteDetector`, separately from the general-purpose tuner pitch detector. The ViewModels expose screen state as `StateFlow` to shared Compose UI.

Hero recording attaches a sample observer to the existing `AudioCapture` stream, so pitch matching and recording do not create competing microphone sessions. A bounded common recorder converts captured samples into a mono 16-bit take and stores the score note/progress offset. Android and JVM storage adapters persist one take per song in app-private files. During replay, platform tone players mix the take samples with generated guide audio; guide timing is scaled to the take duration while recorded samples remain unchanged. The score and source song are not rewritten.

### Song inputs and sharing

- Bundled MIDI resources are converted by the `generateBundledSongs` build task into a serialized song catalog; runtime selection loads that catalog. User-selected MIDI files are parsed and converted at runtime.
- WAV/MP3 imports are streamed through the platform `AudioFileReader` and analyzed by `FluteTranscriptionEngine`; transcription opens in a notation review editor before practice.
- Manual notation text is parsed by `SongNotationParser`; valid text can be loaded into the normal song-selection and playback path.
- Printed-score OCR uses a bundled Japanese vertical model and supports vertical printed Kinko-kana. It retains the source image in app-private storage and does not infer score rhythm.
- A reviewed score can be aligned with a WAV/MP3 recording. Matching estimates are editable before measured durations are applied.
- User-saved songs are stored through `SavedSongStorage`. Sharing uses a versioned notation-text representation; Android opens the native chooser and desktop copies the text to the system clipboard.

MIDI conversion and audio transcription are approximations, not preservation of arbitrary source arrangements. Transcribed notes retain measured durations for playback; displayed notation uses simplified timing.

### Notation rendering

`NotationSettings` selects glyphs, register labels, timing marks, card sizing, and layout. Shared converters provide note and register labels; Compose components render Kinko-style cards, the Fuhou/Chikuho preset, dynamic practice notation, or a Western-staff-inspired view. Preset names do not imply complete fidelity to a particular school score convention; see [Notation fidelity](../reference/notation-fidelity.md).

## State, dependencies, and verification

ViewModels own mutable screen state and expose read-only flows. Preferences, audio capture/playback, and file readers are injected through shared interfaces so platform APIs stay outside common business logic. Shared tests live under `composeApp/src/commonTest`; they cover selected parser, pitch, MIDI, audio, measure, and ViewModel behavior. Passing shared tests does not establish equivalent real-device audio behavior on Android and desktop. See [Build and test ShakuHero](../how-tos/build-and-test.md).

## Current boundaries

- MIDI conversion selects a monophonic line and quantizes durations.
- Audio transcription and pitch matching depend on recording quality and selected theoretical flute length.
- Notation views support a limited note vocabulary and simplified timing/fingering displays.
- Microphone capture and generated audio behavior depend on platform implementation and hardware.
