# Shakuhachi sound-model prototype

`ShakuhachiSoundModel` is a shared, sample-at-a-time prototype for exploring a richer timbre separately from the existing guide-tone generator. It is not currently connected to playback.

## Current behavior

The model combines a fundamental with three harmonics whose levels vary with a normalized fingering-openness input. A smoothed frequency transition avoids resetting oscillator phase when the target note changes. Breath pressure controls a short attack and longer release, with a small deterministic noise component. Samples are clamped to `[-1, 1]`.

The harmonic balance is a hand-tuned approximation, not a measured air-column or bamboo-resonance simulation. Fingering openness is a generic control, not a mapping from shakuhachi fingerings. Automated tests check bounded output, note-transition continuity, and a change in harmonic balance.

A desktop comparison used 4096-sample Hann-windowed frames starting 200 ms into the included 1.8-shaku Ro and Tsu recordings, with harmonics normalized to the fundamental. Ro's recorded H2–H5 ratios were 0.189/0.551/0.063/0.116; the prototype at openness 0.5 produced 0.135/0.058/0.026/approximately 0. Tsu's recorded ratios were 0.041/0.656/0.008/0.014, against prototype ratios of 0.138/0.059/0.027/approximately 0. This limited spectral check shows the prototype does not reproduce these recordings' harmonic balance. It remains unconnected to playback and is not a validated or school-specific instrument model; the optional song interpretation renderer instead uses the existing tone generator's expression controls.
