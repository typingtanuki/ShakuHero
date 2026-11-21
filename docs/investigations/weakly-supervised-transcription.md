# Improving transcription without hand-synchronized notation

## Recommendation

**Use existing scores as weak supervision, not as exact performances. Start with an offline, repeat-aware alignment experiment and pretrained acoustic baselines; do not wait for a newly hand-timed shakuhachi corpus.** Public datasets with existing labels can test the machinery independently. Domain-randomized synthetic phrases can supply exact training targets, and confident matches in real recordings can adapt the system to shakuhachi.

There are two different products:

- **Known-score assistance:** the song is supplied, and the system estimates how it was performed. This can improve immediately through score constraints, without training a new model. Preserve extra/missing notes and expressive timing rather than copying the score.
- **Score-free transcription:** the system must transcribe an unknown recording. Use scores during offline training, but never supply the test song to the transcriber at inference. This needs separate evidence of generalization.

Both can be investigated without anyone manually synchronizing notation. Neither makes an automatically warped score independent ground truth. Exact real-shakuhachi onset accuracy remains unmeasured unless a suitable existing reference becomes available; this limits claims, not the ability to experiment.

The initial repository/literature investigation is followed below by executed experiments. Those experiments are offline developer tools; app transcription remains unchanged.

## What the project already provides

The following counts come from filesystem and metadata inspection. Files are not necessarily unique compositions, independent performances, licensed training examples, or correct transcriptions.

| Local resource | Observed inventory | Useful role and caveat |
|---|---:|---|
| MIDI resources | 75 `.mid`/`.midi` files under `composeApp/src/commonMain/resources/midi` | Symbolic phrases and exact synthesis commands; choose the melody track and preserve tempo maps before converting to shakuhachi identities. |
| Imported text notation | 1,946 files under `midi/import` | Candidate weak scores and sequence priors; headers have titles/schools but no explicit source/version fields in the inspected metadata inventory. |
| Filename families after removing trailing numeric suffixes | 499 | A crude deduplication lead, not a verified count of tunes. Variants of the same melody must not leak across evaluation splits. |
| Audio under `media` | 34 WAV/MP3/Opus files | Includes alternate encodings and crops, not an independent-recording count. |

Candidate pair families already exist: `San_ya_Taizan_Ha` / `Taizan-ha-San-ya.wav`, `Asuka_Reibo_Taizan_Ha` / `Taizan-ha-Asuka-Reibo.wav`, `Taki_Ochi_Taizan_Ha` / `Taizan-ha-Taki-Ochi.wav`, and `Zuiko` / the Tozan Zuiko recording. Matching names establish candidates only: check lineage, edition, arrangement, passage, and whether the notation came from that very recording. Likewise, a Kojo MIDI and a Kojo recording need not have identical arrangement or key.

Important implementation findings:

- [`AudioFileTranscriber`](../../composeApp/src/commonMain/kotlin/com/shaku/hero/audio/AudioFileTranscriber.kt) computes custom pYIN candidates, chooses a flute length, restores supported candidates, groups notes, then resolves ambiguous note identities using sequence information. It does not currently consume a reference song. Frame F0, note segmentation, and intended fingering/notation are separate problems.
- Its current default is `TranscriptionCleanupMode.PRESERVE_EVENTS`; aggressive cleanup is opt-in. Some older prose in the [pipeline reference](../reference/audio-to-notation-conversion.md) describes historical default artifact merging. Use implementation and pinned revisions for experiment configuration, not those historical defaults.
- [`GenerateImportedNotationIndexCli`](../../composeApp/src/jvmMain/kotlin/com/shaku/hero/cli/GenerateImportedNotationIndexCli.kt) uses `audio-transcription` as the fallback version label. This does **not** prove every text file is automatic, but it does mean the catalog cannot certify an independent human score. Record provenance explicitly before training or evaluating.
- The [GOT investigation](got-audio-score-alignment.md) already tried fixed-tempo offset searches and local pYIN transition matching. Sparse correspondences and timing ambiguity did not support production corrections. Flexible tempo and structural alignment are materially different experiments; rerunning global offset search is not enough.
- [`BundledMidiToneRoundTripTest`](../../composeApp/src/desktopTest/kotlin/com/shaku/hero/audio/BundledMidiToneRoundTripTest.kt) supplies an existing synthetic foundation, but merges adjacent identical pitches. It therefore cannot validate detection of same-pitch re-attacks. A new synthetic corpus must preserve those attacks.
- The [private corpus](../explanations/solo-audio-screening/local-corpus-validation.md) has permission for local training/evaluation, not redistribution; recording-level solo/mixed labels are not note labels. Performer/source grouping is incomplete. Keep its audio and derived weights out of Git under the existing permission terms.

### Additional sibling corpus: `shaku_finder`

The owner subsequently identified `../shaku_finder/resource-downloads/` and `../shaku_finder/midi-audio-correlations.csv`. This substantially expands the local weak-supervision opportunity beyond the app fixtures. **Use these existing correlations as the first pairing input, before searching for more training recordings.** Public datasets still provide an external labeled evaluation track.

Filesystem/CSV inspection and `ffprobe` metadata checks established:

| Sibling-corpus resource | Observed inventory |
|---|---:|
| Audio filenames with WAV/Opus/M4A/MP3/FLAC/OGG extensions, excluding `.part` files | 1,876 |
| MIDI files in `resource-downloads` | 96 |
| Explicit correlation rows / unique MIDI-audio pairs | 46 |
| Distinct correlated MIDI files / audio files | 5 / 46 |
| Correlated duration from container metadata | Approximately 4.75 hours |
| Correlated files missing on disk | 0 |
| Correlated audio files successfully inspected by `ffprobe` | 46 |
| Correlated recordings labeled solo / labeled non-solo / unlabeled | 2 / 2 / 42 |

The existing `audio-labels.csv` contains recording-level labels for only part of the directory. An unlabeled recording is **not** assumed solo. Among the correlated non-solo labels, one has sound effects and one has other accompaniment; retain them as separate mixed/noisy diagnostics rather than the initial monophonic training subset.

| Correlated MIDI | Audio candidates | MIDI header track count | Existing solo labels |
|---|---:|---:|---:|
| `Echigo Jishi.mid` | 10 | 3 | 1 |
| `Hon Shirabe.mid` | 17 | 1 | 1 |
| `Kimigayo.mid` | 2 | 2 | 0 |
| `Kojo No Tsuki.mid` | 16 | 7 | 0 |
| `Kosunoto.mid` | 1 | 3 | 0 |

These are MIDI header track counts, including any metadata tracks, not verified melody-voice counts. All correlated MIDI files are byte-identical by SHA-256 to the same-named files under the app's source `composeApp/src/commonMain/resources/midi/`. The CSV currently points into `composeApp/build/processedResources/metadata/commonMain/midi/`; resolve to the verified source files in the inventory instead of depending on disposable build outputs. Do not rewrite the owner's CSV to conceal this distinction.

**Pilot choice:** start with the existing solo-labeled Hon Shirabe recording (`__youtube-8WTR8Mk9Qtk.opus`), then the solo-labeled Echigo Jishi recording (`__youtube-fGmhLC7JQaE.opus`). Hon Shirabe has the smallest initial track-selection burden; neither solo labels nor a single MIDI track guarantee an exact melody/performance match. Verify note polyphony, tempo/transposition, section order and acoustic support before accepting an alignment. Both are stereo Opus; mono analysis and timestamp handling must be explicit.

The current documented file-import path supports WAV/MP3, while this pilot contains Opus/M4A. The offline harness should decode those into a private analysis cache, preserving the source hash, channel policy and source-time mapping; do not assume the app reader accepts them directly. `ffprobe` metadata inspection confirms container readability, not full decoding or an absence of audible corruption.

Group duplicates before choosing train/test examples. Across the audio directory, filename inspection found 133 YouTube identifiers appearing under multiple filenames; none of the correlated identifiers had that particular duplication. This is a duplicate-grouping clue, not a performer/source identity guarantee. Use content/fingerprint and provenance grouping as well, and keep all recordings of the same composition together for score-free generalization tests. The five MIDI families are a useful pilot, not a large independent-repertoire benchmark.

The correlations give candidate song correspondences, **not** time synchronization, acoustic validation, performer identity or a rights grant. Preserve the existing local-only/non-redistribution constraints; keep audio, label CSVs and generated private manifests outside Git. The download manifest's URL fields do not override the previously documented owner clarification that YouTube references may be upload destinations rather than original sources.

This addition is tracked by `shaku-hero-0yj.39`; `.33` ingests the correlation and label CSVs, and `.36` should use the solo-labeled candidates as its first local alignment pilot. Metadata checks alone do not validate an alignment.

### Updated recording-label snapshot

The owner's subsequent CSV update contains 378 distinct existing paths: 190 labeled solo and 188 labeled with accompaniment, effects or multiple shakuhachi. Its SHA-256 is `cfa8105968d612567b1ff0112342d366f59d9ce4d647e74926f5c8cf1526d86b`. A new private inventory preserves the original freeze and records the changed label input: inventory hash `6176becfef6bd2693eb0aa0f2cc6403dd553bcd9a22ec3ca2c44eeaa6a68480e`. Asset/group counts are unchanged, and independent local holdouts remain unqualified.

Among the 46 MIDI correlations, four are now solo-labeled, four explicitly non-solo and 38 unlabeled. The added solo candidates are a second Hon Shirabe (`__youtube-hK04QvwSy0A.opus`) and Kojo No Tsuki (`__youtube-RuD-8rgEi70.opus`). They supplement, rather than replace, the two initial pilot candidates; arrangement, melody voice and acoustic support still require validation.

Two upload identifiers have contradictory labels across filename aliases. `bjlkC9j7NCo` is labeled both solo and singing; exclude both aliases from monophonic weak-label selection unless resolved. `lRYl8-CMUeM` has competing sanshin/koto labels, both non-solo. Neither conflict affects the four currently correlated solo candidates. Recording classes do not establish synchronized note truth, original-source rights or independent performers.

## Approach 1: flexible score-guided alignment

### A practical design

1. **Pair and normalize.** Store source hashes, score provenance, edition/school, melody track, nominal pitch convention, and known repeat structure. Retain original MIDI timing and unmodified notation. Unknown or transcriber-derived scores remain weak evidence, never evaluation gold.
2. **Find sections before notes.** Compare score-derived chroma/onset features against audio CQT/chroma and onset features. Search plausible global transpositions and tuning; retain absolute-frequency evidence separately. Use subsequence alignment for introductions, excerpts, and outros.
3. **Allow local tempo variation.** Use a constrained multiscale DTW baseline, not a fixed BPM or a single stretched duration. Penalize implausible stretches so silence or one sustained pitch cannot explain a whole phrase.
4. **Handle structural differences explicitly.** Within sections, use insertion/deletion/substitution transitions. Between sections, use bounded repeat/skip edges or enumerate plausible traversals. Ordinary monotone DTW and standard CTC cannot represent arbitrary backward jumps through the score without this extra structure.
5. **Refine with independent attack evidence.** Use short-time spectral change, energy, and voicing alongside pitch. An onset may occur without a pitch change; a bend may change pitch without starting a new written note. Keep note release distinct from the next attack and from reverberant decay.
6. **Keep alternatives and unmatched events.** Export competing paths, section/repeat decisions, source-time intervals, coverage, local acoustic support, and reasons for abstention. Reject unrelated scores and unsupported matches. Do not manufacture a note or a rest simply to complete the score.

[Sync Toolbox](https://github.com/groupmm/synctoolbox) provides an MIT-licensed Python reference for multiscale audio/score synchronization using chroma and onset features; its example audio has separate terms. [Parangonar](https://github.com/sildater/parangonar), Apache-2.0, offers symbolic/audio matching and mismatch-related tools worth comparing before writing another aligner. These are research dependencies, not drop-in common Kotlin components. [Nakamura et al.](https://eita-nakamura.github.io/articles/TNakamura_etal_AudioScofo_ACMIEEE_TASLP_2015.pdf) specifically model performance errors and arbitrary repeats/skips; the relevant idea is a score-position graph with explicit jumps.

For shakuhachi, chroma alone loses octave/register identity, and nominal semitones do not fully describe meri, bends, or alternate fingerings. Use chroma for coarse search, then octave-aware pitch evidence and soft notation priors. A score can suggest a likely identity, but sound alone may not distinguish acoustically equivalent fingerings.

### Why this can improve score-free transcription too

[Note_EM, Maman and Bermano, ICML 2022](https://proceedings.mlr.press/v162/maman22a.html) directly addresses our situation: synthetic pretraining, alignment of separate-source MIDI to real performances using predicted note/onset likelihoods, then retraining with aligned labels and pseudo-labels. The method combines uncertain-label masking and pitch-shift augmentation; it is not merely waveform similarity between a renderer and a recording. Its published experiments support the method family, not an expected shakuhachi accuracy gain.

A conservative adaptation is to use only score events supported by independent acoustic teachers and a stable alignment. Treat uncertain regions as **unknown**, not silence. Train a small onset/voicing or pitch model first; compare with synthetic-only and no-adaptation baselines. Repeated relabeling can reinforce mistakes, so limit iterations and select on a frozen external validation split rather than decreasing training alignment cost.

## Approach 2: public datasets with existing labels

Prioritize **isolated real wind tracks** for domain relevance and **explicitly licensed data** for a baseline that does not depend on permission requests. Downloadability is not a training or redistribution license. The terms below are observed source terms, not a legal opinion; pin the actual version and license with each acquired dataset.

| Dataset and primary source | What it supplies | Relevance and limitations | Access / observed terms |
|---|---|---|---|
| [URMP](https://labsites.rochester.edu/air/projects/URMP.html), [documentation](https://labsites.rochester.edu/air/projects/URMP/URMP_doc.pdf) | Separately recorded real instrumental tracks, MIDI/PDF scores, frame F0 and note onset/pitch/duration files across 44 chamber pieces. Includes flute, clarinet, oboe, bassoon and other winds. | **Best first wind target.** Use `AuSep` tracks, not mixtures, for the monophonic pipeline. MIDI score timing and performed-note timing are different references. Classical concert flute is not shakuhachi. | Sample available directly; full package linked through a form. No explicit blanket reuse license was found in the inspected official page/document; confirm applicable terms. |
| [Bach10 documentation](https://labsites.rochester.edu/air/datasets/Bach10%20Dataset_v1.0.pdf) | Ten chorales with isolated violin, clarinet, saxophone and bassoon, mixtures, MIDI, F0/note labels and beat-based score alignment. | Compact real-wind benchmark. F0 was YIN-derived with manual corrections; score note alignment is interpolated from tapped beats. These are not perfectly independent measurements of every acoustic boundary. | Official description links a registration/download form; no explicit blanket reuse license found in that document. |
| [MedleyDB Pitch Tracking Subset](https://zenodo.org/records/2620624) | 103 solo monophonic stems with manually annotated F0. | Better pitch/voicing comparison than full mixtures; select instrument metadata. Does not automatically supply every note onset/offset or shakuhachi identity. Do not confuse it with the separate predominant-melody mix subset. | Zenodo marks access restricted; check granted terms. |
| [NSynth](https://magenta.tensorflow.org/datasets/nsynth) | Four-second isolated notes with pitch, velocity, instrument/source and quality metadata; acoustic and synthetic flute-family samples. | Good timbre coverage and sample-based synthetic phrases. Nominal MIDI labels are not sample-accurate acoustic onset/release or continuous-F0 truth. Not expressive solo performances. | **CC BY 4.0**, explicit official license; instrument-disjoint provided splits. |
| [GuitarSet](https://zenodo.org/records/3371780) | Real guitar audio, per-string pickup recordings, time-aligned pitch contours and rich annotations. | Accessible external acoustic control; plucked strings differ substantially from wind attacks. Check the published known timing/duplicate-note issues. | **CC BY 4.0**, verified in the [record metadata](https://zenodo.org/api/records/3371780). |
| [TRIOS](https://zenodo.org/records/6797837) | Separated tracks and aligned MIDI for five chamber trios. | Small alignment supplement, not a broad shakuhachi benchmark. | Explicit **CC BY-NC-SA 2.0 UK**; noncommercial/share-alike restrictions. |
| [Slakh2100-redux](https://zenodo.org/records/4599666) | Synthesized stems and aligned MIDI, with instrument-patch metadata. | Exact symbolic synthesis targets and varied timbres; not evidence of real wind performance. Start small rather than fetching the full corpus. Use redux splits and exclude the documented duplicated-MIDI `omitted` set. | **CC BY 4.0**, verified record metadata. |
| [PH_Shaku / GANkyoku](https://arxiv.org/abs/1911.10119), [repository](https://github.com/omarperacha/GANkyoku) | Shakuhachi-specific **symbolic** music. | Useful sequence prior/repertoire lead. **Not synchronized audio or F0 labels.** Existing local symbolic material may already be more immediately useful. | Repository software license does not by itself establish separate dataset rights; verify before reuse. |

**Acquisition order:** NSynth/GuitarSet for a clearly licensed baseline while seeking URMP terms; URMP isolated flute/wind tracks for the main external wind comparison; MedleyDB-Pitch for broader real pitch behavior. Bach10 and TRIOS are supplementary. Slakh is optional pretraining data, not the first large download.

MusicNet and its [Note_EM relabeling](https://benadar293.github.io/) are relevant weak-supervision examples, but automatically improved labels are still not independent gold for evaluating the same labeling method. MAESTRO is useful for precise piano-oriented benchmarks, not a substitute for winds. Commercial shakuhachi dataset listings found during search did not establish downloadable, trustworthy event-level annotations and training terms; they are not recommended on marketing descriptions alone.

No reviewed source established a large, clearly licensed expressive-shakuhachi corpus with trusted event-level annotations. This is a search result, not a claim that no such corpus exists.

## Approach 3: other routes that avoid new synchronized annotation

| Route | Concrete experiment | Important limit |
|---|---|---|
| **Pretrained acoustic teachers** | Compare current pYIN with [CREPE](https://github.com/marl/crepe), [PESTO](https://github.com/SonyCSLParis/pesto), and [Basic Pitch](https://github.com/spotify/basic-pitch). Hold note segmentation fixed for F0 comparisons; then hold pitch fixed when testing onsets/offsets. | Better pitch does not automatically fix repeated-note segmentation. Basic Pitch supplies note/onset evidence; CREPE/PESTO primarily supply F0. None establishes intended shakuhachi fingering. Check evaluation-data overlap and checkpoint terms. |
| **Self-supervised pitch adaptation** | [SPICE](https://research.google/pubs/spice-self-supervised-pitch-estimation/) and PESTO learn pitch-shift equivariance from unlabelled audio. Test PESTO inference first; consider adaptation to permitted solo shakuhachi later. | Equivariance alone cannot certify absolute pitch/octave, voicing, boundaries, or notation. A consistently wrong estimator can pass a consistency test. |
| **Synthetic paired phrases with domain randomization** | Render MIDI/notation with both existing generators and reusable flute samples; vary tuning, continuous tempo, envelopes, breaths, vibrato, re-attacks, short ornaments, room/noise and codec. Deliberately alter performed notes and save those altered events as targets. | Domain gap remains. Do not grade on the generator used for training alone, merge identical-pitch repeats, or label a sustained reverberant tail as a new note. Do not confuse intended score with deliberately changed performance targets. |
| **Duration-aware attack/sustain/release decoding** | Combine spectral flux, energy, voicing and F0 in a small semi-Markov/state decoder with soft duration priors. Compare to current grouping at fixed F0. | A minimum-duration rule can erase genuine ornaments. An [Irish-flute study](https://archives.ismir.net/ismir2015/paper/000106.pdf) motivates separate note, ornament, breath and silence states, but its model used manually labeled initialization; it is not evidence of zero-label shakuhachi performance. Bootstrap from synthetic/public/weak labels instead. |
| **Agreement and consistency on unlabelled recordings** | Keep only teacher-agreed pitches/voicing, stable bidirectional alignments and transformations whose timestamps/pitches are known. Use repeated GOT passes as a consistency check after independently matching sections. | Agreement is a precision-oriented filter, not truth. Teachers share errors; difficult breaths/ornaments may be excluded disproportionately. Report rejected coverage, not only agreement. Separate passes from one recording are not independent held-out performers. |
| **Symbolic sequence priors** | Learn soft interval, register, duration and phrase priors from independent notation, conditioned on school/length where known. Apply only to acoustically plausible alternatives. | Can improve conventionality while making the actual performance less accurate. Preserve deviations and alternatives; do not train on unknown-origin transcription files as if authoritative. |
| **Unpaired cycle-consistent audio/symbolic learning** | The 2026 [Music Transcription with (Almost) No Supervision implementation](https://github.com/SaebyeolShin/almost_unsupervised_amt) combines a symbolic VAE and audio/symbolic cycle training, including unpaired data. | The authors recommend a small paired anchor; this is not proof that arbitrary unpaired scores/audio identify the correct mapping. Training infrastructure and reuse terms need investigation. Higher-risk than teacher baselines and weak pairing. |
| **Analysis by synthesis / differentiable rendering** | Use reconstruction or harmonic-consistency as an auxiliary loss when adapting to permitted unlabelled recordings. | The existing sound model is not a validated physical instrument. A renderer can fit pitch/timbre with wrong note identities; waveform similarity cannot independently validate notation. Not the first project to implement. |

PESTO's repository is LGPL-3.0 and includes ONNX export tooling; Basic Pitch is Apache-2.0 and distributes TFLite/ONNX variants; CREPE code is MIT. Package, checkpoint, dependency and training-data terms still need separate review. Prototype on desktop outside the app first. Only after a measured gain consider a small model or distilled decoder for Android; no Python runtime or unbounded neural work belongs in the live audio callback.

## Evaluation without commissioning hand-timed notation

Use distinct evidence tracks rather than a single misleading accuracy number:

1. **Existing external labels:** evaluate raw F0 in cents, octave errors, voicing, one-to-one onset and onset-plus-offset precision/recall, and boundary residuals where labels support them. Pin frame-center conventions and tolerances, and distinguish performed-note files from beat-interpolated score timing. Public labels may have known annotation defects; report those limits.
2. **Exact synthetic targets:** test known tempo warps, inserted/deleted/substituted notes, repeats, long gaps, same-pitch attacks and noisy rejection cases. Hide the injected alignment path from the aligner. Labels represent generated events, not universal acoustic onset definitions.
3. **Unaligned local scores:** compare pitch/interval sequence edit distance, insertions/deletions/substitutions, repeat-aware coverage and broad phrase structure after declaring the allowed transposition/warp. [MV2H's non-aligned evaluation](https://arxiv.org/html/1906.00566v2) demonstrates that score-content assessment need not require manually aligned timestamps. Content agreement with an intended score is a useful proxy, not proof the performer played it or that milliseconds are correct.
4. **Unlabelled local audio:** report teacher disagreement, octave instability, unsupported jumps, unexplained onsets, rest coverage, transformation consistency and rejected spans. These diagnose risks; they are not transcription accuracy percentages.

Freeze splits **before** augmentation, matching, pseudo-label creation or parameter tuning. Group compositions/arrangements as well as performers, instruments, sessions, source files, crops and transcodes; filename suffixes and hashes alone do not prevent melody leakage. Where provenance cannot support a clean split, label that result exploratory. Check whether a pretrained model already trained on the chosen external benchmark; otherwise its apparent held-out result may not be held out.

Do not improve a result by selecting the easiest matched window, discarding unmatched notes, changing the allowed key per event, or increasing timing tolerance after seeing errors. Fit transposition and tempo on training/alignment evidence, expose ambiguous alternate paths, and freeze evaluation rules. Calibrate pseudo-label acceptance on public reference data with its labels hidden during alignment; report precision **and retained coverage**, including short notes, rests, breaths and repeats.

For score-free tests, the matching score is unavailable at inference; compute weak score-content metrics afterward. For known-score assistance, explicitly label results score-informed. Never compare score-informed agreement directly with score-free transcription as though they were the same task.

A gain on public wind data supports cross-domain acoustic performance; a gain on synthetic data supports controlled behavior. Neither alone proves exact shakuhachi event accuracy. The original [independent corpus work](audio-transcription-review.md#beads) remains valuable for stronger claims but is **not a prerequisite for the new research path**.

## Executed public-label baseline

The [public acoustic evaluation CLI](../reference/cli/public-acoustic-evaluation.md) now separates raw pYIN, generic event segmentation and public references from shakuhachi identities. Dataset adapters cover NSynth, GuitarSet, and permission-gated URMP/Bach10. Hashes, pinned versions/licenses, frozen groups and known label defects travel with each reference. Omitted F0 timestamps remain unknown; nominal NSynth MIDI commands are not acoustic labels.

The first real baseline uses GuitarSet 1.1.0, CC BY 4.0: `05_Funk1-114-Ab_solo`, six isolated string channels from **one** approximately 25.26-second performance. Performer 05 and Funk belong to the frozen test partition, but a single available performance is exploratory, not a representative held-out study. The selected WAV/JAMS ZIP members passed CRC checks; extracted SHA-256 values are pinned in a private acquisition record. Full archive checksums were not verified. WAV SHA-256: `15497c9635592658f31f73d3db0701a976e5bba3bf1836fa59bfc3f9ba472aac`; JAMS: `96dfafa94b6e96aecd6fcbd880d4d6b136f58ba7a76f6e903dbc2497b3c91f5b`.

| Measurement | Raw pYIN + six-frame run decoder |
|---|---:|
| Correct pitch within 50 cents / voiced reference frames | 1,919 / 2,074 (92.53%) |
| Conditional absolute pitch error | 17.56 cents |
| Octave-error frames | 1 |
| Onset-and-pitch matches / reference / predicted notes | 45 / 60 / 105 |
| Onset-and-pitch F1 | 54.55% |
| Onset/offset-and-pitch F1 | 37.58% |
| Per-record runtime, summed across six channels | 7.74 seconds |
| Audio duration, summed across six channels | 151.55 seconds |

No warp or transposition search was used during grading. Note tolerances are 50 ms onset, 50 cents pitch and max(50 ms, 20% duration) offset, with one-to-one matching. Pitch contours cover only supplied timestamps: 2,087 reference frames, including just 13 explicitly unvoiced frames. Voicing metrics therefore do not describe silence throughout the recording. This result motivates boundary/fragmentation comparisons, not a claimed shakuhachi gain. The note decoder is deliberately generic, not the production shakuhachi grouper.

At the public-baseline stage, only the GuitarSet subset was acquired successfully; the initial NSynth transfer failed without disabling certificate validation. NSynth was subsequently acquired and verified for the synthetic experiment below, not added retrospectively to the frozen acoustic benchmark. URMP/Bach10 acquisition remains permission-gated.

## Executed fixed-pitch boundary comparison

The [acoustic ablation tools](../reference/cli/acoustic-transcription-ablations.md) keep every pYIN frame unchanged while adding independent spectral-flux/energy attacks and release decisions. A second mode adds bounded attack/sustain/release duration states; neither uses a score or minimum-note-length filter.

On the same GuitarSet recording, both modes produce the same event counts. Relative to the baseline above:

| Fixed-F0 boundary result | Measured value |
|---|---:|
| Onset-and-pitch F1 | 48.37% (−6.17 percentage points) |
| Onset/offset-and-pitch F1 | 43.72% (+6.15 percentage points) |
| Predicted events / reference events | 155 / 60 |
| Short-note target recall, under 150 ms | 27 / 30 |
| Same-pitch reattack target recall | 9 / 9 |
| Added attack / duration stage runtime | 0.345 / 0.351 seconds |

Subset recalls independently match those targets one-to-one, without a subset precision claim. Improved attack recall is outweighed by extra false events. **Retain the production baseline; do not adopt this decoder from this result.** One connected recording group cannot support a confidence interval, and thirteen supplied unvoiced timestamps cannot establish whole-recording rest accuracy.

Six separate original procedural diagnostics cover vibrato, a same-pitch reattack, a 70-ms note, breath/rest, a bend and unpitched noise. Both boundary modes recover all eight generated note commands within onset/offset tolerances, keep the short note and reattack, and emit no noise-only notes. Duration-mode event occupancy falsely covers 17 / 420 supplied unvoiced frames versus 60 / 420 for the baseline. This diagnoses the intended mechanisms, not real-instrument accuracy; these shared-generator cases are excluded from real-population confidence intervals.

## Executed pretrained-teacher comparison

Real CPU inference compared PESTO `mir-1k_g7` (pesto-pitch 2.0.1) and full CREPE (torchcrepe 0.0.24, weighted argmax) using Torch/torchaudio 2.6.0. No score or reference labels enter inference. Frame F0 is segmentation-independent; note comparisons retain the exact pYIN intervals and substitute only the teacher's median supported pitch. An interval with no voiced teacher samples abstains rather than inventing a pitch.

| Teacher | Raw pitch accuracy | Missed voiced frames | Octave-error frames | Fixed-boundary onset / onset+offset F1 |
|---|---:|---:|---:|---:|
| PESTO | 77.68% | 451 | 0 | 71.43% / 48.21% |
| CREPE full | 94.55% | 42 | 1 | 62.41% / 43.97% |

PESTO's apparent event-F1 gain is not better boundary detection: it retains only 52 of the 105 baseline intervals and matches 40 reference attacks, versus the baseline's 45. CREPE retains 81 intervals and matches 44. Both lose short-note targets relative to the baseline. Under these frozen, uncalibrated confidence gates, PESTO's high abstention cost outweighs its fewer false-voiced frames; CREPE's raw-pitch improvement is modest and expensive.

Fresh resource capture on the same six channels:

| Process/stage | Record wall-time (s) | Separate setup (s) | Peak RSS (MiB) |
|---|---:|---:|---:|
| pYIN JVM | 6.95 | Not measured | 152.8 |
| PESTO, four Torch threads | 4.97 | 2.60 | 795.2 |
| CREPE full, four Torch threads | 200.95 | 2.25 | 1,260.0 |
| Attack stage only, separate Python process | 0.345 | Included | 70.4 |
| Duration stage only, separate Python process | 0.351 | Included | 70.6 |

Neural RSS is Linux current-exec `VmHWM`, including imports/model/setup/prior records, not incremental model storage. An inherited launcher peak made `ru_maxrss` unsuitable here; a minimal Python process reported 820,144 KiB there versus 11,900 KiB in `VmHWM`. JVM RSS comes from the child process under `/usr/bin/time`; stage peaks must not be added as if a combined process were measured. Runtime excludes separately recorded neural setup and JVM startup. Fresh CREPE capture had two fewer within-50-cent frame matches than the first capture; exact-repeatability claims are not warranted.

On the procedural probes both teachers preserve pitched-frame accuracy and the short note, but fixed baseline boundaries still miss the same-pitch reattack and fragment the bend. Raw false-voiced frame counts improve to 24 (PESTO) and 41 (CREPE) from 60; this does not repair the unchanged event intervals. Per-recording/class deltas and abstention counts remain in private comparison artifacts. The single real recording group has no defensible confidence interval; shared-generator probes do not supply independent real-population uncertainty.

PESTO checkpoint SHA-256 is `16c32e06ddd950e3e4866dfa3c7f8a87c4988f8adf43e57977b189f031f26f3e`; CREPE full is `133225604dedd2e4005f8bbd1bd0a2ec073ba8b7a6cd31ff6d5edbbfa3539986`. PESTO's [upstream training description](https://github.com/SonyCSLParis/pesto) names MIR-1K. [CREPE's](https://github.com/marl/crepe) also names Bach10, RWC-Synth, MedleyDB, MDB-STEM-Synth and NSynth, making those unsuitable as unqualified unseen benchmarks for that checkpoint. GuitarSet is not listed, not proof of no performer/recording overlap. Upstream repository terms are LGPL-3.0 / MIT; no separate checkpoint-specific grant was verified, and weights remain outside Git/app distribution.

**Decision: retain production pYIN and its existing decoder.** CREPE can supply offline comparative evidence, not a justified app replacement from one guitar performance. These experiments separate pitch, abstention and boundary failures without commissioning synchronized shakuhachi notation.

## Executed weak-score alignment

The [weak-alignment CLI](../reference/cli/weak-score-alignment.md) now compares independent spectral chroma/onset multiscale DTW with an edit-aware score-position graph. It exports three competing paths where available, global transposition, traversal visits, skips/substitutions, full source-clock intervals and unknown regions. The graph permits bounded repeat edges, local dwell/tempo changes and observed insertions; it does not copy nominal score timing onto audio.

Original procedural controls with withheld performed times exercise nonlinear tempo, +25-cent tuning/+3-semitone transposition, same-pitch attacks, two passes separated by an exact five-second pause, and performance insertions/deletions/substitutions:

| Control | DTW raw onset / onset+offset F1 | Graph raw onset / onset+offset F1 |
|---|---:|---:|
| Rubato and tuning | 83.33% / 83.33% | 100% / 100% |
| Double pass and long pause | 55.56% / 55.56% | 100% / 100% |
| Missing, extra and substituted events | 66.67% / 33.33% | 72.73% / 72.73% |

Both methods reject the unrelated-score and noise controls; no weak targets survive those cases. These are controlled mathematical signals, not measured real-shakuhachi accuracy.

For the existing GuitarSet performance, each string's annotation pitch order became a known-score proxy with uniform nominal timing. Performed timestamps were withheld from inference; this supplies song content, not an independent external MIDI edition. Whole-reference results, including rejected channels and all errors:

| Public result | DTW | Repeat/edit graph |
|---|---:|---:|
| Accepted channels, from one six-channel recording | 0 | 3 |
| Raw onset matches / reference / predicted events | 15 / 60 / 57 | 42 / 60 / 58 |
| Raw onset F1 | 25.64% | 71.19% |
| Raw onset+offset F1 | 10.26% | 49.15% |
| Fully qualified onset matches / retained events | 0 / 0 | 33 / 35 |
| Fully qualified onset recall against all 60 reference events | 0% | 55% |
| Fully qualified onset+offset matches / retained events | 0 / 0 | 23 / 35 |

The graph's retained onset precision is useful partial evidence, but release timing remains much less reliable, and rejected/unmatched regions remain unknown rather than silence. Do not compare known-score-assisted results with score-free pYIN as if they were the same task. Confidence gates are uncalibrated engineering priors; one recording does not establish generalization or justify app deployment.

The local Hon Shirabe pilot was decoded from stereo Opus into private mono float WAV at its native 48 kHz, preserving the decoded playback clock and source/cache hashes. Decoded duration is 207.2535 seconds; the supplied 42-note MIDI voice is monophonic, with nominal last-note offset 78.2492 seconds. A declared −12…+24-semitone search finds +18 as the best global shift in both methods:

| Hon Shirabe primary path | Supported score events | Explained active audio | Search wall-time |
|---|---:|---:|---:|
| DTW | 47.62% | 29.82% | 8.76 s |
| Repeat/edit graph | 40.48% | 50.28% | 50.67 s |

Both fail the frozen score-support gate and retain **zero** training-target seconds. That is an abstention, not a corrected notation or evidence the pairing is exact. Full competing paths and excluded coverage remain available for diagnosis.

The Echigo Jishi MIDI has one note-bearing track/channel, 163 notes and five overlapping events. It is not certified monophonic merely because its recording is solo-labeled; the current prototype refuses a guessed highest-note reduction. Its legitimate sequential tempo updates at tick zero follow MIDI playback order, not an erroneous conflicting-tempo rejection. This input finding does not authorize deleting notes or changing the owner's correlation CSV.

A regression caught cheap, brief unsupported graph visits masquerading as missing score notes; event-level edit priors corrected that behavior. Timing grading was also corrected to count each score-event/traversal visit once, retain substitutions in raw errors, and require fully qualified spans for retained-event metrics. Existing inference artifacts were regraded without changing paths, timing tolerances or reference denominators.

**Decision:** keep the graph as an offline weak-label research tool, not a source of automatic gold notation. It recovers structural repeats in controlled cases and some public timing, while conservatively refusing the current local Hon Shirabe alignment. No new human-synchronized labels were needed to obtain these findings.

## Executed paired-synthesis experiment

The [paired-corpus tool](../reference/cli/synthetic-paired-corpus.md) now renders actual app guide and harmonic generators plus licensed NSynth sample playback. Intended score, deliberately altered performance commands, dry oscillator references and transformed audio remain separate. Tempo curves, gaps, reattacks, ornaments, bends, tuning, gain, room, noise and actual Opus encode/decode are seeded.

The official NSynth 2017 test archive passed its published MD5 and a recorded SHA-256 check. Two flute donors were acquired with their CC BY 4.0 provenance: synthetic instrument metadata ID 82 and acoustic ID 86. Only acoustic ID 86 was used by this seed. Upstream test material is synthesis material here, not an unseen benchmark; it can overlap CREPE pretraining.

| Controlled corpus | Clips | Score families | Renderer | Effected duration |
|---|---:|---:|---|---:|
| Train | 4 | 2 | Genuine guide generator | 88.37 s |
| Validation | 4 | 2 | Acoustic flute sample | 72.95 s |
| Test | 4 | 2 | Genuine harmonic shakuhachi model | 63.18 s |

Full melodic content and the actually rendered prefix are both grouped before splitting; a different unused score suffix cannot create an independent excerpt. Source hashes, frozen inventory groups, computed score families, renderer families and sample identities cannot cross splits. Instrument shift is confounded with renderer shift. Undocumented near-duplicate arrangements and true physical-instrument identity remain unverified.

The two oscillator splits contain 12,030 known dry-model centers and 1,338 omitted unequal-F0 overlap centers. These references come from oscillator state, not independent acoustic/perceptual measurements. Sample commands assert neither measured F0 nor acoustic onset/offset. Unknown centers are not silence, repeated attacks remain distinct, and command note-off, dry release and room-tail end are different times. Wet labels retain an explicit, codec-calibrated source clock; no synthetic-only real-world accuracy claim is made.

The private seed is `shaku-synthetic-v1`; plan SHA-256 is `89cf3efc46014367bdbffb5beadd7531acd7ef7448c438c4f640c482b8426a1d` and completed manifest SHA-256 is `97a8551196ff4c611c05c0992f82bcc3a047d9a4de6ab966afd91c5cddbd4d0f`. Audio, donor samples and manifests stay outside Git. This corpus enables the next ablation; it is not a trained or adopted transcriber.

## Executed confidence-masked adaptation

The [weak-target and student tools](../reference/cli/weak-voicing-adaptation.md) now separate label creation, timed-reference audit, training and score-free inference. Fresh GuitarSet train (`00_BN1-147-Gb_solo`) and validation (`04_Jazz1-130-D_solo`) performances were acquired as CRC-checked, hashed ZIP members under CC BY 4.0; whole-archive MD5 was not verified. The original `05_Funk1-114-Ab_solo` test manifest was frozen unchanged before pseudo-label creation. Each split contains six strings of one performance, not six independent recordings.

For this public proxy, ordered reference note pitches become a score with uniform dummy durations; all original timing is removed before alignment. This is public-label-derived pitch-order assistance, not an independent written score. Positive masks require an accepted zero-transposition graph core and pYIN/CREPE/score agreement. Sustained acoustic quiet plus both teachers unvoiced can supply negative masks independently of score rejection. Boundary uncertainty, missing teachers, deviations and pitch ambiguity remain unknown.

| Mask audit | Positive / negative / unknown centers | Audited positive voicing precision | Reference coverage |
|---|---:|---:|---:|
| Train | 152 / 227 / 9,743 | 114/114 | 6.54% |
| Validation | 387 / 1,559 / 9,502 | 354/355 | 29.32% |
| Test, score-assisted audit only | 292 / 4,480 / 8,284 | 266/266 | 25.44% |

Conditional positive pitch correctness within 50 cents was 100% on matched voiced references. **Negative precision is unavailable:** no negative mask matched an annotated reference timestamp. Neither missing reference times nor high conditional pitch consistency establishes silence precision, repeated-note identity, or attack/release accuracy. Test-assisted masks never train the student and are not its score-free predictions.

A deterministic logistic voicing gate was fitted from controlled dry-model targets, then from those targets plus only the public train mask, with equal domain weight. Unknown/zero-weight centers affect neither fitted normalization nor loss. Student inference uses local acoustics and pYIN only; it never receives score, CREPE or test labels, and never changes a retained frequency. Validation contained only 17 known-unvoiced centers, below the frozen minimum, so both models used the predeclared uncalibrated 0.5 threshold.

| Measurement and reference scope | No adaptation | Synthetic-only | Weak-adapted |
|---|---:|---:|---:|
| Public test raw F0 accuracy, 50 cents | 92.53% | 92.53% | 92.33% |
| Public test voicing F1 | 99.20% | 99.20% | 99.13% |
| Public test generic-decoder onset F1 | 54.55% | 54.55% | 61.15% |
| Public test generic-decoder onset/offset F1 | 37.58% | 37.58% | 43.31% |
| Held-out synthetic dry-model voicing F1 | 97.50% | 98.34% | 98.51% |
| Unlabelled Hon Shirabe voiced-support retention, **not accuracy** | 100% | 100% | 100% |

Public event gains coexist with slightly worse voicing/F0 and come from the generic six-frame decoder on one guitar performance. Synthetic gains measure known oscillator support, not independent wet-acoustic or real-wind correctness. The 207.2535-second original-source Hon Shirabe proxy retained all 13,113 baseline voiced centers in every variant; its previous known-score graph alignment still contributes zero qualified seconds. Local accuracy remains unavailable rather than being inferred from retention or score agreement.

**Decision: reject production adoption.** The frozen criteria found no voicing gain over controls, insufficient independent test performances, insufficient known-unvoiced test support and no independent wind test audio. Do not loosen masks or tune on the test performance to turn these results into an adoption. The promising event-F1 change is a bounded research finding, not a shakuhachi improvement claim.

No new human-timed labels were required. Existing recordings, ordered scores, public performed references and controlled synthesis are enough to run this falsifiable experiment, but they do not automatically establish reliable silence labels or target-domain gains. This supplies a reproducible alternative to curating an entire synchronized notation corpus while preserving the stronger blockers on `.6`, `.16` and `.17`.

Private trial protocol SHA-256 is `553c8389046e690639d4ca5f61873b9fde0d8660254f830639f4b9e1d7f8b6b2`; summary SHA-256 is `2d88cb164bcc3097ca6856b45b228e5fe3bd2f48cb42def92cdf56bf6d83a6a2`. Frozen references, audio, pseudo-labels, predictions and model weights remain outside Git.

## Ordered experiments in Beads

Beads is authoritative for status and dependencies. These are experiments with adopt/reject decisions, not promises of a particular improvement.

| Order | Bead | Deliverable |
|---|---|---|
| 1 | `shaku-hero-0yj.33` | Implemented [private inventory CLI](../reference/cli/transcription-inventory.md): hashes, canonical score paths, qualified candidate pairs and frozen connected groups. Current local provenance only supports train-only membership, not independent local holdouts. |
| 2 | `shaku-hero-0yj.34` | Implemented [public acoustic evaluation](../reference/cli/public-acoustic-evaluation.md), with an exploratory real GuitarSet baseline and permission-gated wind adapters. |
| 3 | `shaku-hero-0yj.35` | Implemented [teacher/boundary ablations](../reference/cli/acoustic-transcription-ablations.md); real and procedural results separate pitch, abstention, segmentation, runtime and memory. Production baseline retained. |
| 4 | `shaku-hero-0yj.36` | Implemented [repeat/edit-aware weak alignment](../reference/cli/weak-score-alignment.md), complete alternatives/abstentions, controlled/public timing trials and a provenance-qualified local pilot. |
| 5 | `shaku-hero-0yj.37` | Implemented [paired synthesis](../reference/cli/synthetic-paired-corpus.md) with actual app generators, licensed acoustic-flute samples, seeded performance/effect edits, dry-model uncertainty and disjoint computed score/renderer families. |
| 6 | `shaku-hero-0yj.38` | Implemented [confidence-masked adaptation](../reference/cli/weak-voicing-adaptation.md), hidden-timing public mask audits and real synthetic-only/weak-student training; held-out and local-proxy findings support rejecting production adoption. |

The investigation itself is `shaku-hero-0yj.32`. Existing `.6`, `.16`, `.17` retain their stronger independent-shakuhachi-label scope; their blockers were not bypassed or relabeled as solved.

## Verification and remaining uncertainty

Inspected the transcriber, catalog generator, MIDI roundtrip test, existing GOT investigations, local metadata inventory and permission record. Checked primary papers, official repositories, dataset descriptions and Zenodo license/access metadata. Executed results and their limits are recorded above; no production accuracy improvement is claimed.

The inventory CLI was exercised on the actual app and sibling corpus: 6,078 assets, 46 candidate correlations, no missing correlated paths, two solo-labeled pairs and 501 connected groups. Every asset remains train-only because original source/performer or score-origin provenance is incomplete; qualified audio holdouts are zero. The frozen manifest stays outside Git. Twelve Python regression tests passed, along with `assemble`, `:androidApp:assembleDebug`, and `ktlintCheck`. Read-only reviews covered grouping and private-data safety; an origin-validation issue was corrected and regression-tested.

Public-evaluation verification: 52 Python tests passed; focused exporter/transcriber desktop tests, standalone JAR, `assemble`, `:androidApp:assembleDebug` and `ktlintCheck` passed. The real GuitarSet export/evaluation completed outside Git. Reviews covered dataset time conventions, reference licensing/grouping and metric semantics; out-of-duration predictions and sparse-voicing reporting were corrected and regression-tested.

Acoustic-ablation verification: 82 Python tests passed; real pYIN, PESTO, CREPE and both boundary modes ran on frozen public/procedural inputs. `assemble`, `:androidApp:assembleDebug` and `ktlintCheck` passed. Reviews covered teacher clocks/checkpoint loading and boundary/comparison semantics. Current-exec memory collection has separate regression coverage; no models or private data were committed.

Weak-alignment verification: 120 Python tests passed; `assemble`, `:androidApp:assembleDebug` and `ktlintCheck` passed. Controlled and six-string public trials ran, plus original-source Hon Shirabe decode/alignment; Echigo voice/polyphony was inspected without reduction. Reviews covered dynamic-programming clocks/search and weak-target/provenance safety. Inference artifacts, decoded private audio and the refreshed label inventory remain outside Git.

Paired-synthesis verification: 136 Python suite tests passed, followed by 12 focused corpus tests after adding rendered-prefix leakage protection. Eighteen desktop renderer/generator cases, the standalone renderer JAR, `assemble`, `:androidApp:assembleDebug` and `ktlintCheck` passed. The actual 12-clip corpus rendered with room/noise and both Opus/uncompressed paths. Reviews covered oscillator labels, source clocks, sample loops and split safety.

Weak-adaptation verification: all 160 Python tests, `assemble`, `:androidApp:assembleDebug` and `ktlintCheck` passed. Fresh licensed public acquisition, genuine pYIN/CREPE export, pitch-order alignment, separate mask audits, both student fits and frozen public/synthetic/local inference completed. Regression coverage includes unknown-mask normalization leakage, source clocks, boundaries/reverb tails, unchanged microtonal F0 and public split aliases. No new production runtime or redistributed audio/models were introduced.
