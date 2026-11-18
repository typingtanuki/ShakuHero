---

id: "got-audio-annotation"
title: "Audio annotation editor"
revision: 16
trailingNewlines: 0
description: "Controls, note editing, report sharing, and session limits for bundled GOT and Taizan-ha solo shakuhachi recordings."
quadrant: reference
---

# Audio annotation editor

The main menu opens an annotation editor for the three GOT songs Lament of the Storm, Shadows in the Fog, and The Sun Warm Embrace, plus the Taizan-ha solo shakuhachi recordings San-ya, Asuka Reibo, and Taki Ochi. On Android the editor requests landscape orientation and restores the previous orientation when it closes.

## Analysis view

The editor analyzes each bundled recording with the offline pYIN transcription pipeline and shows a 160 dp spectrogram chart for each 12-second row. Automatic transcription events are drawn over the upper half; human-validated score notation appears in the lower half when available. Note fills are lightly translucent, and note labels are white with a black shadow. The lower reference lane is read-only; note edits and boundary taps apply only to the upper lane. Timeline labels include shakuhachi register when the event is wide enough to display them. The **Previous** and **Next** controls select every event in order; the selected event label includes its pitch/register or REST. Transcription selects a shakuhachi length automatically from pitch-table fit, using 1.8 shaku as the preferred length when fits tie. After analysis, the **Shakuhachi length** selector lets the reviewer choose another supported length; this changes generated-note pitch lookup and the sound-model comparison, not the detected note events or source transcription. Transcription uses the app default of 80 BPM.

The transcription pipeline trims leading silence from the note sequence, so the editor restores the detected lead-in as a REST timeline event. This keeps detected note boundaries and generated-note playback aligned with the recording and spectrogram without treating the silence as a pitched note.

The sound-model spectrogram is synthesized from the current note timeline at 22,050 Hz and compared with source-audio energy in the same chart. It shares the 12-second row time range and playback head, and regenerates after note, length, or boundary edits. It is a sound-model output, not a validated physical shakuhachi simulation.

## Playback

- **Play** and **Pause** control the source recording; **Stop** returns to its start.
- The time slider seeks through the source recording.
- **Play generated notes in sync** overlays the detected notes using the source playback position as the shared clock.

## Editing

- Use **Previous** and **Next** to select any event. They are keyboard-focusable and have event-specific screen-reader labels; the selected event label identifies the current event even when its canvas label is hidden because it is narrow.
- **Edit** opens separate **Register** and **Note** selectors. A REST event can be changed into a pitched note; REST is not a selectable pitch.
- **Split** divides the selected event at its midpoint when both resulting segments are at least 50 ms long. After a successful split, selection moves to the right-hand segment. For a precise touch split, tap **Add boundary**, then tap within a note region. Splits closer than 50 ms to either end are ignored.
- **Merge** joins the selected event with its preceding event. The merged region keeps the left-hand pitch, and selection stays on the surviving left-hand event. This also provides a keyboard and screen-reader action for merging a boundary.
- **Delete note** removes a pitched event and extends the immediately preceding event through its end time. The preceding event keeps its pitch, or remains REST. The first event cannot be deleted because there is no preceding event to extend; REST events cannot be deleted with this control.

## Sharing timing and note data

Tap **Text report** to open a selectable, scrollable text report for the currently selected recording and edited timeline. It includes the song title, shakuhachi length, tempo, event count, and one row per event with its index, start and end times in seconds, duration in milliseconds, note/register or REST, and written sixteenth-note duration where applicable. **Copy report** places the complete report on the clipboard; the report can then be pasted into feedback or another app. The report reflects current in-memory edits and is not saved with the song.

Edits are held in memory only. They are not saved to user songs or written to bundled recording or notation assets.

For pitch identity ambiguity and manual review, see [Reviewing acoustic pitch identity](got-audio-annotation/pitch-identity-review.md).
