# Represent Kinko beat and subdivision semantics

## Scope

Add a textual/structured way to represent the June 2026 guide's beginner-score timing: right-side downbeat and left-side upbeat positions, held notes across unmarked beat points, silent beat points (empty triangles), and subdivisions such as double strokes and notes beginning between beat points. This is not score-image recognition; the app should only claim support for explicitly entered timing.

## Acceptance criteria

- Represent beat positions and note onset/duration independently enough to encode a held beat, a silent beat point, and an off-beat onset without inserting a false rest or shifting later notes.
- Preserve source timing in text round-trips; retain existing sixteenth-unit notation as a separate app representation unless a lossless mapping is established.
- Playback and notation views agree on source beat positions at variable tempi, including the guide's dotted-eighth/sixteenth example.
- Add regression fixtures from *Yuyake koyake* and *Kimigayo* explanations, with source/page citations and expected onset/duration positions.
- State clearly that these KSK score rules do not decode Iwamoto's unkeyed rhythm examples or establish all Kinko editions' timing.

## Sources

[Exercise reference](../reference/kinko-notation-exercises.md), June 2026 guide pp. 45–51; contrast with Iwamoto printed p. 2, whose rhythm-pattern legend is insufficient to assign exact durations.
