# Reproducibility Guide

Use a private Python environment and pinned public splits from DATASET_MANIFEST.json. Keep each split's metadata.jsonl and ID.jpg files under data/validation or data/test. Preserve original IDs. The test benchmark checks image hashes.

```sh
python -m pip install -r ocr/requirements.txt rapidfuzz
python ocr/setup_model.py
python ocr/benchmark.py data/validation padded balanced word_vote
python ocr/benchmark.py data/test word_vote
python -m pip install -r evaluation/requirements.txt
python evaluation/score.py private/paired.jsonl --permissions private/permissions.json --targets private/targets.json
```

The last command is only for authorized complete rows. It consumes pre-matched annotations. Inspect denominators, duplicates, permissions and missing values independently. Calibration, group uncertainty and weighted agreement need additional analysis before pilot.

The permission registry must be an independently controlled JSON array of approved reference IDs. The target file must contain every proposed threshold, a nonempty scope, approved set to true and a traceable approval_ref. Keep the checked-in proposal unapproved. Validate both files against institutional records outside the tool. Never create an approval to pass the gate.

Only the test partition is gated. Exit 0 means all thresholds passed. Exit 1 means missing evidence, unapproved targets or a missed threshold. Exit 2 means malformed inputs. Missing denominators, all abstentions or absent critical-field observations cannot pass. Invalid numerical predictions remain counted as failures. Review time savings compare paired mean assisted and manual time. Use independently adjudicated scoring units with one scored row per answer and pre-matched evidence and region IDs.
