# Playback and play-along logic

## Overview

Hero mode combines two independent activities: timed guide playback and microphone-based pitch matching. The guide follows the song timeline at the selected BPM; enabling the microphone adds feedback but does not gate the guide on a correct note.

## Hero playback lifecycle

`HeroViewModel` owns the selected song, playback job, current note, pause state, and UI progress.

- Selecting a song prepares the tone player and resets progress to the beginning.
- Play starts or resumes the coroutine that walks the song's note list.
- Each note or rest is timed using its sixteenth-note duration and the selected BPM. Non-rest notes are sent to the injected tone player when available. An explicit breath marker (`breathPause`, rendered as △ in notation styles that use that mark) shortens the preceding sound by one sixteenth when another playable note follows, while preserving the written event slot and next onset. It does not add a timed rest; a normal timed rest remains unchanged.
- Tone generation defaults to Neutral. Interpretive mode adds restrained pitch/vibrato flourishes and a volume taper that reaches one-third reduction at four whole notes while leaving whole-note-length sounds at full intensity. Independently of tone style, playback adds a half-note breath at phrase ends after more than three whole notes of net duration; rests longer than a half note reset the count, shorter rests subtract from it. The thicker dotted phrase-end line marks this pause, which is included in guide and play-along timing. Interpretive gestures are generic, not school-specific readings. Timed expression segments are bounded by the note's duration, including measured audio-derived durations.
- Pause cancels the playback job and stops the guide tone while retaining the current progress for resumption.
- Stop cancels playback and listening, resets note/progress state, and returns to the beginning.
- Clicking a rendered note updates the current position, allowing practice to jump within the song.

For songs with explicitly entered `KinkoScoreTiming`, note onsets and durations come from the source timing model rather than being inferred from adjacent `noteDuration` values. The one-sixteenth breath cutoff is a playback approximation, not a model of a real breath; free-rhythm honkyoku breathing is not covered. Kinko-style silent beat points are not automatically treated as breath marks. Hero and Challenge playback use those positions at the selected BPM, and the Kinko card layouts use the same positions for beat marks and any blank timing gaps. Silent beat points are visual markers, not rest events. Songs without source timing retain the existing sixteenth-unit sequence behavior.

UI progress and note scheduling use the same per-note clock. Output latency is not added at every note boundary, since that would accumulate as silence and slow the song; device buffering may still create a small fixed offset between the display and audible output.

## Pitch matching

When microphone listening is enabled, captured samples are checked against the expected note by `ExpectedNoteDetector` (currently `GoertzelNoteDetector`). The ViewModel exposes the detected pitch and match progress to the UI. The tuner instead uses `YinPitchDetector` to estimate an unconstrained pitch. The two displays can therefore respond differently to the same recording.

## Challenge mode

Challenge mode has a separate `ChallengeViewModel` and dynamic-layout progress. It adds a countdown/lead-in and accuracy tracking while sharing the song inputs and platform audio services. Its time-signature visibility preference only controls the marker; the selected meter remains part of the song data.

Implementation details can change; the ViewModels and playback components are the source of truth. Related user-facing controls are listed in the [UI reference](../reference/ui-reference.md).
