"""Evaluate public Bengali lines without exporting their transcriptions."""
import argparse
import hashlib
import json
from time import perf_counter
from recognize import Reader, cv2, Path, sys
from setup_model import REV
from rapidfuzz.distance import Levenshtein

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
from evaluate import normalized


def benchmark(folder, mode, engine):
    baseline = json.loads((ROOT / "qa/evidence/handwriting-public-benchmark.json").read_text())
    expected = {x['case_id']: x['image_sha256'] for x in baseline['cases']}
    cases = [json.loads(s) for s in (folder / "metadata.jsonl").read_text(encoding="utf8").splitlines()]
    edits = chars = word_edits = words = empty = flagged = 0
    seen = set()
    start = perf_counter()
    for case in cases:
        name = case["file_name"]
        cid = "HF-" + str(case["id"])
        if name != str(case["id"]) + ".jpg" or cid in seen:
            raise ValueError("Unexpected file or duplicate ID")
        seen.add(cid)
        path = folder / name
        if folder.name == "test" and hashlib.sha256(path.read_bytes()).hexdigest() != expected[cid]:
            raise ValueError("Test image mismatch")
        _, rows = engine.read(cv2.imread(str(path), 0), mode)
        prediction = normalized("\n".join(r["text"] for r in rows))
        reference = normalized(case["text"])
        edits += Levenshtein.distance(reference, prediction)
        chars += len(reference)
        word_edits += Levenshtein.distance(reference.split(), prediction.split())
        words += len(reference.split())
        empty += not prediction
        flagged += not rows or any(r['confidence'] < 80 for r in rows)
    if not seen or (folder.name == "test" and seen != set(expected)):
        raise ValueError("Incomplete benchmark")
    return dict(dataset=baseline["dataset"], revision=baseline["revision"], split=folder.name,
                orus=REV, mode=mode, cases=len(cases), writers=len({c["contributor_id"] for c in cases}),
                edits=edits, characters=chars, cer=edits/chars, wer=word_edits/words,
                empty=empty, flagged=flagged, seconds=round(perf_counter()-start, 2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("folder", type=Path)
    parser.add_argument("modes", nargs="+", choices=["extended", "word_vote", "balanced", "padded", "auto", "contrast", "crop"])
    args = parser.parse_args()
    reader = Reader()
    for mode in args.modes:
        print(json.dumps(benchmark(args.folder, mode, reader)), flush=True)
