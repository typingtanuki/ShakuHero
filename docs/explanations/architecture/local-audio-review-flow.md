---

id: "local-audio-review-flow"
title: "Local audio import and review flow"
revision: 2
trailingNewlines: 0
---

# Local audio import and review flow

Tools > Import routes WAV and MP3 files into the shared `HeroViewModel` import handler. The platform `AnnotationDraftStorage` immediately copies the selected file into private local storage and hashes the original bytes. On desktop, MP3 is decoded to a companion PCM WAV because the JVM annotation player consumes WAV; the original MP3 remains the source. Android plays and analyzes its private source copy.

The import handler writes an empty draft and navigates with its ID to the shared annotation screen. `AnnotationViewModel` decodes the playable path and estimates source BPM from those raw decoded samples. For local imports only, it conditions the in-memory sample array before transcription and source-spectrogram analysis: band limiting attenuates rumble/hiss, an adaptive RMS gate reduces low-level noise, and edge silence is zeroed with padding while sample count and timeline remain unchanged. Normalization is capped. The stored source file and playback path are unchanged; bundled annotation recordings bypass this preprocessing. The view model then persists the generated event baseline, pitch contour, duration, leading silence, and current review. Timeline edits update only reviewed events and are autosaved through the platform storage adapter. On restart, the latest local draft is loaded; a changed source duration leaves the saved review protected.

The user can use the reviewed timeline to create an imported `ShakuhachiSong`. Event/rest gaps and measured millisecond durations are preserved in song notes; navigation then enters the existing play-mode chooser. Neither local transcription nor this handoff establishes independent ground truth, and no source audio is sent to a service.
