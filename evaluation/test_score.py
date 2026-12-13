"""Synthetic arithmetic checks only."""
import unittest
from evaluation.score import score


class ScoringTest(unittest.TestCase):
    def setUp(self):
        self.row = dict(writer="one",script="A",page=1,question="Q",predicted_question="Q",
                        split="validation",image_sha256="a",permission="fixture",verified="abc def",
                        raw="abc de",evidence=["s"],predicted_evidence=[],regions=["r"],
                        predicted_regions=["r"],moderated=2,suggestion=None,maximum=3,
                        manual_seconds=1,assisted_seconds=1,correction_seconds=0,ocr_seconds=1,
                        iou=1,override=False,corrected=True)
        for key in ("lines","negations","numbers"):
            self.row[key+"_correct"] = self.row[key+"_total"] = 0

    def test_abstention(self):
        s = score([self.row])["validation"]
        self.assertIsNone(s["mae"])
        self.assertIsNone(s["numbers_accuracy"])
        self.assertEqual(s["cer"],1/7)
        self.assertEqual(s["wer"],0.5)
        self.assertEqual(s["evidence"]["f1"],0)

    def test_accuracy(self):
        s = score([dict(self.row,suggestion=4)])["validation"]
        self.assertEqual(s["invalid"],1)
        self.assertEqual(s["rmse"],2)

    def test_overlap(self):
        for other in (self.row,dict(self.row,script="B",split="test"),
                      dict(self.row,script="B",split="test",writer="two")):
            with self.assertRaises(ValueError):
                score([self.row,other])
