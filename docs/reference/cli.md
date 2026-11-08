---

id: "cli"
title: "Command-line interfaces"
revision: 1
trailingNewlines: 0
quadrant: reference
---

# Command-line interfaces

This reference documents the desktop audio transcription and notation playback tools, plus the developer task that generates the bundled song catalog. The Android and desktop apps are primarily operated through their UI; there is no separate end-user CLI for controlling the app.

## End-user audio transcription CLI

Run the desktop Gradle task with an input file:

```bash
./gradlew :composeApp:transcribe -PaudioFile=/path/to/recording.wav
```

The `file` project property is an alias for `audioFile`. Optional Gradle properties:

| Property | Meaning |
|---|---|
| `bpm` | Supply a tempo from 40 through 120 BPM. Without it, the CLI estimates tempo and uses 80 BPM when confidence is low. |
| `length` | Shakuhachi length enum, for example `L_1_8`; defaults to `L_1_8` (1.8 shaku). |

Example:

```bash
./gradlew :composeApp:transcribe -PaudioFile=recording.mp3 -Pbpm=90 -Plength=L_1_8
```

The CLI supports JVM WAV and MP3 decoding and prints detected notes as a Kinko-style notation string to standard output. Decode failures or recordings with no detected notes produce an error on standard error. The direct `TranscribeCli` entry point also accepts `<audio-file>`, `--bpm <int>`, `--length <ShakuhachiLength>`, and `--help`/`-h`; BPM values outside 40–120 are rejected. Its help path prints usage and exits with status 1.

## Desktop notation playback

The `play-notation` CLI parses a notation text file and plays its notes using desktop audio. Run it through the Gradle task:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt
```

The default flute length is 1.8 shaku (`L_1_8`). Select another length with `-Plength`, using either a numeric value such as `1.6` or an enum name such as `L_1_6`:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Plength=1.6
```

Supported lengths: 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.3, 2.4, 2.6, and 2.8 shaku. The direct CLI accepts `--length <shaku>` and `--realistic`; the Gradle property `-Prealistic=true` passes the latter option. `--help` and `-h` print usage and identify the 1.8 default. Playback uses a song tempo when present, otherwise 80 BPM. An unreadable or invalid notation file, unsupported length, or playback failure reports an error and exits nonzero. See [How to play a notation file on desktop](../how-tos/play-notation-file.md).

## Developer build-time generator

`./gradlew :composeApp:generateBundledSongs` converts supported bundled MIDI resources into the runtime song catalog under the build directory. The Gradle task calls `GenerateBundledSongsCli` with one output-file path; this generator is a build implementation detail, not an end-user interface.

## Other CLIs

No separate Android app-control CLI is provided. Standard Gradle build and test tasks are not app runtime interfaces.
