# Kinko-style notation exercises and source transcription notes

This page records original test fixtures and a cautious reading of lesson material in the locally supplied scans. Source notation is transcribed only where legible; unclear marks and timing are not silently normalized into ShakuHero's own syntax. Kinko conventions vary by teacher and edition.

## Sources reviewed

- [Yoshikazu Iwamoto, *Introduction to Shakuhachi*](yoshikazu-iwamoto-introduction-to-shakuhachi.pdf) (1987), cover and pp. 1–12 (PDF pp. 2–13). It presents basic note/fingering lessons, repeated-note and rhythm studies, register-change rules, meri notes, and a list followed by handwritten elementary pieces.
- Markus Guhe, *How to shakuhachi* (June 2026), especially pp. 17–19 and 44 onward. Guhe explicitly describes the guide's notation as Kinko, more precisely KSK notation, and explains basic notes/registers. The digital text layer makes the prose searchable; the shakuhachi score figures remain visual material.

The Iwamoto scan is included with this repository. The Guhe scan was supplied locally for review and is not included; its page citations refer to that supplied edition.
- [Kinko-ryū notation](kinko-notation.md) and [KSK score materials](ksk-notation.md) provide wider context and distinguish broad conventions from app behavior.

The Iwamoto scan is readable for headings, note symbols, and much of the music notation. It is not sufficiently unambiguous to assign exact beat values to every mark or to confidently produce a complete machine-readable transcription of all handwritten pieces. The transcriptions below preserve the source's visible distinctions and mark limits explicitly.

## What these lessons establish

### Note names, registers, and Hi

Iwamoto pp. 1 and 3 (PDF pp. 2 and 4) labels the basic lower/first register (乙, also called Otsu/Ryo) and second register (甲, Kan). On p. 3 (PDF p. 4), the lesson labels two contextual register changes **without a register sign**: *ri-ro* (Ro becomes a Kan note) and *ri-tsu* (Tsu becomes a Kan note). Thus, this source teaches that register inference can depend on note context; it is not always recoverable from an attached glyph alone.

Guhe pp. 17–19 distinguishes the same-pitch alternatives イ (I, Otsu) and ロ in Kan (Kan no Ro), and says the Kan counterpart of リ is ヒ. It also notes a fingering/context qualification for ヒ (hole 2 may be open or closed in context). Together, these sources support the fact that the **syllable/name can vary with register and fingering identity**: lower リ and upper ヒ are not simply one register-independent label. This is different from ShakuHero's current app model, where `HI` is a fixed high endpoint one octave above Ro. Tests must not conflate the app's fixed note identity with the lesson's register-dependent Kinko/KSK naming.

Iwamoto p. 4 (PDF p. 5) introduces third-register (大甲, Dai-kan) notes and uses names including Ha, Go no Ha, Ni no Ha, San no Ha, and Shi no Ha. These source-specific labels should not be mapped onto the app's fixed `HI` without further fingering/pitch evidence.

### Repeated notes and rhythm studies

Iwamoto p. 2 (PDF p. 3) is headed “Repeat of the same note (Oshi and Uchi).” The top examples align note symbols with small wedge/chevron marks, vertical connecting strokes, and other marks; the page then gives sixteen numbered rhythm patterns and an unnumbered practice exercise. This is direct evidence that the lesson teaches repeated-note articulation and visual rhythm reading, but the page does not provide a textual legend assigning a universal numeric duration to each mark. Guhe pp. 23–24 independently explains KSK repeats as a quick finger lift (or tap), not a sustained intervening note; it cautions that a slow lift changes the melody and rhythm.

A safe textual inventory of the numbered studies is:

| Source section | What is visible | Transcription status |
|---|---|---|
| “Repeat of the same note (Oshi and Uchi)” | A row of note examples, with repeated-note articulation marks and connected-note examples. | Heading and overall purpose are legible; individual mark-to-syllable alignment is not sufficiently certain to expand into a definitive ordered sequence. |
| “Rhythm” 1–4 | Four short vertical patterns, mainly Ro-shaped note glyphs, with differing side dots/marks and grouping. | Pattern boundaries and note glyphs are visible; exact duration values are not stated on this page. Preserve as facsimile references, not durations. |
| “Rhythm” 5–8 | Four patterns including vertically connected groups and small wedge/triangle-like marks; pattern 8 also has isolated triangular marks. | Visible grouping can be described, but the precise performance value of every mark remains unverified. |
| “Rhythm” 9–12 | Four patterns combining individual symbols, connected sequences, dots, and a circle in pattern 10. | Circle and side-mark distinctions should be retained; do not equate the circle with ShakuHero's measured rest without a source definition. |
| “Rhythm” 13–16 | Four patterns with more complex connected groups and combinations of side marks/circles. | Readable as notation examples; no source legend on this page permits reliable conversion to exact beat counts. |
| “Exercise” | Five vertical groups of note symbols and marks below the numbered studies. | Exercise is present; it is not copied as a full score transcription here. |

The visible lower-page patterns are not Western meter notation. Iwamoto's scan does not give a key or fixed tempo for these numbered patterns. Guhe pp. 45–51 supplies an explanatory key for the beginner-piece scores in that guide: right-side dots are downbeats (*omote ma*), left-side dots are upbeats (*ura ma*); a blank beat position sustains the current note; an empty triangle marks a felt but silent beat; double vertical strokes halve the single-stroke duration. In Guhe's *Yuyake koyake* example the note begins halfway between beats after an empty beat (dotted-eighth timing), and its double-stroke Re is a quarter-beat/sixteenth-note duration. His *Hi no maru no hata* example also describes a Re held across two beat positions as twice the common short-note length. These rules clarify the cited Guhe arrangements; they should not be retroactively imposed on Iwamoto's unkeyed exercise page without confirmation.

The guide specifies no fixed tempo for early exercises: play at slow, medium, and fast tempos. Its first-exercise progression (pp. 28–29) adds one skill at a time: long notes and deliberate one-beat breaths; new note groups; legato transitions; faster one-beat notes; larger finger changes; eighth/quarter-note mixtures; and finally repeated notes and a first song. The scores on p. 30 illustrate the sequence, but the prose—not pixel-derived transcription—is the dependable description of intended learning steps. Converting Iwamoto's numbered exercises into app sixteenth-note counts would still invent information. For close study, compare printed p. 2 directly with the PDF and seek teacher/source confirmation for its mark values.

### Elementary pieces in the Iwamoto scan

The “List of Elementary Pieces” is on printed p. 9 (PDF p. 10). It identifies the following exercises/pieces and, where shown, starting note or register. Titles below are a catalog transcription, not a transcription of their complete melodies:

| No. | Title as printed (normalized capitalization) | Subtitle / starting indication |
|---:|---|---|
| 1 | Ichibanboshi | “The first star”; starts from 乙レ (Otsu Re) |
| 2 | Hiraita-Hiraita | “Flowers have bloomed”; starts from 乙レ |
| 3 | Ichibanboshi | “The first star”; starts from 甲レ (Kan Re) |
| 4 | Hiraita-Hiraita | “Flowers have bloomed”; starts from 甲レ |
| 5 | Komori-Uta | “Lullaby” |
| 6 | Hietsuki-Bushi | “Corn grinding song” |
| 7 | Kokiriko-Bushi | “Song of the bamboo clappers” |
| 8 | Ichibanboshi | “The first star”; starts from 甲ロ (Kan Ro) |
| 9 | Ichibanboshi | “The first star”; starts from 乙チ (Otsu Chi) |
| 10 | Hiraita-Hiraita | “Flowers have bloomed”; starts from 乙チ |
| 11 | Kazoe-Uta | “Counting song”; starts from ハ (Ha) |
| 12 | Kazoe-Uta | “Counting song”; starts from イ (I) |
| 13 | Itsuki no Komori-Uta | “Lullaby of Itsuki province” |
| 14 | Sakura | “Cherry blossom”; starts from リ (Ri) |
| 15 | Sakura | “Cherry blossom”; starts from 甲レ (Kan Re) |
| 16 | Kōjō no Tsuki | “Moon over the ruined castle” |
| 17 | Tanchame | “By the sea at Tancha” |

The handwritten scores follow the vertical Kinko-style layout; text and music columns are read from right to left, with note progression down columns. The visible pages use small triangular/chevron marks, dots/circles, attached register signs, connecting strokes, and double horizontal separators. Guhe pp. 45–51 explains beat-dot placement and selected duration examples for his own beginner songs, but that does not prove every Iwamoto mark has the same meaning. Some Iwamoto note shapes/attachments remain ambiguous at scan scale; a complete note-by-note transcription would need image crops and Kinko/KSK teacher review. No full melody is reproduced here.

### Practical KSK rules in Guhe's beginner pieces

Guhe's score explanations (pp. 45–53) provide useful, explicitly KSK-specific rules for the pieces shown in that guide:

- Register signs set the octave; otherwise the current octave carries forward. Ri is played in Otsu, Hi in Kan, and Ro/Tsu after Ri move to Kan unless marked otherwise. A following note after the contextual move stays in Kan until another rule or explicit register sign changes it. This is an interpretive rule, not merely a glyph-to-register lookup.
- Right-side beat dots indicate downbeats (*omote ma*), left-side dots indicate upbeats (*ura ma*). An absent dot at an expected beat means sustain through that beat, not an added rest.
- An empty triangle is a silent beat point; it does not interrupt the held note. Some following notes begin midway between beat points. Double strokes halve the single-stroke duration.
- The KSK repeat sign 々 repeats the preceding note. Performance uses a quick finger lift or tap to articulate the repetition, without making the intervening fingering into another melodic note. KSK's preferred repeated-note fingering is the lowest covered hole; the guide also describes context-specific choices, including U and Tsu-meri.
- Breathing must not add time to the pulse: shorten the preceding sound and start the next sound on its beat. ShakuHero applies this rule when a song explicitly carries its `breathPause` marker (available as △ in notation styles that use it); the current String parser treats Kinko `△` as a strong-attack marker, not that breath event. Silent beat points are not implicitly treated as breaths. Playback distinguishes `breathPause` from timed rests and phrase-end pauses by shortening the preceding sound one sixteenth without shifting the next onset. This is not a physical breath model, and free-rhythm honkyoku breathing is not covered.
- Meri is not just a symbolic semitone: the guide's U and Tsu-meri instructions combine embouchure angle, half-holing, and lower volume. ShakuHero's equal-tempered meri intervals are practice approximations, not sufficient models of these playing instructions.

These rules are evidenced for the guide's stated KSK materials, not established as universal rules for every Kinko lineage or edition. KSK-only pitch identities and calibration are documented in [KSK score materials](ksk-notation.md), not in the general Kinko pitch vocabulary. The song examples on pp. 45–53 include *Hi no maru no hata*, *Haru no ogawa*, *Yuyake koyake*, *Kimigayo*, and *Kazoe uta*; descriptions below retain their source/page limits.

### Cross-reference: Guhe's beginner-piece timing lessons

Guhe pp. 45–53 discusses *Hi no maru no hata*, *Haru no ogawa*, *Yuyake koyake*, *Kimigayo*, and *Kazoe uta*. These are useful interpretive examples alongside Iwamoto's index, but are not asserted to be the same editions or arrangements.

| Piece / pages | Lesson points that can inform a textual exercise |
|---|---|
| *Hi no maru no hata*, pp. 45–46 | Starts in Otsu; 々 repeats the preceding note. Most notes share a common pulse; a Re held through the right and left beat positions is twice the common short-note length. The Ri–Ro rule puts Ro after Ri in Kan unless specified otherwise. The guide says the rhythmic pattern recurs four times and warns against adding time for breaths. |
| *Haru no ogawa*, pp. 46–47 | Four parts use an even rhythm; each part's final note is twice the ordinary note length. Starts Chi–Ri–Ro, with Ro in Kan after Ri; register carries forward unless changed. |
| *Yuyake koyake*, pp. 47–49 | Four parts; two beat markers mean two full beats. An empty triangle is a silent beat point; in the example the following note starts halfway to the next beat (dotted eighth). A double stroke halves duration; the example's Re is one quarter beat (a sixteenth note). |
| *Kimigayo*, pp. 49–51 | Double strokes mark quick notes in the second phrase. The later empty-triangle/double-stroke figure uses the same syncopation as *Yuyake koyake*. Tsu chu-meri coincides with a rhythmically tricky passage. |
| *Kazoe uta*, pp. 51–53 | Regular pulse but phrase lengths vary; includes U and Tsu-meri, repeats, and register changes. Described repeat fingering choices are performance instructions, not duration changes. |

The guide gives no fixed tempo for these beginner exercises; it recommends practicing the patterns at slow, medium, and fast tempos. These prose notes are summaries, not score transcriptions. Derive exact app durations only when a fixture explicitly defines the source beat unit and subdivision.

## Original app test fixtures

The following are newly authored, concise examples for testing ShakuHero, not copied lesson passages. Input tokens and durations refer to the app, not to the scanned score marks.

| Exercise | Fixture | Expected app result |
|---|---|---|
| Basic note names | `ロ ツ レ チ リ` | Five identities in order: Ro, Tsu, Re, Chi, Ri. |
| Meri spelling | `ツメ レメ` | Lowered Tsu and Re; app pitch model lowers each by one semitone. That interval is an app approximation, not a fixed instrument target. |
| App register label | Ro represented in Otsu, Kan, then Dai-kan settings | Same underlying Ro identity with configured register labels 乙 / 甲 / 大甲. This tests app behavior, not Iwamoto's contextual rules. |
| Register-context research fixture | Iwamoto p. 3's “ri-ro” and “ri-tsu” examples | A future source-faithful notation test should preserve preceding context and distinguish the contextual Kan Ro/Tsu from an explicitly marked register. Do not encode the source rule as app behavior unless the parser/model implements it. |
| Ri/Hi distinction across register | Guhe pp. 17–19: Otsu リ, Kan ヒ; Otsu イ versus Kan ロ are described as same-pitch alternatives with different note/register identity. | A source-convention test can assert labels are not reducible to pitch alone. Current ShakuHero `HI` remains its app-defined endpoint; the lesson rule is not currently represented as an interchange in the app. |
| Short versus long app duration | Ro at durations 1, 2, and 4 | Kinko card output uses two short lines at duration 1, one at duration 2, none at 4. These are app duration marks. |
| Measured rest and phrase end | `0` versus `/` | `0` is timed silence; `/` is a zero-duration phrase boundary. Neither is claimed to reproduce the scanned circle or double separator. |

ShakuHero's ordinary Kinko cards use sixteenth-note units as an app convention; these values must not be presented as the decoded rhythm of Iwamoto's patterns. Separately, explicitly entered guide timing is stored as Kinko source timing: one source pulse maps losslessly to four app sixteenth units, while each note's onset and duration and each beat point (side and silent status) are retained in the lossless song-text JSON. Source timing, when present, controls playback and Kinko card placement; it does not cause synthetic rests to be inserted. This representation does not decode Iwamoto's unkeyed rhythm examples or establish timing rules for all Kinko editions.

The regression fixtures below are short timing patterns derived from the guide explanations, not transcriptions of full melodies:

| Source | Explicit timing fixture | Expected positions in app sixteenth units |
|---|---|---|
| *Yuyake koyake*, pp. 48–49 | A note is held across the silent left-side point at unit 2; Re begins halfway to the next right-side point at unit 3 and lasts one unit (one quarter beat/sixteenth). The held lead-in spans three units (a dotted eighth). | Onsets 0, 3, 4; durations 3, 1, 4. |
| *Kimigayo*, pp. 50–51 | The same silent-point syncopation is followed by a one-unit double-stroke note. | Onsets 0, 3, 4; durations 3, 1, 4. |

The guide's tempo is not fixed; changing BPM scales the explicit pulse grid without changing its stored positions. These examples encode only the explanations cited above, not the complete score or an interpretation of other editions.

## Source convention versus app behavior

| Topic | Source evidence | App behavior / limit |
|---|---|---|
| KSK style | Guhe calls the guide's system Kinko, more precisely KSK notation. | KSK has its own U glyph and KSK-only Tsu-meri/U calibration; timing remains on the shared Kinko-style grid. |
| Register naming | Iwamoto gives context-sensitive “ri-ro” and “ri-tsu” rules without signs; Guhe distinguishes Otsu I from Kan Ro and Otsu Ri from Kan Hi. | The parser/model does not infer register from those contextual lesson rules. The app's HI identity is fixed. |
| Rhythm | Iwamoto's p. 2 offers named repeats and 16 visual rhythm examples, but no duration legend there. | Sixteenth-unit dots/lines are app card quantization, not a transcription of the lesson marks. |
| Elementary pieces | Iwamoto's pp. 9–12 index and handwrite seventeen entries, including alternate starting registers for familiar melodies. | The page documents titles and starts only; it does not include reproduced full scores or claim parser support. |

## Implementation comparison and regression fixtures

The text parser and card renderer support Kinko note names, explicit register prefixes, meri spellings, sixteenth-unit durations, and distinct timed-rest/phrase-end events. Repeated notes are written as separate note tokens; playback derives a brief quiet articulation from adjacent same-pitch events, and the UI draws its repeat glyph independently of text. The parser rejects `々`. Shared regression tests cover these supported behaviors, not the lesson-specific register rules:

- `SongNotationParserTest.repeatedNotesExportAsPitchesWithoutAtariMarker`
- `SongNotationParserTest.rejectsAtariRepeatMarkerInNotationInput`
- `ToneGeneratorTest.repeatedShortNoteHasABriefSilenceWithoutAnIntermediatePitch`
- `TonePlayerExpressionTest.repeatedNoteUsesAQuietBreak`
- `ShakuhachiNoteTest.kinkoHiIsTheAppHighEndpointNotTheAlternateHaVariant`
- `ShakuhachiNotationTest.kinkoDurationMarksFollowSixteenthUnitSlots`
- `ShakuhachiNotationTest.kinkoMeasuredRestAndPhraseEndAreDistinct`
- `ShakuhachiNotationTest.kskPresetKeepsKinkoTimingWithKskSpecificGlyphsAndIdentity`
- `KinkoScoreTimingTest.yuyakeKoyakeFigureKeepsTheSilentBeatAndDottedEighthOnset`
- `KinkoScoreTimingTest.kimigayoFigureKeepsTheSameSyncopatedOnsetAndQuickStroke`
- `KinkoScoreTimingTest.songTextRoundTripPreservesKinkoSourceTiming`
- `KinkoScoreTimingTest.explicitOnsetsPreserveGapsWithoutAddingRestEvents`

The app currently falls short of the June 2026 guide in several user-visible ways:

| Guide behavior | Current app behavior | Consequence / follow-up |
|---|---|---|
| Contextual Ri–Ro/Ri–Tsu register inference and register carry | `SongNotationParser` changes register only on explicit register prefixes; it does not infer KSK context. | A text sequence such as `リロ` stays in Otsu unless `甲` is written. See [KSK contextual register interpretation](../tasks/ksk-contextual-register.md). |
| 々 repeat sign and repeat technique cues | The parser rejects `々`; repeated note events use consecutive note tokens, and playback derives the brief articulation from equal pitch/register events. | The UI still displays a repeat glyph for adjacent same-note cards; text notation does not encode that display mark or a separate Atari token. |
| Right/left beat dots, silent beat points, and source subdivisions | Guhe pp. 45–51 explains selected timing examples; Iwamoto p. 2 has no key for its patterns. | Explicit Kinko source timing stores note onsets/durations and beat-point side/silence in lossless song text; cards and playback use it. This is manual timing entry, not score recognition or a claim about every Kinko edition. |
| Breathing without adding a beat | App-generated phrase-end pauses can add time; the guide's instruction instead shortens a sound so the next note remains on its written beat. | Explicit `breathPause` marks shorten the preceding sound by one sixteenth when followed by another playable note, without shifting the next onset. Timed rests and generated phrase-end pauses remain distinct; this is a timing approximation, not a breath model. See [playback logic](../explanations/playback-logic.md). |
| KSK guide's U and instrument-relative meri targets | These notes and calibration are modeled only by the KSK preset; the shared Kinko pitch behavior stays unchanged. | The equal-tempered values are fallbacks, not guarantees of the guide's real-instrument targets. See [KSK score materials](ksk-notation.md) and the [pitch guide](pitch-guide.md). |

New shared tests in `KinkoExerciseRegressionTest` encode the app-supported core-note, explicit-register, repeated-event, and duration behaviors using short exercises derived from the guide's progression. They intentionally do not assert that unsupported source notation is implemented. The scanned exercise inventory informed the linked roadmap tasks; the cited June 2026 guide supports these examples as KSK-specific, not universal Kinko rules. Full score transcription is omitted. Use the cited local pages for study and confirm interpretation with a qualified teacher.
