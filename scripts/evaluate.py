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
    return numerator / denominator if denominator else None


def mean(values):
    return statistics.mean(values) if values else None


def identifier(value):
    return isinstance(value, str) and bool(value.strip()) and value == value.strip()


def finite_number(value):
    try:
        return type(value) in (int, float) and math.isfinite(value)
    except OverflowError:
        return False


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate JSON property: {key}")
        result[key] = value
    return result


def read_json(text):
    def invalid_constant(value):
        raise ValueError(f"Non-finite JSON number: {value}")
    return json.loads(text, object_pairs_hook=unique_object, parse_constant=invalid_constant)


def validate_rows(rows):
    """Validate before aggregation, including records outside the held-out split."""
    if not isinstance(rows, list) or not rows:
        raise ValueError("Evaluation requires a nonempty list of cases")
    cases, splits = set(), {}
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("Each case must be a JSON object")
        writer, split = row.get("writer"), row.get("split")
        if not identifier(writer):
            raise ValueError("Each case needs a pseudonymous writer ID")
        if not isinstance(split, str) or split not in {"train", "validation", "test"} or splits.setdefault(writer, split) != split:
            raise ValueError("Use exactly one train, validation or test split per writer")
    for row in rows:
        case_id = row.get("case_id")
        if not identifier(case_id) or case_id in cases:
            raise ValueError("Each case requires a unique, nonempty case_id")
        cases.add(case_id)
        for field in ("reference_transcription", "ocr_transcription"):
            if not isinstance(row.get(field), str):
                raise ValueError(f"{case_id}: {field} must be a string; use an empty string for missing OCR output")
        for field in ("abstained", "review_corrected"):
            if (field == "abstained" or field in row) and type(row.get(field)) is not bool:
                raise ValueError(f"{case_id}: {field} must be Boolean")
        for field in ("reference_fields", "ocr_fields"):
            values = row.get(field, {})
            if not isinstance(values, dict) or any(
                not identifier(key) or not isinstance(value, str) or
                (field == "reference_fields" and not value.strip())
                for key, value in values.items()
            ):
                raise ValueError(f"{case_id}: {field} must map nonempty field IDs to text labels")
        for field in ("reference_evidence", "linked_evidence"):
            values = row.get(field, [])
            if not isinstance(values, list) or any(not identifier(value) for value in values) or len(set(values)) != len(values):
                raise ValueError(f"{case_id}: {field} must contain unique, nonempty evidence IDs")
        if ("review_seconds" in row) != ("manual_seconds" in row):
            raise ValueError(f"{case_id}: supply both assisted and manual review durations")
        for field in ("review_seconds", "manual_seconds"):
            if field in row and (not finite_number(row[field]) or row[field] < 0):
                raise ValueError(f"{case_id}: {field} must be finite, nonnegative seconds")


def evaluate(rows):
    validate_rows(rows)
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
        counts.update(predicted=len(linked), required=len(required), linked=len(required & linked))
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
        "evidence_precision": divide(counts["linked"], counts["predicted"]),
        "evidence_recall": divide(counts["linked"], counts["required"]),
        "evidence_f1": divide(2 * counts["linked"], counts["predicted"] + counts["required"]),
        "timing_coverage": divide(len(times), len(rows)),
        "correction_coverage": divide(counts["reviewed"], len(rows)),
        "abstention_rate": divide(counts["abstained"], len(rows)),
        "reviewer_correction_rate": divide(counts["corrected"], counts["reviewed"]),
        "mean_assisted_review_seconds": mean(times), "mean_manual_review_seconds": mean(manual_times)
    }


def held_out(path):
    rows = [read_json(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]
    validate_rows(rows)
    test = [row for row in rows if row["split"] == "test"]
    if not test:
        raise ValueError(f"{path.name}: a held-out test split is required")
    return test


def paired_cases(candidate, baseline):
    validate_rows(candidate)
    validate_rows(baseline)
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
        if not finite_number(limit):
            raise ValueError(f"Target for {metric} must be a finite number")
        if limit < 0 or (metric in {"scripts", "writers"} and int(limit) != limit):
            raise ValueError(f"Target for {metric} must be nonnegative and counts must be integers")
        # CER is an edit ratio and may exceed one when OCR inserts characters.
        if metric not in {"scripts", "writers", "character_error_rate",
                          "mean_assisted_review_seconds", "mean_manual_review_seconds"} and limit > 1:
            raise ValueError(f"Target for {metric} must be between zero and one")
        actual = metrics[metric]
        passed = actual is not None and (actual >= limit if direction == "min" else actual <= limit)
        check = {"metric": metric, "actual": actual, direction: limit, "passed": passed}
        coverage = {"mean_assisted_review_seconds": "timing_coverage",
                    "mean_manual_review_seconds": "timing_coverage",
                    "reviewer_correction_rate": "correction_coverage"}.get(metric)
        if coverage and metrics.get(coverage) != 1:
            check.update(passed=False, reason=f"Requires complete {coverage}")
        checks.append(check)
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
            targets = read_json(args.targets.read_text(encoding="utf-8"))
            report["acceptance"] = check_targets(metrics, targets)
    except (OSError, ValueError, KeyError, TypeError, AttributeError) as error:
        parser.error(str(error))
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return int(args.targets is not None and not report["acceptance"]["passed"])


if __name__ == "__main__":
    raise SystemExit(main())
