# ShakuHero architecture

ShakuHero is a Kotlin Multiplatform application targeting Android and JVM desktop. Compose screens, ViewModels, song models, notation conversion, pitch models, and most analysis logic are shared. Platform source sets supply audio, file, resource, preference, saved-song storage, and song-sharing integrations.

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
  Rel(shared, platform, "Depends on shared interfaces")
```

The platform boundary is implemented in `androidMain` and `jvmMain`; Koin combines those platform bindings with the common module. iOS is not a current target.

## Main data flows

### Tuner

1. `TunerViewModel` starts the injected `AudioCapture` and receives sample buffers.
2. `YinPitchDetector` estimates pitch and confidence over a broad 80–2500 Hz search range; the tuner requests 1024-sample capture blocks and analyzes each block.
3. `ShakuhachiPitchDatabase` finds a nearby target for the selected length and register.
4. The ViewModel publishes state through `StateFlow`, which the Compose screen renders.

General tuner targets are theoretical equal-tempered pitches. Meri and dai-meri use shared one- and two-semitone shifts across notation presets. A separate Tozan calibration profile stores optional measured pitch centers and observed ranges by base note, modifier, and register; Hero and Challenge use saved targets to override those defaults. Kari still requires a Tozan calibration. Profiles are persisted through the platform preference adapters.

### Hero and Challenge practice

`HeroViewModel` and `ChallengeViewModel` own song selection, playback, microphone matching, and progress. `TonePlayer` produces guide tones. The expected-note matcher (`GoertzelNoteDetector`) checks for the current target, separately from the tuner's general-purpose pitch detector. It uses a 45 ms analysis window, weighted fundamental/harmonic energy, and a YIN pitch guard. The ViewModels expose screen state as `StateFlow` to shared Compose UI.

Hero recording attaches a sample observer to the existing `AudioCapture` stream, so pitch matching and recording do not create competing microphone sessions. A bounded common recorder converts captured samples into a mono 16-bit take and stores the score note/progress offset. Android and JVM storage adapters persist one take per song in app-private files. During replay, platform tone players mix the take samples with generated guide audio; guide timing is scaled linearly to the take's duration while its recorded samples remain unchanged. The score and source song are not rewritten.

### Song inputs

- Bundled MIDI source resources are converted by the `generateBundledSongs` build task into a serialized song catalog; only that catalog is packaged, and `ShakuhachiSongDatabase` loads it at runtime.
- A user-selected MIDI file passes through `MidiParser`, `MidiTrackParser`, then `MidiShakuConverter` at runtime. Conversion searches instrument lengths using the shared note intervals; pitch fit no longer selects a notation-specific tone mapping.
- WAV/MP3 imports are streamed through the platform `AudioFileReader` and analyzed by `FluteTranscriptionEngine`; results enter the notation editor before playback.
- Manual string entry is parsed by `SongNotationParser` into preview notes on each edit; loading valid text sends the resulting song through the normal selection/playback path.
- Printed score images pass through the platform Tesseract adapter and bundled Japanese vertical model; `PrintedScoreNotationParser` orders vertical glyphs right-to-left and produces per-event confidence-marked Kinko-kana candidates. The original image is stored in app-private storage. Recognition is limited to vertical printed Kinko-kana and does not infer score rhythm.
- A user may pass a WAV or MP3 recording alongside the reviewed notes; `ScoreAudioAligner` estimates note matches, and manual corrections are retained with the song before measured durations are applied.
- MIDI imports remain directly selectable after conversion, and text entered on the String tab can still load directly through `SongNotationParser`.
- In Hero and Challenge playback, saving a song stores its model under a user-entered title through `SavedSongStorage`; Android and desktop adapters persist individual song files. Saved songs load into the Songs list and can be deleted there.
- Sharing passes a versioned lossless notation-text representation through `SongShareService`; Android opens the native chooser, while desktop copies the text to the system clipboard.

Audio imports run `TempoDetector` on a first streaming pass and pass its BPM (or the 80 BPM low-confidence fallback) into `FluteTranscriptionEngine` on a second pass. The CLI's explicit `--bpm` bypasses detection. Transcribed notes retain measured durations for playback, while notation uses sixteenth-note approximations; playback scales measured timing from the detected source BPM with the user's tempo control. MIDI conversion and audio transcription are approximations, not preservation of an arbitrary source score or arrangement.

### Notation rendering

`NotationSettings` selects glyphs, register labels, timing marks, card sizing, and layout. Shared converters provide note/register labels; Compose components render Kinko-style cards, the app's Fuhou/Chikuho preset, the dynamic practice layout, or the Western-staff-inspired view. Preset names do not imply complete fidelity to a particular school's score conventions; see [Notation fidelity](../reference/notation-fidelity.md).

## State, dependencies, and tests

ViewModels own mutable state and expose read-only flows. Preferences are provided through shared interfaces with Android and desktop implementations. Audio capture/playback and file readers are injected so platform APIs stay outside common business logic.

Shared tests live under `composeApp/src/commonTest`. They cover selected parser, pitch, MIDI, audio, measure, and ViewModel behavior; passing them does not establish equivalent real-device audio behavior on Android and desktop. See the repository [build and test commands](../../AGENTS.md).

## Current boundaries

- MIDI conversion selects a monophonic line and quantizes durations.
- Audio transcription and pitch matching depend on recording quality and selected theoretical flute length.
- Notation views support a limited note vocabulary and simplified timing/fingering displays.
- Microphone capture and generated audio behavior depend on platform implementation and hardware.
