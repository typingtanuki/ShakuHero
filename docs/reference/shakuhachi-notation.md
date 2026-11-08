---

id: "shakuhachi-notation"
title: "Shakuhachi notation reference"
revision: 1
trailingNewlines: 0
quadrant: reference
---

# Shakuhachi notation reference

ShakuHero represents a song as notes, rests, phrase separators, register choices, durations, and selected expression properties. Its display presets are practice views; see [Notation fidelity](notation-fidelity.md) for important limitations.

## Note vocabulary

The Kinko-kana labels implemented by the app are:

| Note | App label | Lowered variants |
|---|---|---|
| Ro | ロ | ロメ |
| Tsu | ツ | ツメ, ツ大メ |
| Re | レ | レメ |
| Chi | チ | チメ |
| Ri | リ | リメ, リ大メ |
| App Hi | ヒ | ヒメ |
| Rest | 0 | — |

The app Hi is a fixed high-end model note one octave above Ro, with the ヒ glyph; it is not a separate representation for lineage-specific 五のヒ or alternate ハ / 比 notes. The hole indicators are simplified five-hole states: open, closed, and partially closed. They are not a complete fingering dictionary.

## Display presets

- **Kinko** uses Kinko-kana note labels, kanji register marks, Kinko-style timing marks, and app card layout.
- **Chikuho** uses the Fuhou glyph mapping, kanji register marks, tick timing marks, and fixed-size cards. This mapping has not been validated as a complete Chikuho score system.
- **Tozan** displays the app Tozan glyph mapping, dot register marks, and baseline/half/quarter duration ticks in card views. Its Tozan-specific text conversion can be used through `SongNotationParser` with `TOZAN_KANA`; the String import screen still parses Kinko tokens.
- **Western** maps the app pitch model to a treble-staff-inspired view.
- Custom display settings and romaji/number glyph sets are represented in code, although not every combination is exposed as a named UI preset.

Register labels are **乙** (Otsu), **甲** (Kan), and **大甲** (Dai-kan). Romanized register labels are Ot, Ka, and DK; numeric labels are 1, 2, and 3. Card text styling and the registered notes are distinct: display notation does not change the underlying pitch.

## Text input grammar

The **String** import accepts Kinko-kana tokens, not whichever display glyph happens to be selected. Parsing is sequential:

- `乙`, `甲`, and `大甲` change the active register for following notes; the initial register is Otsu.
- `0` creates a rest. It is not a volume prefix.
- `1` through `9` set the starting volume of the following note to 10% through 90%; no prefix means 100%. A prefix must be followed by a note.
- `/` creates a phrase-end marker.
- `|` halves the default duration of 4 sixteenth-note units; repeated bars continue halving to a minimum of 1.
- `-` adds 4 units to the current duration for each suffix.
- `~` adds 4 units and marks tremolo; it is supported on note tokens.
- `△` marks a strong attack and `"` marks mura-iki. These can precede a note in either order.
- An optional `[Song title]` at the beginning sets the imported title.
- Whitespace is ignored.

Examples:

```text
[Scale] ロ ツ レ チ リ ヒ
甲ロ 乙ツ| 0 /
△ロ "ツ ロ~
```

The parser rejects unknown note symbols and invalid too-short durations. If a marker is not followed by a valid note or rest, import fails with a parse error.

## Per-note volume changes

Volume prefixes and suffixes affect note playback amplitude, not pitch. A numeric prefix from `1` to `9` sets the note starting volume to 10% through 90% of maximum; without a prefix it starts at 100%. `0` remains the rest token and cannot be used as a volume prefix. Prefixes apply to notes, not rests or phrase-end markers.

Append one to four `v` markers to fade the note linearly from its starting volume to 75%, 50%, 25%, or 0% of that starting volume. Append one to four `^` markers to raise volume linearly by 25 percentage points per marker, capped at 100% maximum. A note cannot mix `v` and `^`; each suffix form requires a duration of at least four sixteenth-note units. Volume suffixes cannot be applied to rests.

Examples:

```text
乙ロ 5ツ 0 9レ
乙ロ 4ツv 3レ^^ 2チvvvv
```

In the second example, `v` fades the note to 75% of its starting volume, `^^` raises the next note by 50 percentage points, and `vvvv` fades the last note to silence. `|` shortens duration, so a note shortened below four sixteenth units cannot carry a volume suffix unless later duration modifiers extend it.

## Duration units

Song durations are stored in sixteenth-note units: 4 units is one quarter-note duration at the selected BPM, 2 is an eighth, and 1 is a sixteenth. Playback converts these units to elapsed time using the selected tempo. MIDI conversion may quantize durations to its supported duration set; see the [MIDI reference](midi-technical-details.md).
