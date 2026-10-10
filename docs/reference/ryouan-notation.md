# Myōan Taizan-ha shakuhachi notation

This page describes the **Myōan Taizan-ha (明暗対山派)** / Kyōchiku-zan Myōan-ji transmission as a baseline for software support. Myōan honkyoku notation uses vertical score layouts and flexible spatial timing (*ma*) rather than a metronomic grid. This summary gives a practical glyph vocabulary; manuscript shorthand may vary.

## Reading direction and layout

Read top-to-bottom within a column, proceeding right-to-left across columns. Myōan notation uses vertical score layouts and flexible spatial timing (*ma*).

## Core notes and reference pitches

The pitch reference is a 1.8-shaku flute with nominal D4 Ro as its fundamental. The target lineage uses the historical Fu-Ho-U note names and the following glyphs:

| Note | Glyph | Kinko-equivalent note | Reference pitch | Simplified fingering¹ |
|---|---|---|---|---|
| Fu | フ | Ro | D4 | All five holes closed |
| Ho | ホ | Tsu | F4 | Lowest front hole open |
| U | ウ | Re | G4 | Lowest two front holes open |
| Hachi | ハ | Chi | A4 | Lowest three front holes open |
| Rei | リ | Ri | C5 | Lowest four front holes open |

The older forms 一, 二, 三, 四, 五 are hole-reference/fingering annotations found in historical manuscript layers or some sub-lineages; they do not replace the primary note glyphs in the standard score vocabulary. A secondary number-based display may map 一 through 五 to the five note indices (from the closed-root Fu through the fingering with the fourth front hole open). Keep that display mapping separate from primary score parsing.

¹ Fingering is schematic and does not show partial coverage or head angle.

## Meri, dai-meri, and kari

*Meri* lowers pitch through head angle and/or finger shading. A small メ appended to the right or lower-right of the note (for example ホメ) marks the inflection. *Dai-meri* uses 大 beside or within the base glyph, particularly for Fu and Ho, and indicates a deep lowering. The resulting pitch shift is expressive and should not be treated as a fixed equal-tempered interval.

*Kari* raises pitch. In this honkyoku tradition it is generally implied by phrase direction and breath pressure rather than marked with a standalone glyph. A separate kari glyph parser is not required for this baseline; modern transitional editions may add explicit marks.

## Registers

- **Otsu (乙 / 低音):** lower register, written with the unmodified base glyph.
- **Kan (甲 / 高音):** upper register, approximately D5–C6 on a 1.8-shaku flute; mark with a superscript dot or small enclosing circle directly above the glyph.
- **Dai-Kan (大甲):** ultra-high register, D6 and above; mark with 大甲 or double superscript dots above the character.

Both Kan and Dai-Kan are in scope for complete honkyoku notation support.

## Rhythm, duration, and spatial timing

Myōan notation does not use metronomic barlines or rigid Western subdivision grids. The physical vertical gap between successive note glyphs conveys relative duration and breathing space (*ma*); larger gaps generally indicate longer decay or silence. Vertical extension tails below a character indicate sustained tone/continuous airflow. A renderer may use proportional spacing and tail length, but these are relative, not absolute beat values.

## Rests, breath, and section endings

- **Inline 〇:** an unmeasured pause, breathing space, or phrase spacer with no fixed metrical beat value.
- **Terminal 〇 or `||`:** at the end of a column/section, marks a phrase ending or major section boundary with zero playback duration.
- **△ (*iki-tsugi*):** an unmeasured physical inhalation point; it controls phrasing and flexible *ma*, not a fixed grid duration.

Distinguish inline and terminal circle meanings by column position and surrounding notation. The symbol alone does not determine a measured duration.

## Ornaments and articulation

| Technique | Mark | Meaning and placement |
|---|---|---|
| Atari (当り) | `>` or a small dot | To the left of the note; quick finger tap. |
| Nayashi (なやし) | Upward-curving stroke | Attached to the top/side of the note; scoop into the target pitch. |
| Oshimeri (押メリ) | Downward stroke/arrow | Beside the note; head-tilt pitch lowering during sustain. |
| Tamane / Koro (玉音 / 吹込) | タマネ / コロ | Vertical annotation beside the note; fluttering or throat-trill effect. |
| Muraiki (ムライキ) | ムライキ | Text mark beside a high-register note; explosive, noisy breath attack. |

## Scope and variation

A main Myōan notation mode should support the Taizan-ha core glyphs, meri/dai-meri modifiers, Otsu/Kan/Dai-Kan marks, vertical right-to-left layout, proportional spacing and prolongation tails, pause/breath/section marks, and the listed ornaments. The alternate 一–五 number-based presentation is a separate display layer mapped to the same five underlying note identities; it does not change primary score parsing. Kari remains contextual unless a specific modern edition requires an explicit mark.
