---

id: "audio-annotation-drafts"
title: "Local audio annotation drafts"
revision: 2
trailingNewlines: 0
---

# Local audio annotation drafts

`AudioAnnotationDraft` stores a private source path and SHA-256 fingerprint, decoded/playable path, source duration, leading silence, selected shakuhachi length and BPM, the original generated event baseline, the editable reviewed event list, and the pYIN pitch contour. Each event retains start/end milliseconds, pitch/register, and optional acoustic F0 candidates. The generated and reviewed lists stay distinct so restarting the editor cannot replace edits with a fresh transcription.

Android stores JSON and copied audio in app-private files. Desktop stores them under `~/.shaku-hero/audio-annotation-drafts`; desktop MP3 imports retain the original MP3 and a companion decoded WAV for the JVM audio player. Android uses `AtomicFile` for draft JSON; desktop uses an atomic move where supported and a replace-existing move otherwise. Drafts remain local unless a user explicitly exports annotation text or an imported song. Text exports include the source fingerprint and an unverified-review label; they do not include audio bytes.
