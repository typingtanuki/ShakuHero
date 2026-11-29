---

id: "expression-curve-timing-and-resume"
title: "Expression-curve timing and resume"
revision: 1
trailingNewlines: 0
---

# Expression-curve timing and resume

Expression-curve points with the same playback timestamp are applied together before the next audio segment, so simultaneous controls such as pitch bend and modulation both reach the player. Resuming within a note restores controls from points at or before the resume time and continues the volume ramp from the resumed progress without marking the segment as a repeated-note articulation.
