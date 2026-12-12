"""Regression tests for standalone and paired evaluation input integrity."""
import copy
import json
from pathlib import Path
import tempfile
import unittest

from evaluate import evaluate, held_out, check_targets, read_json


def case(**changes):
    return dict(case_id="case-1", writer="writer-1", split="test",
                reference_transcription="বাংলা abc", ocr_transcription="বাংলা abc",
                abstained=False, **changes)


class EvaluationValidationTest(unittest.TestCase):
    def test_exact_boundary(self):
        row = case()
        row.update(reference_transcription="abc", ocr_transcription="ab")
        self.assertFalse(check_targets(evaluate([row]), {"character_error_rate": {"max": 0.3333}})["passed"])

    def test_incomplete_timing(self):
        other = case()
        other["case_id"] = "second"
        m = evaluate([case(review_seconds=1, manual_seconds=10), other])
        self.assertEqual(m["timing_coverage"], 0.5)
        self.assertFalse(check_targets(m, {"mean_assisted_review_seconds": {"max": 1}})["passed"])

    def test_extra_links(self):
        m = evaluate([case(reference_evidence=["A"], linked_evidence=["A", "B", "C"])])
        self.assertEqual(m["evidence_precision"], 1/3)
        self.assertEqual(m["evidence_recall"], 1)
        self.assertEqual(m["evidence_f1"], 0.5)

    def test_bug_001_duplicate_case_ids(self):
        with self.assertRaises(ValueError):
            evaluate([case(), case()])

    def test_bug_002_strict_boolean_abstention(self):
        row = case()
        row["abstained"] = 3
        with self.assertRaises(ValueError):
            evaluate([row])

    def test_bug_003_negative_review_duration(self):
        with self.assertRaises(ValueError):
            evaluate([case(review_seconds=-1, manual_seconds=10)])

    def test_bug_004_missing_case_id(self):
        row = case()
        del row["case_id"]
        with self.assertRaises(ValueError):
            evaluate([row])

    def test_invalid_schemas(self):
        changes = [
            {"case_id": " "}, {"case_id": 1}, {"writer": " x"}, {"split": []},
            {"split": "TEST"}, {"reference_transcription": None},
            {"ocr_transcription": None}, {"abstained": 0}, {"abstained": "false"},
            {"review_corrected": 1}, {"reference_fields": []},
            {"reference_fields": {"x": ""}}, {"ocr_fields": {"x": 7}},
            {"reference_evidence": "x"}, {"linked_evidence": ["x", "x"]},
            {"reference_evidence": [""]}, {"linked_evidence": [1]},
            {"review_seconds": float("nan"), "manual_seconds": 1},
            {"review_seconds": 1, "manual_seconds": float("inf")},
            {"review_seconds": True, "manual_seconds": 1},
            {"review_seconds": 1}, {"manual_seconds": 1},
        ]
        for change in changes:
            row = case()
            row.update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                evaluate([row])
        for rows in ([], {}, [None], ["row"]):
            with self.subTest(rows=rows), self.assertRaises(ValueError):
                evaluate(rows)

    def test_missing_prediction_is_rejected_but_empty_prediction_is_counted(self):
        row = case()
        del row["ocr_transcription"]
        with self.assertRaises(ValueError):
            evaluate([row])
        row["ocr_transcription"] = ""
        self.assertEqual(1, evaluate([row])["character_error_rate"])

    def test_valid_optional_data_and_zero_duration(self):
        row = case(reference_fields={"q": "abc"}, ocr_fields={"q": ""},
                   reference_evidence=["e1"], linked_evidence=["extra"],
                   review_corrected=True, review_seconds=0, manual_seconds=1.5)
        before = copy.deepcopy(row)
        result = evaluate([row])
        self.assertEqual(1, result["missed_critical_content_rate"])
        self.assertEqual(0, result["source_linked_evidence_coverage"])
        self.assertEqual(0, result["mean_assisted_review_seconds"])
        self.assertEqual(before, row)

    def test_all_splits_checked_before_selecting_test(self):
        for rows in ([case(), dict(case(), split="train")],
                     [case(), dict(case(), case_id="case-2", split="train")]):
            with tempfile.TemporaryDirectory() as folder:
                path = Path(folder) / "cases.jsonl"
                path.write_text("\n".join(json.dumps(r) for r in rows), encoding="utf-8")
                with self.assertRaises(ValueError):
                    held_out(path)

    def test_invalid_target_domains(self):
        metrics = evaluate([case()])
        targets = [
            {"abstention_rate": {"max": 3}}, {"abstention_rate": {"min": -1}},
            {"mean_assisted_review_seconds": {"max": -1}},
            {"scripts": {"min": 1.5}}, {"writers": {"min": True}},
            {"character_error_rate": {"max": float("inf")}},
            {"scripts": {"max": -1}}, {"unknown": {"max": 1}},
        ]
        for target in targets:
            with self.subTest(target=target), self.assertRaises(ValueError):
                check_targets(metrics, target)

    def test_character_error_rate_can_exceed_one(self):
        row = case()
        row.update(reference_transcription="a", ocr_transcription="aaaa")
        metrics = evaluate([row])
        self.assertEqual(3, metrics["character_error_rate"])
        self.assertTrue(check_targets(metrics, {"character_error_rate": {"max": 3}})["passed"])

    def test_json_duplicate_properties_and_nonfinite_constants(self):
        for text in ('{"abstained":true,"abstained":false}', '{"max":NaN}', '{"max":Infinity}'):
            with self.subTest(text=text), self.assertRaises(ValueError):
                read_json(text)

    def test_numeric_overflow_is_a_validation_error(self):
        with self.assertRaises(ValueError):
            evaluate([case(review_seconds=10 ** 1000, manual_seconds=1)])
        with self.assertRaises(ValueError):
            check_targets(evaluate([case()]), {"scripts": {"min": 10 ** 1000}})


if __name__ == "__main__":
    unittest.main()
