---

id: "batch-screening-cli"
title: "Batch solo-audio screening CLI"
revision: 1
trailingNewlines: 0
---

# Batch solo-audio screening CLI

The screening CLI processes one or more local audio paths without modifying the inputs. It supports `.wav`, `.wave`, and `.mp3` files using the desktop WAV/MP3 decoder, downmixes decoded samples to mono, and resamples them to 16 kHz. AudioSet scores remain uncalibrated; see [Solo-audio screening](../solo-audio-screening.md) for model and decision limits.

## Run the command

To build a standalone local distribution:

```bash
./gradlew :screeningCli:installDist
```

Run the generated launcher with one manifest path and one or more input files:

```bash
./screeningCli/build/install/screeningCli/bin/screeningCli \
  --manifest /path/to/screening.json \
  /path/to/recording.wav /path/to/another-recording.mp3
```

The Gradle development task is also available:

```bash
./gradlew :screeningCli:run --args="--manifest /path/to/screening.json /path/to/recording.wav"
```

Use `--help` for the short usage line. `--manifest PATH` is required and must not refer to an input file. `--outcome solo-likely|mixed|uncertain` filters the console's decision rows only; every supplied path, including errors and outcomes filtered from the console, remains represented in the manifest. Errors are printed to stderr. The process exits `0` when all inputs screen successfully, `1` when one or more inputs fail, and `2` for invalid options or an unreadable/unsupported manifest.

The pinned YAMNet ONNX model downloads on first successful analysis, is verified by SHA-256, and is cached locally. Initial setup requires network access; subsequent analysis uses the cache. Audio is not uploaded. Each input's content hash is SHA-256 over the original file bytes.

## Manifest format and reruns

The UTF-8 JSON manifest has `schemaVersion: 1`, an ISO-8601 `updatedAt`, and an `entries` array. Each entry stores the absolute normalized `path`, `contentHash`, and `status` (`screened` or `error`). A screened entry also stores `durationMs`, `modelVersion`, `policyVersion`, `decision`, `reasonCodes`, `meanActiveEventScores`, `activeWindowCount`, `activeSpans`, and every window's start time, active flag, RMS, selected event scores, voiced/multi-pitch evidence fractions, and reason codes. An error entry stores its message and includes a null content hash only when the file could not be read for hashing.

Entries are keyed by the pair `(path, contentHash)`. Rerunning the same file replaces its matching entry; changed contents or the same bytes at a different path create distinct entries. Existing unmatched entries are retained. An unknown manifest schema or malformed entry is rejected instead of overwritten. Manifest writes use a temporary file and rename so a failed write does not leave a partial JSON file.
