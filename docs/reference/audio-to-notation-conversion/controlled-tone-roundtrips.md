---

id: "controlled-tone-roundtrips"
title: "Controlled tone roundtrips"
revision: 2
trailingNewlines: 0
---

# Controlled tone roundtrips

The desktop roundtrip diagnostics render deterministic notation through both the app tone generator and `ShakuhachiSoundModel`, then transcribe the resulting samples with the offline pYIN pipeline. Fixtures cover the Otsu scale across every supported flute length, Otsu/Kan register changes, meri pitches, repeated same-pitch notes, explicit rests, and varied note lengths. The test reports raw-YIN pitch windows, pYIN acoustic-pitch sequence matches, extra/missed events, and duration differences separately.

The startup-frequency fix sets the sound model to its first requested pitch when the first nonzero-pressure sample arrives; later pitch changes keep the existing smooth transition. The regression begins with silent pre-roll, checks the first sounding pitch directly, and requires no extra pYIN events for the scale, register, meri, and varied-duration fixtures. Current synthetic runs show no short leading pYIN event. Raw YIN remains unreliable on Otsu/Kan register transitions (five of six windows mismatch) even though the pYIN acoustic sequence matches; HI/OTSU and RO/KAN, likewise HI_M/OTSU and RO_M/KAN, are acoustic-frequency aliases.

Both renderers still collapse three adjacent same-pitch RE notes of 1, 2, and 4 sixteenths into one 1,312 ms pYIN event, despite raw YIN finding pitch in all expected windows. With explicit rests, pYIN recovers all three repeated RE pitches, but note/rest boundary estimates differ by up to 197 ms. These deterministic tones isolate renderer/transcriber interactions; they do not establish real-flute accuracy, natural attacks, breath behavior, or human-acceptable notation.
