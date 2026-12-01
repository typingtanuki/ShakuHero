# Current engineering limits

## Overview

This page records constraints that affect how ShakuHero should be used and extended. It is not a release checklist or a history of fixes; verify behavior against the current source before relying on implementation details.

## User-visible constraints

- **Pitch targets are theoretical.** The pitch table maps flute length to equal-tempered frequencies and does not calibrate an individual instrument.
- **MIDI is converted, not reproduced.** Polyphonic tracks are reduced to a monophonic line, note lengths may be quantized, and the fingering/register mapping is selected by a cost model.
- **Audio transcription is approximate.** WAV/MP3 transcription works best with a clear, mostly monophonic shakuhachi recording. It does not separate instruments or recover a source score.
- **Notation is a practice aid.** The app models a limited note/fingering vocabulary. Its Kinko/Chikuho labels and Western staff view should not be treated as authoritative editions; see [Notation fidelity](../reference/notation-fidelity.md).
- **Audio differs by device.** Shared analysis does not guarantee equal microphone access, latency, or tone quality across Android and desktop hardware.

## Engineering areas needing ongoing validation

- Keep tests for MIDI tempo-map parsing, track conversion, note duration quantization, and malformed inputs aligned with parser changes.
- Verify pitch detection and generated tone behavior against recordings and physical instruments; synthetic tests alone cannot establish real-world calibration or latency.
- Add source-verified examples and expert review before claiming school-specific notation fidelity.
- Check platform file decoding and permission behavior on supported Android and desktop versions when those adapters change.

These are boundaries of the current product and test evidence, not promises about future features.
