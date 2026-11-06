# Command-line interfaces

The repository has a desktop audio-transcription CLI for users and a build-time bundled-song generator for developers. The Android and desktop apps are primarily operated through their UI; there is no separate end-user CLI for controlling the app.

## End-user audio transcription CLI

Run the desktop Gradle task with an input file:

```bash
./gradlew :composeApp:transcribe -PaudioFile=/path/to/recording.wav
```

The `file` project property is an alias for `audioFile`. Optional properties:

| Property | Meaning |
|---|---|
| `bpm` | Supply a tempo from 40 through 120 BPM. Without it, the CLI estimates tempo and uses 80 BPM when confidence is low. |
| `length` | Shakuhachi length enum, for example `L_1_8`; defaults to `L_1_8`. |

Example:

```bash
./gradlew :composeApp:transcribe -PaudioFile=recording.mp3 -Pbpm=90 -Plength=L_1_8
```

The CLI supports JVM WAV and MP3 decoding and prints detected notes as a Kinko-style notation string to standard output. A failed decode or a recording with no detected notes produces an error on standard error. The direct `TranscribeCli` entry point also accepts `<audio-file>`, `--bpm <int>`, `--length <ShakuhachiLength>`, and `--help`/`-h`; BPM values outside 40–120 are rejected. The current help path prints usage and exits with status 1. The Gradle task exposes the input, BPM, and length options through the project properties above.

## Developer build-time generator

`./gradlew :composeApp:generateBundledSongs` converts supported bundled MIDI resources into the runtime song catalog under the build directory. The Gradle task calls `GenerateBundledSongsCli` with one output-file path; this generator is a build implementation detail, not an end-user interface.

## Desktop notation playback

Play a notation file with the desktop tone generator:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt
```

Pass `-Prealistic=true` to select the shakuhachi sound model. The Gradle task translates this property to the CLI's `--realistic` flag.


## Other CLIs

No separate Android app-control CLI is provided. Standard Gradle tasks documented in the repository README are build and test commands, not app runtime interfaces.
