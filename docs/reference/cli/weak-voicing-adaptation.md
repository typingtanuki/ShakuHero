---

id: "weak-voicing-adaptation"
title: "Confidence-masked voicing adaptation"
revision: 2
trailingNewlines: 1
---

# Confidence-masked voicing adaptation

Run the offline voicing-gate ablation without supplying a score or acoustic teacher to student inference. It compares retained pYIN, synthetic-only training and confidence-masked weak adaptation. It does not deploy or change the app transcriber.

## Weak labels and separate audit

`transcription_weak_targets.py generate` accepts JSONL `--requests`, `--alignments`, `--pyin`, `--teacher` and a new private `--output`. Requests contain **only** `id`, `audio`, `audio_sha256`; timed references are rejected. Alignment rows contain the complete repeat/edit alignment under `alignment`, with matching identities and audio hashes. Use [raw evidence and teacher exports](acoustic-transcription-ablations.md) and [weak score alignment](weak-score-alignment.md).

Positive labels require the accepted best graph path at zero transposition, an eligible match core outside an 80-ms boundary guard, and pYIN/CREPE/score pitch agreement within 35 cents. A more convenient alternative or transposition cannot rescue a rejected best path. Deviation or pitch-identity uncertainty becomes unknown; retained Hz is never snapped to the score.

Negative labels require both teachers unvoiced, both source-RMS checks below 0.001, teacher confidence below 0.21 and a continuous quiet run of at least 240 ms with 80-ms guarded ends. Missing teachers, uncertain intervals, score omissions and alignment rejection do not imply silence. Weights are engineering masks, not calibrated probabilities.

Only after generation, run `audit --targets TARGETS --reference-manifest REFERENCES --output AUDIT`. This matches supplied source centers within 10 ms and reports positive/negative voicing precision, conditional pitch precision and reference-grid coverage with separate denominators. Missing reference timestamps remain unknown. Sparse known-unvoiced labels cannot validate all negative masks.

The public proxy uses ordered reference note pitches with uniform dummy durations as its score, with original times/durations removed before alignment. This is pitch-order assistance derived from public references, **not an independent written-score benchmark**. Generation and timed-reference audit are separate stages.

## Student and trial

`transcription_voicing_student.py` exposes local 64-ms acoustic windows, 20-ms flux lag and original pYIN availability/confidence. There is no score, CREPE dependency, recording-wide normalization or test-fitted scaling at inference. A deterministic weighted logistic model excludes unknown/zero-weight rows from both normalization and fitting. The gate only removes voiced Hz; it cannot repair missing F0, octave errors or microtonal pitch estimates.

Prepare the paired corpus for the raw exporter:

```bash
python scripts/transcription_adaptation.py prepare-synthetic \
  --corpus /private/corpus/manifest.jsonl --output /private/synthetic-references.jsonl
java -jar composeApp/build/libs/shaku-hero-acoustic-evidence-cli.jar \
  --requests /private/synthetic-references.jsonl --output /private/synthetic-pyin.jsonl
python scripts/transcription_adaptation.py run \
  --config /private/ablation-config.json --output-dir /private/new-trial
```

Configuration contains `public` entries `train`, `validation`, `test`, each with `references` and `predictions` JSONL paths; train also needs `targets`. `synthetic` contains `corpus`, `references`, `predictions` paths. Optional `local` contains `references`, `predictions` and explicitly non-gold `known_score_assistance` metadata. Sources, predictions and targets must match frozen IDs/hashes. Public group, performance and waveform aliases cannot cross splits; [paired synthesis](synthetic-paired-corpus.md) supplies its own computed-family guards.

Dry oscillator labels are used only away from performed-command boundaries and with audible dry support. A dry-silent center following voiced material remains unknown throughout the recorded room-response tail. Sample-donor commands never become acoustic frame gold. Training gives equal total weight to synthetic and weak domains and equal weight to qualified clips within each domain; unknown density does not alter domain balance.

The trial records policy and artifact hashes before fitting, writes private model JSON, and uses only public validation labels for a fixed threshold grid. Fewer than 25 known-unvoiced validation centers trigger the predeclared uncalibrated 0.5 threshold, not test-based tuning. Group/performance freeze must precede weak-label generation; public test and synthetic test never train either model.

## Results and decision semantics

Private outputs retain full source-time predictions and frame/note evaluation for every control, thresholds, input hashes and training counts. Public audio and dry-model synthetic measurements are separate. Optional local reports expose only voiced-support retention with unchanged Hz, not accuracy against an unsupported score. Known-score assistance and score-free student inference are different tasks.

Adoption requires sufficient independent test performances and known-unvoiced support, no unacceptable raw-pitch regression, voicing improvement over both controls and relevant independent wind audio. Guitar and synthetic results alone are proxies. A rejected experiment is a completed finding, not justification to weaken masks or force production integration. See the [research evidence](../../investigations/weakly-supervised-transcription.md) for executed results and remaining limits.

The executed trial rejected production adoption: public event F1 improved while frame voicing/F0 regressed slightly, and neither gate changed the unlabelled local proxy. Silence-mask precision could not be audited on sparse public reference timestamps. Full measurements and frozen artifact hashes are in the linked research evidence; these findings do not establish a wind-instrument gain.
