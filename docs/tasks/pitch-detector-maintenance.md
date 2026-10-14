# Clarify pitch detector state and timestamps

**Priority: P3 — maintenance**

Remove unused detector state and define what the returned timestamp measures. Optimize the difference-function work only if profiling on supported targets shows a meaningful cost.

## Acceptance

- Remove state that has no effect on detection.
- Timestamp semantics are accurate and covered by a focused test if the API is retained.
- Do not change detection behavior or add optimization complexity without measured need.
