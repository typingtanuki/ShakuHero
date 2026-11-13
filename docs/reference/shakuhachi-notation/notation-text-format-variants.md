---

id: "notation-text-format-variants"
title: "Text formats and syntax variants"
revision: 7
trailingNewlines: 0
---

# Text formats and syntax variants

The [Shakuhachi notation reference](../shakuhachi-notation.md) defines the shared token grammar, metadata fields, duration units, and volume suffixes. This section documents where syntax differs by selected glyph set and what each export format preserves. Tokens are parsed sequentially against the selected glyph set; a valid-looking glyph from a different school can be rejected or interpreted as another token.

## Glyph-set-specific token families

| Glyph set or display family | Implemented text behavior | Scope and caveat |
|---|---|---|
| Kinko-kana | Kinko note glyphs, Otsu/Kan/Dai-kan register tokens. | The parser rejects `々`; write repeated notes as repeated pitch tokens. |
| KSK | KSK note glyphs and its supported register tokens. | The `KSK_U` note is supported only in Otsu. Kinko serialization cannot represent `KSK_U`. |
| Kinko romaji | Romanized note names. | The romanization is an app token set, not a universal standard; repeat notes with repeated pitch tokens. |
| Tozan | Tozan note tokens; `>` strong attack; `⌒` Nayashi; `カ`/`カリ` techniques; `〰` Yuri; `∿` swell; `↓` Oshimeri. | These mappings describe the parser and app model, not every Tozan score convention. |
| Fuhou / Chikuho mapping | Fuhou note tokens; `>` strong attack; selected shading and Karakara/Korokoro technique tokens. | The app's Chikuho preset uses the Fuhou glyph mapping; that does not establish a complete school notation. |
| Myōan | Myōan note tokens; `>` and `.` strong attack; `⌒` Nayashi; `↓`, `タマネ`, `コロ`, and `ムライキ` technique tokens; `〇` and `||` phrase/rest behavior. | `△` creates a zero-duration breath-pause. `〇` is REST except when it is the final non-whitespace token on a line, where it becomes PHRASE_END. `||` maps to PHRASE_END with a Myōan-specific end flag. |
| Myōan numbers | Note labels use `一`–`五` for RO–RI; this is a separate parser glyph set from Arabic digits. | `〇` and `||` retain Myōan rest/phrase behavior. |
| Arabic number and Western text glyph sets | The converters emit Arabic hole-count labels with `m`/`d` meri suffixes, and the Western text converter currently uses the same labels. | The parser consumes `1`–`9` as volume prefixes before note matching, so these Arabic note labels are not a usable String-import note grammar. The Western staff-inspired display is separate and does not use Western pitch-letter text. |

The generic `0` rest, duration marks, volume prefixes/suffixes, and selected shared modifiers are interpreted alongside the active glyph set. `乙`, `甲`, and `大甲` change the active register for subsequent notes. Unsupported register/note combinations are rejected rather than inferred from a different school's fingering system. Strong-attack glyphs set `attackStrength`; they do not encode a separate Atari flag, even where a traditional source describes a similar pointer or triangle as Atari. The text parser does not accept `々` in any glyph set; repeated events must be represented by repeating the note token. Playback derives re-articulation from adjacent notes with the same pitch and register. The UI can show a repeat mark independently of text serialization. Other text formats do not have a repeat marker.

## Shared modifiers and event mapping

| Text form | Event field or effect | Parsing rule |
|---|---|---|
| `0` | REST with a written duration | Not a volume prefix. The parser's initial duration is four sixteenth units. |
| `/` | PHRASE_END | Zero-duration boundary, not a measured rest. |
| `|` | Halves the current note duration | May repeat while duration remains above one unit; another halving at one unit is an error. |
| `-` | Adds four sixteenth units | Repeated dashes extend duration repeatedly. |
| `~` | Tremolo flag plus four units | Additional tildes add duration; they do not encode tremolo depth. |
| `1`–`9` before a note | Starting volume, 10%–90% | No prefix means 100%; `0` remains the rest token. |
| `v`, `vv`, `vvv`, `vvvv` | Fade to 75%, 50%, 25%, or 0% of start volume | One to four identical suffix markers, only on notes at least four units long. |
| `^`, `^^`, `^^^`, `^^^^` | Crescendo by 25 percentage points per marker, capped at 100% | Cannot mix with `v`; only on notes at least four units long. |
| `△` | Strong attack in Kinko/KSK and glyph sets that do not reserve it for breath. | Tozan, Fuhou, and Myōan instead use it for a zero-duration breath-pause event. |
| `>` | Strong-attack flag in Tozan, Fuhou, and Myōan. | Not an Atari token. |
| `.` | Strong-attack flag in Myōan. | Glyph-set-specific. |
| `⌒` | Nayashi flag in Tozan, Fuhou, and Myōan. | Glyph-set-specific. |
| `"` | Mura-iki flag | Parsed as a prefix; Myōan output uses `ムライキ`. |

The characters describe the app's note-event model. They do not encode arbitrary fingerings, continuous pitch curves, audio envelopes, exact onset timestamps, or every school-specific articulation. A display mark can exist without a corresponding text token in that glyph set.

## Three distinct serialization layers

1. **Notation body** — readable school/glyph-set tokens parsed by the String import. It is interpreted using the selected notation and loses event properties that have no token in that syntax.
2. **Notation text with metadata** — `SongNotationParser.toNotationString` can prepend a `---` header containing nonblank song metadata, then writes the readable notation body. Metadata names, JSON quoting, and import behavior are documented in the parent reference.
3. **Lossless app song text** — `toSongText` begins with `@ShakuHeroSong/1`, stores the complete song as JSON, then includes readable notation. This is an app serialization envelope, not ordinary school notation; use it when complete model preservation matters.

Do not treat a successful parse-and-export as proof of lossless round-tripping for every glyph set or song property. Verify the selected parser glyph set and inspect fields that are not representable by its notation body. For display conventions and school-specific limits, see [notation fidelity](../notation-fidelity.md) and the individual [Kinko](../kinko-notation.md), [Chikuho](../chikuho-notation.md), [Tozan](../tozan-notation.md), and [Ryōan/Myōan](../ryouan-notation.md) references.
