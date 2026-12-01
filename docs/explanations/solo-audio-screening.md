---

id: "solo-audio-screening"
title: "Solo-audio screening"
revision: 11
trailingNewlines: 0
description: "Explains generic and trained screening modes, local data flow, privacy, and the narrow held-out evaluation limits."
quadrant: explanation
---

# Solo-audio screening

## Overview

The desktop screening tool has two modes. The generic prototype ranks local recordings from broad AudioSet event scores and acoustic pitch evidence; it remains unvalidated. An optional trained model separates recordings labeled solo shakuhachi from other shakuhachi-containing recordings in the owner's local corpus. It does not identify shakuhachi in arbitrary audio: the CLI requires an explicit `--assume-shakuhachi-present` flag when a trained model is used.

## Data flow

```mermaid
flowchart LR
    Operator["Local operator<br/>Person"]
    subgraph ShakuHero["ShakuHero desktop tools"]
        direction LR
        Trainer["Training script<br/>Python and Gradle"]
        CLI["screen-audio<br/>JVM CLI"]
    end
    Corpus["Private labeled recordings<br/>Local corpus"]
    Inputs["Local input recordings<br/>Private files"]
    Artifact["Classifier JSON artifact<br/>Kept outside Git"]
    ModelHost["Pinned YAMNet ONNX host<br/>External model host"]
    Operator -->|Runs local training| Trainer
    Trainer -->|Reads locally; no upload| Corpus
    Trainer -->|Creates temporary WAVs and invokes| CLI
    Trainer -->|Writes locally| Artifact
    Operator -->|Uses explicit shakuhachi-presence assumption| CLI
    CLI -->|Reads locally| Inputs
    CLI -->|Loads when selected| Artifact
    CLI -->|Downloads pinned model on first use| ModelHost
```

YAMNet is a pinned third-party ONNX export with 521 generic AudioSet classes. It has no Shakuhachi or Koto class, so its wind, flute, voice, plucked-string, percussion, and ensemble scores cannot establish instrument identity or performer count. Audio is processed locally and is not sent to the model host. The model and class map are cached under `~/.cache/shaku-hero/yamnet-f25b741c`; first use needs network access. See the [YAMNet tutorial](https://www.tensorflow.org/hub/tutorials/yamnet), [model card](https://github.com/tensorflow/tfhub.dev/blob/master/assets/docs/google/models/yamnet/1.md), and [pinned ONNX export](https://huggingface.co/audiomagic/yamnet-onnx/tree/f25b741c2f0bdc6d7e6db24b5fddda23347dbafd). The conversion is third-party, not an official TensorFlow distribution; check source and license before redistribution.

## Screening modes

The generic prototype returns `solo_likely`, `mixed`, or `uncertain` using generic wind/flute event evidence, competing event scores, and an independent spectral multiple-pitch heuristic. Its `--candidate-threshold` applies only to this prototype; its scores and thresholds are not calibrated.

The optional `shakuhachi-solo-mixed-logistic-v1` model consumes 28 recording-level features: active-window mean, 90th percentile, fraction above a fixed cutoff, and maximum for each of wind, flute, voice, plucked strings, percussion, ensemble, and multiple-pitch ratio. Event-score cutoffs are 0.05; the multiple-pitch cutoff is 0.25. Training-only standardization is stored in the external JSON artifact. The logistic sigmoid score is a ranking score, not a calibrated probability. Development data selects separate mixed and solo thresholds; values between them produce `uncertain`. The model assumes every input already contains shakuhachi.

Reports retain generic per-window evidence and add `classifierModelVersion` and `classifierScore` when the artifact is used. `policyVersion` identifies the decision policy. Silence and unreadable inputs remain uncertain. See the [screening CLI reference](../reference/cli/standalone-audio-screening.md) for training and invocation commands.

## Local evaluation and limits

The authorized local snapshot contained 203 distinct recording files: 101 solo labels and 102 mixed shakuhachi-containing labels. A fixed-seed file-hash split used 141 training, 30 development, and 32 held-out recordings. Only training data fit the logistic model; development data selected thresholds (mixed `<= 0.258549`, solo `>= 0.663895`); held-out data was evaluated once.

| Held-out metric | Mixed | Solo | Overall |
|---|---:|---:|---:|
| Precision | 92.3% | 88.2% | — |
| Recall | 75.0% | 93.8% | — |
| Predicted / actual | 13 / 16 | 17 / 16 | 30 / 32 covered |
| Selective accuracy | — | — | 90.0% |
| ROC AUC | — | — | 0.949 |

This is a small file-hash split, not a performer-, instrument-, or original-source-separated test. The owner-provided labels are recording-level; independent double-review is not documented. The corpus has no non-shakuhachi, other-wind-only, or poor/noisy class. These metrics do not establish instrument detection, source-independent performance, or generalization beyond these labeled shakuhachi-containing recordings. The current generic prototype separately classified all 203 recordings as mixed and missed all 101 solo-labeled recordings.

See [Local corpus limits](solo-audio-screening/local-corpus-validation.md) for authorization and provenance details. The corpus and learned weights remain outside Git; local training/evaluation is authorized, redistribution is not.
