"""Local CPU reading of a cropped answer or a single-column page."""
import sys
import math
import re
from rapidfuzz.distance import Levenshtein
from pathlib import Path
import cv2
from setup_model import MODEL

sys.path[:0] = [str(MODEL), str(MODEL / "orus")]
from ocr import Detector, Recognizer
from indra_ocr.rec_preproc import crop_line
from indra_ocr.pipeline import preview, estimate_skew, rotate_page, DESKEW_MIN, unrotate_box

cv2.setNumThreads(1)


def join_fragments(boxes):
    """Group fragments of the same handwritten baseline before recognition."""
    groups = []
    for x, y, right, bottom, *_ in sorted(boxes, key=lambda b: b[0]-b[2]):
        center = (y + bottom) / 2
        candidates = []
        for group in groups:
            left, top, end, base = group
            height = min(bottom-y, base-top)
            delta = abs(center - (top+base)/2)
            if delta <= 0.42 * height and max(left-right, x-end) <= 2 * height:
                candidates.append((delta, group))
        if not candidates:
            groups.append([x, y, right, bottom])
            continue
        group = min(candidates, key=lambda item: item[0])[1]
        group[0], group[2] = min(group[0], x), max(group[2], right)
    return groups


def consensus(readings):
    """Return an observed line, favoring agreement across nearby crop sizes."""
    def score(item):
        penalty = sum(Levenshtein.normalized_distance(item[0], other[0]) for other in readings)
        return item[1] - 2 * penalty / len(readings)
    return max(readings, key=score)


class Reader:
    def __init__(self):
        self.rec = Recognizer(str(MODEL / "orus_rec.onnx"), threads=2, lm=str(MODEL / "orus_lm.npz"))
        self.det = Detector(str(MODEL / "det.onnx"), threads=2, pic=None)

    def read(self, gray, mode="balanced"):
        if mode not in {"balanced", "padded", "auto", "contrast", "crop"}:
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
        if mode == "balanced":
            # Preserve detail on full pages with small handwriting.
            self.det.long_side = 512 if original_w >= 1.3 * original_h else 1024
        else:
            self.det.long_side = 1024
        boxes = [(0, 0, w, h)] if mode == "crop" else list(self.det(gray))
        if not boxes and w >= 3*h:
            boxes = [(0, 0, w, h)]
        if len(boxes) > 250:
            raise ValueError("Too many lines")
        if mode == "balanced":
            boxes = join_fragments(boxes)
        boxes.sort(key=lambda b: (b[1]+b[3], b[0]))
        margins = (.1, .05, .15, .2, 0.) if mode == "balanced" else (.2,)
        rows = []
        for start in range(0, len(boxes), 8):
            batch = boxes[start:start+8]
            crops = [crop_line(gray, b[:4], height=self.rec.height, window=3, pad_y=margin)
                     for b in batch for margin in margins]
            readings = self.rec.read_crops(crops)
            if len(readings) != len(crops):
                raise ValueError("Incomplete line recognition")
            for text, confidence in readings:
                if not isinstance(text, str) or not math.isfinite(confidence) or not 0 <= confidence <= 1:
                    raise ValueError("Invalid line recognition")
            for i, b in enumerate(batch):
                variants = readings[i*len(margins):(i+1)*len(margins)]
                text, confidence = consensus(variants)
                if sum(other == text for other, _ in variants) * 2 < len(variants):
                    confidence = min(confidence, .79)
                if mode == "balanced":
                    text = re.sub(r" +([।,!?])", r"\1", text)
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
