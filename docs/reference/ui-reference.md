---

id: "ui-reference"
title: "UI reference"
revision: 55
trailingNewlines: 0
description: "Current ShakuHero screens, modes, tools, imports, and user-visible behavior across practice and settings."
quadrant: reference
---

# UI reference

This page describes user-facing screens and controls currently present in ShakuHero. Names may vary slightly between Android and desktop layouts. Android content respects the status-bar inset and does not overlap system icons.

## Main menu

The home screen has exactly three primary actions: **Play**, **Tools**, and **Settings**. **Play** opens a mode chooser with **Listen**, **Training**, **Play Along**, **Challenge**, and **Learn**. Listen opens the song playback screen without microphone pitch matching controls. Training opens Play Along with Piece Learning enabled. Play Along opens the ordinary Hero experience with Piece Learning initially off. Challenge opens Challenge Mode; Learn opens the beginner course. **Tools** opens the tuner, audio annotation editor, and song import tools. Settings continues to open the existing settings screen.

## Tools

- **Tuner** opens the existing real-time pitch and calibration screen.
- **Annotation** opens the song selection list, then the spectrogram and note-annotation editor for the chosen recording.
- **Import** opens the **String** and **File** import workflows. String accepts notation text and shows a live notation preview. File accepts MIDI, WAV, and MP3; MIDI import shows ranked track/channel candidates, instrument rationale, pitch-fit score, and recommended flute length. The file workflow lets users preserve repeated attacks or merge touching repeats, and choose best fit across flute lengths or the selected Shakuhachi Length; changing an option re-converts the current file. Preview a candidate before choosing **Use track**; skipped tracks show their reasons. File processing shows progress, and failed MIDI imports clear previous results and distinguish invalid files, unsupported formats, and no suitable tracks. For details, see [Selecting imported MIDI tracks](ui-reference/midi-track-selection-and-audition.md). WAV/MP3 import transcribes the audio and opens the notation review editor. The file workflow offers **Use selected length** and **Detect automatically** modes beside the Shakuhachi Length and custom-tuning-range controls. Automatic length ambiguity is shown in notation review. After importing notation text or selecting a MIDI track, the app returns to the Play mode chooser so the imported song can be opened in Listen, Training, Play Along, or Challenge. Audio transcription opens the review editor in Play Along; **Use notation** opens the reviewed song for playback.

## Tuner

- **Length** selects a theoretical shakuhachi pitch table.
- **Register** selects Otsu, Kan, or Dai-kan targets.
- **Start/Stop** controls microphone capture.
- **Calibrate Tozan Meri / Kari** records an optional pitch center and observed range for a selected base note, modifier, and register. It overrides the shared one-semitone meri/two-semitone dai-meri defaults; kari still requires calibration.
- With the KSK notation preset active, **Calibrate KSK Tsu-meri / U** records instrument-relative target frequencies and accepted ranges for those KSK notes. U is Otsu-only. These settings do not change Kinko targets.
- **Measured pitch note** selects a note to calibrate for the selected instrument length and register. **Measure this instrument pitch target** records a personal center and accepted range; clearing it restores the existing target fallback. These measurements are instrument-specific, not school-wide guidance.
- The scale and pitch feedback show the detected frequency and its nearest supported pitch. Accuracy depends on the selected length, flute, room, and microphone.

## Play Along (Hero)

### Song selection

- The **Songs** list contains bundled and imported catalog songs plus locally saved songs. The **Show** menu selects **All songs**, **Bundled**, **Import**, or **User-created**. Saved songs appear in a separate section and include a delete control with confirmation. Unreadable saved files are reported and kept; when their contents can be read, **Copy original contents** copies them to the clipboard for recovery.
- Catalog songs with the same title are grouped into one primary row. The row shows the title and the lowest difficulty across its versions. Selecting a title with multiple versions opens a version selector; a single-version title selects directly. Version labels include MIDI track number, track/instrument name, and channel when available; repeated labels for a title receive numeric suffixes. Selecting a version keeps that version and its own song data.
- Song rows show available school, catalog, artist, and century metadata. The generic `Traditional / Anonymous` artist attribution is omitted from the row. Metadata is not inferred when it is unknown.
- The filter menu contains the existing difficulty checkboxes for meri, dai-meri, Kan, and dai-kan notes, plus multi-select **Catalog** and **School** checkboxes when values are available. Catalog and school selections combine as filters; multiple selections within one category match any selected value. These filters preserve the source and text-search controls.
- Search matches title, Japanese title, artist, catalog, school, and century.
- String and file imports are no longer tabs in the mode song selector. Use **Tools > Import**; text input and preview, MIDI re-attack handling and flute-fit choices with candidate audition, audio length selection, and custom-range controls are described under [Tools](#tools).
- Imported WAV/MP3 audio opens the notation review editor before playback. The **Use notation** action opens the resulting song for practice.

Bundled English/Japanese titles, catalogs, centuries, and artist/composer metadata come from the build-time song catalog. School labels are included only where the catalog identifies them; see [Data models](data-models.md).

### Notation review

After importing WAV/MP3 audio from **Tools > Import**, the review screen places editable string notation in the upper third and a live notation preview in the lower two-thirds. **Use notation** opens the resulting song for practice. The **String** import tab provides the same live preview while entering notation and loads valid input into the Play mode chooser.

### Playback

- The **Song settings** cog appears in the page toolbar during both song selection and playback, and opens a scrollable popup for settings that are changed less often.
- **Length** selects the pitch/fingering model for playback, and **BPM** selects guide playback tempo from 20 to 120 BPM; lower settings support slow practice without changing the song.
- In the playback **Song settings** popup, **Tone generator** selects **Neutral** or **Interpretive (experimental)**. Interpretive playback adds restrained vibrato/pitch flourishes on sustained notes without source expression; these are not school-specific readings. Neutral remains the default for comparison.
- **Notation** offers Kinko, KSK, Chikuho, Tozan, Myōan, Myōan numbers, and Western display presets. KSK uses a distinct glyph/parser path for U and KSK-only calibrated targets; other presets do not accept or target KSK U. Notation selection otherwise does not change shared fallback pitch targets.
- **Play/Pause** starts or suspends the timed guide; **Stop** resets playback and listening state.
- **Save song** opens a title field for the selected song and stores it locally; saved songs appear under **Songs** and can be deleted there.
- **Copy notation** copies human-readable notation text without the structured full-song data. **Share song** exports the same readable notation; Android opens the system share chooser, while desktop copies it to the system clipboard. **Copy lossless song** copies `@ShakuHeroSong/1` text, whose JSON preserves the song for re-import; the following notation is a readable preview, not authoritative.
- Select a note in the notation, then set **Loop start** and **Loop end** to repeat that inclusive range. You can also long-press a note and choose **Loop start**, **Loop end**, or **Clear loop** from the popup. After both endpoints are set, their note cards use a distinct background; loop boundaries remain fixed when changing notation views. **Clear** returns to full-song playback. Guide playback and microphone matching repeat the selected range until stopped, and pausing resumes from the current note.
- The microphone control enables or disables pitch matching independently of guide playback. **Takes: Off/On** in the playback toolbar toggles visibility of take-management controls. When shown, those controls record one local performance of up to five minutes for the selected song, replay and mix it with the guide tone, or delete it. Recording reuses the existing microphone capture; the app asks for microphone permission when needed. Takes remain in app storage until deleted or replaced; Android system backup may retain a copy. Pausing the guide temporarily excludes samples from an active take while leaving pitch matching on.
- Note cards show the target note, register, timing marks, and fingering information. Selecting a note jumps to that location. **Show silent beat markers** in Song settings controls the display of inferred or source-timed silent Kinko beat points and is saved across sessions.
- The meter is displayed for the selected song. Western notation shows staff rows and measure bars; traditional-style views use app-specific cards and timing marks.

## Beginner course

The course lists prerequisite-ordered lessons with objectives, instructions, and repeatable passages. A lesson can be practiced in Play Along when its prerequisites are complete; completion is saved locally. Completion is not a technique certification. School-specific guidance remains subject to qualified-teacher review.

## Challenge Mode

Challenge uses the dynamic practice layout and the same song catalog selection as other playback modes. String and File imports are centralized under **Tools > Import**; after choosing an imported notation string or MIDI track, choose Challenge from the Play mode chooser. Audio transcription opens the review editor before practice. Challenge playback includes a countdown/lead-in and its own progress/accuracy feedback. Its **Song settings** cog appears in the page toolbar during both song selection and playback and opens the length and tempo controls; notation remains fixed to the dynamic challenge layout. The time-signature marker is hidden in the current screen; this does not alter the stored meter.

## Settings

The **Notation Settings** screen lets you preview and configure note glyph style, register glyph style, card size, timing marks, and notation appearance. **Notation Font** selects **Modern** (the default font) or **Classic** (the bundled Nagayama Kai handwritten font); **Notation size** scales the notation and its spacing from 75% to 150%. Its audio section exposes a volume-threshold control for listening features.

For behavior and limitations beyond the screen controls, see [notation fidelity](notation-fidelity.md), [time signatures](time-signatures.md), [MIDI import](midi-technical-details.md), and [song data models](data-models.md).
