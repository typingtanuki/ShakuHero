# Record and replay a learner performance

## Goal

Let a player record their own performance, replay it with the score cursor in sync, and fade between the recording and the app's guide tone.

## Acceptance criteria

- Let the learner explicitly start/stop a local recording during song practice and replay or delete the take.
- Synchronize score progress to the recording timeline on replay, including a stable offset for the take's start; keep the original score and timing unchanged.
- Provide a continuous mix/fade control from the learner's recording to the generated guide tone, including clear endpoints for hearing either one alone.
- Avoid opening a second microphone capture while pitch matching is active; share or coordinate the existing capture lifecycle.
- Request microphone permission before recording, explain local storage/retention, and provide deletion controls.
- Handle pause, stop, song changes, app navigation, and interrupted capture without leaking audio resources or losing a completed take.
- Add tests for score synchronization, mix endpoints, persistence/deletion, and recording interruption.

## Open behavior detail

Decide how replay stays aligned when a learner's performance drifts from the guide tempo: preserve the recorded timing and follow it, or offer a corrected/warped replay. Do not silently time-stretch a take.
