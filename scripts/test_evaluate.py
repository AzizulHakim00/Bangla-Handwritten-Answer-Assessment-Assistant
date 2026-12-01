import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from evaluate import held_out


class PilotEvaluationTest(unittest.TestCase):
    def test_paired_cli_checks_targets_and_rejects_mismatched_cases(self):
        row = {
            "case_id": "case-1", "writer": "writer-1", "split": "test", "reference_transcription": "abc",
            "ocr_transcription": "abc", "abstained": False, "reference_fields": {"field": "abc"},
            "ocr_fields": {"field": "abc"},
        }
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            candidate = root / "candidate.jsonl"
            baseline = root / "baseline.jsonl"
            targets = root / "targets.json"
            candidate.write_text(json.dumps(row), encoding="utf-8")
            baseline.write_text(json.dumps(dict(row, ocr_transcription="axc", ocr_fields={"field": ""})), encoding="utf-8")
            targets.write_text(json.dumps({"character_error_rate": {"max": 0.25}, "writers": {"min": 1}}), encoding="utf-8")
            cli = [sys.executable, str(Path(__file__).with_name("evaluate.py"))]
            paired = cli + [str(candidate), "--baseline", str(baseline), "--targets", str(targets)]
            run = subprocess.run(paired, text=True, capture_output=True, check=True)
            report = json.loads(run.stdout)
            self.assertEqual(0, report["candidate"]["character_error_rate"])
            self.assertEqual(1, report["baseline"]["missed_critical_content_rate"])
            self.assertTrue(report["acceptance"]["passed"])
            failed_gate = subprocess.run(cli + [str(baseline), "--targets", str(targets)], text=True, capture_output=True)
            self.assertEqual(1, failed_gate.returncode)
            self.assertFalse(json.loads(failed_gate.stdout)["acceptance"]["passed"])
            baseline.write_text(json.dumps(dict(row, case_id="case-2")), encoding="utf-8")
            self.assertEqual(2, subprocess.run(paired, capture_output=True).returncode)

    def test_writer_cannot_appear_in_both_training_and_test(self):
        with tempfile.TemporaryDirectory() as folder:
            data = Path(folder) / "data.jsonl"
            data.write_text('{"writer":"writer-1","split":"train"}\n{"writer":"writer-1","split":"test"}\n', encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "exactly one train, validation or test split per writer"):
                held_out(data)


if __name__ == "__main__":
    unittest.main()
