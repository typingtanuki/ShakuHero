---

id: "cli"
title: "Command-line interfaces"
revision: 6
trailingNewlines: 0
quadrant: reference
---

# Command-line interfaces

This reference documents the desktop audio/MIDI transcription and notation playback tools, plus the developer task that generates the bundled song catalog. The Android and desktop apps are primarily operated through their UI; there is no separate end-user CLI for controlling the app.

## End-user audio and MIDI transcription CLI

Run the desktop Gradle task with input and output paths:

```bash
./gradlew :composeApp:transcribe -PaudioFile=/path/to/recording.wav -PoutputFile=/path/to/notation.txt
```

The `file` project property is an alias for `audioFile`. Supported input formats are WAV, MP3, MIDI (`.mid`), and MIDI (`.midi`). For WAV/MP3, the CLI estimates tempo and uses 80 BPM when confidence is low, or accepts an explicit tempo from 40 through 120 BPM. Audio transcription defaults to 1.8 shaku (`L_1_8`); `length` selects a `ShakuhachiLength` enum. MIDI conversion uses tempo stored in the file and chooses its best-fitting supported length.

| Gradle property | Meaning |
|---|---|
| `audioFile` | Input WAV, MP3, or MIDI file. `file` is an alias. |
| `outputFile` | Required output notation-text path. |
| `bpm` | Audio transcription tempo from 40 through 120 BPM; without it, tempo is estimated and low-confidence estimates fall back to 80 BPM. Not used for MIDI timing. |
| `length` | Audio transcription shakuhachi length enum, for example `L_1_8`; defaults to `L_1_8`. MIDI conversion selects its best-fitting length. |
| `school` | Set the `school` notation metadata field. |
| `song` | Set the English song title. |
| `songJapanese` | Set the Japanese song title. |
| `history` | Set the history text. |
| `catalog` | Set the catalog name. |
| `century` | Set the century or period. |
| `artist` | Set the artist/composer. |
| `disableVolume` | When `true`, omit starting-volume levels and fade/crescendo markers. |
| `multiPass` | When `true`, run the finer pitch pass to recover supported short passing notes. Audio only. |

Example metadata properties:

```bash
./gradlew :composeApp:transcribe -PaudioFile=recording.wav -PoutputFile=notation.txt \
  -Pschool=Kinko-ryū -Psong="Misty Sea" -PsongJapanese=霧海箎 \
  -Phistory=notes -Pcatalog=Kinko-Honkyoku -Pcentury=Edo-period -Partist=Anonymous
```

The direct `TranscribeCli` entry point takes `<input-file> <notation-output-file>` and accepts `--bpm <int>`, `--length <ShakuhachiLength>`, `--multi-pass`, `--disable-volume`, and `--help`/`-h`. Metadata options map to the same header fields: `--school`, `--song`, `--song-japanese`, `--history`, `--catalog`, `--century`, and `--artist`. Quote arguments with spaces or newlines for the shell. The `TranscribeCli` usage text currently omits some accepted metadata options.

For MIDI input, explicitly supplied metadata overrides matching converted-song fields; fields omitted from the command retain MIDI metadata. Audio has no source-song metadata, so only supplied values are written. Metadata values containing newlines, carriage returns, or leading/trailing whitespace are JSON-quoted in the notation header. See [notation metadata front matter](shakuhachi-notation.md#metadata-front-matter) for the format, supported keys, and export behavior.

The CLI writes Kinko-style notation text to the requested output file. Audio decode failures, invalid arguments, or write errors report an error on standard error; audio confidence below 80% returns a nonzero status after writing the transcription. MIDI conversion reports detector confidence as not applicable.

## Desktop notation playback

The `play-notation` CLI parses a notation text file and plays its notes using desktop audio. Run it through the Gradle task:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt
```

The default flute length is 1.8 shaku (`L_1_8`). Select another length with `-Plength`, using either a numeric value such as `1.6` or an enum name such as `L_1_6`:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Plength=1.6
```

Supported lengths: 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.3, 2.4, 2.6, and 2.8 shaku. The direct CLI accepts `--length <shaku>` and `--realistic`; the Gradle property `-Prealistic=true` passes the latter option. `--help` and `-h` print usage and identify the 1.8 default. Playback uses a song tempo when present, otherwise 80 BPM. Four sixteenth-note units make one quarter note; at `BPM`, each unit lasts `15,000 / BPM` milliseconds (750 ms for four units at 80 BPM). The notation grammar starts notes at four units, `|` halves the current duration while it is greater than one unit; another bar at one unit is invalid. Each `-` adds four units. Notes and rests are timed from their encoded durations; a rest stops the tone for that span. For song data with a `breathPause` marker, the desktop CLI shortens the preceding sound by one unit when its written slot exceeds one. It processes the zero-duration marker without waiting for the remaining slot, so the next sound can begin before its stored onset; the stored onset itself does not change. An unreadable or invalid notation file, unsupported length, or playback failure reports an error and exits nonzero. See [How to play a notation file on desktop](../how-tos/play-notation-file.md) and the [notation duration reference](shakuhachi-notation.md#duration-units).

## Developer build-time generator

`./gradlew :composeApp:generateBundledSongs` converts supported bundled MIDI resources into the runtime song catalog under the build directory. The Gradle task calls `GenerateBundledSongsCli` with one output-file path; this generator is a build implementation detail, not an end-user interface.

## Other CLIs

No separate Android app-control CLI is provided. Standard Gradle build and test tasks are not app runtime interfaces.
