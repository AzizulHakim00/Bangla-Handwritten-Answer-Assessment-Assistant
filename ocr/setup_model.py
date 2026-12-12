"""Fetch pinned noncommercial Orus assets. Only the ONNX path is used."""
import hashlib
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parent
MODEL = ROOT / "model"
REV = "61c1d7dd5a320a62adfc5d22ac9ee45a351b1f05"


def install():
    for line in (ROOT / "model.sha256").read_text().splitlines():
        digest, name = line.split()
        target = MODEL / name
        target.parent.mkdir(exist_ok=True, parents=True)
        if not target.exists():
            url = f"https://huggingface.co/mhabrar/Orus-OCR-V0/resolve/{REV}/{name}"
            with urllib.request.urlopen(url, timeout=90) as response:
                data = response.read(8_000_000)
            if hashlib.sha256(data).hexdigest() != digest:
                raise ValueError(f"Download mismatch for {name}")
            target.write_bytes(data)
        if hashlib.sha256(target.read_bytes()).hexdigest() != digest:
            raise ValueError(f"Corrupt model file {name}")
    # Extract only the pinned vocabulary and CTC decoder. No training runtime.
    src = (MODEL / "orus/ocr_model.py").read_text(encoding="utf8")
    vocab = src[src.index("_EXTRA ="):src.index("class Block(")]
    (MODEL / "ocr_model.py").write_text("import unicodedata\n" + vocab, encoding="utf8")
    print("Orus ready for noncommercial use. See model/LICENSE.")


if __name__ == "__main__":
    install()
