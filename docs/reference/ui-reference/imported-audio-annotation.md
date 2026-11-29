---

id: "imported-audio-annotation"
title: "Importing and validating local audio"
revision: 5
trailingNewlines: 0
---

# Importing and validating local audio

Tools > Import accepts WAV and MP3 audio. Selecting a file copies it locally and opens Audio annotation directly. The source audio remains in private app storage and is not uploaded. Desktop keeps an original MP3 plus a decoded WAV for playback.

The Tools > Annotation picker lists every saved local audio draft separately from the three bundled GOT recordings. Rows show the source name, last-updated date, and reviewed-event count; any saved draft can be reopened.

The editor shows a local-draft notice and source-duration mismatch warning when applicable. Generated events and acoustic pitch evidence remain distinct from reviewed timeline edits. A changed source duration protects the prior review and disables edits/export until the source is reimported. The transfer dialog separates timeline-only version-1 text from a versioned full review backup. A backup preserves generated/reviewed events, decisions, dynamics, acoustic evidence, and source fingerprint; restore supports identical-file reimports with a new draft id and rejects different audio of the same duration without overwriting the active draft. Neither format includes audio bytes. **Use reviewed result** opens the result in the existing play-mode flow with measured note/rest timing; it does not certify the result as ground truth.

The **Playback tracks** picker separates source audio from the editable generated notation. A local draft without a human reference offers **Audio only**, **Generated only**, and **Audio + generated**; human-only and audio-plus-human options appear only when a human reference is supplied. See [Annotation playback](../got-audio-annotation.md#playback) for track, speed and timing behavior. Timeline-only text labels local provenance as unverified; a review backup restores review data without certifying ground truth.

Automatic length mode reports plausible flute-length candidates when the audio is ambiguous. The selected review length is stored separately from the original preferred length, and reopening a saved draft retains both the selection and the ambiguity notice.
