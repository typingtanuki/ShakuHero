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

## Implemented behavior

Replay stores the score note and within-note progress at recording start, then linearly scales remaining guide timing to the take's total duration. Recorded samples are not time-stretched and the source score is not edited. Individual note attacks are not aligned to local rubato; the replay is a self-practice aid, not a technique assessment.
