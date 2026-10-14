# Make ViewModel audio cleanup reliable

**Priority: P1 — resource lifecycle**

Review `HeroViewModel` shutdown and navigation paths. Ensure playback jobs, tone output, and microphone capture are stopped before the processing scope is cancelled.

## Acceptance

- Cleanup does not depend on a coroutine launched into a scope that is immediately cancelled.
- Tone and capture resources stop on ViewModel clearing and normal stop/navigation paths.
- Add focused tests where platform abstractions allow; verify platform resource cleanup remains intact.
