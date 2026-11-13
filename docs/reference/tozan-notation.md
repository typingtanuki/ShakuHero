# Tozan-ryū shakuhachi notation

Tozan-ryū (都山流), founded in 1896 by Nakao Tozan (中尾都山), is a modern shakuhachi lineage with a codified score tradition. This guide describes the standard notation published by the Tozan-ryū Foundation (公益財団法人 都山流尺八楽会) in *Tozan-ryū Gakufu*. It summarizes conventions for software rendering and parsing; performance pitch inflections still depend on context.

## Reading direction and layout

Read vertically from top to bottom within a column, moving from right to left across the page.

## Core notes and reference pitches

The reference instrument is a 1.8-shaku flute with nominal D4 Ro as its fundamental. Tozan uses Ha (ハ) for the fifth note where Kinko uses Ri (リ).

| Note | Glyph | Reference pitch | Simplified fingering¹ |
|---|---|---|---|
| Ro | ロ | D4 | All five holes closed |
| Tsu | ツ | F4 | Lowest front hole open |
| Re | レ | G4 | Lowest two front holes open |
| Chi | チ | A4 | Lowest three front holes open |
| Ha | ハ | C5 | Lowest four front holes open |

The four front holes are numbered 1–4 from bottom to top; the rear thumb hole is hole 5. The table is a reference fingering/pitch mapping for a standard 1.8-shaku flute.

¹ Fingering is schematic and does not show partial coverage or head angle.

## Meri, dai-meri, and kari

*Meri* lowers pitch through head angle and/or shading. In published scores, a small メ placed beside the lower-right of the base glyph is the standard parseable meri indicator (for example ツメ or チメ). ◓ may appear in instructional fingering diagrams to show partial hole coverage; it is not the standard score token.

*Dai-meri* is written with 大 adjacent to the note (for example ロ大 or ツ大) and indicates a deep pitch drop, roughly a whole step or more. These pitch values are expressive rather than fixed equal-tempered intervals.

*Kari* raises pitch through the opposing head-joint movement. It is marked by a small カ or カリ appended to the note. Its pitch effect depends on context.

## Registers

- **Otsu (乙):** lower octave; write the base character without a register mark.
- **Kan (甲):** upper octave; place a small dot or tick immediately to the left or upper-left of the base glyph.
- **Dai-Kan:** third octave, D6 and above; advanced scores use double-dot modifiers or specialized compound prefixes alongside the note.

The Kan range is approximately D5–C6 on a 1.8-shaku reference flute. Dai-Kan is in scope for advanced notation.

## Rhythm and duration

Tozan scores use a vertical timeline (backbone) crossed by horizontal *hyōshi-sen* bar lines. The backbone position marks note onset and the vertical line below the note marks its sustained duration. Spacing between major grid ticks or bar lines represents the primary beat/measure unit.

Duration marks attached to the vertical line follow this hierarchy:

- No tick: standard beat duration (for example, a quarter-note equivalent).
- One horizontal tick: half the duration (eighth-note equivalent).
- Two horizontal ticks: quarter of the duration (sixteenth-note equivalent).

Tozan notation accommodates metrical ensemble performance; the grid and subdivisions provide clearer metric structure than notation relying only on flexible breath timing.

## Phrases, rests, breath, and section endings

- **Measured rest:** a small inline 〇 on the timeline equals one baseline beat. Two sequential circles (〇〇) indicate a two-beat rest.
- **Breath pause (*iki-tsugi*):** △ marks a flexible, unmeasured breath pause, not a fixed grid duration.
- **Section ending:** a larger, bold, or double-enclosed circle at a line/column boundary marks a phrase, section, or movement ending and has zero playback duration.

Use size and placement to distinguish measured inline rest circles from structural ending marks.

## Ornaments and articulation

- **Atari (当り):** small `>` accent pointer or dot immediately left of the note, indicating a quick finger tap.
- **Nayashi:** concave upward slur flowing into the top of the character, indicating an initial scoop toward the target pitch.
- **Vibrato (*yuri*) and dynamic swell:** wavy vertical *yuri-sen* along the right side of the held-note duration line.
- **Oshimeri:** small descending arrow beside the duration backbone, indicating an active head-tilt pitch drop.

These symbols specify the standard Tozan forms summarized here; individual score layouts may adapt their placement to the column.

## Current app scope

The Tozan preset uses right-to-left card columns with top-to-bottom note order. It renders the five core note glyphs (with ハ mapped to the app's RI pitch/fingering identity), supported meri variants, Kan/Dai-Kan dot marks, a vertical duration backbone across held-note cards, horizontal duration ticks, measured-rest circles, a zero-duration △ breath pause, and double-circle phrase-end cards. Its duration baseline is 4 app sixteenth-note units: durations 2 and 1 receive one and two ticks respectively; other values receive no Tozan tick. Rest circles are rounded up to one per 4-unit beat. A horizontal *hyōshi-sen* is drawn at card ends that coincide with a measure boundary, using the selected song meter (or 4/4 when no song is selected); it does not draw intermediate grid divisions inside a held note or rest.

Nayashi, kari, yuri/dynamic-swell, and Oshimeri are represented by distinct source marks in the notation reference. With the Tozan glyph set selected, the String import parses `>` as a strong-attack marker, `⌒` for Nayashi, カ/カリ for kari, `〰` for yuri, `∿` for dynamic swell, and `↓` for Oshimeri. The source Atari pointer does not map to a separate Atari/repeat-articulation event in the current parser; Kinko input uses the Kinko glyph set.

The app also accepts the existing `KSK_U` pitch identity as ウ in Otsu with the Tozan glyph set. This is app behavior, not a claim about standard Tozan score vocabulary.

The Tuner screen can capture an optional contextual target for each base note, modifier (standard, meri, dai-meri, or kari), and register. A captured center and observed frequency range are stored as cents relative to the selected flute’s base-note pitch and override the shared default when available. Without a calibration, meri and dai-meri use the app-wide one- and two-semitone interval model; kari still requires a captured target. Calibrated values are player-and-instrument-specific, not values asserted by the Tozan Foundation. The preset remains a partial Tozan-style practice display, not a complete transcription of *Tozan-ryū Gakufu*.
