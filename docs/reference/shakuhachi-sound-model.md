# Shakuhachi sound-model prototype

`ShakuhachiSoundModel` is a shared, sample-at-a-time prototype for exploring a richer timbre separately from the existing guide-tone generator. It is not currently connected to playback.

## Current behavior

The model combines a fundamental with three harmonics whose levels vary with a normalized fingering-openness input. A smoothed frequency transition avoids resetting oscillator phase when the target note changes. Breath pressure controls a short attack and longer release, with a small deterministic noise component. Samples are clamped to `[-1, 1]`.

The harmonic balance is a hand-tuned approximation, not a measured air-column or bamboo-resonance simulation. Fingering openness is a generic control, not a mapping from shakuhachi fingerings. Automated tests check bounded output, note-transition continuity, and a change in harmonic balance; rendered samples have not been compared with reference recordings or real instruments.
