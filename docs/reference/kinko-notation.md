# Kinko-ryū shakuhachi notation: conventions and implementation scope

This page summarizes the Kinko-ryū conventions and parsing-oriented rules used by ShakuHero. Kinko scores are read vertically, but details such as fingering, pitch inflection, glyph placement, and ornament marks vary among lineages and editions. The pitch values below are reference approximations, not fixed tuning requirements.

## Reading direction and layout

Read notes top-to-bottom within a column, then continue across columns from right to left. The vertical arrangement carries the musical sequence; adjacent columns may be scanned together to anticipate motifs, register changes, and phrase boundaries. That visual relationship does not define an additional timing rule.

## Reference instrument and note vocabulary

The pitch examples use a 1.8-shaku flute with a nominal D4 fundamental for Ro. The core Otsu vocabulary commonly includes Ro, Tsu, Re, Chi, and Ri:

| Note | Kana | Reference pitch on 1.8-shaku flute | Simplified fingering¹ |
|---|---|---|---|
| Ro | ロ | D4 | All five front holes closed |
| Tsu | ツ | F4 | Lowest front hole open |
| Re | レ | G4 | Lowest two front holes open |
| Chi | チ | A4 | Lowest three front holes open |
| Ri | リ | C5 | Lowest four front holes open |

¹ Fingering is schematic and does not encode meri shading, head angle, or all instrument/lineage variations.

Additional notes and variants occur in Kinko and related repertories:

- **Tsu-meri (ツメ):** lowered Tsu. In ShakuHero's shared practice model, it is one equal-tempered semitone below Tsu (E4 on the 1.8-shaku reference); dai-meri variants are two semitones below their base note. This is an app convention, not a fixed Kinko performance target.
- **Re-meri (レメ):** lowered Re. ShakuHero uses one semitone below Re (F-sharp4 on the 1.8-shaku reference); actual performance targets vary with context and tradition.
- The June 2026 KSK guide describes U (ウ) as a pitch associated with Chi-meri. ShakuHero supports the `KSK_U` identity in both KSK and Tozan notation, not as part of the general Kinko vocabulary; see [KSK score materials](ksk-notation.md) and [Kinko, Tozan, and KSK presets](shakuhachi-notation/school-specific-presets.md).
- **I (イ):** a high/chromatic variant associated with Ri, approximately B4 or a flattened C5.
- **App Hi (ヒ):** the model's high endpoint, one octave above Ro (D5 on the 1.8-shaku reference flute), with a fixed five-hole fingering state. The Kinko converter displays this note as ヒ (and ヒメ when lowered). This is the app's explicit practice-note identity, not a claim that all Kinko sources use the same meaning or pitch for ヒ.
- **Go no Hi (五) and alternate Hi (ハ / 比):** these terms and glyphs have context- and lineage-dependent use. ShakuHero does not model them as separate note identities or fingering variants; `五` is not accepted by the Kinko text parser, and they must not be inferred from the app's ヒ note.

These pitch descriptions are approximate. Instrument, fingering, register, school, and phrase context affect sounding pitch. A renderer should not infer a single universal frequency from the note name alone.

## Meri and register markings

*Meri* lowers pitch through head angle and/or finger shading; *kari* raises it. Printed Kinko notation may show meri by placing a small メ beside or over the base kana (for example ツメ or チメ), or by a slash/stroke through the character. Exact placement and form vary by edition. A digital rendering can place メ closely to the right of, or visually subordinate to, its base glyph; this is a readable convention, not a claim that every score uses that typography.

- **Otsu (乙):** base note glyph without a high-register modifier.
- **Kan (甲):** upper octave, approximately D5–C6 in this reference range. Scores may mark it with a small circle, dot, or other attached/superscript mark; the exact mark is edition-dependent.
- **Dai-kan (大甲):** ultra-high register, D6 and above. Advanced scores may use specialized note variants or a 大 modifier combined with register marks. A digital system may model this as a distinct tier/double modification, but that is an implementation convention and is not a universal printed glyph.

## Rhythm, duration, and timing marks

Kinko notation uses a vertical temporal backbone rather than relying on Western barlines alone. The backbone indicates progression down the column; lateral ticks (often described as *koku* or subdivision marks) divide or articulate duration. Longer vertical spans can indicate sustained sound.

Left- and right-side tick placement can distinguish primary pacing, ornament triggers, or coordination cues in ensemble (*gassō*) material. The supplied conventions do **not** define a universal mapping from each tick pattern to a precise duration or MIDI offset. Do not infer fixed half-note/quarter-note values from the side of a tick alone.

ShakuHero uses this explicit **app-only quantization** for its Kinko practice cards. Note durations are stored in sixteenth-note units (4 units are one quarter note). For a note spanning `[start, end)`, where `start` is the cumulative duration before that note, a right dot is produced for each occupied unit position divisible by 4; a left dot is produced for each position congruent to 2 modulo 4. If there is at least one right-dot position, only the right-dot count is shown; otherwise the left-dot count is shown. Duration 1 draws two short lines, duration 2 draws one, and other durations draw no duration line. Rest cards use the same dot-position rule with triangle symbols and also show a pause circle.

This quantization is an app display convention, not an edition-specific Kinko rule or a complete duration encoding: dot placement depends on the note's cumulative start position, and marks do not define authoritative MIDI timing. Actual playback uses the stored duration units and tempo.

## Phrases, breath, and *ma*

Kinko performance allows expressive flexibility in *ma* (musical space and timing), and phrases are not necessarily bounded by rigid metronomic bars. Source-specific breath and phrase marks vary and do not imply a universal fixed pause duration.

ShakuHero uses these distinct app-level meanings:

| Input / display | App meaning | Model and playback behavior |
|---|---|---|
| `0` / pause card circle with `▲` duration marks | Measured silence | A `REST` note with a stored duration; playback waits for that duration. The circle is a rest-card graphic, not a Kiri/section marker. |
| `△` before a note | Strong attack | Increases the note's `attackStrength`; it is not an inhalation or pause. |
| `"` before a note | Mura-iki articulation | Sets `muraIki` on the note; it is a timbral instruction, not a breath pause. |
| `/` / horizontal divider | Phrase or section boundary | A zero-duration `PHRASE_END` marker; playback does not pause for it. |

In Kinko notation, the app has no separate breath-pause symbol/event and does not parse source-style `〇` or `息継ぎ` as Kinko pause symbols. The shared model and Tozan, Fuhou/Chikuho, and Myōan parsers do support a breath-pause event, represented by `△` in those glyph sets. These app inputs and card graphics are deliberately distinct from edition-dependent Kinko score punctuation; players should not read them as authoritative reproductions of Kiri or Iki-tsugi.

## Ornaments and articulation

The following descriptions identify performance instructions, not a complete machine-readable glyph standard. Marks are placed adjacent to the target note, with exact shape and placement varying by score:

| Technique | Typical indication | Performance meaning |
|---|---|---|
| Atari (当り) | Small point or chevron immediately to the left of the target note | Rapid finger tap articulating the tone without stopping the breath. |
| Nayashi (なやし) | Curved stroke flowing into the top or side of the note | Initial pitch scoop into the target. |
| Oshimeri (押メリ) | Arrow or downward-deflection stroke | Active head-angle pitch drop. |
| Karakara / Koro koro | カラカラ / コロコロ written vertically beside notes | Rapid multi-finger flutter or trill-like loop. |

These textual descriptions are insufficient to reliably parse arbitrary score images without edition-specific glyph definitions or examples.

## Scope and variation

This guide targets mainstream Kinko-ryū conventions as described in modern teaching contexts, not every Kinko lineage or publication. Fingering details, register signs, and ornamental stroke placement can differ between schools and editions (including neighboring traditions and publishing variants). ShakuHero's shared fallback lowers meri by one equal-tempered semitone and dai-meri by two; KSK's separately calibrated Tsu-meri and U targets apply only with the KSK preset. These fallback intervals are practice approximations, not fixed real-instrument intonation.

The labels and approximate pitch descriptions here are not a substitute for a cited score edition or instrument-specific teaching source. The document defines a practical vocabulary and highlights where a software implementation needs explicit conventions; it does not establish a universal Kinko transcription standard.
