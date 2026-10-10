# UI reference

This page describes the user-facing screens and controls currently present in ShakuHero. Names may vary slightly between Android and desktop layouts.

## Main menu

The main menu routes to **Tuner**, **Play Along** (Hero), **Challenge Mode**, and **Settings**.

## Tuner

- **Length** selects a theoretical shakuhachi pitch table.
- **Register** selects Otsu, Kan, or Dai-kan targets.
- **Start/Stop** controls microphone capture.
- **Calibrate Tozan Meri / Kari** records a pitch center and observed range for a selected base note, modifier, and register; Tozan modified notes require a saved calibration for synthesis and matching.
- The scale and pitch feedback show the detected frequency and its nearest supported pitch. Accuracy depends on the selected length, the flute, room, and microphone.

## Play Along (Hero)

### Song selection

- **Songs** lists built-in songs, with search and filters for meri/dai-meri and Kan/dai-Kan.
- **String** accepts the app's notation text.
- **File** imports MIDI or audio files through the system picker.

### Playback

- **Length** selects the pitch/fingering model for playback.
- **BPM** selects guide playback tempo.
- **Notation** offers Kinko, Chikuho, Tozan, Myōan, Myōan numbers, and Western display presets. The Myōan choices use partial notation-inspired practice card views; see [Myōan reference](ryouan-notation.md) for their limits.
- **Play/Pause** starts or suspends the timed guide; **Stop** resets playback and listening state.
- The microphone control enables or disables pitch matching independently of guide playback.
- Note cards show the target note, register, timing marks, and fingering information. Selecting a note jumps to that location.
- The meter is displayed for the selected song. Western notation shows staff rows and measure bars; traditional-style views use app-specific cards and timing marks.

## Challenge Mode

Challenge uses the dynamic practice layout and the same song selection and import tabs. Its playback includes a countdown/lead-in and its own progress/accuracy feedback. The time-signature marker is hidden in the current screen; this does not alter the stored meter.

## Settings

The **Notation Settings** screen lets you preview and configure note glyph style, register glyph style, card size, and timing marks. Its audio section exposes a volume-threshold control for listening features.

For behavior and limitations beyond the screen controls, see [notation fidelity](notation-fidelity.md), [time signatures](time-signatures.md), and [MIDI import](midi-technical-details.md).
