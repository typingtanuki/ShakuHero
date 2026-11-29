---

id: "audio-annotation-drafts"
title: "Local audio annotation drafts"
revision: 4
trailingNewlines: 0
---

# Local audio annotation drafts

`AudioAnnotationDraft` stores a private source path and SHA-256 fingerprint, decoded/playable path, source duration, leading silence, selected shakuhachi length and BPM, the original generated-event baseline, the editable reviewed event list, and the pYIN pitch contour. Each event retains start/end milliseconds, pitch/register, review decision, acoustic F0 candidates, and a serializable shakuhachi note with its expression and dynamics. An optional `endVolume` stores the final amplitude when a ramp is split or requantized into a note shorter than the four-sixteenth marker minimum. Generated and reviewed lists stay distinct so restarting the editor cannot replace edits with a fresh transcription.

Android stores JSON and copied audio in app-private files. Desktop stores them under `~/.shaku-hero/audio-annotation-drafts`; desktop MP3 imports retain the original MP3 and a companion decoded WAV for the JVM audio player. Android uses `AtomicFile` for draft JSON; desktop uses an atomic move where supported and a replace-existing move otherwise. Drafts remain local unless a user explicitly exports annotation text or an imported song. Timeline-only `SHAKU_ANNOTATION\t1` text contains notation timing/pitch and an optional source-fingerprint comment, but omits generated events, decisions, dynamics, and acoustic evidence. `SHAKU_REVIEW_BACKUP\t1` preserves generated and reviewed events, decisions, note dynamics, acoustic evidence, pitch contour, tempo/length settings, and source fingerprint; it omits local paths and audio bytes. Restore matches by source fingerprint and duration, not a transient draft id.
