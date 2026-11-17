---

id: "feature-midi-export"
title: "MIDI export"
revision: 2
trailingNewlines: 0
description: "Explains how selected songs are mapped to Standard MIDI Files, including timing, pitch, expression, save destinations, and export limits."
quadrant: explanation
---

# MIDI export

## Overview

The song playback action menu exports the selected song as a Standard MIDI File (format 0, one track, 480 ticks per quarter note). The exporter maps each shakuhachi pitch and register to an equal-tempered MIDI note using the song recommended flute length, defaulting to 1.8 shaku when no length is recorded. REST and phrase-end events remain silent and retain their timeline duration.

## Timing and metadata

The file contains tempo and time-signature metadata, including their changes. MIDI-imported score-grid positions and gaps are preserved. When a song has measured note durations and no tempo map, measured milliseconds determine note starts and durations at the exported base tempo; notes without measurements use their sixteenth-note duration. This keeps audio-transcription timing available without making MIDI a required transcription intermediate.

## Expression and limits

Note attack and release strength map to MIDI velocities. Volume, expression, brightness, portamento, vibrato, tremolo, aftertouch, and pitch-bend data map to standard MIDI channel messages. Pitch bend uses a two-semitone range and is reset at note end. School-specific fingering, notation glyphs, and articulation labels without a supported MIDI representation are not encoded.

## Saving

On desktop, Export MIDI opens a file chooser; canceling it creates no file. Android saves through shared Music storage, using Music/Shaku Hero on Android 10 and newer. Save and encoding failures are reported in the playback screen.
