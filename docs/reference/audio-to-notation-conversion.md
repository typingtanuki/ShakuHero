---

id: "audio-to-notation-conversion"
title: "Audio-to-notation conversion"
revision: 35
trailingNewlines: 0
description: "Documents offline WAV/MP3 transcription, bounded acoustic heuristics, review evidence, and known limits."
quadrant: reference
---

# Audio-to-notation conversion

This reference describes the current offline WAV/MP3 transcription path. The goal is to map a monophonic shakuhachi-like recording to ShakuHero note identities, registers, measured event durations, and a tempo estimate. It is not a polyphonic source-separation system or a score recognizer. Real-time tuner input continues to use YIN; file transcription analyzes the full recording with the offline probabilistic-YIN implementation.

## Input and analysis flow

WAV input provides an exact decoded frame count; other formats may provide only a duration estimate. The transcriber stores mono samples for full-file analysis, validates the expected count before allocation, and grows the buffer only within a 64 MiB decoded-audio limit. Inputs outside 1–384 kHz are rejected. Inputs above 48 kHz are band-limited downsampled to 48 kHz before tempo, pitch, and spectrogram analysis; lower rates are retained, and frame times remain tied to source recording time. Decoder callbacks and the preparation, tempo, pYIN, spectral-correction, stabilization, grouping, and spectrogram loops check cancellation. This remains full-file rather than streaming inference; the decoded mono samples and their derived frame state are bounded by the input limit. On desktop, annotation playback decode, format conversion, and line opening run off the UI thread with a separate 64 MiB decoded-PCM limit. Replacing or stopping a preparation cancels it and discards stale output; Android playback uses platform MediaPlayer preparation.

| Stage | Current behavior |
|---|---|
| Pitch frame | The frame and hop preserve the 4096/512-sample durations at 44.1 kHz. Inputs above 48 kHz are band-limited downsampled to 48 kHz before analysis; lower rates are retained. The default search range is 80–2500 Hz. |
| Candidate generation | Compute a YIN difference function and cumulative-mean-normalized difference curve. Test 49 thresholds from 0.02 through 0.50, with Gaussian weights centered at 0.15 (standard deviation 0.08). Each accepted local minimum contributes probability mass; a small 1% prior is reserved for the global minimum. |
| Per-frame output | Keep up to five voiced pitch candidates plus an unvoiced candidate. Probabilities are normalized within the frame. |
| Temporal path | A Viterbi decoder selects a voiced/unvoiced candidate sequence. Same-state voiced/unvoiced transitions are favored over switching; voiced transitions are penalized by squared semitone distance, with a three-semitone transition-width parameter. |

This is ShakuHero's pYIN-style probabilistic YIN implementation, not a call to an external pYIN package. The frame-level candidate probabilities are emission scores; they are not the live tuner's YIN confidence threshold and are not calibrated percentages of correct transcription.

## Selecting the shakuhachi length

File transcription can use either a known length or automatic inference. The Tools > Import UI defaults to **Use selected length**, which evaluates only the selected flute's pitch table; **Detect automatically** compares all supported lengths. The desktop transcription CLI defaults to automatic inference. Its `--length <ShakuhachiLength>` option fixes a known length, while `--auto-length` explicitly selects automatic inference.

For automatic inference, each supported length is evaluated against its complete pitch/register table, including meri and dai-meri identities. Every frame above the recovery RMS threshold contributes at most one match: the highest-probability pYIN candidate within 80 cents of a supported pitch. Stable per-length recording-tuning estimates are retained for diagnostics but are not used to shift this scoring tolerance. Lengths rank first by matched-frame count, then by mean absolute pitch error.

The transcriber retains alternative lengths when they are within one percent of the best matched-frame count (at least one frame) and within 15 cents of the best mean pitch error. When more than one length is plausible, the requested length is used only as a display fallback if it is among those candidates; otherwise the best-scoring length is shown. The result marks the selection ambiguous and keeps each candidate's tuning estimate, but withholds a single recording-tuning estimate. Identical or insufficient pitch evidence cannot establish the physical flute length.

The match count is frame-based, not a count of distinct note events. Recording-tuning estimates are computed from stable non-meri matches, requiring at least three distinct non-meri pitches with at least four candidate frames each, offsets within ±40 cents, and median offsets agreeing within 15 cents. Recording-tuning estimates are diagnostic only and do not affect length scoring or note classification. Applying the estimate during length scoring increased GOT Shadows from 26 to 44 events (outside the 24–40 gate) and changed selected alternatives on two generated-visible review clips without changing any note-identity match; these are not held-out instrument-length results. Ambiguities remain visible rather than being hidden by the preferred length.

## Supported pitch choice and meri mapping

Before pitch-table restoration, a short (at most 350 ms) low-period excursion with stable higher-pitch context can be corrected from the source spectrum. Recovery requires a strong coherent upper component, very weak fundamental/lower components and clear dominance over competing non-octave components. This handles common-period aliases from simultaneous third/fourth harmonics, not just octaves. Genuine low fundamentals, long excursions, silence and ambiguous mixtures are left unchanged. Existing supported pYIN candidates are preferred; a spectral-only recovered frequency has zero pYIN probability/periodicity evidence rather than an invented confidence.

After length selection, the candidate path is compared with that length's supported pitch/register table. A supported candidate must be within 80 cents of at least one table pitch. If the selected candidate is unsupported, the transcriber can promote the highest-probability supported alternative from the same pYIN frame. This is intended to prefer stable shakuhachi-compatible subharmonic/fundamental hypotheses over unsupported peaks; it cannot prove which acoustic partial the player intended.

The note classifier chooses the nearest supported pitch by absolute frequency distance. A non-meri identity is preferred when it is within 80 cents and no more than five cents farther from the observation than the nearest overall pitch. Otherwise the nearest pitch—including meri/dai-meri—is retained if within tolerance. The shared fallback pitch table places meri one semitone and dai-meri two semitones below their base identities. Tozan and KSK calibration rules are separate from this audio transcription model; no per-player calibration is applied here.

Before note grouping, the transcriber estimates a low-energy recovery threshold as the larger of 0.001 RMS and 60% of the 10th percentile of nonzero frame RMS. Low-RMS frames below it are unvoiced. Independent recovery requires periodicity evidence of at least 0.5; weaker recovery requires at least 0.1 evidence on each of four temporally stable candidate frames. Candidate evidence is filtered before probability ranking, so an absolute-prior peak cannot hide a weaker genuinely periodic alternative. Repeated zero-evidence prior candidates cannot seed voiced runs.

Gap recovery is bounded in source time: at most 200 ms for above-threshold interruptions, and 100 ms for quiet dips. Quiet recovery still requires real candidates agreeing within 80 cents with both neighboring supported pitches. Short audible interruptions may use corroborated candidates, or carry edge pitches only when both anchors have evidence of at least 0.1 and either both have at least 0.5 evidence or their pitches differ by at most 180 cents. Inferred edge carries have zero probability and periodicity evidence, rather than inheriting anchor confidence. The longer audible budget preserves brief low-evidence vibrato excursions without extending pitches through seconds of uncertain background. Raw F0/evidence remains unchanged for review; these heuristics do not establish that every recovered event is a real note.

Modulation stabilization uses bounded continuous pitch runs rather than a 17-frame moving median. Nearby reliable anchors can bridge short low-evidence recovery detours; genuinely quiet/unvoiced gaps and independent attacks remain boundaries. A run needs sustained 30–180-cent movement with multiple meaningful reversals; held plateaus, abrupt pitch jumps and new attacks split the run. Accepted grouping frames use the run median, and only its interior can suppress same-pitch energy-onset splitting. This avoids turning a fading vibrato into alternating meri/dai-meri events. The original source contour and candidate evidence remain unchanged. These are acoustic heuristics, not proof of player intent or a reason to merge all short notes or deliberate ornaments.

## Tempo estimate and override

The tempo detector accumulates 10 ms RMS envelope frames and uses positive RMS increases as onset strength. It autocorrelates that onset sequence over candidate periods. Candidate tempo search is 40–240 BPM; a faster half-, third-, or quarter-period is accepted only when its score is at least 75% of the strongest score. If the resulting score is no more than 1.5 times the score at 80 BPM and the 80 BPM score is nonzero, the detector selects 80 BPM. If the estimate confidence is below 0.2 or no estimate is available, the fallback is 80 BPM. The audio transcription result is then bounded to 40–120 BPM. The CLI/API may override tempo within 40–120; that override controls duration quantization but does not change the pYIN pitch candidates. See [CLI options](cli.md#end-user-audio-and-midi-transcription-cli).

The estimate is a single initial BPM for this transcription result. It does not infer a full tempo map from expressive rubato. The detector's confidence is onset-envelope periodicity, not score accuracy.

## Continuous F0 contour and annotation review

`AudioTranscription` retains the Viterbi-selected pYIN fundamental frequency at each analysis-window center before period-alias correction, supported-note promotion and modulation stabilization. The annotation editor overlays this raw contour on the source spectrogram while keeping automatic transcription labels and human reference labels in separate lanes. The contour is not quantized to note-table semitones; gaps remain visible as breaks. Line opacity reflects pYIN periodicity support, not probability of correctness. This lets reviewers inspect bends, vibrato, attacks, and low-energy gaps without the app asserting gesture labels. Existing human-validated GOT scores do not annotate sub-note gestures and cannot validate automatic gesture segmentation.

## Note boundaries and duration values

The selected pYIN frames are fed to the shared note-grouping engine. Its shorter grouping window scales from 2048 samples at 48 kHz (about 42.7 ms), and its hop matches the pYIN hop. It consumes one selected pYIN candidate per hop, using the candidate’s actual analysis-window center as its timestamp rather than the shorter grouping-window center. A new pitch/register must persist for six frames before it replaces the current group; those six frames span five hops, about 58 ms. Two quiet hops followed by renewed energy create an onset cue, except within an identified modulated sustain when the mapped pitch identity is unchanged. Independent attacks at modulation-run boundaries remain onset cues. Boundaries otherwise follow the first frame of a stable new pitch. At finish, zero-padded partial grouping frames are processed until every candidate hop before the recording end is consumed. The first and final boundaries are constrained by the recording start and end.

Each event stores `measuredDurationMs` from those boundaries. Its `noteDuration` is a separate approximate sixteenth-note value: round `durationMs / (15,000 / BPM)` and clamp to at least one unit. A quarter note is four units. Displayed notation may therefore be quantized even while playback retains measured milliseconds. Leading and trailing REST spans are trimmed; interior rests initially remain explicit.

With `multiPass` enabled, a second, finer YIN pass uses a 1024-sample frame and 256-sample hop (at the default engine configuration) to recover some short supported events. This does not replace the full-file pYIN path; it is a refinement pass. `--multi-pass` is documented by the desktop CLI. When coarse and fine passes trim different lead-ins, fine events are mapped to the source clock without stretching coarse measured duration. If continuous melody is known in advance, a separate continuous-melody post-process can merge interior REST spans into the preceding note; that is an explicit assumption and must not be used when the recording contains real rests.

## Artifact and pause filters

Default file transcription preserves event candidates and interior rests rather than enabling duration-based player-articulation cleanup. The following asymmetric duration filters use measured milliseconds when available and apply in explicit aggressive cleanup mode:

| Pattern | Rule | Result |
|---|---|---|
| Atari-like pitch excursion | A short non-rest event between two sustained events of the same note and register is removed when its duration is at most the smaller of 80 ms and half a sixteenth at the selected BPM. | The two surrounding same-pitch events are joined. A real short repeated melody note can be lost if it has this shape. |
| Transition ornament | An event of at most 80 ms whose note identity differs from both neighbors is removed when the neighboring notes themselves differ in note identity or register. | Its duration is added to the following event. |
| Short meri change | A note of at most two sixteenth units is merged into a longer following event in the same register when one is meri and the other is not, and both identities resolve to the same modeled mouth-position semitone. | The longer following note supplies the resulting pitch identity. This is an app approximation, not observed fingering. |
| Short register excursion | An event of at most two sixteenth units in a different register from same-register neighbors is merged when it is shorter than both. | Its time is added to the longer adjacent event, whose pitch/register is retained; ties favor the preceding event. |
| Interior REST | Merge the REST into the preceding playable note when `rest duration + timing uncertainty < one quarter note`. The uncertainty is one grouping window plus one hop (about 54 ms). | The gap disappears from the output. At 44.1 kHz and 80 BPM the threshold is about 696 ms; this can merge a musically meaningful pause shorter than that. |

These filters reduce common Atari, transition, meri-mouth-position, register-harmonic, and low-energy-gap artifacts. They can also remove real short notes or rests that satisfy the same pattern. The note boundaries should be reviewed against audio when the distinction matters.

## Optional volume transcription and output

Relative volume dynamics are not a pitch-match gate. The detector still uses absolute and file-relative RMS thresholds to distinguish likely silence; low-RMS frames can be classified as unvoiced or enter limited gap recovery. Separately, a default RMS analysis estimates starting volume relative to the loudest note and emits a fade/crescendo only for sufficiently linear trends on notes at least four units long. `--disable-volume` omits those starting-volume and fade/crescendo markers. It does not alter the pYIN pitch path.

The result contains note events, selected length, initial BPM, mean supported-candidate score per above-threshold frame, supported-pitch frame coverage, length ambiguity, and an optional recording-tuning diagnostic. Above-threshold frames without a supported pitch contribute zero to the mean score. These metrics describe pYIN detector support; neither is a calibrated probability of transcription correctness. The desktop audio CLI writes lossless song text with a readable Kinko-style notation preview, as described below. Audio transcriptions with notes exit successfully regardless of these metrics; no detected notes or operational failures return nonzero. For text syntax and what the generated string can preserve, see [Shakuhachi notation](shakuhachi-notation.md).

## Lossless CLI exports and review diagnostics

Audio CLI output uses the existing `@ShakuHeroSong/1` format: the next line is authoritative song JSON, followed by a readable notation preview. The song retains selected length, initial BPM, per-event measured milliseconds, expression, and detector-support hints. Editing only the preview does not change playback; use the app to edit the song or edit the authoritative JSON while preserving its model constraints. Handwritten plain notation and MIDI CLI output remain supported.

`transcriptionDiagnostics` records the source basename and SHA-256, packaged generator JAR SHA-256, normalized length/BPM/cleanup/multi-pass/continuous-melody/volume options, raw source-tempo estimate, leading silence, length ambiguity and alternatives, tuning estimate, and playability semitone shift. The generator hash is null when running unpackaged classes, so that export does not identify an exact packaged generator. Raw pre-transposition pitch intervals are retained separately; the full frame contour is not embedded. When audio preparation is applied, `audioPreparationReport` records its profile, source and analysis sample counts/rates, edge blanking, estimated noise floor, gate threshold, and normalization gain; it describes conditioning, not transcription correctness.

Generation-time review hints include pitched/rest counts, meri counts (including dai-meri), separate dai-meri counts, adjacent pitched jumps of at least twelve semitones, adjacent repeated pitches, and one-based uncertain event numbers below 0.5 support. Rests and phrase ends break adjacent-pitch comparisons. These are structural flags and detector-support hints, not note-accuracy scores or human acceptance decisions. They describe the original generation snapshot and are not recomputed after song edits.

Desktop notation playback uses embedded measured note/rest durations and leading silence, and selects the recommended flute length unless explicitly overridden. A plain notation file without timing metadata still uses its sixteenth-note grid and the existing 80 BPM fallback. Exported metadata survives renaming or moving the notation file; no filename-based audio lookup is needed. Intentional playability transposition remains audible, so compare the retained shift before attributing pitch differences to detector errors. Source audio itself is not embedded, and human review decisions are not persisted by this export.

## Known limits for external review

- The path assumes one dominant melodic source. Background instruments, rain/thunder, speech, reverberation, and overlapping pitches can create or mask candidates.
- The pitch table assumes a nominal flute length and equal-tempered intervals. Instrument tuning, player intonation, and meri practice vary.
- pYIN candidate support, frame recovery, vibrato stabilization, onset grouping, and artifact merging are heuristics. A high candidate probability is not proof of a correct note.
- Some note identity ambiguity is unavoidable when two register/note combinations share nearly the same pitch, or when an overtone is stronger than the fundamental.
- The generated sixteenth-grid notation is an approximation. Measured milliseconds are retained separately; the selected BPM does not prove that every onset lies on a rigid grid.

For pitch identity ambiguity and manual review, see [Acoustic pitch and notation identity](audio-to-notation-conversion/pitch-identity-ambiguity.md).

For short three-pitch bends, see [Short pitch-bend crossings](audio-to-notation-conversion/pitch-bend-crossings.md).

For the Review 17 inhale heuristic and its limits, see [Quiet pitched inhale artifacts](audio-to-notation-conversion/quiet-pitched-inhale-artifacts.md).
