"""Synthetic arithmetic checks only."""
import unittest
from evaluation.score import acceptance, decode, score as evaluate

def score(rows):
    return evaluate(rows, {"fixture"})


class ScoringTest(unittest.TestCase):
    def setUp(self):
        self.row = dict(writer="one",script="A",page=1,question="Q",predicted_question="Q",
                        split="validation",image_sha256="a"*64,auto_finalized=False,permission="fixture",verified="abc def",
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

    def test_bad_schema(self):
        for field, value in (("maximum",0),("moderated",-1),("moderated",4),("suggestion",True),
                             ("manual_seconds",-1),("ocr_seconds",float("inf")),("iou",1.1),
                             ("override",1),("writer"," "),("page",False),("raw",[]),
                             ("permission","absent"),("image_sha256","a"),("numbers_correct",1),
                             ("lines_total",-1),("evidence",["a","a"]),("regions","bad"),("extra",True)):
            with self.subTest(field=field), self.assertRaises(ValueError):
                score([{**self.row, field:value}])
        for data in ([],[{}],[dict(self.row,suggestion=float("nan"))]):
            with self.assertRaises(ValueError):
                score(data)
        with self.assertRaises(ValueError):
            evaluate([self.row])
        with self.assertRaises(ValueError):
            decode('{"a":1,"a":2}')

    def test_conflicting_keys(self):
        for patch in (dict(script="B"),dict(page=2),dict(question="b",image_sha256="b"*64),
                      dict(writer="ONE",split="test",script="B",image_sha256="c"*64)):
            with self.assertRaises(ValueError):
                score([self.row,dict(self.row,**patch)])
        self.assertEqual(score([self.row,dict(self.row,question="Q2")])["validation"]["n"],2)

    def test_fail_closed(self):
        from pathlib import Path
        targets = decode(Path(__file__).with_name("PROPOSED_ACCEPTANCE_TARGETS.json").read_text())
        row = dict(self.row,split="test",raw=self.row["verified"],suggestion=2,
                   predicted_evidence=["s"],assisted_seconds=0.5)
        for k in ("lines","numbers","negations"):
            row[k+"_correct"]=row[k+"_total"]=1
        metrics = score([row])
        targets.update(min_writers=1,approval_ref="fixture-only")
        self.assertFalse(acceptance(metrics,targets)["passed"])
        targets["approved"]=True
        self.assertTrue(acceptance(metrics,targets)["passed"])
        from evaluation.score import LIMITS
        for target, (key, _, _) in LIMITS.items():
            partial = dict(metrics["test"])
            del partial[key]
            self.assertFalse(acceptance({"test":partial},targets)["passed"])
            self.assertFalse(acceptance(metrics,{k:v for k,v in targets.items() if k!=target})["passed"])
            self.assertFalse(acceptance(metrics,dict(targets,**{target:True}))["passed"])
        for change in (dict(manual_seconds=0),dict(auto_finalized=True),dict(suggestion=None),
                       dict(suggestion=9),dict(raw=""),dict(lines_total=0,lines_correct=0)):
            self.assertFalse(acceptance(score([dict(row,**change)]),targets)["passed"])
