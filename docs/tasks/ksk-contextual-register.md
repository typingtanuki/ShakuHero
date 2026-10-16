# Add KSK contextual register interpretation

## Scope

Implement the June 2026 guide's KSK register reading rules as an opt-in interpretation, separate from the current generic Kinko parser. The source says explicit register signs set the octave; absent a sign, the current octave carries forward; Ri is Otsu, Hi is Kan, and Ro/Tsu after Ri move to Kan unless explicitly marked otherwise. The resulting register carries forward until the next rule or sign.

## Acceptance criteria

- Add an explicit KSK mode/setting; generic Kinko parsing and existing saved notation retain current behavior.
- Test transitions in the guide's explained examples, including Ri–Ro, Ri–Tsu, the following-note register carry, and explicit register override.
- Preserve source note identity separately from register; do not alias app `HI` to `RI` or pitch-deduplicate notes.
- Add round-trip and playback-pitch tests for source-derived examples, with cited guide page references.
- Document that these rules are sourced to the cited KSK guide and are not universal Kinko conventions.

## Sources

[Exercise reference](../reference/kinko-notation-exercises.md), June 2026 guide pp. 18–19, 45–48, and 50–53.
