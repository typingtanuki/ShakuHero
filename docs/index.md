# ShakuHero documentation

ShakuHero is a multiplatform shakuhachi practice app for Android and desktop. These documents are grouped using [Diátaxis](https://diataxis.fr/): tutorials teach by doing, how-to guides help complete a task, reference pages describe implemented behavior, and explanations discuss how or why the system works.

## Tutorials

- [Get started](tutorials/getting-started.md) — tune a flute and practice a song for the first time.

## How-to guides

- [Import a file or notation string](how-to/import-midi-songs.md) — choose a MIDI, WAV, or MP3 file, or load notation text.
- [Adjust a practice session](how-to/use-advanced-practice-features.md) — use tempo, notation, filters, and Challenge mode.

## Reference

- [UI reference](reference/ui-reference.md) — screens, controls, and their purpose.
- [Shakuhachi notation](reference/shakuhachi-notation.md) — supported note vocabulary and text-input syntax.
- [Kinko-ryū notation](reference/kinko-notation.md) — reading conventions, approximate pitch vocabulary, register, rhythm, and edition-dependent marks.
- [Chikuho-ryū notation](reference/chikuho-notation.md) — core note vocabulary, register, timing, and edition-dependent marks.
- [Tozan-ryū notation](reference/tozan-notation.md) — core notes, registers, timing, rests, and articulation marks.
- [Myōan Taizan-ha notation](reference/ryouan-notation.md) — note vocabulary, registers, spatial timing, pauses, and honkyoku articulations.
- [Notation conversion](reference/notation-conversion.md) — what the notation displays encode.
- [Notation fidelity](reference/notation-fidelity.md) — known limits of the Kinko-style, Chikuho-style, and Western views.
- [Pitch guide](reference/pitch-guide.md) — instrument lengths, registers, and pitch model.
- [MIDI reference](reference/midi-technical-details.md) — import, timing, track selection, and conversion behavior.
- [Time-signature reference](reference/time-signatures.md) — meter metadata and measure rendering.
- [Atari reference](reference/atari-mechanism.md) — the strike effect used by generated tones.

## Explanation

- [Architecture](explanation/architecture.md) — system boundaries, shared components, and data flows.
- [Playback logic](explanation/playback-logic.md) — how timed playback and pitch-following practice differ.
- [Time signatures and measures](explanation/time-signatures-and-measures.md) — how duration units relate to measure boundaries.
- [Current engineering limits](explanation/project-review.md) — known implementation constraints and validation gaps.

## Work tracker

- [Kinko U and Go no Hi coverage](tasks/kinko-missing-notes.md)
- [Kinko Hi glyph and pitch](tasks/kinko-hi-glyph-and-pitch.md)
- [Kinko rhythm-mark quantization](tasks/kinko-rhythm-mark-quantization.md)
- [Kinko phrase and pause marks](tasks/kinko-phrase-and-pause-marks.md)
- [Chikuho core note glyphs](tasks/chikuho-core-note-glyphs.md)
- [Chikuho duration ticks](tasks/chikuho-duration-ticks.md)
- [Chikuho measured rest tokens](tasks/chikuho-measured-rest-tokens.md)
- [Chikuho register glyphs](tasks/chikuho-register-glyphs.md)
- [Chikuho expression marks](tasks/chikuho-expression-marks.md)
- [Add Tozan-ryū notation support](tasks/add-tozan-notation.md)
- [Add Myōan Taizan-ha notation support](tasks/add-myoan-notation.md)
- [Add Myōan alternate number notation](tasks/add-myoan-number-notation.md)

## For contributors

See the repository [README](../README.md) for build prerequisites and commands. Keep documentation aligned with the implementation; contributor guidance is in [AGENTS.md](../AGENTS.md).
