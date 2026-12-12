"""Regression checks for source geometry and incomplete recognizer results."""
import unittest
from unittest.mock import Mock, patch
import numpy as np
import recognize


class ReaderTest(unittest.TestCase):
    def reader(self, boxes, readings):
        reader = object.__new__(recognize.Reader)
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
        _, rows = reader.read(np.full((100, 100), 255, dtype=np.uint8))
        self.assertEqual("abc", rows[0]["text"])
        self.assertLess(rows[0]["confidence"], 80)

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
