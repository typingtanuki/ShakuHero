# Import a file or notation string

Hero and Challenge modes can load a song from a file or from ShakuHero's notation text. Imports are temporary until saved; saved songs are kept in app-local storage and remain available after restarting the app.

## Import MIDI, WAV, or MP3

1. Open **Play Along** or **Challenge Mode** from the main menu.
2. In song selection, open the **File** tab and choose **Import File**.
3. Select a `.mid`/`.midi`, `.wav`, or `.mp3` file in the system picker.
4. For MIDI, choose one of the imported tracks. For audio, select the shakuhachi length before import so the transcription engine can map detected pitches; the result opens in the notation review editor.
5. For MIDI, select the track you want to practice. For audio, review the notation and select **Use notation** to continue.
6. In playback, choose **Save song**, enter a title, and confirm to keep a MIDI or audio-derived song.
7. Choose **Share song** to export the current song as portable notation text. Android opens the system share chooser; desktop copies the text to the clipboard.

MIDI tracks are converted to a monophonic shakuhachi line. The converter favors suitable melodic tracks when possible, but overlapping/polyphonic material is reduced and note lengths are quantized. MIDI time signature metadata is retained when available and used to derive Kinko-style beat points from imported note timing; see the [MIDI reference](../reference/midi-technical-details.md).

WAV and MP3 files are transcribed from their audio. Results depend on clear, mostly monophonic shakuhachi audio and the selected shakuhachi length; this is an estimate, not a source-separation tool. The app estimates tempo (falling back to 80 BPM when confidence is low) and clamps it to 40–120 BPM, matching the tempo controls. The desktop `transcribe` CLI accepts `--bpm` only in that range and clamps automatic tempo estimates to it. File decoding support can vary by platform. Notation durations are shown as sixteenth-note approximations, while playback uses the measured audio durations scaled by the tempo control.

The review editor shows editable Kinko-style string notation in the upper third and its notation display in the lower two-thirds. Edit the string to update the preview, then select **Use notation** to practice the resulting song. To compose manually, open the **String** tab, enter notation, and use its live preview before selecting **Load Song**.

## Import a printed Kinko score

1. Open **Play Along** or **Challenge Mode**, then open the **Score** tab.
2. Select an upright JPEG or PNG image of printed vertical Kinko-kana notation. OCR runs offline on Android and desktop.
3. Review the editable notation before choosing **Use notation**. Recovery continues past unrecognized OCR text: later recognized Kinko notes are kept, while the unknown text is listed separately in the editor and not inserted into the notation field. Each event's initial OCR confidence is shown; values below 75% are highlighted. Correct the notation for missed or incorrect notes, register, and rhythm. If no Kinko-kana notes are recognized, import reports an error instead of opening the editor.
4. Optionally choose **Align recording** and select a WAV or MP3 performance. The app estimates note matches from pitches, displays match confidence and unmatched events, and lets you correct each match or mark it unmatched. Zero-confidence matches do not change score durations unless you manually correct them.
5. Review the alignment, then choose **Use notation** to apply matched measured audio durations. Save the resulting song from playback to retain it.

The original image is kept in app-local storage with a saved song and deleted when an unsaved import is discarded. Recognition currently supports only vertical printed Kinko-kana text; it does not read Western staff notation or claim support for other schools or specific editions. OCR confidence and audio alignment are estimates, not verification. Image clarity, orientation, printing, and audio quality affect results. Printed score timing is not inferred by OCR; correct rhythm in the editor or align a recording.

## Load notation text

1. In song selection, open the **String** tab.
2. Paste or type a notation string (syntax is documented in [Shakuhachi notation](../reference/shakuhachi-notation.md)); the notation preview updates as you enter valid notation.
3. Choose **Load Song**. A valid string opens as a song for practice.
4. In playback, choose **Save song**, enter a title, and confirm to keep it.
5. Choose **Share song** in playback to export the current song as portable notation text; Android opens the system share chooser, while desktop copies the text to the clipboard.
6. Open **Songs** to find saved songs. Use **Show** to display all songs, bundled songs, or user-created songs. Use the delete button on a saved-song row and confirm to remove it from this device.

Notation text uses the app's Kinko-kana input vocabulary, even if another display style is selected later. Text-imported songs use 4/4 by default.

## If import fails

- Confirm the extension is one of the file types offered by the picker.
- For MIDI, try a file with a melodic track containing at least ten changing notes. Extremely short, percussion-only, or unsupported tracks may not convert.
- For audio transcription, confirm the file contains a clear flute line and re-import with the correct instrument length and tempo.
- If the app reports an error, try another file; the app does not repair malformed or unsupported files.
