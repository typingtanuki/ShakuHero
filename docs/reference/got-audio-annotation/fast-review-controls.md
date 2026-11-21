---

id: "fast-review-controls"
title: "Fast event review and corrections"
revision: 3
trailingNewlines: 0
---

# Fast event review and corrections

Select an event and use **Play span** to hear it once with up to 750 ms of context on each side, or **Loop span** to repeat that same range on the selected playback tracks. **Stop span loop** or Pause stops auditioning; manually seeking leaves the loop and continues normal playback. Selection or note edits do not move the range of a running loop. Move the playback slider into the selected event and choose **Split at playhead** to split it at that millisecond and select the right-hand event. The split requires at least 50 ms on each side. **Focus** zooms around the entire selected event with up to 1.5 seconds of context on each side; **Full timeline** restores the regular horizontal view. **Time (ms)** edits whole-millisecond boundaries and rejects invalid, overlapping, or out-of-recording ranges. **Rest** marks a selected pitched event as a rest. **Undo** and **Redo** restore timeline events, exact boundaries, and selection, with a 50-edit history limit. After a timeline edit, the previous generated-tone spectrogram remains visible while its replacement is computed, so review does not have to wait for the redraw; until it completes, that comparison can still reflect the previous timeline.
