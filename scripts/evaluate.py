"""Summarize OCR and rubric evidence quality for consented, writer-disjoint JSONL data."""
import argparse
import json
import math
import statistics
import unicodedata
from collections import Counter
from pathlib import Path


def normalized(text):
    return unicodedata.normalize("NFC", text)


def edit_distance(reference, observed):
    previous = list(range(len(observed) + 1))
    for i, expected in enumerate(reference, start=1):
        current = [i]
        for j, actual in enumerate(observed, start=1):
            current.append(min(current[-1] + 1, previous[j] + 1, previous[j - 1] + (expected != actual)))
        previous = current
    return previous[-1]


def divide(numerator, denominator):
    return round(numerator / denominator, 4) if denominator else None


def mean(values):
    return round(statistics.mean(values), 3) if values else None


def evaluate(rows):
    counts = Counter()
    times, manual_times = [], []
    for row in rows:
        reference = normalized(row["reference_transcription"])
        observed = normalized(row["ocr_transcription"])
        counts["edits"] += edit_distance(reference, observed)
        counts["characters"] += len(reference)
        fields = row.get("reference_fields", {})
        extracted = {key: value for key, value in row.get("ocr_fields", {}).items() if value.strip()}
        correct_fields = sum(
            key in extracted and normalized(value) == normalized(extracted[key]) for key, value in fields.items()
        )
        counts.update(fields=len(fields), extracted_fields=len(extracted), correct_fields=correct_fields,
                      missing_fields=len(set(fields) - set(extracted)))
        required = set(row.get("reference_evidence", []))
        linked = set(row.get("linked_evidence", []))
        counts.update(required=len(required), linked=len(required & linked))
        counts["abstained"] += row["abstained"]
        if "review_corrected" in row:
            counts["reviewed"] += 1
            counts["corrected"] += row["review_corrected"]
        if "review_seconds" in row and "manual_seconds" in row:
            times.append(row["review_seconds"])
            manual_times.append(row["manual_seconds"])
    return {
        "scripts": len(rows), "writers": len({row["writer"] for row in rows}),
        "character_error_rate": divide(counts["edits"], counts["characters"]),
        "critical_field_exact_match_and_recall": divide(counts["correct_fields"], counts["fields"]),
        "critical_field_precision": divide(counts["correct_fields"], counts["extracted_fields"]),
        "missed_critical_content_rate": divide(counts["missing_fields"], counts["fields"]),
        "source_linked_evidence_coverage": divide(counts["linked"], counts["required"]),
        "abstention_rate": divide(counts["abstained"], len(rows)),
        "reviewer_correction_rate": divide(counts["corrected"], counts["reviewed"]),
        "mean_assisted_review_seconds": mean(times), "mean_manual_review_seconds": mean(manual_times)
    }


def held_out(path):
    rows = [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]
    splits = {}
    for row in rows:
        writer, split = row["writer"], row["split"]
        if not isinstance(writer, str) or not writer or writer != writer.strip():
            raise ValueError(f"{path.name}: each case needs a pseudonymous writer ID")
        if split not in {"train", "validation", "test"} or splits.setdefault(writer, split) != split:
            raise ValueError(f"{path.name}: use exactly one train, validation or test split per writer")
    test = [row for row in rows if row["split"] == "test"]
    if not test:
        raise ValueError(f"{path.name}: a held-out test split is required")
    return test


def paired_cases(candidate, baseline):
    def references(rows):
        cases = {}
        for row in rows:
            case_id = row.get("case_id")
            if not isinstance(case_id, str) or not case_id or case_id != case_id.strip() or case_id in cases:
                raise ValueError("Paired evaluation requires a unique, nonempty case_id in each held-out file")
            cases[case_id] = (row["writer"], normalized(row["reference_transcription"]),
                              row.get("reference_fields", {}), set(row.get("reference_evidence", [])))
        return cases

    if references(candidate) != references(baseline):
        raise ValueError("Candidate and baseline must contain the same held-out cases, writers, and reference labels")


def check_targets(metrics, targets):
    if not isinstance(targets, dict) or not targets:
        raise ValueError("Supply a nonempty JSON object of approved metric targets")
    checks = []
    for metric, bounds in targets.items():
        if metric not in metrics or not isinstance(bounds, dict) or set(bounds) not in ({"min"}, {"max"}):
            raise ValueError(f"Invalid acceptance target for {metric}")
        direction, limit = next(iter(bounds.items()))
        if type(limit) not in (int, float) or not math.isfinite(limit):
            raise ValueError(f"Target for {metric} must be a finite number")
        actual = metrics[metric]
        passed = actual is not None and (actual >= limit if direction == "min" else actual <= limit)
        checks.append({"metric": metric, "actual": actual, direction: limit, "passed": passed})
    return {"passed": all(check["passed"] for check in checks), "checks": checks}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jsonl", type=Path, help="candidate OCR and rubric results")
    parser.add_argument("--baseline", type=Path, help="baseline results for the same labeled held-out cases")
    parser.add_argument("--targets", type=Path, help="institution-approved acceptance thresholds in JSON")
    args = parser.parse_args()
    try:
        test = held_out(args.jsonl)
        metrics = evaluate(test)
        report = {"candidate": metrics} if args.baseline or args.targets else metrics
        if args.baseline:
            baseline = held_out(args.baseline)
            paired_cases(test, baseline)
            report["baseline"] = evaluate(baseline)
        if args.targets:
            targets = json.loads(args.targets.read_text(encoding="utf-8"))
            report["acceptance"] = check_targets(metrics, targets)
    except (OSError, ValueError, KeyError, TypeError, AttributeError) as error:
        parser.error(str(error))
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return int(args.targets is not None and not report["acceptance"]["passed"])


if __name__ == "__main__":
    raise SystemExit(main())
