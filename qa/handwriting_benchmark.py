"""Noncommercial public held-out handwriting benchmark; no institutional acceptance claim."""
import argparse, concurrent.futures, hashlib, importlib.util, json, os
from pathlib import Path
import subprocess, time, urllib.request

DATASET='ashrafulsohan/bengali-handwritten-text'
ROOT=Path(__file__).resolve().parent.parent

def fetch(url):
    with urllib.request.urlopen(url,timeout=45) as r:
        b=r.read(12_000_001)
    if len(b)>12_000_000: raise ValueError('Download exceeds per-file benchmark bound')
    return b

def main():
    p=argparse.ArgumentParser();p.add_argument('--tesseract-root',type=Path,required=True);p.add_argument('--revision')
    args=p.parse_args()
    metadata=json.loads(fetch('https://huggingface.co/api/datasets/'+DATASET))
    revision=args.revision or metadata['sha']
    base='https://huggingface.co/datasets/'+DATASET+'/resolve/'+revision+'/'
    work=ROOT/'qa/runtime/handwriting';work.mkdir(parents=True,exist_ok=True)
    readme=fetch(base+'README.md'); (work/'README.md').write_bytes(readme)
    if b'cc-by-nc-4.0' not in readme: raise ValueError('Expected research benchmark license missing')
    splits={}
    for split in ('train','validation','test'):
        splits[split]=[json.loads(x) for x in fetch(base+'data/'+split+'/metadata.jsonl').decode().splitlines() if x.strip()]
    writers={s:{str(x['contributor_id']) for x in rows} for s,rows in splits.items()}
    assert not(writers['train']&writers['validation'] or writers['train']&writers['test'] or writers['validation']&writers['test'])
    test=splits['test'];assert 40<=len(test)<=100
    spec=importlib.util.spec_from_file_location('p33_evaluate',ROOT/'scripts/evaluate.py');evaluation=importlib.util.module_from_spec(spec);spec.loader.exec_module(evaluation)
    env=dict(os.environ,TESSDATA_PREFIX=str(args.tesseract_root/'tessdata'),OMP_THREAD_LIMIT='1')
    executable=args.tesseract_root/'tesseract.exe'
    def case(row):
        name=Path(row['file_name']).name
        if name!=row['file_name'] or not name.endswith('.jpg'): raise ValueError('Unexpected dataset filename')
        image=work/name
        if not image.exists():image.write_bytes(fetch(base+'data/test/'+name))
        started=time.perf_counter(); error=None
        try:
            run=subprocess.run([str(executable),str(image),'stdout','-l','Bengali','--oem','1','--psm','6','-c','tessedit_char_blacklist=ৰৱ'],env=env,capture_output=True,timeout=45,check=True)
            prediction=run.stdout.decode('utf-8').strip()
        except (subprocess.SubprocessError,UnicodeError) as ex:
            prediction='';error=type(ex).__name__
        result={'case_id':'HF-'+str(row['id']),'writer':'HF-'+str(row['contributor_id']),'split':'test','reference_transcription':row['text'],'ocr_transcription':prediction,'abstained':not bool(prediction)}
        detail={'case_id':result['case_id'],'image_sha256':hashlib.sha256(image.read_bytes()).hexdigest(),'seconds':round(time.perf_counter()-started,3),'error':error,'empty':not bool(prediction)}
        return result,detail
    started=time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool: outcomes=list(pool.map(case,test))
    rows=[x[0] for x in outcomes]
    (work/'candidate.jsonl').write_text(''.join(json.dumps(x,ensure_ascii=False)+'\n' for x in rows),encoding='utf-8')
    report={'dataset':DATASET,'revision':revision,'source':'https://huggingface.co/datasets/'+DATASET,'license':'CC-BY-NC-4.0; noncommercial research evaluation only','scope':'Entire published held-out test split; no training or tuning on its labels. Not school-answer grading or institutional acceptance.','writer_disjoint_splits':True,'split_counts':{s:len(v) for s,v in splits.items()},'model_sha256':hashlib.sha256((args.tesseract_root/'tessdata/Bengali.traineddata').read_bytes()).hexdigest(),'engine':subprocess.check_output([str(executable),'--version'],env=env).decode().splitlines()[0],'settings':'Bengali --oem 1 --psm 6, same blacklist as NativeOcr; 45s/case; two workers','elapsed_seconds':round(time.perf_counter()-started,3),'metrics':evaluation.evaluate(rows),'cases':[x[1] for x in outcomes],'institutional_thresholds':'Not supplied; no post-hoc passing threshold invented'}
    target=ROOT/'qa/evidence/handwriting-public-benchmark.json';target.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    print(json.dumps({k:v for k,v in report.items() if k!='cases'},indent=2))

if __name__=='__main__':main()
