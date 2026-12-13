# Backup Recovery Guide

Quiesce writes and workers. Snapshot Mongo data and index definitions with encrypted files and trust metadata at one checkpoint. Encrypt the archive, record its checksum and escrow the key separately. Test in an isolated replica set with no outbound providers. Verify counts, file hashes, approvals, appeals, revocations and signatures using independently trusted keys. Restore writes only after reconciliation. For rollback stop the new app, snapshot new writes, verify the previous reader against the current schema and reconcile every intervening approval before cutover. Never overwrite later grades with a stale snapshot.

## Reproducible synthetic drill

From a clean checkout with Docker Engine, Java 21, Maven, Python 3 and the native OCR dependencies listed in .github/workflows/verify.yml, run

```sh
python qa/rc_drill.py
```

The runner starts an isolated loopback replica set, runs ProductAcceptanceTest and checks its Surefire evidence. The test creates signed synthetic data, serializes MongoDB rows and index definitions plus encrypted storage, encrypts the archive with an ephemeral test key and rejects a truncated copy. Recovery uses a new randomly named database and a fresh directory. It verifies original bytes, both approved revisions, appeal, audit and trust for the rubric and report. The test drops only its own random restore database. The disposable Docker container stops on exit.

The earlier Windows upgrade rehearsal is retained as qa/legacy_windows_drill.py for historical reproducibility where its previous-version fixtures exist. It is outside the clean recovery path. Neither test demonstrates live backup consistency, production key escrow or site recovery times.