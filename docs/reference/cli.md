---

id: "cli"
title: "Command-line interfaces"
revision: 59
trailingNewlines: 0
description: "Documents desktop audio cleaning, transcription, notation playback, and developer CLI workflows."
quadrant: reference
---

# Command-line interfaces

This reference documents desktop audio cleaning, audio/MIDI transcription, notation playback, and developer CLI tools such as bundled-song generation. The Android and desktop apps are primarily operated through their UI; there is no separate end-user CLI for controlling the app.

## End-user audio and MIDI transcription CLI

Run the desktop Gradle task with input and output paths:

```bash
./gradlew :composeApp:transcribe -PaudioFile=/path/to/recording.wav -PoutputFile=/path/to/notation.txt
```

The `file` project property aliases `audioFile`; `outputFile` is required for both input paths. Supported inputs are WAV, MP3, MIDI (`.mid`), and MIDI (`.midi`), with MIDI extensions recognized case-insensitively. For WAV/MP3, the CLI estimates tempo and uses 80 BPM when confidence is low, or accepts an explicit tempo from 40 through 120 BPM. Audio transcription defaults to automatic length selection; Gradle property `length` selects a known `ShakuhachiLength`, and the direct CLI accepts `--length` or `--auto-length`. MIDI conversion uses tempo stored in the file and chooses its best-fitting supported length.

For MIDI, use the same task and output property with a MIDI path:

```bash
./gradlew :composeApp:transcribe -PaudioFile=/path/to/song.mid -PoutputFile=/path/to/notation.txt
```

The `.midi` extension is also accepted.

| Gradle property | Meaning |
|---|---|
| `audioFile` | Required input WAV, MP3, or MIDI file. `file` is an alias. |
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
| `disableVolume` | When `true`, reset volume/expression and remove volume-curve points while preserving pitch-bend, vibrato, and other non-volume controls. |
| `lossless` | When `true`, MIDI output uses `@ShakuHeroSong/1`; defaults to readable notation. |
| `multiPass` | When `true`, run the finer pitch pass to recover supported short passing notes. Audio only. |
| `audioPreparationProfile` | Audio preparation profile: `raw` (default) or `annotation-v1`; this option applies only to WAV/MP3. |

Example metadata properties:

```bash
./gradlew :composeApp:transcribe -PaudioFile=recording.wav -PoutputFile=notation.txt \
  -Pschool=Kinko-ryū -Psong="Misty Sea" -PsongJapanese=霧海箎 \
  -Phistory=notes -Pcatalog=Kinko-Honkyoku -Pcentury=Edo-period -Partist=Anonymous
```

The direct `TranscribeCli` entry point accepts either `<input-file> <notation-output-file>` or `<input.mid> --list-tracks`. It accepts `--bpm <int>`, `--length <ShakuhachiLength>`, `--auto-length`, `--multi-pass`, `--disable-volume`, `--lossless`, `--audio-preparation <raw|annotation-v1>` (audio only; defaults to `raw`), `--track <number>`, `--list-tracks`, and `--help`/`-h`. MIDI listing does not require an output path. Metadata options map to the same header fields: `--school`, `--song`, `--song-japanese`, `--history`, `--catalog`, `--century`, and `--artist`. Quote arguments with spaces or newlines for the shell.

### Audio pitch metrics

For WAV/MP3, the CLI reports mean supported-candidate pYIN emission score per above-threshold frame and supported-pitch frame coverage. Above-threshold frames without a supported pitch contribute zero to the mean and reduce coverage. These metrics describe detector support; they are not calibrated percentages or probabilities of transcription correctness. The CLI also reports whether length inference is ambiguous and lists plausible lengths. Audio with detected notes exits successfully regardless of these metrics; no detected notes, decode failures, missing arguments, invalid option values, or output-write failures return nonzero.

### MIDI track selection and pitch-metric applicability

For MIDI input, `MidiShakuConverter` filters tracks that cannot be converted and ranks all eligible candidates by instrument family (Shakuhachi; Shamisen or Koto; brass, reed, pipe, or harmonica; synth; then other instruments), pitch-fit score, and source order. The CLI prints the full ranking with `--list-tracks` (without requiring an output path), exports the recommended first candidate by default, and `--track <number>` selects a 1-based candidate from the list. The two selection options are mutually exclusive. No suitable candidate returns nonzero; invalid files, unsupported formats, and unsuitable files have distinct errors. Valid MIDI conversion prints pYIN pitch metrics as not applicable because it does not use pitch detection; no audio metric-based exit gate applies. `--bpm` and `--length` do not change MIDI timing or selected length; the MIDI tempo and best-fitting supported length are used. `--multi-pass` is audio-only and returns nonzero if used with MIDI.

For MIDI input, explicitly supplied metadata overrides matching converted-song fields; fields omitted from the command retain MIDI metadata. Audio has no source-song metadata, so only supplied values are written. Metadata values containing newlines, carriage returns, or leading/trailing whitespace are JSON-quoted in the notation header. See [notation metadata front matter](shakuhachi-notation.md#metadata-front-matter) for the format, supported keys, and export behavior.

Audio output uses the existing `@ShakuHeroSong/1` lossless song format: authoritative JSON followed by a readable Kinko-style notation preview. It retains BPM, selected flute length, measured durations and support hints, plus source/generator SHA-256, normalized options, ambiguity, playability shift and generation-time structural flags. The generator hash is null when running unpackaged classes. Editing the preview does not alter the song. MIDI CLI output remains plain Kinko-style notation by default. Use `--lossless` or Gradle property `-Plossless=true` to emit `@ShakuHeroSong/1` JSON with a readable preview. With `--disable-volume`, volume/expression data is removed while pitch-bend, vibrato, and other non-volume expression curves remain. See [lossless exports and review diagnostics](audio-to-notation-conversion.md#lossless-cli-exports-and-review-diagnostics). An audio transcription with no detected notes leaves the notation file in place and exits nonzero; candidate score and coverage do not affect the exit code.

## Desktop notation playback

The `play-notation` CLI parses a notation text file and plays its notes using desktop audio. Run it through the Gradle task:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt
```

Playback uses the song’s recommended flute length when present, otherwise 1.8 shaku (`L_1_8`). Select another length with `-Plength`, using either a numeric value such as `1.6` or an enum name such as `L_1_6`:

```bash
./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Plength=1.6
```

Supported lengths: 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.3, 2.4, 2.6, and 2.8 shaku. The direct CLI accepts `--length <shaku>` and `--realistic`; the Gradle property `-Prealistic=true` passes the latter option. `--help` and `-h` print usage and explain the recommended-length default and explicit override. Playback uses a song tempo when present, otherwise 80 BPM. Four sixteenth-note units make one quarter note; at `BPM`, each unit lasts `15,000 / BPM` milliseconds (750 ms for four units at 80 BPM). The notation grammar starts notes at four units, `|` halves the current duration while it is greater than one unit; another bar at one unit is invalid. Each `-` adds four units. Measured note/rest milliseconds take precedence when present without a tempo map, and audio-export leading silence is retained. Otherwise notes and rests use their encoded grid durations; a rest stops the tone for that span. For song data with a `breathPause` marker, the desktop CLI shortens the preceding sound by one unit when its written slot exceeds one. It processes the zero-duration marker without waiting for the remaining slot, so the next sound can begin before its stored onset; the stored onset itself does not change. An unreadable or invalid notation file, unsupported length, or playback failure reports an error and exits nonzero. See [How to play a notation file on desktop](../how-tos/play-notation-file.md) and the [notation duration reference](shakuhachi-notation.md#duration-units).

## Desktop audio-cleaning CLI

Clean a local WAV, WAVE, or MP3 recording with the same preprocessing used for annotation imports:

```bash
./gradlew :composeApp:cleanAudio \\
  -PaudioFile=/path/to/recording.mp3 \\
  -PcleanedAudioFile=/path/to/recording-cleaned.wav
```

Both Gradle properties are required. The command downmixes decoded audio to mono and writes 16-bit PCM WAV at the decoded source sample rate. It preserves sample count and source-time alignment by silencing low-level leading/trailing blanks with padding instead of deleting frames. Input and output paths must differ; the source is never modified. A separate existing output path is replaced only after the new file has been written successfully.

The `cleanAudio` task and local annotation imports use the shared `annotation-v1` profile. It attenuates rumble below 80 Hz and hiss above 8 kHz, adaptively gates low-level noise, and normalizes toward a peak of 0.8 with a maximum gain of 24x. Edge detection is independent of the stronger soft-gate threshold so quiet notes beside louder events can remain in the analysis. The report includes the selected profile and source timing/blanking details. This conservative filter is not source separation and does not remove louder overlapping voices or music. Processing stays local. Decoded mono float samples are capped at 64 MiB; oversized inputs are rejected.

## Developer build-time generator

`./gradlew :composeApp:generateBundledSongs` converts supported bundled MIDI resources into the runtime song catalog under the build directory. The Gradle task calls `GenerateBundledSongsCli` with one output-file path; this generator is a build implementation detail, not an end-user interface.

## Other CLIs

No separate Android app-control CLI is provided. Standard Gradle build and test tasks are not app runtime interfaces.

## Source Wiki documentation CLI

The `source-wiki` developer CLI manages documentation records and renders their Markdown projections under `docs/`.

| Command | Behavior |
|---|---|
| `source-wiki review` | Lists pages whose recorded source files changed since their verification commit; a listing is a review signal, not proof of incorrect content. |
| `source-wiki audit [project-directory]` | Prints a JSON documentation report without modifying files or accessing the database. |
| `source-wiki history <page-id>` | Lists edit history for one page. |
| `source-wiki generate [output-directory]` | Renders stored Source Wiki pages as Markdown. |
| `source-wiki update [--legacy] [--dry-run] [docs-directory]` | Imports Markdown with Source Wiki frontmatter; legacy migration can be previewed with `--legacy --dry-run`. |

Inspect and edit stored content with `list`, `read`, `add`, `update-page`, and the section commands. Do not edit generated Markdown directly; use the Source Wiki commands, then regenerate.
