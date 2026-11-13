# Shakuhachi sound-model prototype

`ShakuhachiSoundModel` is a shared, sample-by-sample harmonic-synthesis prototype. It is selected by the optional desktop notation-playback CLI flag `--realistic` (`-Prealistic=true` with Gradle); normal Android and desktop practice playback uses `ToneGenerator`. This model is not a calibrated bamboo-resonance simulation. See the full [notation-to-audio generator reference](notation-audio-generation.md).

## Current behavior

The model combines a fundamental with seven partials (the second through eighth harmonics) whose levels vary with a normalized fingering-openness input. A smoothed frequency transition avoids resetting oscillator phase when the target note changes. Breath pressure controls a short attack and longer release. Samples are clamped to `[-1, 1]`.

The harmonic balance is a hand-tuned approximation, not a measured air-column or bamboo-resonance simulation. Fingering openness is a generic control, not a mapping from shakuhachi fingerings. Automated tests check bounded output, note-transition continuity, and a change in harmonic balance.

The prototype remains an experimental timbre option, not a validated or school-specific instrument model. It is not the default practice generator and is not available through the Android player.
