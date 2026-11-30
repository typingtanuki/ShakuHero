---

id: "got-audio-annotation"
title: "Audio annotation editor"
revision: 65
trailingNewlines: 0
description: "Documents normal annotation playback, editing, source timing, human reference lanes and sharing."
quadrant: reference
---

# Audio annotation editor

**Tools → Annotation** opens the shared song picker, limited to songs with an annotation recording. Use its usual search, filters, and alphabetical index to find a recording. Choose a song to open the editor, or use **Resume draft** when a local draft is available. Back from the editor returns to the list when opened this way. The list contains only three GOT recordings: Lament of the Storm, Shadows in the Fog, and The Sun's Warm Embrace. On Android the editor requests landscape orientation and restores the previous orientation when it closes.

## Analysis view

The editor analyzes each bundled recording with the offline pYIN transcription pipeline and shows a single spectrogram band that scrolls horizontally from left to right. The band is 320 dp high when space permits; hide the controls to free space on short screens. Automatic transcription events are drawn over the upper half; human-validated score notation appears in the lower half when available. Note fills are lightly translucent, and note labels are white with a black shadow. The lower reference lane is read-only; note edits apply only to the upper lane. Timeline labels include shakuhachi register when the event is wide enough to display them. The **Previous** and **Next** controls select every event in order; the selected event label includes its pitch/register or REST. Transcription selects a shakuhachi length automatically from pitch-table fit, using 1.8 shaku as the preferred length when fits tie. Transcription uses the app default of 80 BPM.

The transcription pipeline trims leading silence from the note sequence, so the editor restores the detected lead-in as a REST timeline event. This keeps detected note boundaries and generated-note playback aligned with the recording and spectrogram without treating the silence as a pitched note.

The harmonic-model spectrogram is synthesized from the current note timeline at 22,050 Hz and compared with source-audio energy in the same chart: red marks recording-only energy, blue harmonic-model-only energy, and green energy present in both. Window-center times and frequency bins are aligned between the source and model. A local edit reuses only tiles whose event context and preceding pitch state are unchanged; changed tiles include samples needed by overlapping FFT windows. The model applies note pitch bend, volume ramps, and repeated-note amplitude dips, but it is a visual reference only; annotation playback uses the separate guide-tone generator. It is not a validated physical shakuhachi simulation.

An energy dip that signals a new attack keeps neighboring notes at the same pitch as separate events; a steady pitched run without a detected attack remains one event.

## Playback

The header next to **Save / Load** contains a **Play / Pause** icon, a **Stop** icon, and a **Playback settings** gear. They stay visible when the edit controls are collapsed. Open the gear to see **Source audio BPM** and adjust **Generated song BPM**, **Playback tracks**, and **Playback speed**. After analysis, the gear also offers **Shakuhachi length**. Changing length reruns transcription and updates the generated notes and sound-model comparison. For bundled GOT recordings, the timeline is retained per selected length; returning to a previously used length restores its notes and shows a status message. A local draft with reviewed edits cannot change length without reimporting the source. Loading and error messages remain visible; routine playback and ready messages are hidden.

The controls panel stays above the spectrogram timeline while the band scrolls horizontally. Select **Hide controls** to give the timeline more room, or **Show controls** to reopen the panel. Collapsing it does not stop playback or clear the selection. If the expanded controls do not fit, scroll inside the panel to reach the remaining controls.

- **Play** and **Pause** control playback; **Stop** returns to the start.
- **Playback speed** offers 0.5×, 0.75×, 1×, 1.25×, and 1.5×. It changes the listening rate without changing the pitch of source audio or generated tones, including in combined playback and span loops. It does not change BPM fields, annotation timestamps, or the source file. The chosen speed stays set while switching recordings in the editor.
- **Playback tracks** offers **Audio only**, **Generated only**, **Human notation only**, **Audio + generated**, and **Audio + human**. The two human choices appear only when a human reference is provided. Generated playback always uses the editable transcription lane; human playback uses the read-only reference lane. Neither silently substitutes for the other.
- For the three built-in GOT songs with a reference, playback defaults to **Audio + human**. Source audio plays unchanged. The reference lane and human tones use the same two recording-specific spans, uniformly stretching the written score within each pass. The second pass starts at the recorded opening, not after a fixed rest. Approximate spans in seconds: Lament 2.7–51.8 and 55.3–95.0; Shadows 2.4–63.2 and 66.4–124.9; Sun 1.5–58.7 and 61.1–115.0. These pitch landmarks are not independently verified note boundaries; individual notes may drift and later material is not scored. Choose **Generated only** or **Audio + generated** to hear the transcription instead.
- The time slider seeks through the selected tracks. Any mode containing audio uses source-player position as the shared clock; generated-only and human-only modes use a monotonic timeline clock and do not require an available source player. Tone playback waits for analysis readiness. Switching tracks preserves the current source position and replaces the active tone with the selected notation source.
- The **Audio review queue** offers **Play source**, **Play reviewed**, and **Compare** for each event. Each action selects the corresponding playback mode, which the queue displays; it does not inherit a human-reference mix. Source and comparison actions require prepared audio. Reviewed-note playback and timeline seeking remain available in tone-only mode after analysis is ready.

## Editing

- Tap a generated note to select and highlight it; a popup menu offers **Edit**, **Shift start**, and **Shift end**. Tapping outside the popup closes it. The shift popup stays anchored to the tapped time while the note shape changes.
- **Edit** opens separate **Register** and **Note** selectors. To mark an event as a rest, select **Rest** under **Register**, then **Apply**. This keeps its start and end times. To turn a rest back into a pitched note, select a register and note, then **Apply**.
- The shift controls use **<** to move earlier and **>** to move later by one 1/64 note at 80 BPM. This is 46.875 ms, rounded to 47 ms because annotation event times are stored as integer milliseconds. Shifts adjust the neighboring event boundary to keep events aligned and preserve a minimum 50 ms segment.
- Use **Previous** and **Next** to select any event. They are keyboard-focusable and have event-specific screen-reader labels; the selected event label identifies the current event even when its canvas label is hidden because it is narrow.
- **Split** divides the selected event at its midpoint when both resulting segments are at least 50 ms long. After a successful split, selection moves to the right-hand segment. For an exact split, use **Split at playhead**. Splits closer than 50 ms to either end are ignored.
- **Merge** joins the selected event with its preceding event. The merged region keeps the left-hand pitch, and selection stays on the surviving left-hand event. This also provides a keyboard and screen-reader action for merging a boundary.
- **Delete note** removes a pitched event and extends the immediately preceding event through its end time. The preceding event keeps its pitch, or remains REST. The first event cannot be deleted because there is no preceding event to extend; REST events cannot be deleted with this control.

## Sharing timing and note data

The **Save / Load** dialog offers two formats. **Timeline only** copies or restores the version-1 tab-separated timeline: exact millisecond event bounds, pitch/register or REST, written sixteenth-note duration, recording id, shakuhachi length, and duration. It omits the generated event baseline, review decisions, note dynamics, and acoustic evidence. Local-audio exports carry a SHA-256 fingerprint; the editor uses it to accept an identical-file reimport even when its draft id changes, and rejects a different source or duration. Older text without a fingerprint still requires the same recording id.

**Review backup** uses the `SHAKU_REVIEW_BACKUP\t1` format and preserves generated and reviewed events, review decisions, note dynamics, acoustic evidence, pitch contour, tempo/length settings, and the source fingerprint. Restore it only after importing the original audio; the source fingerprint and duration must match. A different file with the same duration is rejected without changing the current draft. Neither format contains audio bytes. Loaded timeline edits and restored reviews update the current local draft, but never bundled recordings or user songs.

Tap **Text report** to open a selectable, scrollable human-readable report. It includes the song title, shakuhachi length, tempo, event count, and one row per event with its index, start and end times in seconds, duration in milliseconds, note/register or REST, and written sixteenth-note duration where applicable. **Copy report** places the complete report on the clipboard; the report can then be pasted into feedback or another app.

Edits to bundled recordings remain in memory only. Imported-audio edits and restored review backups persist in a private local draft; they are not saved to user songs or written to bundled recording or notation assets.

For pitch identity ambiguity and manual review, see [Reviewing acoustic pitch identity](got-audio-annotation/pitch-identity-review.md).

For source-versus-generated tempo semantics, see [Source and generated BPM](got-audio-annotation/bpm-fields.md).
