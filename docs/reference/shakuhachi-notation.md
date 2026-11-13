---

id: "shakuhachi-notation"
title: "Shakuhachi notation reference"
revision: 22
trailingNewlines: 0
description: "Documents ShakuHero note vocabulary, notation display presets, text grammar, metadata, volume, and duration behavior."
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
- **Tozan** displays the app Tozan glyph mapping, dot register marks, and baseline/half/quarter duration ticks in card views. The String import passes the selected notation glyph set to the parser, so Tozan and KSK selections use their own supported token grammar.
- **Western** maps the app pitch model to a treble-staff-inspired view.
- Custom display settings and romaji/number glyph sets are represented in code, although not every combination is exposed as a named UI preset.

Register labels are **乙** (Otsu), **甲** (Kan), and **大甲** (Dai-kan). Romanized register labels are Ot, Ka, and DK; numeric labels are 1, 2, and 3. Card text styling and the registered notes are distinct: display notation does not change the underlying pitch.

## Text input grammar

The **String** import parses tokens using the selected notation glyph set; supported tokens therefore depend on the active notation. Parsing is sequential:

- `乙`, `甲`, and `大甲` change the active register for following notes; the initial register is Otsu.
- `0` creates a rest. It is not a volume prefix.
- `1` through `9` set the starting volume of the following note to 10% through 90%; no prefix means 100%. A prefix must be followed by a note.
- `/` creates a phrase-end marker.
- Repeated notes are written as separate note tokens; `々` is not accepted as an input token.
- `|` halves the current duration while it is greater than 1 unit; another bar at 1 unit is rejected.
- `-` adds 4 units to the current duration for each suffix.
- `~` adds 4 units and marks tremolo; it is supported on note tokens.
- In Kinko/KSK and glyph sets that do not reserve it for breath, `△` marks a strong attack. In Tozan, Fuhou, and Myōan it marks a zero-duration breath-pause event; `>` marks a strong attack in those sets, and Myōan also accepts `.`. `"` marks mura-iki where supported; Myōan uses `ムライキ`. Prefixes can be combined where the selected glyph set supports them.
- An optional `[Song title]` at the beginning sets the imported title.
- Whitespace is ignored.

Examples:

```text
[Scale] ロ ツ レ チ リ ヒ
甲ロ 乙ツ| 0 /
△ロ "ツ ロ~
```

The parser rejects unknown note symbols and invalid too-short durations. If a marker is not followed by a valid note or rest, import fails with a parse error.

## Metadata front matter

Text notation can begin with an optional metadata header bounded by a line containing `---`. The header is followed by the notation body. The recognized fields are:

| Header key | Imported song field |
|---|---|
| `school` | School or lineage label |
| `song (english)` | English title; used as the song title when nonblank |
| `song (japanese)` | Japanese title |
| `history` | Historical or descriptive text |
| `catalog` | Catalog name |
| `century` | Century or period label |
| `artist / composer` | Artist or composer |

Keys are matched case-insensitively. Blank lines in the header are ignored, and unknown keys are ignored. Each nonblank header line must contain a colon after its key; whitespace around the key and value is trimmed, while colons after the first separator remain part of the value. A missing closing `---` is an error. When no English title is supplied, the notation body title is used if present; otherwise the imported song is titled `Imported Song`.

Example:

```text
---
school: Kinko-ryū
song (english): Misty Sea
song (japanese): 霧海箎
history: "First line\nSecond line: with a colon"
catalog: Kinko Honkyoku
century: Edo period
artist / composer: Traditional / Anonymous
---
乙ロ 甲ツ|
```

Quoted values use JSON string syntax, not YAML block-scalar syntax. The notation exporter JSON-quotes values containing line breaks, carriage returns, or leading/trailing whitespace, so whitespace inside a quoted JSON value survives import. Plain values are trimmed at their outer edges; quote them in JSON when those spaces are significant. The `\n` escape in the example becomes a newline in the imported value.

`SongNotationParser.toNotationString` writes this header when supplied metadata has at least one nonblank value. It emits only nonblank fields, and uses the supplied song name as the English title when metadata has no nonblank English title. `SongNotationMetadata.fromSong` maps the song title, Japanese title, school, history, catalog, century, and artist into the header. `parseSongText` restores those fields on the imported song. The separate `toSongText` lossless format begins with `@ShakuHeroSong/1` and stores the complete song as JSON before its readable notation; it is distinct from the metadata-header form.

## Per-note volume changes

Volume prefixes and suffixes affect note playback amplitude, not pitch. A numeric prefix from `1` to `9` sets the note starting volume to 10% through 90% of maximum; without a prefix it starts at 100%. `0` remains the rest token and cannot be used as a volume prefix. Prefixes apply to notes, not rests or phrase-end markers.

Append one to four `v` markers to fade the note linearly from its starting volume to 75%, 50%, 25%, or 0% of that starting volume. Append one to four `^` markers to raise volume linearly by 25 percentage points per marker, capped at 100% maximum. A note cannot mix `v` and `^`; each suffix form requires a duration of at least four sixteenth-note units. Volume suffixes cannot be applied to rests.

Examples:

```text
乙ロ 5ツ 0 9レ
乙ロ 4ツv 3レ^^ 2チvvvv
```

In the second example, `v` fades the note to 75% of its starting volume, `^^` raises the next note by 50 percentage points, and `vvvv` fades the last note to silence. `|` shortens duration, so a note shortened below four sixteenth units cannot carry a volume suffix unless later duration modifiers extend it.

### Parsing, export, and conversion

The parser accepts up to four identical suffix markers after a note token and its duration marks. Five or more markers, mixed `v` and `^`, a suffix on a rest, or a suffix on a note shorter than four sixteenth units is rejected. Volume suffixes apply to explicit note tokens; `々` is not an accepted input marker.

Notation export writes the explicit fade/crescendo count back as `v`/`^` markers, so parsing and exporting preserves these values. For notes without explicit counts, export can encode an expression curve only when its points represent an approximately linear full-note change of roughly 25 percentage points per marker; partial-note or irregular curves are not represented by these suffixes. Starting-volume prefixes reflect the note start amplitude, including an expression value at the beginning when present.

Audio transcription estimates each note start and end level relative to the recording, and emits a fade or crescendo count only for a sufficiently linear trend on notes at least four sixteenth units long. MIDI import retains MIDI expression data on note events; when a converted note is serialized, only a curve that fits the notation suffix rules can be represented by these markers. These are approximate quantized dynamics, not a lossless encoding of arbitrary audio or MIDI expression.

### Playback ramp

For `n` fade markers, playback starts at the note volume and ramps linearly in amplitude to `starting volume × (1 - 0.25 × n)` over the note duration: one marker ends at 75% of its start, two at 50%, three at 25%, and four at zero. The `^` crescendo uses the corresponding linear increase of 25 percentage points per marker, capped at full volume. A numeric prefix scales the starting level, so the fade endpoint is relative to that level. The same explicit ramp is used by guide playback; the experimental Interpretive style does not add its separate long-note taper when an explicit fade or crescendo is present.

## Duration units

Song duration is stored in sixteenth-note units: 4 units is one quarter-note, 2 is an eighth, and 1 is a sixteenth. At tempo `BPM`, one unit lasts `15,000 / BPM` milliseconds; for example, 4 units last 750 ms at 80 BPM. In text notation, each `|` halves the current duration while it is greater than 1 unit; a further bar at 1 unit is rejected. Each `-` adds 4 units. Playback times notes and rests by their encoded duration; a rest stops the tone while its duration elapses. For song data with a `breathPause` marker, the desktop CLI shortens the preceding sound by 1 unit when its written slot exceeds 1. It then processes the zero-duration marker without waiting for the remaining slot, so the next sound can begin before its stored onset; stored onset positions themselves do not change. Song timing data can supply source-grid onsets/durations and tempo changes; elapsed time is calculated across tempo segments. See the [MIDI reference](midi-technical-details.md) for MIDI duration conversion limits.
