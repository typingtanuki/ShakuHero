# Solo-audio screening classifier

## Goal

Train a narrow experimental classifier for solo shakuhachi versus mixed shakuhachi-containing recordings. Evaluation is recording-level and applies only to this local corpus; it does not establish non-shakuhachi detection or performer/source-independent performance.

## Why this is needed

YAMNet has no shakuhachi or koto class, and broad event scores cannot establish instrument identity. The approved local corpus contains recording-level solo and mixed shakuhachi labels, but no non-shakuhachi, other-wind-only, or poor/noisy examples, and no original-source or performer mapping. The existing prototype does not separate the available solo and mixed labels.

## Work

- Use the owner-authorized local corpus; map `shakuhachi solo` to solo and every other shakuhachi-containing label to mixed. Do not commit audio or labels.
- Split train, development, and held-out sets by source-file SHA-256 with a fixed seed. Tune model parameters and thresholds on train/development only; report recording-level held-out results without claims about performers, original sources, or non-shakuhachi audio.
- Use active-window mean, 90th percentile, fraction above a fixed cutoff, and maximum for YAMNet wind, flute, voice, plucked-strings, percussion, ensemble, and the independent multiple-pitch ratio. Cutoffs are 0.05 for event scores and 0.25 for multiple-pitch ratio.
- Provide `scripts/train_solo_screening.py` to decode local Opus/M4A with ffmpeg, run the pinned YAMNet screening CLI, train standardized L2 logistic regression, and write a JSON artifact outside the repository. Standardization uses training recordings only; the seed is fixed.
- Choose separate mixed and solo thresholds using development predictions only, requiring at least 90% precision and three predictions per class. The CLI returns mixed at or below the mixed threshold, solo-likely at or above the solo threshold, and uncertain between them.
- Guard any corpus-dependent test by checking the manifest and every referenced local file; skip explicitly when data is unavailable.
- Load the external artifact optionally with `--classifier-model`; require `--assume-shakuhachi-present` because the classifier does not identify the instrument. Keep the generic prototype as an explicitly unvalidated mode.

## Acceptance

The desktop CLI can load a reproducible local model artifact and returns solo-likely, mixed, or uncertain decisions from the documented feature contract. It requires explicit acknowledgment that the input already contains shakuhachi. Training and threshold selection do not consume held-out recordings; report only recording-level performance on shakuhachi-containing files. Corpus-dependent tests must skip explicitly when the local manifest or any referenced recording is absent. Never commit the corpus, labels, or learned weights without redistribution permission.

## Evidence

- [TensorFlow Hub YAMNet tutorial](https://www.tensorflow.org/hub/tutorials/yamnet) describes YAMNet's 521 AudioSet event classes.
- [AudioSet/YAMNet class map](https://github.com/tensorflow/models/blob/master/research/audioset/yamnet/yamnet_class_map.csv) includes broad flute/woodwind labels but no shakuhachi or koto class.

## Measured local result

The trainer produced model `shakuhachi-solo-mixed-logistic-v1` from 203 unique recordings using 141 train, 30 development, and 32 held-out recordings. The development-only thresholds are mixed at scores `<= 0.258549` and solo-likely at scores `>= 0.663895`; the intervening range abstains. The sigmoid score is not a calibrated probability.

| Held-out metric | Mixed | Solo | Overall |
|---|---:|---:|---:|
| Precision | 92.3% | 88.2% | — |
| Recall | 75.0% | 93.8% | — |
| Predicted / actual | 13 / 16 | 17 / 16 | 30 / 32 covered |
| Selective accuracy | — | — | 90.0% |
| ROC AUC | — | — | 0.949 |

This is one small file-hash split with no performer or original-source grouping. Labels are owner-provided, independent double-review is not documented, and the corpus contains no non-shakuhachi class; these results do not establish instrument detection or source-independent performance.
