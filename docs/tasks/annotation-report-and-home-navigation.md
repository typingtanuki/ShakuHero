# Annotation report and home navigation

## Goal

Make annotation review data easy to share and group app entry points around Play, Tools, and Settings. Keep the existing behavior of each playback/practice mode while removing mode-specific import and guided-exercise tabs.

## Ordered work

1. **Annotation report** (`shaku-hero-jxq`): Add an annotation-screen action that opens a plain-text report of the selected song, shakuhachi length, tempo, and current timeline events. Include event timing and pitch/register or REST; provide copy-to-clipboard so reviewers can paste the report into feedback. The report reflects current in-memory edits and does not save to bundled notation.
2. **Home navigation** (`shaku-hero-7z4`): Replace the current home actions with Play, Tools, and Settings. Play opens a mode chooser for Listen, Training, Play Along, Challenge, and Learn. Training is Play Along with Piece Learning enabled; Learn opens the existing beginner course. Tools contains tuner, annotation, and an Import section. Settings behavior remains unchanged.
3. **Remove Guided tab** (`shaku-hero-qqz`): Remove the Guided song-selection tab from playback and practice modes. The Learn entry continues to open the beginner course.
4. **Move import tabs** (`shaku-hero-0am`): Remove String and File tabs from mode song selectors and make both import workflows available from Tools > Import. Preserve import behavior, previews, selected shakuhachi length, and custom range controls.

## Acceptance criteria

- Annotation report text contains enough event-indexed timing and pitch/register information to correlate with spectrogram annotations; copy action copies the complete current report.
- Home has only Play, Tools, and Settings as its primary actions. Play exposes the five named modes, and Tools exposes tuner, annotation, and import entry points.
- Listen, Training, Play Along, and Challenge retain their intended behavior; Training enables Piece Learning without changing ordinary Play Along defaults.
- No playback/practice mode shows Guided, String, or File tabs after the ordered migration.
- String and File imports remain available under Tools and preserve their current parsing and preview features.
- Update UI reference documentation and release notes after implementation. Keep each item linked to its Beads issue and complete/commit each bead in order.
