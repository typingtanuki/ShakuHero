# Pitch and instrument-length reference

ShakuHero calculates theoretical pitch targets from a selected shakuhachi length. The shared fallback uses equal-tempered MIDI pitches referenced to A4 = 440 Hz. The KSK preset can separately store measured instrument-relative targets for Tsu-meri and U; this does not calibrate other notes or compensate for temperature, construction, or playing technique generally.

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

These are the app's pitch-model values, not claims that every register is exactly an octave apart. The shared fallback places meri one equal-tempered semitone below its base and dai-meri two semitones below. KSK-only measured Tsu-meri and U targets override those fallback frequencies only when the KSK preset is active. Neither the fallback nor measured ranges establish universal performance targets. The full note/fingering inventory is listed in [Shakuhachi notation](shakuhachi-notation.md); KSK-specific behavior is described in [KSK score materials](ksk-notation.md).

The tuner's custom pitch range calibrates Otsu and Kan. Dai-kan uses the standard pitch targets because the custom range does not include a Dai-kan calibration.

## Frequency conversion

Given MIDI note number `n`, the app uses equal temperament:

```text
frequency = 440 × 2^((n - 69) / 12)
```

Pitch detection compares measured audio against these theoretical frequencies. Results can be affected by microphone input, room noise, the selected length, and the player's tone. A stable reference instrument or tuner is needed for real-instrument calibration.
