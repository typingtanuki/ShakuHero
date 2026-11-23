---

id: "local-audio-drafts"
title: "Reviewing imported local audio"
revision: 5
trailingNewlines: 0
---

# Reviewing imported local audio

Tools > Import accepts WAV and MP3 files and opens the annotation editor after copying the source into private app storage. Desktop stores drafts under `~/.shaku-hero/audio-annotation-drafts`; Android uses app-private files. The recording is not uploaded or added to the repository. Desktop keeps the original MP3 and decodes a private WAV copy for synchronized playback and analysis. The stored source file is never modified.

Imported audio is conditioned only for annotation analysis. An 80 Hz high-pass and 8 kHz low-pass attenuate rumble and hiss; an adaptive 10 ms RMS soft gate reduces low-level noise; leading and trailing blank regions are silenced with 30 ms context; and active samples are peak-normalized toward 0.8 with a 24× gain cap. Edge silencing keeps the original sample count and source-time axis, so note and pitch-contour timings remain aligned. The spectrogram and generated notes reflect this conditioning, while audio playback continues to use the original recording. This conservative filtering does not remove louder overlapping vocals or music and is not source separation. The editor shows a preprocessing status while this pass runs.

The import uses the currently selected shakuhachi length and the annotation default of 80 BPM. The editor shows source audio, a spectrogram, generated note events, pitch-contour evidence, and an editable review timeline. Local changes are saved as a draft and the song selection list in Tools > Annotation offers **Resume draft** for the latest draft. Pending changes are flushed before the annotation back action or Android system Back navigates away. The stored generated events and reviewed events remain separate.

A source-duration mismatch displays the saved review with its evidence but protects it from edits and export until the source is reimported. **Use reviewed result** creates an imported song while preserving event and rest intervals in measured milliseconds; it does not certify the draft as ground truth. The editor and exported version-1 annotation text label local results as unverified. Text exports include a SHA-256 source fingerprint in a comment; older version-1 readers ignore that comment. Exported annotation text and songs contain event data, not the original audio.
