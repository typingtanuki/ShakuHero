---

id: "play-notation-file"
title: "How to play a notation file on desktop"
revision: 4
trailingNewlines: 0
description: "Explains desktop notation playback, recommended and overridden flute lengths, and lossless source timing."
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

   Quote the property value if the path contains spaces. Playback uses the song’s recommended length when present, otherwise 1.8 shaku (`L_1_8`). An explicit length overrides the recommendation. The CLI prints the song title and selected length before playback.

2. To select another flute length, add `-Plength` with a supported numeric value or enum name. For example:

   ```bash
   ./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Plength=1.6
   ```

   `-Plength=L_1_6` selects the same length. Supported lengths are 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.3, 2.4, 2.6, and 2.8 shaku.

3. To use the shakuhachi sound model instead of the default desktop tone generator, add `-Prealistic=true`:

   ```bash
   ./gradlew :composeApp:playNotation -PnotationFile=/path/to/song.txt -Prealistic=true
   ```

## Note and rest duration

Notation durations use sixteenth-note units. Four units make one quarter note; at `BPM`, one unit lasts `15,000 / BPM` milliseconds (so four units last 750 ms at 80 BPM). A text-notation note starts at four units, each `|` halves the current duration while it exceeds one unit, and another bar at one unit is invalid. Each `-` adds four units. Playback uses the song tempo when present and 80 BPM otherwise. Rests stop the tone while their written duration elapses. For song data with a `breathPause` marker, the desktop CLI shortens the preceding sound by one unit when its written slot exceeds one. It processes the zero-duration marker without waiting for the remaining slot, so the next sound can begin before its stored onset; the stored onset itself does not change.

Audio CLI exports retain measured note/rest milliseconds and source leading silence in their lossless song header; playback honors those instead of approximating the performance from its sixteenth grid. The following readable notation is only a preview: editing it does not change the authoritative song JSON. Plain handwritten notation has no measured timing and continues to use its encoded grid. See [lossless audio exports](../reference/audio-to-notation-conversion.md#lossless-cli-exports-and-review-diagnostics) for provenance and review limits.

## Verify playback

The task should print `Playing <title> on a <length> shakuhachi` and play the parsed notes. Rests remain silent for their encoded duration; phrase-end markers stop the tone.

## Troubleshooting

- A missing or unreadable file, invalid notation, or unsupported length causes a nonzero task result and an error message. Check the file path and use one of the supported lengths above.
- Gradle must run the desktop target; this task does not install or control the Android app.

See [Command-line interfaces](../reference/cli.md) for the direct CLI options and the audio transcription tools.
