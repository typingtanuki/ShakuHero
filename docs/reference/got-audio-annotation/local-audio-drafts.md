---

id: "local-audio-drafts"
title: "Reviewing imported local audio"
revision: 4
trailingNewlines: 0
---

# Reviewing imported local audio

Tools > Import accepts WAV and MP3 files and opens the annotation editor after copying the source into private app storage. Desktop stores drafts under `~/.shaku-hero/audio-annotation-drafts`; Android uses app-private files. The recording is not uploaded or added to the repository. Desktop keeps the original MP3 and decodes a private WAV copy for synchronized playback and analysis.

The import uses the currently selected shakuhachi length and the annotation default of 80 BPM. The editor shows source audio, a spectrogram, generated note events, pitch-contour evidence, and an editable review timeline. Local changes are saved as a draft and the song selection list in Tools > Annotation offers **Resume draft** for the latest draft. Pending changes are flushed before the annotation back action or Android system Back navigates away. The stored generated events and reviewed events remain separate.

A source-duration mismatch displays the saved review with its evidence but protects it from edits and export until the source is reimported. **Use reviewed result** creates an imported song while preserving event and rest intervals in measured milliseconds; it does not certify the draft as ground truth. The editor and exported version-1 annotation text label local results as unverified. Text exports include a SHA-256 source fingerprint in a comment; older version-1 readers ignore that comment. Exported annotation text and songs contain event data, not the original audio.
