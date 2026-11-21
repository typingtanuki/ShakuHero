---

id: "transcription-inventory"
title: "Private transcription corpus inventory"
revision: 2
trailingNewlines: 0
---

# Private transcription corpus inventory

Run the standard-library developer tool from the repository root:

```bash
python3 scripts/transcription_inventory.py \
  --finder /path/to/shaku_finder \
  --output "$HOME/.local/share/shaku-transcription/inventory.json"
```

`--repo` defaults to the script repository. `--correlations` and `--labels` default to `midi-audio-correlations.csv` and `resource-downloads/audio-labels.csv` beneath `--finder`. `--seed` defaults to `shaku-transcription-v1`. Optional `--provenance` reads a JSON object keyed by absolute asset path, with fields `composition`, `performer`, `instrument`, `session`, `recording_family`, `derived_from`, `school`, `edition`, `melody_track`, `length`, `tuning_hz`, `repeats`, `origin` and `rights`. These are supplied provenance, not inferred facts. `derived_from` must identify another inventoried asset.

The inventory hashes audio, MIDI and text assets from app resources/media and the sibling resource/MIDI downloads. Existing correlation rows are retained with canonical source-MIDI resolution and explicit missing-file exclusions. Source/build MIDI disagreement and conflicting labels fail instead of silently changing a pair. The JSON contains private paths, labels, provenance qualifications, hashes, candidate pairs, connected groups and frozen split assignments. A compact summary prints to stdout.

Content hashes, shared upload identifiers, normalized composition names, correlation edges, and declared performer/instrument/session/recording-family/derivative relationships join assets before splitting. Known groups use deterministic hash buckets (80/10/10 train/validation/test in expectation, not a balanced allocation). A group with unknown score origin or incomplete original-recording provenance is train-only and explicitly not a qualified holdout. This conservatively accommodates unidentified crops/transcodes: it does not claim fingerprints can recognize every edited recording. Candidate pairs are not gold or training targets until acoustic validation. Solo labels are required for a verified monophonic candidate; unlabeled recordings are not assumed solo.

Output must be outside the repository, is created with owner-only permissions, and refuses overwrite so an experiment cannot silently receive a new split. Use a new filename for a changed inventory and retain its `inventory_sha256`. Keep source data, labels, overrides and inventories private; the tool does not redistribute or copy recordings and does not infer licensing or synchronized labels. It does not decode audio or establish melody-track selection, tuning, flute length, repeat structure or note accuracy.

The existing local corpus lacks adequate performer/source provenance for an independent holdout; its initial inventory is therefore train-only. Public, separately licensed evaluation data is required for independent evidence rather than a random local-file split.

`origin` accepts only `unknown`, `automatic_transcription`, `independent_score`, `owner_recording`, or `licensed_public_reference`. Invalid values fail; unknown or automatic origins never qualify a holdout, even if performer fields are populated.
