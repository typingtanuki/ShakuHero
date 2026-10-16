# Keep breathing within the written pulse

## Scope

Support the guide's instruction to breathe by shortening the preceding sound while starting the following note on its written beat, without adding an implicit beat of silence. Keep this distinct from the existing app-generated phrase-end breath pauses, which may extend total playback time.

## Acceptance criteria

- Represent an explicit breath opportunity/mark separately from a timed rest and from a generated phrase-end pause.
- In pulse-based exercise playback, breathing does not move later note onsets or change the total written beat count.
- Preserve existing phrase-pause behavior for songs that request it; do not globally remove or reinterpret it.
- Add tests for consecutive beat-aligned notes around a breath, including actual played onset times at normal and accelerated test playback.
- Explain that free-rhythm honkyoku breathing is not covered by this beginner-score rule.

## Sources

[Exercise reference](../reference/kinko-notation-exercises.md), June 2026 guide pp. 28–29 and 45–46.
