---

id: "short-event-filter-validation"
title: "Short-event filter validation"
revision: 3
trailingNewlines: 0
---

# Short-event filter validation

Tests use explicit score-event labels and tone-rendered fixtures; counts below are controlled regression cases, not results from GOT recordings. The three GOT source WAVs are available under the repository root at `media/test_data/` and are referenced as `../media/test_data/` when Gradle runs from `composeApp/`. No per-event-class GOT attribution is reported here.

| Event class | Input events | Output events | Result |
|---|---:|---:|---|
| Brief pitch excursion between sustained repeated pitches (30 ms) | 3 | 1 | Excursion and duplicate pitch boundary removed as an atari-like artifact. |
| Score-derived 125 ms note between repeated pitches, rendered at 120 BPM and transcribed at 40, 80, and 120 BPM | 3 | 3 | No score event deleted. The former 200 ms rule collapsed this note at the 120 BPM transcription setting. |
| Repeated same-pitch notes separated by a 30 ms articulation gap | 3 | 3 | All score events retained. |
| Sustained vibrato on one pitch | 1 | 1 | No pitch-fragment insertions. |
| Short meri-only shift into a longer same-mouth-position note | 2 | 1 | Merged intentionally per transcription rule. |
| Short register excursion bracketed by the same register | 3 | 2 | Excursion removed; surrounding score events preserved. |
| Transition ornament of 60 ms | 3 | 2 | Short event removed. A 150 ms real transition is retained (3 to 3). |

The atari-excursion cutoff is now the smaller of 80 ms and half the configured sixteenth duration. This retains a full sixteenth at the engine-supported 40–120 BPM while still removing very brief measured excursions. The GOT WAVs are available for follow-up diagnostics; the counts above come only from deterministic labeled fixtures and tone rendering.
