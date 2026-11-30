# Import a file or notation string

Hero and Challenge modes can load a song from a file or from ShakuHero's notation text. Imports are temporary until saved; saved songs are kept in app-local storage and remain available after restarting the app.

## Import MIDI, WAV, or MP3

1. Open **Tools** from the main menu and choose **Import**.
2. Open the **File** tab.
3. For audio, choose **Use selected length** to honor the Shakuhachi Length dropdown, or **Detect automatically** to infer a length from the full supported pitch table. Automatic selection can remain ambiguous; the review editor identifies alternatives. MIDI import is unaffected by this setting.
4. Choose **Import File** and select a `.mid`/`.midi`, `.wav`, or `.mp3` file in the system picker. The selected filename and an import progress indicator appear while it is processed.
5. For MIDI, select the track you want to practice. The results show the source filename and each track's number/name, instrument, and MIDI channel so similar titles can be distinguished. For audio, review the notation and select **Use notation** to continue.
6. In playback, choose **Save song**, enter a title, and confirm to keep a MIDI or audio-derived song.
7. Choose **Share song** to export the current song as portable notation text. Android opens the system share chooser; desktop copies the text to the clipboard.

MIDI tracks are converted to a monophonic shakuhachi line. The converter favors suitable melodic tracks when possible, but overlapping/polyphonic material is reduced and note lengths are quantized. MIDI time signature metadata is retained when available and used to derive Kinko-style beat points from imported note timing; see the [MIDI reference](../reference/midi-technical-details.md).

WAV and MP3 files are transcribed from their audio. Results depend on clear, mostly monophonic shakuhachi audio; this is an estimate, not a source-separation tool. Length selection can honor the selected flute length or compare all supported lengths, including meri pitches. If the audio does not identify one length reliably, the review editor reports plausible alternatives. The app estimates tempo (falling back to 80 BPM when confidence is low) and clamps it to 40–120 BPM, matching the tempo controls. The desktop `transcribe` CLI accepts `--bpm` only in that range and clamps automatic tempo estimates to it. File decoding support can vary by platform. Notation durations are shown as sixteenth-note approximations, while playback uses the measured audio durations scaled by the tempo control.

The review editor shows editable Kinko-style string notation in the upper third and its notation display in the lower two-thirds. Edit the string to update the preview, then select **Use notation** to practice the resulting song. To compose manually, open the **String** tab, enter notation, and use its live preview before selecting **Load Song**.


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
- For audio transcription, confirm the file contains a clear flute line, then choose a known length or automatic detection. If the review editor reports ambiguous lengths, select a known length and re-import.
- If an import fails, the app shows a file-specific error. Failed MIDI imports clear prior track results; try another valid file, as the app does not repair malformed or unsupported files.
