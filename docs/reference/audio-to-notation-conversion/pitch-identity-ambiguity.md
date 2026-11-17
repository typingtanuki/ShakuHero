---

id: "pitch-identity-ambiguity"
title: "Acoustic pitch and notation identity"
revision: 2
trailingNewlines: 0
---

# Acoustic pitch and notation identity

For each transcribed event with selected F0 frames, the result retains the median acoustic frequency separately from its note/register label. The annotation editor marks events with multiple pitch-table identities within five cents of the closest table match with `?`; opening the event shows the measured median and candidate note/register identities. For a run of pitch-ambiguous events, a sequence mapper selects a low-cost representative using the same pitch-fit, fingering/meri, register, and transition costs as MIDI import. The complete close-candidate set remains visible for manual review. These are close pitch-table matches, not inferred fingerings, lineage-specific notation, or proof of player intent. The F0 median and candidate list are descriptive estimates, not calibrated confidence.
