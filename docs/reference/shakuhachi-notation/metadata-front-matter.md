---

id: "metadata-front-matter"
title: "Metadata front matter"
revision: 1
trailingNewlines: 0
---

# Metadata front matter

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

Keys are matched case-insensitively. Blank lines in the header are ignored, and unknown keys are ignored. Each nonblank header line must contain a colon after its key; the value is everything after the first colon. A missing closing `---` is an error. When no English title is supplied, the notation body title is used if present; otherwise the imported song is titled `Imported Song`.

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

Quoted values use JSON string syntax, not YAML block-scalar syntax. Values containing line breaks, carriage returns, or leading/trailing whitespace are emitted as JSON-quoted strings; `\n` in the example becomes a newline in the imported value. Plain values may contain colons after the first separator.

`SongNotationParser.toNotationString` writes this header when supplied metadata has at least one nonblank value. It emits only nonblank fields, and uses the supplied song name as the English title when metadata has no nonblank English title. `SongNotationMetadata.fromSong` maps the song title, Japanese title, school, history, catalog, century, and artist into the header. `parseSongText` restores those fields on the imported song. The separate `toSongText` lossless format begins with `@ShakuHeroSong/1` and stores the complete song as JSON before its readable notation; it is distinct from the metadata-header form.
