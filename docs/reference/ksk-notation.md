# KSK shakuhachi score materials

## Scope and evidence

KSK refers to the Kokusai Shakuhachi Kenshūkan (国際尺八研修館), an international shakuhachi training center founded by Katsuya Yokoyama. The available sources describe KSK-transmitted repertoire and KSK-attributed score materials; they do not establish a single, separate “KSK notation” standard that applies to every KSK teacher or edition.

The most useful published example located for this review is Katsuya Yokoyama’s *Shakuhachi Koten Honkyoku: Practice, Techniques & Notation*. Its publisher’s description quotes Yokoyama saying that the note symbols are written in the Kinko style, that the edition does not use school-specific rhythm symbols, and that free-rhythm *honkyoku* timing (*ma*) is learned by listening to performance examples. The same page describes a 1.8-shaku flute as a convenient self-study reference, not as a required length for every piece.

A shakuhachi dealer describes complete KSK-transmitted honkyoku score sets written out by Teruo Furuya and printed in Japan. Furuya’s biography lists shakuhachi honkyoku and Fukuda Rando works in Kinko notation published by KSK, and identifies him as a principal KSK teacher. The European Shakuhachi Society separately lists a Chikushinkai/KSK fingering chart alongside a comparative Kinko/Tozan/Zensabo/KSK chart. Together these support KSK-published Kinko materials and KSK fingering references, but do not establish a distinct notation grammar.

The supplied bibliography review identifies a canonical four-set, 28-piece Furuya compilation and gives *Shakuhachi Koten Honkyoku: Practice, Techniques & Notation* as a companion reference (Tai Hei Shakuhachi, ISBN 0-9722878-9-2). The linked dealer and publisher descriptions confirm the Furuya score sets and Yokoyama edition, but do not independently show the asserted 28-piece score-set structure; see the [remaining questions](ksk-notation-questions.md) before treating that count as bibliographically verified.

## Technical evaluation outcome

The review identifies KSK as an organization/teaching context, not evidence of one universal, independent score grammar. For the identified Yokoyama edition, the note symbols are explicitly described as Kinko style. The review’s 1.8-shaku D4 reference and the core ロ・ツ・レ・チ・リ note names are therefore treated as the ordinary Kinko reference vocabulary, not as KSK-specific features; note glyphs in Japanese use レ (not the Korean lookalike 레).

Meri/dai-meri and register concepts in the submitted evaluation are likewise described as Kinko practice, not a reason for a KSK-specific pitch or glyph model. Real meri targets are context-dependent; ShakuHero currently uses a shared practice approximation of one semitone for meri and two for dai-meri across all notation presets. The available material does not verify the submitted details about KSK-wide メ/大 placement or register marks, so they remain edition-specific research rather than implementation facts.

The submitted reviews report that inspected Furuya transcriptions use standard Kinko note glyphs and vertical right-to-left columns, with occasional △ breath marks, shading cues, and section boundaries as master annotations rather than a separate grammar. The review did not provide edition/page references for those annotations, so document them only as reported observations, not established KSK-wide rules. Separately, the cited Yokoyama edition explicitly says it omits school-specific rhythm symbols and expects free-rhythm *ma* to be learned from performance examples. Do not conflate that edition with Furuya’s score sets or infer a universal KSK timing grammar.

The implementation choice is to expose a **KSK preset label** while reusing the existing Kinko view for KSK-attributed material that uses Kinko note symbols. The KSK choice is a discoverability alias: it does not add a separate glyph set, parser grammar, or tone mapping, and it must not imply that the app transcribes every KSK score convention. The preset label is retained in settings so users can distinguish their choice from Kinko.

This does not mean the app fully reproduces KSK score pages. The described Yokoyama materials intentionally omit school-specific rhythm symbols and rely on performance examples for *ma*. ShakuHero’s Kinko input grammar and sixteenth-note duration model are app conventions, not a faithful transcription of the free-rhythm score layout. A comparative KSK fingering chart is also not, by itself, evidence for adding a score parser or a new pitch mapping.

## Claims not established by the sources reviewed

The following details appeared in preliminary descriptions but were not verified as KSK-wide conventions from the sources above: KSK-specific use of メ or 大 for meri, register marks, backbone lines and branch ticks, measured-rest circles, breath triangles, and specific Atari/Nayashi/Oshimeri/Yuri score glyphs. Some may occur in particular teaching materials or annotated editions; do not implement or describe them as general KSK rules without an identifiable score example and source. See [remaining research questions](ksk-notation-questions.md).

## Sources

- [Katsuya Yokoyama, *Shakuhachi Koten Honkyoku: Practice, Techniques & Notation*](https://www.shakuhachi.com/SM-Yokoyama.html) — publisher description, Yokoyama’s comments about Kinko-style note symbols, omission of school-specific rhythm symbols, free rhythm, and the 1.8-shaku reference.
- [Shakuhachi Atelier notation catalogue](https://shakuhachi-atelier.com/product-category/shakuhachi/notation/) — dealer description of KSK-transmitted honkyoku score sets written out by Teruo Furuya.
- [European Shakuhachi Society: Getting started](https://shakuhachisociety.eu/resources/getting-started/) — lists a Chikushinkai/KSK fingering chart and a comparative Kinko/Tozan/Zensabo/KSK chart.
- [Teruo Furuya biography, KSK North America](https://kskna.com/furuya-teruo/) — describes Furuya’s KSK teaching role.
- [Teruo Furuya profile and publications](https://furuya108.com/%E3%83%97%E3%83%AD%E3%83%95%E3%82%A3%E3%83%BC%E3%83%AB/) — lists KSK-published Kinko notation scores and separately lists four CD volumes of Furuya’s classical honkyoku recordings; do not treat the CD volume count as score-set bibliography.
