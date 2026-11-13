# Notation conversion reference

Every view renders the same `ShakuhachiSong` note events. A view changes labels, register marks, duration graphics, and layout; it does not retune the note or choose a different fingering. The shared model stores a note identity, Otsu/Kan/Dai-kan register, sixteenth-unit duration, five-hole state, and supported expression/articulation flags.

## Shared pitch and fingering model

The pitch table starts from the selected flute length's nominal RO pitch. These are the app's equal-tempered intervals above Otsu RO; real instruments, schools, and players can differ.

| Internal note | Kinko / KSK | Tozan | Fuhou / Chikuho | Myōan | Otsu interval | Simplified app fingering |
|---|---|---|---|---|---:|---|
| RO | ロ | ロ | ふ | フ | 0 semitones | Five holes closed |
| TSU | ツ | ツ | ほ | ホ | +3 | Lowest front hole open |
| RE | レ | レ | う | ウ | +5 | Lowest two front holes open |
| CHI | チ | チ | は | ハ | +7 | Lowest three front holes open |
| RI | リ | ハ | り | リ | +10 | Lowest four front holes open |
| HI | ヒ | ヒ | い | ヒ | +12 | Fixed app endpoint; not a lineage-independent fingering claim |
| KSK_U | ウ | ウ | — | — | +6 | Otsu only; separate identity from CHI_MERI |

The five-hole state model records open, closed, or partially closed holes. It has only one simplified state per note identity; it is not a complete fingering chart with alternate fingerings, head angles, or instrument-specific adjustments. The visible note name is not itself a universal fingering instruction. See the [pitch guide](pitch-guide.md) and the individual [Kinko](kinko-notation.md), [Chikuho/Fuhou](chikuho-notation.md), [Tozan](tozan-notation.md), [Myōan](ryouan-notation.md), and [KSK](ksk-notation.md) references.

Selected lowered identities are separate app notes: RO-meri −1 semitone; TSU-meri −1 and TSU-dai-meri −2; RE-meri −1; CHI-meri −1; RI-meri −1 and RI-dai-meri −2; HI-meri −1. These are shared pitch-table defaults, not fixed school-specific intonation. Tozan calibration and KSK-specific targets are separate, instrument-relative settings.

## Notation views and their differences

| View/preset | Note names and register display | Timing and rest display | Scope |
|---|---|---|---|
| **Kinko** | ロ, ツ, レ, チ, リ, ヒ; register uses 乙/甲/大甲. | Kinko dots are placed from cumulative sixteenth-unit positions; duration 2 draws one short line and duration 1 draws two. A measured rest is a REST event with its own duration. | Semi-proportional practice cards, not a full vertical Kinko score. |
| **KSK** | Kinko identities plus Otsu ウ for `KSK_U`; register uses 乙/甲/大甲. | Defaults to Kinko dots; the app also permits Tozan ticks. | A supported subset, not a universal KSK standard. `KSK_U` is not emitted with Kinko glyphs. |
| **Chikuho / Fuhou** | ふ・ほ・う・は・り map to RO・TSU・RE・CHI・RI; app-only い maps to HI. Register display uses dots. | The card scales with duration; only 2 units receive one horizontal branch and 1 unit receives two. Rest graphics show measured whole-beat circles and shorter supported remainders. | Fixed-size cards and simplified Fuhou glyph mapping; not a complete Chikuho score transcription. |
| **Tozan** | ロ・ツ・レ・チ・ハ map to RO・TSU・RE・CHI・RI; Otsu ウ is the existing `KSK_U` identity. Register display uses dots. | Vertical duration backbone and ticks: 2 units gets one tick, 1 gets two. A measure-end line follows the selected meter. | Semi-proportional cards, not a full *Tozan-ryū Gakufu* page. |
| **Myōan Taizan-ha** | フ・ホ・ウ・ハ・リ map to RO・TSU・RE・CHI・RI; Kan/Dai-kan use register dots. | Relative card height and long-note tails communicate duration; 〇/`||` and △ are interpreted as unmeasured structural/rest/breath events. | Spatial practice display, not recovered manuscript spacing or metronomic timing. |
| **Myōan numbers** | 一–五 map to RO–RI; HI remains ヒ because there is no sixth number identity. | Uses Myōan spatial timing. | A display alternative; it does not change the primary Myōan kana parser. |
| **Western** | Converts the selected length/register pitch to the nearest equal-tempered MIDI note and places it on a treble-staff-inspired display. | Uses sixteenth units, measure lines, and tied visual segments when an event crosses a bar boundary. | Uses sharp spellings; does not preserve source key signatures, enharmonic spelling, or all engraving conventions. |
| **Dynamic** | Kinko note labels in a playback-oriented vertical progress display. | Timing is shown through card extent and playback progress; it is not a traditional rhythm system. | Modern practice visualization, not a separate notation language. |

Preset settings combine note-glyph set, register-glyph set, timing style, card sizing, and layout. Custom combinations and romaji/number glyph sets also exist in code; not all are exposed as named presets. The exact implemented presets are summarized in [notation fidelity](notation-fidelity.md).

## Registers, time, rests, and expression

The shared pitch model shifts Otsu by 0 semitones, Kan by 12, and Dai-kan by 19. Traditional-style cards display those choices using each preset's register marks; Western view expresses them through staff position. In text input, the selected glyph set controls which register tokens are accepted; visible dots in a card are not necessarily text tokens.

Song time is stored in sixteenth-note units: 4 units equal one quarter note, 2 an eighth, and 1 a sixteenth. At `BPM`, a unit lasts `15,000 / BPM` milliseconds. The Kinko dot display is anchored to the event's cumulative start position and is therefore not a direct duration code: right-side dots count positions divisible by four, and left-side dots are used for positions congruent to two when no right-side dot applies. Chikuho and Tozan ticks identify the app's 2- and 1-unit subdivisions; Myōan height is only relative. The [time-signature reference](time-signatures.md) explains measures and tempo changes.

A measured REST has a positive duration and playback waits through it. A PHRASE_END is a zero-duration boundary. A zero-duration breath-pause marker is distinct from both; playback may shorten the preceding written note by one unit before the next playable event. These are model semantics, not a claim that every school's circle, slash, or breath sign has this fixed meaning. Source-timed MIDI and score imports may also carry a separate onset/duration grid; see [MIDI timing](midi-technical-details.md) and [notation text syntax](shakuhachi-notation.md).

Some technique flags have visible marks in selected card presets, but the shared event fields do not guarantee that every view or text glyph can express them. Atari/repeated-note articulation, meri, volume ramps, tremolo, breath, and ornaments are implemented only in the subsets described by the [Kinko](kinko-notation.md), [Chikuho/Fuhou](chikuho-notation.md), [Tozan](tozan-notation.md), [Myōan](ryouan-notation.md), and [KSK](ksk-notation.md) references, and the [text grammar](shakuhachi-notation.md#text-input-grammar) and [syntax variants](shakuhachi-notation/notation-text-format-variants.md). For external review, treat the traditional labels as app-specific practice displays until checked against a named score edition and a musician from that tradition.
