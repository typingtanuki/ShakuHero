# Audio transcription validation

This page records current evidence limits for offline WAV/MP3 transcription. Beads tracks implementation status; the [audio-to-notation reference](../reference/audio-to-notation-conversion.md) describes the current pipeline.

## Current validation evidence

- The offline path produces a monophonic shakuhachi-like transcription using pYIN-style pitch candidates, event grouping, and tempo estimation.
- Historical reports measured three bundled GOT recordings against selected human-validated passages. The recordings and file-backed regression tests have been removed, so those real-recording metrics are not reproducible from the current repository.
- Deterministic MIDI-to-tone roundtrips separately check the app sound model and transcriber. They do not establish accuracy on real performances.
- Detector support, pitch-match rates, and selected-passage metrics are diagnostics, not calibrated probabilities or held-out accuracy claims.

## Known limits

- The transcriber does not separate overlapping instruments or infer a complete tempo map.
- Vibrato, meri, overtones, rests, re-articulations, background sound, and recording conditions can affect pitch and event boundaries.
- Archived GOT comparisons remain diagnostic only; the repository no longer includes the source audio or independent onset/release ground truth.
- Measured event milliseconds are retained, but written sixteenth-note durations are approximate and cannot represent every performance timing nuance.

## Evaluation requirements

Any broader accuracy claim needs permission-cleared audio with independently checked score/audio alignment and event-level note, onset, release, rest, and uncertainty labels. Separate pitch identity from segmentation and timing; split by performer and session before tuning. Keep generated-tone regressions and real-recording comparisons as distinct evidence.
