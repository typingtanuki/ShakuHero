---

id: "controlled-tone-roundtrips"
title: "Controlled tone roundtrips"
revision: 1
trailingNewlines: 0
---

# Controlled tone roundtrips

The desktop roundtrip diagnostics render deterministic notation through both the app tone generator and `ShakuhachiSoundModel`, then transcribe the resulting samples with the offline pYIN pipeline. Fixtures cover the Otsu scale across every supported flute length, Otsu/Kan register changes, meri pitches, repeated same-pitch notes, explicit rests, and varied note lengths. The test reports raw-YIN pitch windows, pYIN acoustic-pitch sequence matches, extra/missed events, and duration differences separately.

Current synthetic results: all 6/6 Otsu scale and 8/8 meri acoustic pitches match for each renderer; all 6/6 Otsu/Kan pitches match through pYIN even though raw YIN mismatches five because it is unreliable on these generated register transitions. HI and HI_M at the last scale degree are acoustically indistinguishable from RO/KAN and RO_M/KAN, so note/register aliasing is expected. Both renderers collapse three adjacent identical RE notes of 1, 2, and 4 sixteenths into one 1,312 ms pYIN event, despite raw YIN finding pitch in all expected windows. With explicit rests, pYIN recovers the three repeated RE pitches in both outputs, but note/rest boundary and duration estimates differ by up to 197 ms. The sound-model renderer also produces a short extra leading pYIN event in these fixtures; this is diagnostic and not currently an acceptance gate.

These deterministic tones isolate renderer/transcriber interactions; they do not establish real-flute accuracy, natural attacks, breath behavior, or human-acceptable notation. Use the repeat-collapse and leading-event findings to target future transcription work without treating the synthetic render as ground truth for performance behavior.
