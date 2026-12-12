"""Fetch pinned noncommercial Orus assets. Only the ONNX path is used."""
import hashlib
import json
import unicodedata
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parent
MODEL = ROOT / "model"
REV = "61c1d7dd5a320a62adfc5d22ac9ee45a351b1f05"


def vocabulary_key(token):
    return unicodedata.normalize("NFC", token.strip("।.,!?‘’“”"))


def install_vocabulary():
    # CC BY-NC 4.0, ashrafulsohan/bengali-handwritten-text, training split only.
    target = MODEL / "training-words.json"
    url = ("https://huggingface.co/datasets/ashrafulsohan/bengali-handwritten-text/"
           "resolve/f3dc369ea79c80619d6c8e1a8ad1e00160320e72/data/train/metadata.jsonl")
    with urllib.request.urlopen(url, timeout=45) as response:
        raw = response.read(4000000)
    if hashlib.sha256(raw).hexdigest() != "23ef3b9807c31a47498c40dde2573c97e9d919951be9ce890935894e20ce15be":
        raise ValueError("Training vocabulary source mismatch")
    words = {vocabulary_key(t) for row in raw.decode("utf8").splitlines()
             for t in json.loads(row)["text"].split()}
    target.write_text(json.dumps(sorted(t for t in words if len(t) > 1)), encoding="utf8")
    (MODEL / "training-words-LICENSE.txt").write_text(
        "Word list extracted and normalized from the train split by ashrafulsohan.\n"
        + url + "\nCC BY-NC 4.0 https://creativecommons.org/licenses/by-nc/4.0/\n", encoding="utf8")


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
    install_vocabulary()
    print("Orus ready for noncommercial use. See model/LICENSE.")


if __name__ == "__main__":
    install()
