---

id: "annotation-generation-progress"
title: "Annotation generation progress"
revision: 2
trailingNewlines: 0
---

# Annotation generation progress

While opening a recording, the annotation editor shows whether it is decoding audio, transcribing notes and estimating tempo, building the timeline, or waiting for source playback. Source-audio spectrogram generation runs alongside transcription and shows a percentage based on analyzed frames. These statuses stay visible when the controls are collapsed. In the expanded controls, sound-model progress follows generated timeline samples and resets when notes, boundaries, or shakuhachi length change. Each progress bar disappears when that spectrogram finishes.
