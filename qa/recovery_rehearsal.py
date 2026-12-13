"""Isolated synthetic backup drill; never accepts an external database URI."""
import hashlib
import io
import json
from pathlib import Path
import secrets
import time
import zipfile

from bson import BSON, decode_all
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from pymongo import MongoClient


def main():
    root = Path(__file__).resolve().parent
    source = root / "runtime/browser-storage"
    destination = root / "runtime/restored-storage"
    if destination.exists():
        raise ValueError("Restore requires a new destination")
    client = MongoClient("mongodb://localhost:27133/?replicaSet=p33", serverSelectionTimeoutMS=10000)
    original = client["p33_browser_20261211"]
    restored = client["p33_restore_20261211"]
    if restored.list_collection_names():
        raise ValueError("Restore requires an empty disposable database")
    files = {p.relative_to(source).as_posix(): p.read_bytes() for p in source.rglob("*") if p.is_file()}
    archive = io.BytesIO()
    collections = {}
    with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as out:
        for collection in original.list_collection_names():
            records = list(original[collection].find())
            collections[collection] = len(records)
            out.writestr("database/" + collection + ".bson", b"".join(BSON.encode(record) for record in records))
            indexes = [dict(name=i["name"], key=list(i["key"].items()), unique=i.get("unique", False))
                       for i in original[collection].list_indexes() if i["name"] != "_id_"]
            out.writestr("indexes/" + collection + ".json", json.dumps(indexes))
        for name, content in files.items():
            out.writestr("storage/" + name, content)
    key, nonce = AESGCM.generate_key(bit_length=256), secrets.token_bytes(12)
    encrypted = nonce + AESGCM(key).encrypt(nonce, archive.getvalue(), b"p33-isolated-recovery-v1")
    (root / "runtime/rehearsal-backup.aesgcm").write_bytes(encrypted)
    (root / "runtime/rehearsal-backup.key").write_bytes(key)
    started = time.perf_counter()
    plaintext = AESGCM(key).decrypt(encrypted[:12], encrypted[12:], b"p33-isolated-recovery-v1")
    with zipfile.ZipFile(io.BytesIO(plaintext)) as backup:
        for collection in collections:
            records = decode_all(backup.read("database/" + collection + ".bson"))
            if records:
                restored[collection].insert_many(records)
            for index in json.loads(backup.read("indexes/" + collection + ".json")):
                restored[collection].create_index([tuple(pair) for pair in index["key"]], name=index["name"], unique=index["unique"])
            assert restored[collection].count_documents({}) == collections[collection]
        for name, content in files.items():
            target = destination / name
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(backup.read("storage/" + name))
            assert hashlib.sha256(target.read_bytes()).digest() == hashlib.sha256(content).digest()
    print(json.dumps({"status": "PASS", "database": "p33_restore_20261211", "collections": collections,
                      "files_verified": len(files), "encrypted_bytes": len(encrypted),
                      "restore_seconds": round(time.perf_counter() - started, 3),
                      "scope": "paused synthetic writes; AES-GCM archive, BSON records, indexes, original ciphertext, encryption and signing keys"}, indent=2))


if __name__ == "__main__":
    main()
