# Notation Fidelity: What the App Shows and What It Does Not

ShakuHero provides notation-inspired practice views. Its Kinko, Chikuho, Tozan, and Myōan presets are useful labels for app configurations, not a guarantee that the display reproduces every published score or school convention. Shakuhachi notation varies by school, lineage, repertoire, teacher, and edition. This review compares the implementation with broad conventions; it is not a scholarly or teacher-approved transcription audit.

## What the app implements

| App view | Implemented representation | Relationship to a real score |
|---|---|---|
| **Kinko preset** | Kana labels for ロ, ツ, レ, チ, リ, ヒ and meri variants; 乙/甲/大甲 register labels; note cards arranged for practice. | The basic note names and register vocabulary are recognizable Kinko-style concepts. The cards, simplified note-duration dots, and limited technique marks are an app-specific teaching display, not a facsimile of a complete Kinko score page. |
| **Chikuho preset** | Five core kana and register dots, a scaled backbone with subdivision branches, beat-counted rest circles, breath, shading, Nayashi, Atari, and rolling-pattern marks; the app-only HI endpoint remains い. | A partial practice-card view: shading is visual only, register text input uses shared Kanji prefixes, and timing/rest layout is simplified rather than a complete Chikuho score transcription. |
| **Tozan preset** | Tozan core kana, register dots, duration/backbone cards, measure-end lines, rest/breath/ending distinctions, ornament marks, and optional user-calibrated pitch targets for each base-note/modifier/register combination. | A partial card practice view; it lacks a full score-page grid. Meri/kari targets are user-calibrated because no supported Tozan-specific default cents table is available; uncalibrated modified notes do not synthesize or match. |
| **Myōan preset** | Taizan-ha core kana, meri/dai-meri labels, Kan/Dai-Kan dots, proportional-height cards and long-note tails, context-sensitive 〇/`||` boundaries, △ breaths, and the listed articulation/ornament marks. | A partial practice view with app-unit-based spacing, not a score facsimile. Modified notes use the base-note pitch target without an inferred cents offset; this does not reproduce the player's expressive meri intonation. The separate Myōan numbers display maps 一–五 to RO–RI without changing note identity. |
| **Dynamic view** | A vertically scrolling/card practice layout with duration-sized elements. | A modern training interface, not a traditional notation system. |
| **Western view** | Equal-tempered pitches mapped to MIDI note numbers and placed on a treble staff. | A Western-staff-oriented visualization of the app's pitch model. It does not preserve every spelling, key signature, or rhythm detail of a professionally engraved score. See the rendering limitation in the [project review](../explanation/project-review.md). |

For the Kinko preset, ヒ denotes the app's fixed high-end HI note one octave above Ro. It is not an implementation of every source-specific 五のヒ or alternate ハ / 比 fingering. The glyph definitions are in `data/notation/NoteGlyphConverters.kt`; presets are in `data/notation/NotationSystem.kt`; the note and fingering subset is in `data/ShakuhachiNote.kt`. The Western pitch conversion and drawing are in `ui/components/WesternNoteSheet.kt` and `data/ShakuhachiPitchDatabase.kt`.

### Tone mapping setting

The **Tone mapping** control is independent of the displayed glyph set, and each notation preset selects a matching default. Kinko retains the app's approximate 25-cent Tsu-meri adjustment; Chikuho uses the app's equal-tempered semitone variants without that Kinko-only adjustment; Tozan uses measured targets for modified notes and has no supported uncalibrated meri/kari target; Myōan maps modified notes to their base-note target because a reliable universal offset is not established. The Chikuho semitone model and Myōan base-note target are practice approximations, not authoritative school-specific intonation. Tone mapping does not change glyph parsing or MIDI's semitone-based import.

## Where the model is a useful approximation

- The app models a five-hole instrument with a compact set of open, closed, and partially covered hole states. This communicates common fingering patterns, but cannot express every alternative fingering or instrument-specific technique.
- Meri and dai-meri are represented as named variants. The Kinko Tsu-meri pitch target is modeled 25 cents below its equal-tempered semitone reference, based on the approximate guide convention. Tozan modified-note targets can use player-measured centers and accepted ranges; this does not make them universal, since real meri/kari depend on embouchure, instrument, and context. Other uncalibrated variants remain approximations.
- Otsu, Kan, and Dai-kan are stored as register choices and mapped to fixed offsets. Register names are widely used, but their marking and octave treatment can differ between scores.
- The note inventory centers on the familiar Ro/Tsu/Re/Chi/Ri/Hi sequence and selected meri variants. It does not encode the full vocabulary of ornaments, articulations, breath marks, alternate fingerings, or school-specific symbols found in real parts.
- The pitch database uses equal temperament derived from a standard length table. A real flute's tuning depends on its construction, bore, temperature, player, and playing technique. The length setting cannot calibrate those differences by itself.

## How to read the labels responsibly

Treat a Kinko, Chikuho, Tozan, or Myōan card as an aid to identifying the app's note and fingering target. Do not assume that a single suffix, dot, tick, register prefix, or hole picture has the same meaning in every school's printed notation. The current card settings and parser syntax are app conventions unless a source-specific mapping is explicitly documented.

The Western view is likewise a translation for practice. The renderer derives pitches from the selected flute length and uses sharp signs for chromatic pitches; it does not preserve enharmonic spelling or a source key signature. For a player following a particular score, confirm the intended pitch and register with that score rather than relying on the display as an authoritative edition.

## What would establish stronger fidelity

1. Name the target lineage and the exact reference edition for each traditional preset.
2. Keep permission-cleared score excerpts as golden examples and document their source and page.
3. Ask experienced Kinko and Chikuho players to check glyph meanings, register marking, rhythm, phrase breaks, meri/dai-meri, and fingering labels.
4. Record verified examples as tests for conversion and rendering, including variants that cannot be represented; reject or visibly flag unsupported material rather than silently approximating it.
5. Separate a source-faithful notation mode from simplified practice cards if both are product goals.

Until those checks exist, describe the presets as **Kinko-style**, **Chikuho-style**, **Tozan-style**, and **Myōan-inspired practice displays**, and describe Western as **Western-staff-inspired**. That wording reflects what the code can currently support without overstating traditional accuracy.
