# Reproducibility Guide

Use a private Python environment and pinned public splits from DATASET_MANIFEST.json. Keep each split's metadata.jsonl and ID.jpg files under data/validation or data/test. Preserve original IDs. The test benchmark checks image hashes.

```sh
python -m pip install -r ocr/requirements.txt rapidfuzz
python ocr/setup_model.py
python ocr/benchmark.py data/validation padded balanced word_vote
python ocr/benchmark.py data/test word_vote
python evaluation/score.py private/paired.jsonl
```

The last command is only for authorized complete rows. It consumes pre-matched annotations. Inspect denominators, duplicates, permissions and missing values independently. Calibration, group uncertainty and weighted agreement need additional analysis before pilot.
