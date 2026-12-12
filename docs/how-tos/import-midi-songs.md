# Import a MIDI file or notation string

Hero and Challenge modes import MIDI files or ShakuHero notation text. Imports are temporary until saved; saved songs remain available in app-local storage after restarting the app.

## Import a MIDI file

1. Open **Tools** from the main menu and choose **Import**.
2. Open the **File** tab, choose **Import File**, and select a `.mid` or `.midi` file.
3. Choose whether to preserve repeated attacks or merge touching repeats, and choose the MIDI flute-fit mode. The controls re-convert the current file.
4. Compare the eligible track/channel candidates, instrument rationale, fit score, and recommended flute length. Preview a track, then choose **Use track**. Skipped tracks show their reason.
5. In playback, choose **Save song**, enter a title, and confirm to keep the song.
6. Choose **Copy notation** or **Share song** for readable notation text. Choose **Copy lossless song** to copy `@ShakuHeroSong/1` for reimport through **Tools > Import > String > Load Song**. Android **Share song** opens the system chooser; desktop copies readable text to the clipboard.

MIDI tracks are converted to a monophonic shakuhachi line. Eligible tracks are ranked by instrument priority, pitch fit, and source order; overlapping or polyphonic material is reduced, and note lengths are quantized. Kinko-style source timing remains separate from quantized display durations. MIDI time-signature metadata is retained when available and used to derive Kinko-style beat points; see the [MIDI reference](../reference/midi-technical-details.md).

## Import notation text

1. Open **Tools > Import** and choose the **String** tab.
2. Paste or type notation text. Syntax is documented in [Shakuhachi notation](../reference/shakuhachi-notation.md), and the preview updates as you enter valid notation.
3. Choose **Load Song** to open the notation as a practice song.
4. In playback, choose **Save song**, enter a title, and confirm to keep it.
5. Choose **Share song** in playback to export portable notation text; Android opens the system share chooser, while desktop copies the text to the clipboard.
6. Open **Songs** to find saved songs. Use **Show** to display all songs, bundled songs, or user-created songs. Use the delete button on a saved-song row and confirm to remove it from this device.

Notation text uses the app's Kinko-kana input vocabulary, even if another display style is selected later. Text-imported songs use 4/4 by default.

## Transcribe audio on desktop

WAV and MP3 transcription remains available through the desktop `transcribe` CLI; it is not part of the app import flow. See the [CLI reference](../reference/cli.md) for options and output behavior.

## If import fails

- Confirm the selected file is a MIDI file with a `.mid` or `.midi` extension, or enter valid notation text.
- Short melodies and one-pitch reattack exercises can be imported when their pitches have a supported shakuhachi fit. Percussion, unsupported instruments, and tracks with no valid fit may be skipped with a reason.
- Invalid files, unsupported MIDI formats, and files with no suitable tracks have distinct errors. Failed MIDI imports clear prior track results; the app does not repair malformed or unsupported files.
