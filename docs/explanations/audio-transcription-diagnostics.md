---

id: "audio-transcription-diagnostics"
title: "Audio transcription diagnostics"
revision: 3
trailingNewlines: 0
quadrant: explanation
---

# Audio transcription diagnostics

The desktop recording diagnostics compare each source recording with a transcription rendered back by ShakuHero. They provide a reproducible corpus snapshot, not human-reviewed ground truth or proof of general instrument accuracy. The measurements are window-level pitch coverage, pitch match, and whole-piece volume match; audio/score alignment and the source recordings are not independently validated. The 85% goal across all metrics remains unmet.

## Azuma Kikyō Gensokyoku recording comparison

The desktop regression reads the checked-in Azuma recording, transcribes it at 80 BPM for a 1.8-shaku flute, round-trips the notation, renders it with the test tone generator, and compares short pitch/volume windows. Source and rendered leading silence are trimmed to their first voiced windows before comparison; the evaluation does not compare raw waveforms or establish score-event ground truth. The recording has about 2.76 seconds of lead-in. A prior bounded-offset pitch-track check reported 99.8% source-voiced coverage (5,291/5,301 frames) and 89.0% pitch agreement (4,710/5,291 paired frames) after accounting for that lead-in; restricting alignment to one second produced a misleading 30.7% agreement. These pitch-track figures use a different comparison from the ten-recording window metrics below.

The regression gates this recording at at least 90% source pitch-window coverage, 75% pitch agreement, 60% pitch-matched volume agreement, and no pitch gap over 275 ms. Pitch agreement allows up to 100 cents; volume agreement allows up to 6 dB. These are test thresholds for this fixture, not general accuracy claims or human-annotated ground truth. This task adds evaluation only: it does not alter the transcription engine or change user-visible transcription behavior.

## Supported pitch-range edge fix

Pitch classification accepts a detected frequency within 80 cents of the nearest supported database pitch, but YIN also needs to search that region. The transcription session now expands its minimum and maximum YIN search frequencies by the same 80-cent factor before classification. This resolves the mismatch where the classifier could accept a pitch near a database endpoint but the detector would not search far enough to find it.

Synthetic boundary tests verify that tones 18 cents below the lowest and 18 cents above the highest supported 1.8-shaku pitches are transcribed to the corresponding endpoint notes. Tones 100 cents outside either endpoint are rejected. A Fudaiji Chōshi diagnostic gap contained a measured 274.1 Hz tone against a 277 Hz supported pitch, about 18 cents low; this exposed the old search-boundary rejection.

## Ten-recording results

The desktop suite reports pitch coverage, pitch match, and whole-piece volume match as percentages. These values are diagnostics, not externally reviewed scores.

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

The stable-frame requirement was reduced from six frames to five. The full ten-recording diagnostic passed with the current five-frame setting. On four weaker tracks, before-to-after coverage/pitch-match/volume-match values were:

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
