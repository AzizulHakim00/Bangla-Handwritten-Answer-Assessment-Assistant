"""Windows synthetic QA fixture only. Requires the sibling rehearsal archive and tools."""
from pathlib import Path
import io, json, sys, subprocess, time, zipfile, tempfile, socket
from contextlib import closing

root = Path(__file__).resolve().parents[1]
base = root.parent / 'product33/qa'
sys.path.insert(0, str(base / 'tools/python'))
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from bson import decode_all
from pymongo import MongoClient
import upgrade_rollback


def restore(client):
    start = time.perf_counter()
    b = base/'runtime/rehearsal-backup'
    data = b.with_suffix('.aesgcm').read_bytes()
    key = b.with_suffix('.key').read_bytes()
    archive = zipfile.ZipFile(io.BytesIO(AESGCM(key).decrypt(data[:12], data[12:], b'p33-isolated-recovery-v1')))
    db = client['p33_restore_20261211']
    assert not db.list_collection_names()
    docs = files = indexes = 0
    for path in archive.namelist():
        if path.startswith('database/'):
            name = Path(path).stem
            records = decode_all(archive.read(path))
            db.create_collection(name)
            if records:
                db[name].insert_many(records)
            assert db[name].count_documents({}) == len(records)
            docs += len(records)
            for idx in json.loads(archive.read('indexes/'+name+'.json')):
                if idx['name'] != '_id_':
                    db[name].create_index([tuple(v) for v in idx['key']], name=idx['name'], unique=idx.get('unique',False))
                    indexes += 1
        if path.startswith('storage/') and not path.endswith('/'):
            assert archive.read(path) == (base/'runtime/restored-storage'/path[8:]).read_bytes()
            files += 1
    assert files and docs
    print(docs, files, indexes, flush=True)
    (root/'qa/evidence/rc-restore.json').write_text(json.dumps(dict(documents=docs, matched_files=files,
        secondary_indexes=indexes, restore_and_compare_seconds=round(time.perf_counter()-start,3)), indent=2)+'\n')


if __name__ == '__main__':
    runtime = root/'qa/runtime'
    for port in (27293,18105):
        with closing(socket.socket()) as s:
            s.bind(('127.0.0.1',port))
    folder = Path(tempfile.mkdtemp(dir=runtime))
    proc = subprocess.Popen([next((base/'tools/mongodb').glob('*/bin/mongod.exe')), '--dbpath',folder,
        '--port','27293','--replSet','p33','--bind_ip','127.0.0.1','--logpath',folder/'mongo.log'],
        creationflags=subprocess.CREATE_NO_WINDOW)
    try:
        client = MongoClient('mongodb://127.0.0.1:27293/?directConnection=true',serverSelectionTimeoutMS=15000)
        client.admin.command('ping')
        assert proc.poll() is None
        client.admin.command('replSetInitiate',{'_id':'p33','members':[{'_id':0,'host':'127.0.0.1:27293'}]})
        for i in range(100):
            if client.admin.command('hello')['isWritablePrimary']:
                break
            time.sleep(.2)
        restore(client)
        upgrade_rollback.main(27293, 'rc-rollback.json')
    finally:
        if proc.poll() is None:
            proc.terminate()
            proc.wait(timeout=20)
