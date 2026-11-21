---

id: "synthetic-paired-corpus"
title: "Synthetic paired transcription corpus"
revision: 1
trailingNewlines: 1
---

# Synthetic paired transcription corpus

Generate controlled, paired monophonic fixtures outside Git from frozen MIDI inventory groups and legally reusable NSynth flute samples. This is an offline research tool, not an alternative live transcriber or evidence of real-shakuhachi accuracy.

## Run

Build the genuine JVM generators with `./gradlew :composeApp:syntheticPhraseCliJar`. Use Python with NumPy, SciPy, SoundFile and mido, plus Java and FFmpeg with libopus:

```bash
python scripts/transcription_synthetic.py \
  --inventory /private/inventory.json \
  --renderer-jar composeApp/build/libs/shaku-hero-synthetic-phrase-cli.jar \
  --samples /private/samples.jsonl \
  --output-dir /private/new-corpus \
  --seed shaku-synthetic-v1 --families-per-split 2 --variants 2
```

The output directory must be new and outside Git. Sources and outputs are hashed; source or renderer changes invalidate the recorded provenance. JSON and WAV outputs are private, exclusive-create files.

## Source and split contract

The inventory comes from [Private transcription inventory](transcription-inventory.md). Only monophonic, non-percussion MIDI voices with sufficient usable events are accepted. Excerpts contain at most 32 notes and 30 seconds, with a three-semitone modulation margin inside the renderer frequency limits. Unsupported sources are excluded explicitly rather than reduced to a guessed top voice.

Sample JSONL records require `id`, `instrument`, `instrument_family_str`, `instrument_source_str`, `pitch`, `audio`, `audio_sha256`, `license` and `version`. Copy source identities and nominal MIDI pitch from the upstream NSynth `examples.json`, resolve the WAV path, and hash its bytes. These are donor metadata, not hand-synchronized note labels. The caller must establish reuse rights; a license string alone does not establish permission.

NSynth 2017 is [CC BY 4.0](https://magenta.tensorflow.org/datasets/nsynth); retain attribution and source metadata. Its [test archive](https://storage.googleapis.com/download.magenta.tensorflow.org/datasets/nsynth/nsynth-test.jsonwav.tar.gz) was verified against the official MD5 `5e6f8719bf7e16ad0a00d518b78af77d`; SHA-256 is `0f9ba5d62beba9ec4612f918d19f5e87a681822f1c566124f05fe8b27a51934c`. Upstream test material is used here as synthesis material, **not** as an unseen NSynth benchmark; CREPE pretraining can overlap it.

Before randomization, grouping joins shared frozen inventory groups, source hashes, normalized full melodic content and identical rendered prefixes. Transposition and global tempo scale do not create independent content. These computed groups do not prove independence of undocumented, near-duplicate arrangements.

Renderer families are deliberately disjoint: guide generator for training, sample playback for validation, harmonic shakuhachi generator for testing. NSynth instrument metadata and donor WAV hashes cannot cross splits. All sample instruments are held out of guide-only training. Instrument and renderer shift are confounded; this is not an isolated physical-instrument generalization experiment. Variant parameters do not change split membership.

## Performed events and audio

The seed controls tempo curves, gaps/breaths, tuning, bends/vibrato, gain and deliberate performance edits. Intended score events remain separate from deletions, substitutions, inserted ornaments and split reattacks. Adjacent identical pitches are not merged.

The JVM exporter calls the actual `ToneGenerator` and `ShakuhachiSoundModel` with preallocated voices and deterministic release control. Guide release is an explicit 150 ms gate; harmonic release uses the model's own 80 ms envelope. This is not live scheduling or a claim about real breath articulation. The sample renderer uses variable-rate resampling and crossfaded body loops; its source pitch and acoustic attack remain nominal.

Each phrase has a dry WAV and an effected WAV. Seeded effects include room convolution, breath/noise, gain and optional real Opus encode/decode. Codec impulse calibration compensates measured delay, and unsupported duration or clock changes fail rather than silently moving labels. Reverberation tails extend output duration; they are not sustained performed notes.

## Outputs and truth limits

`plan.json` freezes sources, grouping, parameters, exclusions and separate intended/performed events. `manifest.jsonl` adds audio hashes, renderer metadata and an explicit dry-to-wet clock mapping. `summary.json` records manifest/plan hashes, split counts and the truth policy.

Guide/harmonic `dry_reference.frames` are 10 ms source-clock observations of actual oscillator F0 and active envelope support. They are **not independently measured acoustic or perceptual truth**. Unequal-F0 overlapping voices are unknown and omitted; their center times are retained in renderer metadata. An explicit null frequency means known-silent dry model support, not an omitted/uncertain center.

Sample-rendered fixtures expose nominal commands only, with no asserted acoustic F0 frames. Do not use these as gold onset/F0 targets without independent measurement. Effects metadata does not promote dry labels into independent wet-mixture truth. Preserve unknown regions and do not label reverb-tail end as note-off.

The executed seed produced 12 clips, four in each split and two score families per split. Validation used NSynth acoustic-flute instrument metadata ID 86; acquired synthetic-flute ID 82 was not used. Both Opus and uncompressed effects occurred in every split. This small controlled corpus does not establish a production accuracy improvement.
