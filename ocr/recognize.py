"""Local CPU reading of a cropped answer or a single-column page."""
import sys
import math
from pathlib import Path
import cv2
from setup_model import MODEL

sys.path[:0] = [str(MODEL), str(MODEL / "orus")]
from ocr import Detector, Recognizer
from indra_ocr.rec_preproc import crop_line
from indra_ocr.pipeline import preview, estimate_skew, rotate_page, DESKEW_MIN, unrotate_box

cv2.setNumThreads(1)


class Reader:
    def __init__(self):
        self.rec = Recognizer(str(MODEL / "orus_rec.onnx"), threads=2, lm=str(MODEL / "orus_lm.npz"))
        self.det = Detector(str(MODEL / "det.onnx"), threads=2, pic=None)

    def read(self, gray, mode="padded"):
        if mode not in {"padded", "auto", "contrast", "crop"}:
            raise ValueError("Unsupported reading mode")
        if gray is None or gray.ndim != 2 or gray.size > 20000000 or min(gray.shape) < 8:
            raise ValueError("Unsupported image dimensions")
        original_h, original_w = gray.shape
        pad = 0
        angle = 0
        if mode == "padded" and original_w >= 1.4*original_h:
            pad = original_h // 4
            gray = cv2.copyMakeBorder(gray, pad, pad, pad, pad, cv2.BORDER_REPLICATE)
        if mode == "contrast":
            gray = cv2.createCLAHE(2.0, (8, 8)).apply(gray)
        if mode != "crop":
            angle = estimate_skew(preview(gray))
            if DESKEW_MIN <= abs(angle) <= 12:
                gray = rotate_page(gray, angle)
            else:
                angle = 0
        h, w = gray.shape
        boxes = [(0, 0, w, h)] if mode == "crop" else list(self.det(gray))
        if not boxes and w >= 3*h:
            boxes = [(0, 0, w, h)]
        if len(boxes) > 250:
            raise ValueError("Too many lines")
        boxes.sort(key=lambda b: (b[1]+b[3], b[0]))
        crops = [crop_line(gray, b[:4], height=self.rec.height, window=3) for b in boxes]
        rows = []
        readings = self.rec.read_crops(crops) if crops else []
        if len(readings) != len(boxes):
            raise ValueError("Incomplete line recognition")
        for b, (text, confidence) in zip(boxes, readings):
            if not isinstance(text, str) or not math.isfinite(confidence) or not 0 <= confidence <= 1:
                raise ValueError("Invalid line recognition")
            if text.strip():
                x0, y0, x1, y1 = unrotate_box(b, angle, (w, h))
                bound = lambda n: min(1.0, max(0.0, n))
                box = [bound((x0-pad)/original_w), bound((y0-pad)/original_h),
                       bound((x1-pad)/original_w), bound((y1-pad)/original_h)]
                rows.append(dict(text=" ".join(text.splitlines()).strip(), confidence=round(confidence*100, 1),
                                 box=box))
        return gray, rows


if __name__ == "__main__":
    _, lines = Reader().read(cv2.imread(sys.argv[1], 0))
    # Tab-delimited metadata followed by text. No script data on stdout.
    with open(sys.argv[2] + ".lines", "w", encoding="utf8", newline="\n") as out:
        for line in lines:
            coords = [f"{v:.6f}" for v in line["box"]]
            print(line["confidence"], *coords, line["text"], sep="\t", file=out)
