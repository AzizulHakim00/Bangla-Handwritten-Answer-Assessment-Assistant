"""Exercise the actual private Java -> Python OCR container using synthetic pages."""
import argparse
import io
import json
import math
import os
from pathlib import Path
import time
import urllib.error
import urllib.request
from PIL import Image, ImageDraw, ImageFont


def verify(endpoint, font, output):
    token = os.environ["ASSESSMENT_WORKER_TOKEN"]
    image = Image.new("RGB", (1000, 360), "white")
    draw = ImageDraw.Draw(image)
    draw.text((45, 40), "বাংলা ভাষা আমাদের মাতৃভাষা", fill="black", font=ImageFont.truetype(font, 48))
    draw.text((45, 150), "আমরা বাংলা ভাষায় কথা বলি", fill="black", font=ImageFont.truetype(font, 48))

    def call(operation, payload, mime, authorized=True):
        headers = {"Content-Type": mime, "X-Page": "1"}
        if authorized:
            headers["Authorization"] = "Bearer " + token
        headers.update({"X-Region-" + k: v for k, v in dict(x="0", y="0", width="1", height="1").items()})
        request = urllib.request.Request(endpoint.rstrip("/") + "/" + operation,
                                         data=payload, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(request, timeout=55) as response:
                body = response.read(120001)
                if len(body) > 120000:
                    raise AssertionError("Worker response exceeded its bound")
                return response.status, response.headers, body
        except urllib.error.HTTPError as error:
            return error.code, error.headers, b""

    jpeg = io.BytesIO()
    image.save(jpeg, "JPEG")
    last_status = "not attempted"
    for attempt in range(30):
        try:
            last_status = call("validate", jpeg.getvalue(), "image/jpeg")[0]
            if last_status == 200:
                break
        except (OSError, urllib.error.URLError) as error:
            last_status = type(error).__name__
        if attempt == 29:
            raise RuntimeError(f"Worker did not become ready ({last_status})")
        time.sleep(2)

    assert call("validate", jpeg.getvalue(), "image/jpeg", False)[0] == 403
    assert call("validate", b"not an image", "image/jpeg")[0] == 422
    cases = []
    for format_name, mime in (("JPEG", "image/jpeg"), ("PDF", "application/pdf")):
        encoded = io.BytesIO()
        image.save(encoded, format_name, resolution=120)
        status, headers, body = call("ocr", encoded.getvalue(), mime)
        assert status == 200, (format_name, status)
        assert headers.get("X-OCR-Engine") == "orus-61c1d7dd-balanced-v2"
        rows = body.decode("utf8").splitlines()
        assert rows and len(rows) <= 250
        found_bengali = False
        for row in rows:
            parts = row.split("\t", 5)
            assert len(parts) == 6 and parts[5].strip()
            confidence, x0, y0, x1, y1 = map(float, parts[:5])
            assert all(math.isfinite(x) for x in (confidence, x0, y0, x1, y1))
            assert 0 <= confidence <= 100 and 0 <= x0 < x1 <= 1 and 0 <= y0 < y1 <= 1
            found_bengali |= any("\u0980" <= char <= "\u09ff" for char in parts[5])
        assert found_bengali, "Synthetic Bengali content was not recognized"
        cases.append({"format": format_name, "status": status, "lines": len(rows),
                      "bengali_present": found_bengali, "valid_source_bounds": True})
    report = {"status": "PASS", "engine": "orus-61c1d7dd-balanced-v2", "cases": cases,
              "unauthorized_rejected": True, "invalid_document_rejected": True,
              "scope": "Synthetic private worker protocol and source bounds, not handwriting accuracy or grading acceptance."}
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf8")
    print(json.dumps(report))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", default="http://127.0.0.1:18090")
    parser.add_argument("--font", required=True)
    parser.add_argument("--output", type=Path, default=Path("target/local-ocr/worker.json"))
    args = parser.parse_args()
    verify(args.url, args.font, args.output)
