# Add KSK notation preset

## Status

Implemented: KSK is a selectable, persisted preset identity that reuses Kinko notation behavior. Remaining source questions concern possible future KSK-specific details and do not block this alias preset.

## Scope

Give users an explicit KSK option in the notation preset selector. KSK-attributed materials use the existing Kinko rendering, input, and pitch behavior; this is a discoverable preset alias, not a claim that the app implements a separate KSK score grammar.

## Evidence and implementation

The [KSK reference](../reference/ksk-notation.md) summarizes the available evidence. Yokoyama’s *Shakuhachi Koten Honkyoku: Practice, Techniques & Notation* describes its note symbols as Kinko style and says school-specific rhythm symbols were omitted. Preserve that distinction in the UI and docs: the app’s input grammar and sixteenth-note duration model remain its own practice conventions, not a transcription of free-rhythm *ma*.

The preset uses the same note glyphs, register marks, card sizing, timing marks, tone mapping, parser, and playback behavior as Kinko. Persist its identity separately from those settings so users can select and retain the KSK label without creating a fake KSK tone mapping or altering existing presets. Keep the new serialized identity optional with a default so existing saved settings decode unchanged.

## Acceptance criteria

- KSK appears as a distinct choice in the existing notation preset dropdown.
- Selecting KSK applies Kinko behavior while retaining a distinguishable KSK preset identity in saved notation settings.
- Existing Kinko, Chikuho, Tozan, Myōan, and Western presets and legacy serialized notation settings continue to work unchanged.
- Tests cover KSK settings parity with Kinko, identity-aware selection, and serialization/legacy decoding.
- Documentation explains that KSK is a discoverability alias using the app’s Kinko path and does not claim full KSK score transcription.
