# Pitch and instrument-length reference

ShakuHero calculates theoretical pitch targets from a selected shakuhachi length. The model uses equal-tempered MIDI pitches referenced to A4 = 440 Hz; it cannot calibrate an individual flute or compensate for temperature, construction, or playing technique.

## Length choices

The app offers these nominal lengths in shaku: 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.3, 2.4, 2.6, and 2.8.

The length converter maps each length to the nearest entry in an internal standard-length table and assigns an Otsu Ro MIDI pitch. Other note pitches are generated as semitone intervals from that Ro pitch. For example, the 1.8-shaku mapping uses D4 (approximately 293.66 Hz) for Otsu Ro; displayed roundings may differ.

## Registers

The internal register shifts are:

| Register | Shift from Otsu |
|---|---:|
| Otsu (乙) | 0 semitones |
| Kan (甲) | +12 semitones |
| Dai-kan (大甲) | +19 semitones |

These are the app's pitch-model values, not claims that every register is exactly an octave apart. Note-specific intervals include selected meri and dai-meri variants. Across all notation presets, a meri variant is one semitone below its base note and a dai-meri variant is two semitones below it. This shared equal-tempered model is a practice approximation, not a claim that real meri intonation is fixed. The full note/fingering inventory is listed in [Shakuhachi notation](shakuhachi-notation.md).

## Frequency conversion

Given MIDI note number `n`, the app uses equal temperament:

```text
frequency = 440 × 2^((n - 69) / 12)
```

Pitch detection compares measured audio against these theoretical frequencies. Results can be affected by microphone input, room noise, the selected length, and the player's tone. A stable reference instrument or tuner is needed for real-instrument calibration.
