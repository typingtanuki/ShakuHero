---

id: "pitch-identity-review"
title: "Reviewing acoustic pitch identity"
revision: 3
trailingNewlines: 0
---

# Reviewing acoustic pitch identity

The automatic transcription note lane marks events with multiple close pitch-table identities using `?`. Select an event to inspect its median acoustic F0 and candidate note/register labels in the note editor, then choose notation manually. The candidates are equal-tempered pitch-table matches, not inferred fingerings or school-specific notation; the measured F0 is not a correctness score.

Splitting, resizing, or merging an event makes the edited span’s per-event acoustic F0 summary unavailable rather than reusing a median from a different interval. This does not remeasure F0: the original contour remains unchanged, and local review edits do not replace the generated-event baseline.

For the fast review actions, see [Fast event review and corrections](fast-review-controls.md).
