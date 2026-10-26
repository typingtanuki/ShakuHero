# Learner recordings and replay

Play Along can capture one learner performance per song, replay it alongside the generated guide tone, and delete it. Capture reuses the microphone stream already used for pitch matching. The recording is stored in app-private storage and is not included in practice-history summaries. Android system backup may retain a copy according to the device's backup settings.

Each take stores its PCM samples, sample rate, song identifier, and score position at the start. Replay starts at that note and progress offset, then scales guide playback to the recording's total duration. It does not change the source song or time-stretch the learner's audio. This linear pacing does not track note-by-note rubato. Pausing the guide while recording temporarily stops adding samples until playback resumes; microphone matching remains active. The replay is not a technique evaluation.

The take remains in app storage until it is deleted or replaced by another recording for the same song; any Android backup copy follows Android's retention settings. Recording is capped at five minutes. See [Record and replay a performance](../../how-to/record-and-replay-take.md) for the user steps.
