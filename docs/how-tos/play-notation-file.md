---

id: "play-notation-file"
title: "How to play a notation file on desktop"
revision: 1
trailingNewlines: 0
quadrant: how_to
---

# How to play a notation file on desktop

## Goal

Replay a text notation file through the desktop tone generator and optionally choose the shakuhachi length.

## Prerequisites

- JDK 25 and the project Gradle wrapper.
- A notation text file accepted by the app notation parser.

## Play the file

1. From the repository root, run the desktop playback task with the file path:

   ```bash
   ./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt
   ```

   Quote the property value if the path contains spaces. The default length is 1.8 shaku (`L_1_8`). The CLI prints the song title and selected length before playback.

2. To select another flute length, add `-Plength` with a supported numeric value or enum name. For example:

   ```bash
   ./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Plength=1.6
   ```

   `-Plength=L_1_6` selects the same length. Supported lengths are 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.3, 2.4, 2.6, and 2.8 shaku.

3. To use the shakuhachi sound model instead of the default desktop tone generator, add `-Prealistic=true`:

   ```bash
   ./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Prealistic=true
   ```

## Verify playback

The task should print `Playing <title> on a <length> shakuhachi` and play the parsed notes. It uses the song tempo when present and 80 BPM otherwise. Rests stop the tone for their written duration; phrase-end markers stop the tone.

## Troubleshooting

- A missing or unreadable file, invalid notation, or unsupported length causes a nonzero task result and an error message. Check the file path and use one of the supported lengths above.
- Gradle must run the desktop target; this task does not install or control the Android app.

See [Command-line interfaces](../reference/cli.md) for the direct CLI options and the audio transcription tools.
