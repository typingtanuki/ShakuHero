---

id: "architecture"
title: "ShakuHero architecture"
revision: 14
trailingNewlines: 0
description: "Application boundaries and data flows, including isolated temporary annotation review trials."
quadrant: explanation
---

# ShakuHero architecture

## Overview

ShakuHero is a Kotlin Multiplatform practice application for Android and JVM desktop. Compose UI and ViewModels use shared song, pitch, notation, MIDI, and audio-analysis code; platform adapters provide device audio, tone output, file access, and storage. The documented workflows run locally and do not depend on a network service.

## System context

```mermaid
flowchart TB
    classDef person fill:#08427B,stroke:#073B6E,color:#FFFFFF;
    classDef internalSystem fill:#1168BD,stroke:#0F5DAA,color:#FFFFFF;
    classDef externalSystem fill:#999999,stroke:#888888,color:#FFFFFF;
    classDef boundary fill:none,stroke:#444444,stroke-dasharray: 5 5,color:#444444;

    player["Player<br/>Tunes a shakuhachi and practices songs"]:::person
    subgraph ShakuHero_Boundary["ShakuHero system"]
        shakuHero["ShakuHero<br/>Android and desktop practice application"]:::internalSystem
    end
    microphone["Device microphone<br/>Tuner and pitch-matching input"]:::externalSystem
    files["Local files<br/>MIDI, WAV, or MP3"]:::externalSystem
    shareTargets["Share targets<br/>Android apps or desktop clipboard"]:::externalSystem
    player -->|Uses| shakuHero
    shakuHero -->|Captures audio with permission| microphone
    player -->|Selects a song or recording| files
    shakuHero -->|Reads selected file| files
    shakuHero -->|Exports portable song text| shareTargets
    class ShakuHero_Boundary boundary;
```

ShakuHero is a Kotlin Multiplatform practice app targeting Android and JVM desktop. Its practice workflows do not require a network service. iOS is not a current target.

## Application containers

```mermaid
flowchart TB
    classDef person fill:#08427B,stroke:#073B6E,color:#FFFFFF;
    classDef container fill:#438DD5,stroke:#3C7FC0,color:#FFFFFF;
    classDef externalSystem fill:#999999,stroke:#888888,color:#FFFFFF;
    classDef boundary fill:none,stroke:#444444,stroke-dasharray: 5 5,color:#444444;

    player["Player<br/>Uses the app"]:::person
    subgraph app["ShakuHero application"]
        direction TB
        ui["Compose UI<br/>Kotlin Multiplatform Compose<br/>Screens, song cards, tuner, notation displays"]:::container
        vm["ViewModels<br/>Kotlin, StateFlow, coroutines<br/>Screen state, selection, playback, listening workflows"]:::container
        shared["Shared domain and data<br/>Kotlin<br/>Song/pitch models, parsers, MIDI conversion, notation, audio analysis"]:::container
        platform["Platform adapters<br/>Android and JVM<br/>Microphone, tone output, files/resources, preferences, saved songs, sharing"]:::container
    end
    microphone["Device microphone<br/>Audio input"]:::externalSystem
    localFiles["Local files and app storage<br/>Imports, bundled MIDI, saved songs, learner takes"]:::externalSystem
    shareTargets["Share targets<br/>Android apps or desktop clipboard"]:::externalSystem
    player -->|Interacts with| ui
    ui -->|Sends actions and observes StateFlow| vm
    vm -->|Uses| shared
    vm -->|Uses injected interfaces| platform
    platform -->|Captures samples| microphone
    platform -->|Reads imports/resources and stores songs and takes| localFiles
    platform -->|Shares portable song text| shareTargets
    shared -->|Uses shared interfaces implemented by| platform
    class app boundary;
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
- User-saved songs are stored through `SavedSongStorage`. Sharing uses a versioned notation-text representation; Android opens the native chooser and desktop copies the text to the system clipboard.

MIDI conversion and audio transcription are approximations, not preservation of arbitrary source arrangements. Transcribed notes retain measured durations for playback; displayed notation uses simplified timing.

### Temporary annotation review trials

The Tools review-trial route hosts a separately keyed annotation ViewModel with packaged synthetic source audio and seeded timelines. The same editor runs Basic and Assisted control sets, records active-time/touch measurements, and scores correction and exact undo against immutable synthetic references. The trial bypasses transcription, never writes normal draft/song storage, and exports memory-only results to the clipboard. It pauses with the app lifecycle; a process restart discards the session. This measures editing usability, not transcription accuracy. See [the trial protocol and controls](../reference/got-audio-annotation.md#temporary-on-device-review-trial).

### Notation rendering

`NotationSettings` selects glyphs, register labels, timing marks, card sizing, and layout. Shared converters provide note and register labels; Compose components render Kinko-style cards, the Fuhou/Chikuho preset, dynamic practice notation, or a Western-staff-inspired view. Preset names do not imply complete fidelity to a particular school score convention; see [Notation fidelity](../reference/notation-fidelity.md).

## State, dependencies, and verification

ViewModels own mutable screen state and expose read-only flows. Preferences, audio capture/playback, and file readers are injected through shared interfaces so platform APIs stay outside common business logic. Shared tests live under `composeApp/src/commonTest`; they cover selected parser, pitch, MIDI, audio, measure, and ViewModel behavior. Passing shared tests does not establish equivalent real-device audio behavior on Android and desktop. See [Build and test ShakuHero](../how-tos/build-and-test.md).

## Current boundaries

- MIDI conversion selects a monophonic line and quantizes durations.
- Audio transcription and pitch matching depend on recording quality and selected theoretical flute length.
- Notation views support a limited note vocabulary and simplified timing/fingering displays.
- Microphone capture and generated audio behavior depend on platform implementation and hardware.
