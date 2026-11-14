---

id: "got-audio-annotation"
title: "GOT audio annotation editor"
revision: 4
trailingNewlines: 0
description: "Controls, note editing, and session limits for the bundled GOT spectrogram annotation editor."
quadrant: reference
---

# GOT audio annotation editor

The main menu opens an annotation editor for Lament of the Storm, Shadows in the Fog, and The Sun Warm Embrace. On Android the editor requests landscape orientation and restores the previous orientation when it closes.

## Analysis view

The editor analyzes each bundled recording with the offline pYIN transcription pipeline and displays a spectrogram above the corresponding detected-note timeline. The chart is divided into 12-second rows so long recordings fit the screen. Note labels include shakuhachi register when the event is wide enough to display them. Transcription selects a shakuhachi length automatically from pitch-table fit, using 1.8 shaku as the preferred length when fits tie; the editor has no length control. Transcription uses the app default of 80 BPM.

The transcription pipeline trims leading silence from the note sequence, so the editor restores the detected lead-in as a REST timeline event. This keeps detected note boundaries and generated-note playback aligned with the recording and spectrogram without treating the silence as a pitched note.

Each 12-second recording row is followed by a sound-model spectrogram synthesized from the current note timeline at 22,050 Hz. It uses the same row time range and playback head for visual comparison, and regenerates after note or boundary edits. It is a sound-model output, not a validated physical shakuhachi simulation.

## Playback

- **Play** and **Pause** control the source recording; **Stop** returns to its start.
- The time slider seeks through the source recording.
- **Play generated notes in sync** overlays the detected notes using the source playback position as the shared clock.

## Editing

- Tap **Add boundary**, then tap within a note region to split it. Splits closer than 50 ms to either end are ignored.
- Tap an existing boundary to merge the neighboring regions. The merged region keeps the left-hand pitch.
- Tap a note region to choose another shakuhachi pitch/register or REST.

Edits are held in memory only. They are not saved to user songs or written to bundled GOT notation files.
