---

id: "pitch-identity-ambiguity"
title: "Acoustic pitch and notation identity"
revision: 4
trailingNewlines: 0
---

# Acoustic pitch and notation identity

For each transcribed event with selected F0 frames, the result retains the median acoustic frequency separately from its note/register label. The annotation editor marks events with multiple pitch-table identities within five cents of the closest table match with `?`; opening the event shows the measured median and candidate note/register identities. For a run of pitch-ambiguous events, a sequence mapper selects a low-cost representative using the same pitch-fit, fingering/meri, register, and transition costs as MIDI import. The complete close-candidate set remains visible for manual review. These are close pitch-table matches, not inferred fingerings, lineage-specific notation, or proof of player intent. The F0 median and candidate list are descriptive estimates, not calibrated confidence.

After that acoustic mapping, a final playability pass tests whole-song transpositions from −6 through +6 semitones on the selected flute length. It uses the shared MIDI fingering/meri, register and fingering-transition costs to choose simpler notation, without penalizing a global departure from the recording’s key. Equal-cost choices prefer the smaller absolute transposition. Every pitched event receives the same semitone shift: melodic intervals, event boundaries, measured durations, rhythm, dynamics and confidence are preserved. Rests and phrase boundaries remain in place and reset transition costs. Notes are never independently snapped to easier pitches or clipped into range.

`AudioTranscription.notes` contains this playable notation. `notationTranspositionSemitones` reports its key shift; `untransposedNotes` retains the grouped notes before that shift, on the same event timeline. Source-pitch diagnostics use the untransposed notes. Continuous-melody mode merges its assumed interior gaps in both note lists without reclassifying the transposed labels against the recording.

Generated playback can therefore be in a different key from the original audio or a human reference. The original audio, raw F0 contour, acoustic medians, pitch-table alternatives, tuning/length diagnostics and human notation are not transposed. Acoustic alternatives still describe the recording, not the simplified score’s shifted labels. This is a playability arrangement, not evidence of the performer’s fingering or a claim that every meri note is an error.

The note classifier allows meri and dai-meri candidates up to 160 cents below their equal-tempered target; the general limit remains 80 cents for upward meri deviations and non-meri pitches. This accommodates deep downward meri without treating unvoiced segments as notes. It remains an acoustic approximation; actual meri intonation varies by player, instrument, and school.
