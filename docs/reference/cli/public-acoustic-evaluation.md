---

id: "public-acoustic-evaluation"
title: "External acoustic reference evaluation"
revision: 4
trailingNewlines: 0
---

# External acoustic reference evaluation

The offline benchmark measures raw pYIN frame pitch and event evidence against reference annotations supplied by the developer. It is separate from app transcription. No dataset download or dataset adapter is provided. Keep audio, manifests, predictions, and reports outside the repository, and verify permission for each external source.

## Export pYIN predictions

Build the exporter with `./gradlew :composeApp:acousticEvidenceCliJar`. Prepare a JSON Lines request manifest with one record per audio file, containing an ID, an absolute audio path, and the SHA-256 of the audio bytes. Export predictions:

```bash
java -jar composeApp/build/libs/shaku-hero-acoustic-evidence-cli.jar \
  --requests /private/requests.jsonl --output /private/predictions.jsonl
```

The exporter verifies source hashes, writes raw pYIN frame pitches and confidence on the source clock, refuses an existing output, and keeps predictions outside the repository.

## Score supplied references

Prepare a separate reference manifest in the format accepted by `scripts/transcription_evaluate.py`, then run:

```bash
python3 scripts/transcription_evaluate.py \
  --manifest /private/references.jsonl \
  --predictions /private/predictions.jsonl \
  --output /private/report.json
```

The evaluator reports pitch, voicing, and event measures with their denominators. References remain developer-supplied; these generic metrics do not establish shakuhachi-specific accuracy.
