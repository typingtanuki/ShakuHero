---

id: "accompanied-recording-assessment"
title: "Accompanied-recording assessment"
revision: 6
trailingNewlines: 0
---

# Accompanied-recording assessment

## Overview

The offline transcription path is for a monophonic shakuhachi-like line. `AudioFileTranscriber` analyzes mono-decoded samples with a single pYIN candidate sequence; it does not separate sources or produce concurrent instrument tracks. The [audio-to-notation reference](../../reference/audio-to-notation-conversion.md) explicitly excludes polyphonic source separation, so accompanied transcription is not a supported capability.

Archived GOT diagnostics compared detected events with a shakuhachi score; the source recordings have since been removed from the repository. They can expose disagreements between that score and the monophonic output, but they do not annotate which acoustic source produced each pitch, mark accompaniment events, or provide source-separated stems. The [transcription diagnostics](../audio-transcription-diagnostics.md) also note that complete human-reviewed pitch/timing labels and verified audio-score alignment are absent. These recordings therefore cannot establish whether accompaniment is a source-separation problem or a transcription/alignment error.

No source-separation change is justified by the current evidence: the repository has no rights-cleared, held-out set with target shakuhachi notes and independently annotated accompaniment/noise tracks. The [screening-corpus audit](../solo-audio-screening.md#current-validation-status) independently documents the repository's missing rights-cleared held-out set. Keep the existing monophonic scope and do not claim polyphonic support.

A future evaluation should use rights-cleared recordings with human-reviewed target-line pitch/timing and accompaniment labels, including koto/other instruments, voice, percussion, multiple shakuhachi, and noisy conditions. Split by performer, recording, and source; compare the current monophonic baseline with any separation approach on the same held-out recordings. Report target-line event precision/recall and timing, accompaniment false positives, and abstention/coverage. Add separation only if it yields a reproducible held-out benefit without degrading clean solo transcription.
