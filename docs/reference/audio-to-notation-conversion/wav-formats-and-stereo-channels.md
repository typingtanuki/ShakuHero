---

id: "wav-formats-and-stereo-channels"
title: "WAV formats and stereo channel selection"
revision: 4
trailingNewlines: 0
---

# WAV formats and stereo channel selection

For desktop WAV and WAVE input, the parser supports signed PCM 16-, 24-, and 32-bit samples, 32-bit IEEE float, and WAVE_FORMAT_EXTENSIBLE with PCM or IEEE float subformat GUIDs. Extensible PCM respects validBitsPerSample in its container; unsupported subformats and bit depths return specific format errors. Decoding preserves the source frame count and sample rate for analysis.

Stereo and multichannel audio is reduced to one analysis channel. `mix` averages every channel; `left` selects the first channel; `right` selects the second channel, falling back to the first for mono input. The desktop CLI accepts `--audio-channel mix|left|right` for transcription and cleaning. The selected channel affects analysis only; the source recording is unchanged.
