# Notation fidelity roadmap

This roadmap groups the open task documents into dependency-aware phases. Complete shared notation-model and rendering work once, then apply it to each school. Preserve existing presets and persisted settings throughout; add focused tests with each change and update reference documentation only to describe verified behavior.

## 1. Kinko

The Kinko-specific fidelity tasks are complete.

## 2. Tozan

Tozan-ryū notation support is implemented as a selectable, partial practice view with glyph conversion, registers, timing, rests, expression marks, and user-calibrated pitch targets. The reference documents its current limitations; do not treat the preset as a complete score transcription.

## 3. Chikuho

Use this order to establish note identity and core score structure before adding dependent marks:

The core Chikuho glyph mapping and parser round-trip are complete. Continue with register marks, duration ticks, measured rests, and expression marks in the order below.

1. [Chikuho register glyphs](chikuho-register-glyphs.md) — associate register marks with the resolved note glyphs.
2. [Chikuho duration ticks](chikuho-duration-ticks.md) — define the baseline and subdivision behavior on the notation backbone.
3. [Chikuho measured rest tokens](chikuho-measured-rest-tokens.md) — render beat counts against the established duration model.
4. [Chikuho expression marks](chikuho-expression-marks.md) — distinguish breath and ornament marks from measured rests and endings.

## 4. Myōan Taizan-ha

1. [Myōan Taizan-ha notation support](add-myoan-notation.md) — add the primary glyph vocabulary, modifiers, registers, vertical layout, pauses/breaths/section boundaries, and ornaments.
2. [Myōan alternate number notation](add-myoan-number-notation.md) — add the 一–五 presentation layer after primary note identities are available. Keep it display-only and separate from score parsing.

## Shared completion checks

Apply these across the phases rather than duplicating them per school:

- Keep notation-specific glyphs and meanings isolated; do not change existing Kinko input semantics or other presets unintentionally.
- Preserve musical identity when changing notation display, and preserve settings compatibility when adding presets.
- Test conversion/parsing, model distinctions, rendering, and duration/pitch edge cases relevant to each task.
- Update the relevant notation reference and UI documentation after behavior is implemented; state approximations and school/edition-dependent limits explicitly.
- Run the focused desktop tests, `./gradlew ktlintCheck`, and `./gradlew assemble` before considering the roadmap complete.
