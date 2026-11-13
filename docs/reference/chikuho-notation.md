# Chikuho-ryū shakuhachi notation: conventions and implementation scope

This page summarizes Chikuho-ryū (竹保流) note names and score conventions for notation software. Chikuho-ryū was founded in 1917 (Taishō 6) by the first Sakai Chikuho (born Sakai Masami, 1892–1984). It emerged as an independent branch from the Matsuchō-ryū lineage of Kansai Sōetsu-ryū, incorporating *Fu-Ho-U* (ふ・ほ・う) Fuke-sect honkyoku materials and modified vertical score markers. Official transmission scores and repertoire collections published by the Chikuho-ryū Sōke are the normative reference for layout. Manuscript shorthand, editorial line weighting, fine pitch offsets, and decorative marks may vary.

## Reading direction

Read top-to-bottom within a column and move across columns from right to left. The vertical backbone represents continuous temporal flow and structural duration. The precise interpretation of individual marks may depend on the score edition.

## Core notes and reference pitches

The reference is a standard 1.8-shaku flute with nominal D4 Ro/Fu as its fundamental. The five primary syllables are Fu, Ho, U, Hachi, and Rei:

| Note | Primary glyph | Other forms | Reference pitch | Simplified fingering¹ |
|---|---|---|---|---|
| Fu | ふ | 乙 in some cross-lineage texts | D4 | All five holes closed |
| Ho | ほ | — | F4 | Lowest front hole open |
| U | う | — | G4 | Lowest two front holes open |
| Hachi | は | 八 | A4 | Lowest three front holes open |
| Rei | り | れ | C5 | Lowest four front holes open |

In modern printed Chikuho scores, the primary notes use hiragana. Alternate kanji/symbol forms generally reflect historical or school-specific typography, not distinct fingerings. The five holes comprise four front finger holes, numbered 1–4 starting from the bottom end farthest from the player's face, and the rear thumb hole (hole 5, or *go*). The fingering and pitch table is a standard reference; U, Hachi, and Rei may vary with regional honkyoku phrasing.

¹ Fingering is schematic and omits partial coverage, head angle, and other performance adjustments.

## Meri, dai-meri, and kari

*Meri* lowers pitch through head angle and partial finger coverage. Real pitch changes are microtonal and context-dependent. In ShakuHero's practice model, meri is one equal-tempered semitone below its base note and dai-meri is two semitones below; this same simplified mapping is used by every notation preset and is not a claim about universal Chikuho intonation.

- A meri may be marked by a small メ adjacent to the note or by a shading indicator such as ◓, representing partial finger coverage.
- A slash `/` is primarily an editorial separator or handwritten shorthand, not a standalone structural token.
- Dai-meri is commonly used with Fu and Ho. It may be shown with 大 next to or embedded in the base glyph (for example, 大 beside ふ). Deep lowering can be roughly a whole step or more; “double-meri” is descriptive, not a fixed interval.
- *Kari* raises pitch through the opposing head-joint movement. It is contextual and may be indicated by upper-register marks; this guide does not specify a separate universal kari glyph.

## Registers

- **Otsu:** lower octave, using the unmodified base glyph.
- **Kan:** middle/high octave, approximately D5–C6 on a standard 1.8-shaku flute.
- **Dai-kan:** ultra-high octave, D6 and above.

Kan and Dai-kan are distinguished by superscript dots or small enclosing symbols placed above the base character frame. Meri may use メ or a partial-shading glyph such as ◓ directly beside the note; dai-meri attaches 大 beside the base glyph. Atari is shown with an explicit accent pointer (`>`) to the left of the note, and Nayashi with a smooth concave slur leading into the top or side of the character. The stated register pitch ranges are acoustic sounding-pitch boundaries for the standard reference instrument. This glyph summary targets modern standardized mainline Chikuho-ryū scores; publication-specific variants may remain.

## Rhythm, duration, and rests

The central vertical backbone indicates temporal flow and structural duration. A clean vertical segment represents the baseline duration, typically a primary pulse or beat. A single horizontal or slightly angled branch halves that duration. Additional stacked or angled ticks indicate faster ornamental pulses or localized rhythmic contractions, such as triplet-like groupings; they do not represent mathematically fixed Western sixteenth notes or a fixed 1/6 duration. Traditional honkyoku timing is flexible and shaped by breath and *ma*, rather than necessarily fitting a uniform Western meter. Right-side ticks typically mark primary subdivisions or structural beats, while left-side ticks typically mark ornamental timing, breath micro-pulses, or ensemble coordination. Exact visual interpretation may vary by publication.

Measured silences use small inline circle tokens (〇) or dash markers within the vertical column. Each rest token equals one baseline temporal beat unit. Tokens are stacked sequentially down the column immediately after the note; their count gives the total silent duration. A larger 〇 at the end of a column or section is instead an unmeasured section/phrase terminator with zero playback duration. Distinguish these meanings using glyph size, column position, and neighboring notes/duration tokens: an inline circle within an active sequence is a one-beat rest; a terminal structural circle is punctuation. For example, a one-beat ふ followed by two beats of silence is written as:

```text
ふ  (note, 1 beat)
〇  (rest, beat 1)
〇  (rest, beat 2)
ほ  (next note)
```

Blank vertical spacing may also contribute to expressive timing and *ma*.

## Phrases and breath

Breath pauses (*iki-tsugi*) form natural sub-phrases, while *ma* allows expressive expansion and contraction of time. A triangle/chevron (△), alone or with structural spacing, indicates a breath pause with flexible duration; it does not encode a fixed metrical silence. A large terminal circle (〇) marks an unmeasured section or phrase ending and has zero playback duration. Small inline circles are measured one-beat rest tokens, as described above. These are readable representations of structural marks; a specific edition may use other forms.

## Ornaments and articulation

Performance directions may appear beside the main note glyph:

- **Atari (当り):** a directional accent or dot, sometimes represented as `>` to the left of the note, for rapid finger-tap articulation without interrupting airflow.
- **Nayashi:** a curved slur-like line leading into the note, indicating an initial pitch scoop.
- **Karakara / rolling patterns:** vertical phonetic annotations such as カラカラ or コロコロ beside the backbone, indicating rapid finger fluttering or trill-like loops.

The marks’ exact shapes and placement can vary by edition; the examples are explanatory forms, not a complete image-parsing alphabet.

## Scope and variation

A minimum implementation targeting this guide should support:

1. Vertical column reading, with columns progressing right-to-left.
2. The five core notes (ふ, ほ, う, は, り) in Otsu and Kan.
3. A documented backbone/tick interpretation for duration sizing.
4. Basic meri (メ or shading indicator) and structural rest/breath marks.

The minimum target is modern standardized Chikuho-ryū mainline notation: the hiragana note set (ふ, ほ, う, は, り), Otsu and Kan, the backbone/tick rhythm system, meri/shading, structural rests, and breath marks. The glyph conventions above provide a concrete starting legend. Variants in published scores may still require edition-aware handling.

## Current app scope

The Chikuho preset and parser map the five core glyphs ふ, ほ, う, は, り to the app's RO, TSU, RE, CHI, and RI pitch identities. The app also retains い for its HI endpoint as an extension outside this five-note core. On note cards, Otsu has no register mark, Kan has one dot above the glyph, and Dai-Kan has two. Text parsing still uses the shared Kanji register prefixes rather than these visual dots. The app's timing baseline is four internal sixteenth-note units: two units receive one connected branch and one unit receives two; other positive values scale the backbone card height without subdivision ticks. Measured rests show one small 〇 per complete four-unit beat, with supported shorter remainders shown by connected branches. A 30 dp minimum card height keeps short-note glyphs legible, so the one-unit card is not geometrically one quarter of the baseline. This is a visual practice mapping, not a claim that Chikuho scores use fixed Western meter.

Text import and card rendering support `△` as a zero-duration breath pause and `>` as a strong-attack marker, plus ◓ shading, ⌒ Nayashi, and vertical カラカラ / コロコロ annotations. The score convention describes its pointer mark as Atari; the current parser stores `>` as `attackStrength`, not as a separate Atari or repeat-articulation event. Shading is preserved as a visible mark and does not automatically alter the pitch target. The annotations are simplified card marks, not a complete score transcription or fingering-level simulation.
