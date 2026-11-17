---

id: "local-corpus-validation"
title: "Local corpus limits"
revision: 2
trailingNewlines: 0
---

# Local corpus limits

A user-provided recording set is available outside this repository. The owner permits local training and evaluation but not redistribution; do not add its audio or label manifest to Git. Any corpus-dependent test or evaluation must first confirm that the local label manifest and every referenced audio file exist; skip explicitly when the local corpus is unavailable.

The dataset owner clarifies that the YouTube references in the sibling manifest are upload destinations for staged files, not the original recording sources. The manifest does not establish original source provenance, performer identity, or rights metadata. Current labels cover shakuhachi-containing recordings (solo and several accompaniment categories), but not non-shakuhachi, other-wind-only, or poor/noisy examples. This set can support limited solo-versus-mixed analysis, but not performer-independent splits, the full screening classifier acceptance criteria, or broad accuracy claims.
