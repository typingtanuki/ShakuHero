---

id: "bpm-fields"
title: "Source and generated BPM"
revision: 4
trailingNewlines: 0
---

# Source and generated BPM

The **Playback** popup shows two distinct tempo values. **Source audio BPM** is the raw TempoDetector estimate from the recording, with its confidence; it is read-only evidence and may be unavailable. It is independent of the fixed BPM override used to build the initial transcription.

**Generated song BPM** is editable from 40 to 120 BPM and is saved with the local draft. Changing it does not change reviewed event start/end milliseconds or the generated-tone preview timeline. When **Use reviewed result** creates a song, this BPM sets the song initial tempo and converts measured event durations to written sixteenth-note units; each note retains its measured milliseconds. The text report lists both tempo values and source confidence. Changing the selected flute length re-runs pitch analysis but does not change either the raw source BPM/confidence or the generated song BPM. A draft whose audio duration no longer matches its source cannot have its tempo edited.
