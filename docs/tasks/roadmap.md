# Notation fidelity roadmap

This roadmap groups the open task documents into dependency-aware phases. Complete shared notation-model and rendering work once, then apply it to each school. Preserve existing presets and persisted settings throughout; add focused tests with each change and update reference documentation only to describe verified behavior.

## 1. Kinko

Resolve the Kinko-specific musical semantics before extending its rendering:

1. [Kinko Hi glyph and pitch](kinko-hi-glyph-and-pitch.md) — decide the supported identity/glyph convention and align guide and converter.
2. [Kinko U and Go no Hi coverage](kinko-missing-notes.md) — define model semantics and pitch/fingering behavior, or explicitly document unsupported cases.
3. [Kinko rhythm-mark quantization](kinko-rhythm-mark-quantization.md) — specify the duration-unit mapping and its visual quantization.
4. [Kinko phrase and pause marks](kinko-phrase-and-pause-marks.md) — distinguish breath, full rest, and phrase/section ending in the model and display.

The note identity and pitch decisions establish semantics for the rhythm and phrase work that follows.

## 2. Tozan

Implement [Tozan-ryū notation support](add-tozan-notation.md) after the shared timing, rest, register, and expression representation is settled. Its task covers preset/settings compatibility, note and modifier conversion, registers, duration marks, measured rests, breath/section distinctions, ornaments, practice-view rendering, and focused tests. Reuse the shared concepts established for Kinko where their semantics match, without assuming school-specific symbols have identical meanings.

## 3. Chikuho

Use this order to establish note identity and core score structure before adding dependent marks:

1. [Chikuho core note glyphs](chikuho-core-note-glyphs.md) — align the five glyphs and parsing.
2. [Chikuho register glyphs](chikuho-register-glyphs.md) — associate register marks with the resolved note glyphs.
3. [Chikuho duration ticks](chikuho-duration-ticks.md) — define the baseline and subdivision behavior on the notation backbone.
4. [Chikuho measured rest tokens](chikuho-measured-rest-tokens.md) — render beat counts against the established duration model.
5. [Chikuho expression marks](chikuho-expression-marks.md) — distinguish breath and ornament marks from measured rests and endings.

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
