---

id: "screen-audio-test-environment"
title: "Run the audio screening CLI in a test environment"
revision: 1
trailingNewlines: 0
---

# Run the audio screening CLI in a test environment

Use the standalone screening JAR to process a local corpus without launching the ShakuHero app or using its transcription pipeline. The report is a candidate-review aid, not a validated shakuhachi decision.

## Prepare the test host

Use JDK 25. The first run needs network access to download the pinned YAMNet ONNX model and AudioSet class map; inference and audio processing are local, and recordings are never uploaded. You can provide a local model with `--model`; if the class map is not cached, the first run still needs network access.

Build the self-contained JAR from the repository root:

```bash
./gradlew :composeApp:screenAudioCliJar
```

## Run a corpus

Write the report outside the input corpus so it is easy to archive and compare. Each run replaces the named report atomically; input recordings are unchanged.

```bash
java -jar composeApp/build/libs/shaku-hero-screen-audio-cli.jar \
  --output /test-results/shakuhachi-screening.jsonl \
  --filter solo_likely \
  /test-data/shakuhachi
```

`--filter` limits only the terminal path list; the JSONL report still contains every supported input. Lower `--candidate-threshold` values increase candidate recall and false positives. Use `--help` for all options.

## Review possible misses

Review `mixed` and `uncertain` records as well as `solo_likely` candidates. A five-file repository WAV smoke run classified all five as `mixed`; this is not validation data, but demonstrates why a candidate result must not be treated as ground truth. The generic YAMNet labels do not identify shakuhachi, and the prototype has no held-out precision/recall claim. Record human-reviewed labels before calibrating or reporting performance.
