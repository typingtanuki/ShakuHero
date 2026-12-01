---

id: "audio-transcription-diagnostics"
title: "Audio transcription diagnostics"
revision: 22
trailingNewlines: 0
description: "Historical and current evidence limits for desktop audio-transcription diagnostics."
quadrant: explanation
---

# Audio transcription diagnostics

## Overview

The desktop recording diagnostics compare source recordings with notation rendered back by ShakuHero. They are exploratory measurements, not human-reviewed score ground truth or proof of instrument calibration. Current acceptance relies on human-validated GOT passages and deterministic MIDI-to-tone roundtrips; unscored recording comparisons are diagnostic only.

## Retired Azuma audio comparison

The dedicated Azuma Kikyō Gensokyoku and Azuma-ryū Komoriuta audio-to-rendering tests were removed as redundant with the better-targeted GOT score tests and MIDI roundtrip tests. The recordings have no human-validated notation, and fixed wall-clock window comparisons conflate transcription errors with performance timing and synthesized timbre. Remaining recording diagnostics use the offline pYIN pipeline and report metrics without quality gates.

The final pYIN run before removal measured 93.2% source pitch-window coverage, 71.2% local pitch agreement, 46.5% pitch-matched volume agreement, and a 2,693 ms longest pitch gap. These are historical observations, not current acceptance results or ground truth.

## Supported pitch-range edge fix

Pitch classification accepts a detected frequency within 80 cents of the nearest supported database pitch, but YIN also needs to search that region. The transcription session now expands its minimum and maximum YIN search frequencies by the same 80-cent factor before classification. This resolves the mismatch where the classifier could accept a pitch near a database endpoint but the detector would not search far enough to find it.

Synthetic boundary tests verify that tones 18 cents below the lowest and 18 cents above the highest supported 1.8-shaku pitches are transcribed to the corresponding endpoint notes. Tones 100 cents outside either endpoint are rejected. A Fudaiji Chōshi diagnostic gap contained a measured 274.1 Hz tone against a 277 Hz supported pitch, about 18 cents low; this exposed the old search-boundary rejection.

## Historical ten-recording results

The table below is an earlier YIN-based diagnostic snapshot. Those ten-recording values are not produced by the current pYIN helper and must not be read as current regression results or externally reviewed scores.

| Recording | Pitch coverage | Pitch match | Whole-piece volume match |
|---|---:|---:|---:|
| Azuma Kikyo Gensokyoku | 96.6% | 80.4% | 72.6% |
| Azuma-ryū Komoriuta | 99.4% | 92.7% | 47.6% |
| Chikuho-ryū Fudaiji Chōshi | 97.2% | 83.3% | 86.7% |
| Min-yō Araumi | 99.2% | 82.5% | 28.3% |
| Seien-ryū San-ya | 94.0% | 84.4% | 65.5% |
| Taizan-ha Kyūshū Reibo | 96.0% | 97.5% | 86.2% |
| Tozan-ryū Asa Kaze | 64.4% | 77.5% | 36.5% |
| Tozan-ryū Umibe no Yūbae | 94.7% | 63.3% | 61.4% |
| Tozan-ryū Zuikō | 84.3% | 57.2% | 53.6% |
| Ueda-ryū Ochiba | 94.2% | 92.7% | 69.0% |

The overall 85% target is not reached across the three measures. Asa Kaze, Umibe no Yūbae, and Zuikō remain below 85% on at least one measure; several other recordings also miss the whole-piece volume target.

## Tested parameter changes

In an earlier YIN-based parameter sweep, the stable-frame requirement was reduced from six frames to five and the ten-recording diagnostic passed. The current pYIN file-transcription engine uses six stable frames to confirm pitch transitions; the historical sweep below is not current pYIN regression evidence. On four weaker tracks, before-to-after coverage/pitch-match/volume-match values were:

| Recording | Six frames | Five frames |
|---|---|---|
| Min-yō Araumi | 99.2 / 82.5 / 28.3% | 98.6 / 83.7 / 28.4% |
| Tozan-ryū Asa Kaze | 64.4 / 77.5 / 36.5% | 65.5 / 75.8 / 38.2% |
| Tozan-ryū Umibe no Yūbae | 94.7 / 63.3 / 61.4% | 94.6 / 65.0 / 62.1% |
| Tozan-ryū Zuikō | 84.3 / 57.2 / 53.6% | 86.1 / 57.5 / 53.3% |

The largest observed regression was 1.7 percentage points in Asa Kaze pitch match; other reported track metrics stayed within 1.2 points. This is a modest tradeoff, not a general accuracy improvement. Four-frame stability caused notable coverage and volume regressions and was rejected. A global YIN subharmonic-selection experiment caused pitch regressions across multiple recordings and was also rejected.

A 256-sample hop with six stable frames improved Kikyo but reduced Seien pitch match to 68.9%; using twelve stable frames raised Seien to 70.8%, so neither configuration was retained. Lowering confidence to 0.30 produced negligible or negative aggregate changes. Raising maximum pitch deviation to 100 cents improved some conditional pitch scores but reduced Fudaiji coverage to 86.8% and volume match to 77.2%; the classifier tolerance remains 80 cents.

## Volume-dynamics observation

Quiet-note fade detection now normalizes a falling amplitude against its own starting level. A regression demonstrated that the previous normalization omitted two `v` fade markers. The correction did not materially improve whole-piece RMS scores, so fade-marker recovery and aggregate volume matching remain separate measures.

## Remaining limitations

The diagnostics align rendered output to source windows and, for passage comparisons, use a score-passage alignment; they do not establish independently reviewed event timing or audio-to-score synchronization. The Kojo comparison uses linear span normalization and a 500 ms timing tolerance as a provisional proxy, not validated reference alignment. The corpus does not supply human-reviewed pitch and timing annotations for every event. These results therefore do not validate arbitrary recordings, instruments, microphone conditions, or school-specific performance. Further work needs permission-cleared recordings with independently checked score/audio alignment and event ground truth.

The development plan, current transcription pipeline, and remaining accuracy work are tracked in the [audio transcription pitch-detection task](../tasks/audio-transcription-pitch-detection.md).
