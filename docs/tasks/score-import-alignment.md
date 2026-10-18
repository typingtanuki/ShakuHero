# Import printed scores and align recordings

## Goal

Reduce manual setup when a learner wants to practise from a printed score or an existing performance recording.

## Acceptance criteria

- Explore image-to-notation recognition for supported score layouts and show an editable, confidence-marked result before creating a song.
- Preserve the original image and let users correct note identity, register, and rhythm; never treat uncertain recognition as authoritative.
- Allow an audio recording to be aligned with the corrected note sequence, with manual correction when automatic timing is uncertain.
- Keep score reading, timing inference, and audio recognition limitations visible and separate.
- Use permission-cleared sample scores for regression tests and do not claim support for unverified schools/editions.
