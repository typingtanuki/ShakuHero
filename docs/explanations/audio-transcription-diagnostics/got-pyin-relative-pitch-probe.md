---

id: "got-pyin-relative-pitch-probe"
title: "GOT pYIN relative-pitch probe"
revision: 3
trailingNewlines: 0
---

# GOT pYIN relative-pitch probe

Archived analysis based on formerly bundled GOT WAVs. The source recordings and file-backed tests have been removed, so these measurements are not reproducible from the current checkout.

A temporary diagnostic compared the existing GOT pitch sequences using dynamic programming (substitution cost = absolute relative-cents error; insertion/deletion cost = 1,200 cents). It found only a few harmonic-ratio-like offsets: Lament 2/21 aligned pairs (−1,200c and +1,300c), Shadows 1/32 (−1,898c, near a 3:1 ratio), and Sun 1/49 (−1,199c). Note-count passage matches were 22/23, 34/32, and 53/52; relative-cents F1 was 71.1%, 63.6%, and 81.9%. These offsets are computed after first-note normalization and heuristic event alignment; they do not establish that pYIN selected a harmonic in a specific raw audio window. The current candidate-level GOT evidence is therefore inconclusive. A prior synthetic harmonic-stack probe selected 220 Hz in 86/87 frames, with 220 Hz candidate probability 0.990 versus 110 Hz at 0.010; this did not reproduce octave-up selection. A stable-path preference can promote lower-probability candidates when their transitions improve, but cannot distinguish a stable harmonic from a stable fundamental by temporal consistency alone.
