---

id: "feature-notation-image-export"
title: "Notation image export"
revision: 4
trailingNewlines: 0
description: "Explains how the play-along notation image export is rendered and shared."
quadrant: explanation
---

# Notation image export

## Overview

Notation image export lets a player save or share a visual copy of the currently selected song notation from the play-along screen. It uses the selected notation layout and its notation preferences, so the exported picture reflects the same notation vocabulary the player sees in the application.

## User flow

The player opens a song in play-along and chooses the image action in the song toolbar. A preview dialog displays the notation and permits horizontal and vertical inspection before export. Export PNG captures the notation renderer, converts the captured pixels to PNG, then hands the output to the platform service. The action shows a progress indicator while the platform service runs; failures are displayed in the dialog and leave it open for retry. Cancelling the preview dialog aborts before export.

Android writes the PNG to the app cache and presents the Android share sheet with an `image/png` attachment. The image is exposed to recipient apps through a narrowly scoped FileProvider path for the notation-export cache directory. The receiving app controls whether and where the image is saved or shared; ShakuHero does not receive the eventual save or cancellation result. Desktop opens a save-file chooser, proposes a sanitized title with a `.png` suffix, and writes the PNG only after a destination is selected. Cancelling the desktop chooser leaves the dialog open.

## Rendering and settings

The export uses the same `DynamicNoteColumn`, `WesternNoteSheet`, or right-to-left card notation renderer selected by the current layout preference. It receives the current song notes, notation settings, length, timing metadata, and silent-beat-marker setting. It renders notation rather than playback controls or the rest of the play-along screen. The export uses a static copy of playback state: current-note progress and loop-endpoint highlights are cleared so the image presents the full song from its beginning. The dynamic layout receives an explicit content height calculated from lead-in units and the maximum timed-note endpoint, including Kinko source timing when available, so the full note sequence is within the capture bounds.

The image is a raster PNG, not an editable score or vector document. Pixels are captured at the Compose rendering density. Very long scores can therefore produce large images and memory use proportional to pixel width times height. The desktop encoder preserves dimensions and pixel colors; a focused desktop test checks those values after decoding the PNG. The Android exporter uses the same pixel array and PNG format through Android Bitmap compression.

## Boundaries and failure behavior

Image content is generated from the current in-memory play-along state. This action does not change or replace the bundled notation file. Android cache output may be removed by the operating system; long-term retention is the responsibility of the receiving share target. The desktop save path is user-selected. An empty song disables export. Capture, encoding, file-writing, and chooser errors are caught and shown in the dialog instead of silently dismissing it.
