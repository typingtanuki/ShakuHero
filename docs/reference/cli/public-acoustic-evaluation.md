---

id: "public-acoustic-evaluation"
title: "Public acoustic transcription evaluation"
revision: 3
trailingNewlines: 0
---

# Public acoustic transcription evaluation

The offline acoustic benchmark measures pYIN frame pitch and event evidence against externally supplied references. It is a developer research path; it does not change app transcription or bundle evaluation audio. Dataset adapters support only permission-gated URMP and Bach10, and they do not download data. Keep source files, manifests, predictions, and reports outside the repository.

## Prepare permitted references

Build the exporter with `./gradlew :composeApp:acousticEvidenceCliJar`. For either dataset, the adapter requires a local extracted root, explicit permission confirmation, exact version, source/terms URL, applicable license or permission description, and a frozen composer/family split file. It rejects overlapping composer or composition-family splits. Example: `python3 scripts/transcription_datasets.py --dataset urmp --root /private/URMP --permission-confirmed --version "$DATASET_VERSION" --source "$TERMS_URL" --license "$PERMISSION_NOTE" --groups /private/urmp-groups.json --output /private/urmp-reference.jsonl`. Bach10 uses `--dataset bach10` with its matching root and frozen groups.

## Export and evaluate

Export pYIN predictions with `java -jar composeApp/build/libs/shaku-hero-acoustic-evidence-cli.jar --requests /private/urmp-reference.jsonl --output /private/urmp-predictions.jsonl`, then evaluate with `python3 scripts/transcription_evaluate.py --manifest /private/urmp-reference.jsonl --predictions /private/urmp-predictions.jsonl --output /private/urmp-report.json`. The evaluator preserves source-clock timing and reports pitch, voicing, event, and boundary measures with their denominators; omitted reference timestamps remain unknown. These generic wind/orchestral references do not establish shakuhachi-specific accuracy.
