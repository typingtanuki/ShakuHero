# Solo-audio screening policy

## Goal

Build a standalone CLI prototype that ranks local audio as solo-likely shakuhachi candidates, mixed, or uncertain. It uses generic audio-event and polyphony evidence to help a user screen a large corpus and manually review possible missed detections. It does not call, consume, or depend on ShakuHero's transcription pipeline, and it does not generate notation.

## Labels and interpretation

- **solo-likely**: a review candidate with wind/flute-like evidence and no strong detected accompaniment. YAMNet has no shakuhachi class, so this is not an instrument identification or guarantee; two shakuhachi players in unison may be indistinguishable from one.
- **mixed**: positive evidence of voice, plucked strings, percussion, ensemble, or multiple simultaneous pitches in active spans.
- **uncertain**: evidence is weak, contradictory, or unavailable. Keep these files available for manual review.

The prototype intentionally permits generic wind/flute scores to nominate candidates for user review. Do not present those scores as evidence that a recording is shakuhachi; user review of misses is part of prototype evaluation.

## Evidence and model limits

The prototype combines:

1. Segment-level YAMNet AudioSet scores for voice, wind/woodwind, plucked strings, percussion, and ensemble-like events.
2. A lightweight spectral multiple-pitch heuristic. It flags concurrent non-harmonically related pitch peaks; it is supporting evidence, not reliable source counting.

YAMNet predicts 521 AudioSet event classes; its taxonomy includes broad labels such as Speech, Singing, Plucked string instrument, Percussion, Orchestra, Wind instrument/woodwind, and Flute, but no shakuhachi or koto label. The model cannot identify shakuhachi or koto specifically. The CLI pins the YAMNet ONNX conversion and verifies the model SHA-256 before caching it. Model inference runs locally; audio files are not uploaded. The model is downloaded on first run unless `--model` supplies a local YAMNet ONNX file.

Shakuhachi unison is not reliably countable from these signals. Do not equate low measured polyphony with a single human performer.

## Windowing and aggregation policy

Analyze overlapping 5-second windows with a 2.5-second hop. Include a final partial window when at least 2.5 seconds of new audio remain; shorter tails are covered by the preceding overlapping window. Mark a window active when its RMS is at least 0.004 on normalized samples. The activity gate and thresholds are provisional prototype constants, not calibrated measurements.

Aggregate the maximum category scores across active windows rather than averaging leading/trailing silence into the result. Retain window positions, active status, category scores, top model events, multiple-pitch ratio, and reason codes. A sufficiently strong voice/accompaniment or multiple-pitch cue yields mixed; wind/flute evidence above the candidate threshold with no strong competing cue yields solo-likely. A single weak or isolated model spike does not by itself imply mixed. No active audio or insufficient evidence yields uncertain.

Default candidate threshold is 0.05; competing event threshold is 0.18; multiple-pitch ratio threshold is 0.25. These are uncalibrated prototype settings. Lower candidate thresholds to increase review recall, with the expected increase in false positives. The CLI preserves per-window evidence so reviewers can examine files placed in mixed or uncertain despite shakuhachi content.

## Decision and output contract

The CLI writes one JSON Lines record per input file, with `solo_likely`, `mixed`, or `uncertain`, concise reason codes, aggregate and per-window scores, top events, model/policy version, and original-file SHA-256. It never modifies the source audio. The output is a candidate ranking for manual review, not a validated shakuhachi detector or a transcription/retrieval status.

## Validation requirements

Review the prototype on rights-cleared recordings covering solo shakuhachi, shakuhachi with accompaniment, voice, percussion, multiple shakuhachi, noisy/poor audio, and non-shakuhachi. Inspect likely misses, including shakuhachi files assigned mixed or uncertain, and record false positives. Split by performer, recording, and source before reporting precision/recall. Until that review is done, model scores and thresholds are exploratory and no reliable shakuhachi/koto or solo guarantee is claimed.

## Evidence

- YAMNet ONNX conversion, class-map provenance, and input/output contract: [audiomagic/yamnet-onnx model card](https://huggingface.co/audiomagic/yamnet-onnx).
- YAMNet's upstream event taxonomy: [AudioSet/YAMNet class map](https://github.com/tensorflow/models/blob/master/research/audioset/yamnet/yamnet_class_map.csv).

The prototype currently uses the pinned generic YAMNet model; it does not contain or claim a shakuhachi-specific classifier.
