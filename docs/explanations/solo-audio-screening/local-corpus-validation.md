---

id: "local-corpus-validation"
title: "Local corpus limits"
revision: 4
trailingNewlines: 0
---

# Local corpus limits

The owner permits local training and evaluation on all current and future entries, but not redistribution. Keep the audio, label CSV, temporary conversions, reports, and learned weights outside Git. Any corpus-dependent test must check that the manifest and every referenced local recording exist and skip explicitly when the corpus is unavailable.

At the evaluated 203-recording snapshot, labels covered 101 `shakuhachi solo` files and 102 other shakuhachi-containing files. The latter include accompaniment, singing, effects, and multiple-shakuhachi labels. These are recording-level labels, not event-level pitch, onset, offset, rest, or ornament annotations. They do not include non-shakuhachi, other-wind-only, or poor/noisy examples. The available split is by file hash only; the manifest has no performer or original-source grouping. Embedded metadata contained no artist, performer, composer, source, comment, or description fields. Independent double-review of the labels is not documented.

The dataset owner clarifies that YouTube references in the sibling download manifest are upload destinations for staged files, not original recording sources. They must not be used as source-provenance or performer identifiers. The model's held-out metrics therefore apply only to this local shakuhachi-containing recording snapshot and do not support source-independent or instrument-detection claims; see [Solo-audio screening](../solo-audio-screening.md) for the measured results.
