---

id: "local-audio-drafts"
title: "Reviewing imported local audio"
revision: 13
trailingNewlines: 0
---

# Reviewing imported local audio

Tools > Import accepts WAV and MP3 files and opens the annotation editor after copying the source into private app storage. Desktop stores drafts under `~/.shaku-hero/audio-annotation-drafts`; Android uses app-private files. The recording is not uploaded or added to the repository. Desktop keeps the original MP3 and decodes a private WAV copy for synchronized playback and analysis. The stored source file is never modified.

Imported audio is conditioned only for annotation analysis. An 80 Hz high-pass and 8 kHz low-pass attenuate rumble and hiss; an adaptive 10 ms RMS soft gate reduces low-level noise; leading and trailing blank regions are silenced with 30 ms context; and active samples are peak-normalized toward 0.8 with a 24× gain cap. Edge silencing keeps the original sample count and source-time axis, so note and pitch-contour timings remain aligned. The spectrogram and generated notes reflect this conditioning, while audio playback continues to use the original recording. This conservative filtering does not remove louder overlapping vocals or music and is not source separation. The editor shows a preprocessing status while this pass runs.

The import uses the currently selected shakuhachi length and the annotation default of 80 BPM. The editor shows source audio, a spectrogram, generated note events, pitch-contour evidence, and an editable review timeline. Local changes persist in a private draft, with generated and reviewed events kept separate. The Tools > Annotation picker lists **Saved audio drafts** separately from the three bundled GOT recordings, sorted newest first; each row shows its source name, last-updated date, and reviewed-event count. Any saved draft can be resumed from that list. Pending changes are flushed before the annotation back action or Android system Back navigates away.

When source duration changes, the saved review and evidence remain visible but edits and exports are blocked until the source is reimported. **Use reviewed result** creates an imported song with measured note/rest intervals; it does not certify the result as ground truth.

The transfer dialog distinguishes **Timeline only** version-1 text from **Review backup** (`SHAKU_REVIEW_BACKUP\t1`). Timeline-only text carries note/rest timing, pitch/register, and an optional source fingerprint, but omits generated events, decisions, note dynamics, and acoustic evidence. A review backup preserves generated and reviewed events, decisions, dynamics, acoustic evidence, pitch contour, tempo/length settings, selected analysis channel, and source fingerprint. It does not include audio bytes or local file paths. Restore requires matching source fingerprint and duration, so an identical-file reimport is accepted even with a new draft id; a different file with the same duration is rejected without replacing the current draft. Timeline-only text marks local provenance as unverified; a review backup does not certify the restored review as ground truth.

The local draft stores its `annotation-v1` preparation report, including source and analysis sample counts/rates, leading and trailing blank durations, estimated noise floor, gate threshold, and normalization gain. After import, **Original source** and **Conditioned analysis** switch the spectrogram view; playback always uses the original recording. The editor shows the profile, source sample count/rate, blank durations, and gain. These preparation details are provenance, not a note-accuracy score.

For stereo imports, **Mix**, **Left**, and **Right** select the channel used for both original-source and conditioned spectrograms and for generated transcription; changing the selection refreshes both without changing the stored source or source-time axis. The choice is saved with the draft, while playback remains the original recording. Channel switching is available before reviewed notation edits and is disabled after edits so analysis cannot replace the review; reimport the source to analyze another channel.
