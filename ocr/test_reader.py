"""Regression checks for source geometry and incomplete recognizer results."""
import unittest
from unittest.mock import Mock, patch
import numpy as np
import recognize


class ReaderTest(unittest.TestCase):
    def reader(self, boxes, readings):
        reader = object.__new__(recognize.Reader)
        reader.vocabulary = frozenset()
        reader.det = Mock(return_value=boxes)
        reader.rec = Mock(height=32)
        reader.rec.read_crops.return_value = readings
        return reader

    @patch.object(recognize, "estimate_skew", return_value=0)
    def test_padding_maps_line_back_to_original_image(self, _):
        reader = self.reader([(25, 25, 225, 125)], [("বাংলা", .75)])
        _, rows = reader.read(np.full((100, 200), 255, dtype=np.uint8), "padded")
        self.assertEqual([0, 0, 1, 1], rows[0]["box"])
        self.assertEqual(75, rows[0]["confidence"])

    def test_crop_mode_reads_a_square_without_detection(self):
        reader = self.reader([], [("বাংলা", .9)])
        _, rows = reader.read(np.full((100, 100), 255, dtype=np.uint8), "crop")
        reader.det.assert_not_called()
        self.assertEqual([0, 0, 1, 1], rows[0]["box"])

    @patch.object(recognize, "estimate_skew", return_value=0)
    def test_missing_lines_are_rejected_instead_of_silently_truncated(self, _):
        reader = self.reader([(0, 0, 100, 50), (0, 50, 100, 100)], [("বাংলা", .9)])
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            reader.read(np.zeros((100, 100), dtype=np.uint8))

    def test_fragments_keep_separate_baselines(self):
        boxes = [(75, 12, 140, 32), (0, 10, 70, 30), (0, 50, 140, 70)]
        self.assertEqual([[0, 50, 140, 70], [0, 10, 140, 30]], recognize.join_fragments(boxes))

    @patch.object(recognize, "estimate_skew", return_value=0)
    def test_disagreement_flags_a_high_confidence_line(self, _):
        reader = self.reader([(0, 0, 100, 50)], [(word, .95) for word in ("abc", "abc", "abd", "abe", "abf")])
        _, rows = reader.read(np.full((100, 100), 255, dtype=np.uint8), "balanced")
        self.assertEqual("abc", rows[0]["text"])
        self.assertLess(rows[0]["confidence"], 80)

    def test_vote_preserves_numeric_anchor_and_flags_disagreement(self):
        with patch.object(recognize, "consensus", return_value=("৪৩ বাংলা", .98)):
            text, score = recognize.word_vote([("৪২ বাংলা", .99)]*4 + [("৪৩ বাংলা", .98)])
        self.assertEqual("৪৩ বাংলা", text)
        self.assertLess(score, 80)

    def test_vocabulary_cannot_introduce_an_unseen_word_or_replace_negation(self):
        readings = [("না", .95)]*3 + [("মা", .95)]*2
        self.assertEqual("না", recognize.word_vote(readings, {"মা", "পানি"})[0])
        readings = [("শত", .9)]*3 + [("সত", .9)]
        self.assertEqual("শত", recognize.word_vote(readings, {"সত", "পানি"})[0])

    def test_vote_requires_aligned_word_boundaries(self):
        with patch.object(recognize, "consensus", return_value=("এক দুই তিন", .95)):
            text, _ = recognize.word_vote([("এক দুই তিন", .95), ("এক চার তিন", .9), ("এক চার তিন", .9)])
        self.assertEqual("এক চার তিন", text)

    @patch.object(recognize, "estimate_skew", return_value=0)
    def test_unanimous_line_skips_wider_crops(self, _):
        reader = self.reader([(0, 0, 100, 50)], [("বাংলা ।", .9)]*5)
        _, rows = reader.read(np.full((100, 100), 255, dtype=np.uint8))
        self.assertEqual("বাংলা।", rows[0]["text"])
        reader.rec.read_crops.assert_called_once()

    @patch.object(recognize, "estimate_skew", return_value=0)
    def test_extended_preserves_first_view_and_bounds_retries(self, _):
        reader = self.reader([(0, 0, 100, 50)], [])
        reader.rec.read_crops.side_effect = [
            [("বাংলা ।", .9)]*4 + [("বালা", .7)], [("বাংলা।", .9)]*20]
        _, rows = reader.read(np.full((100, 100), 255, dtype=np.uint8), "extended")
        self.assertEqual("বাংলা ।", rows[0]["rawText"])
        self.assertEqual("বাংলা।", rows[0]["text"])
        self.assertEqual(2, reader.rec.read_crops.call_count)

    def test_invalid_confidence_is_rejected(self):
        for confidence in (float("nan"), float("inf"), -1, 1.1):
            with self.subTest(confidence=confidence):
                reader = self.reader([], [("বাংলা", confidence)])
                with self.assertRaisesRegex(ValueError, "Invalid line"):
                    reader.read(np.zeros((100, 100), dtype=np.uint8), "crop")

    def test_invalid_image_or_mode_is_rejected(self):
        reader = self.reader([], [])
        for image in (None, np.zeros((2, 100)), np.zeros((100, 100, 3))):
            with self.subTest(shape=getattr(image, "shape", None)), self.assertRaises(ValueError):
                reader.read(image)
        with self.assertRaisesRegex(ValueError, "mode"):
            reader.read(np.zeros((100, 100)), "typo")


if __name__ == "__main__":
    unittest.main()
