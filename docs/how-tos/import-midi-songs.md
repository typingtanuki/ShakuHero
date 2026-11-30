# Import a file or notation string

Hero and Challenge modes can load a song from a file or from ShakuHero's notation text. Imports are temporary until saved; saved songs are kept in app-local storage and remain available after restarting the app.

## Import MIDI, WAV, or MP3

1. Open **Tools** from the main menu and choose **Import**.
2. Open the **File** tab.
3. For audio, choose **Use selected length** to honor the Shakuhachi Length dropdown, or **Detect automatically** to infer a length from the full supported pitch table. Automatic selection can remain ambiguous; the review editor identifies alternatives. MIDI import is unaffected by this setting.
4. Choose **Import File** and select a `.mid`/`.midi`, `.wav`, or `.mp3` file in the system picker. The selected filename and an import progress indicator appear while it is processed.
5. For MIDI, compare eligible track/channel candidates, their instrument rationale, fit score, and recommended flute length. Choose **Preserve repeated attacks** (default) or **Merge touching repeated notes**, then choose **Best fit across flute lengths** or **Use selected Shakuhachi Length**. The controls re-convert the current file; **Preview track** before choosing **Use track**. Any skipped tracks show their reason. For audio, review the notation and select **Use notation** to continue.
6. In playback, choose **Save song**, enter a title, and confirm to keep a MIDI or audio-derived song.
7. In playback, choose **Copy notation** or **Share song** for readable notation text. Choose **Copy lossless song** to copy `@ShakuHeroSong/1` for reimport through **Tools > Import > String > Load Song**; its JSON preserves tempo/meter maps, source-grid timing, flute length, note expression, and audio-measured durations. The following notation preview is readable but not authoritative. Android **Share song** opens the system chooser; desktop copies readable text to the clipboard.

MIDI tracks are converted to a monophonic shakuhachi line. Eligible tracks appear in instrument-priority, pitch-fit, and source-order ranking; the first is recommended, but all candidates remain available to audition and select. Overlapping/polyphonic material is reduced and note lengths are quantized. Touching repeated pitches are preserved as separate attacks by default; the explicit simplification option merges touching repeats. Kinko-style source timing remains separate from quantized display durations. MIDI time signature metadata is retained when available and used to derive Kinko-style beat points from imported note timing; see the [MIDI reference](../reference/midi-technical-details.md).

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
- For MIDI, short melodies and one-pitch reattack exercises can be imported when their pitches have a supported shakuhachi fit. Percussion, unsupported instruments, and tracks with no valid fit may be skipped with a reason.
- For audio transcription, confirm the file contains a clear flute line, then choose a known length or automatic detection. If the review editor reports ambiguous lengths, select a known length and re-import.
- Invalid files, unsupported MIDI formats, and files with no suitable tracks have distinct errors. Failed MIDI imports clear prior track results; the app does not repair malformed or unsupported files.
