---

id: "canvas-and-playback-state"
title: "Canvas and playback state"
revision: 1
trailingNewlines: 0
---

# Canvas and playback state

The notation renderer is placed on a 1200 dp-wide canvas rather than captured as a pixel-identical screenshot of the visible viewport. The selected notation layout and glyph settings remain in effect, while responsive wrapping can differ from the live screen. Rendering uses a static copy of playback state: the current-note marker and playback/play-along progress are cleared, and dynamic notation starts at the beginning so the exported image includes earlier notes even when export is opened during playback. The dynamic layout height is based on the lead-in plus the maximum timed-note endpoint; Kinko source timing is used when present.
