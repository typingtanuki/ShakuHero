---

id: "audio-channel-selection"
title: "Audio channel selection"
revision: 1
trailingNewlines: 0
---

# Audio channel selection

The desktop transcription and cleaning tools support an explicit analysis channel for stereo WAV/MP3 input. Set `-PaudioChannelSelection=mix|left|right` on `:composeApp:transcribe` or `:composeApp:cleanAudio`, or pass `--audio-channel mix|left|right` to the direct CLI. The default is `mix`, which averages all channels; `left` and `right` select the first and second channel respectively, with `right` falling back to the first for mono input. The selected channel is recorded as `audioChannelSelection` in lossless transcription diagnostics. Channel selection changes the mono analysis/cleaned output, not the source file or its frame clock.
