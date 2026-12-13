"""Upgrade/rollback rehearsal against a fresh copy of the prior synthetic restore only."""
from pathlib import Path
import json,os,shutil,subprocess,time,urllib.request
from pymongo import MongoClient

ROOT=Path(__file__).resolve().parent.parent
BASE=ROOT.parent/'product33'

def main(port=27133, evidence='upgrade-rollback.json'):
    work=ROOT/'qa/runtime/upgrade';work.mkdir(parents=True,exist_ok=False)
    storage=work/'storage';shutil.copytree(BASE/'qa/runtime/restored-storage',storage)
    reference=ROOT/'qa/runtime/recovery-reference'
    shutil.copytree(BASE/'qa/runtime/recovery-reference',reference)
    mongo=MongoClient(f'mongodb://127.0.0.1:{port}/?replicaSet=p33',serverSelectionTimeoutMS=5000)
    source=mongo['p33_restore_20261211'];target=mongo['p33_upgrade_20261212']
    if target.list_collection_names():raise ValueError('Rehearsal database must be fresh')
    counts={}
    for name in source.list_collection_names():
        records=list(source[name].find());counts[name]=len(records)
        if records:target[name].insert_many(records)
        for index in source[name].list_indexes():
            if index['name']!='_id_': target[name].create_index(list(index['key'].items()),name=index['name'],unique=index.get('unique',False))
    env=dict(os.environ,MONGODB_URI=f'mongodb://127.0.0.1:{port}/p33_upgrade_20261212?replicaSet=p33',ASSESSMENT_PARTITIONED='true',ASSESSMENT_LOCAL_DEMO='true',ASSESSMENT_DEMO_WORKSPACE='true',ASSESSMENT_AI_ENABLED='false',TEACHER_PASSWORD='upgrade-teacher-synthetic',MARKER_PASSWORD='upgrade-marker-synthetic',MODERATOR_PASSWORD='upgrade-moderator-synthetic',P33_PERF_ISOLATED='1',P33_BROWSER_URL='http://127.0.0.1:18105',PLAYWRIGHT_MODULE=str(BASE/'qa/tools/browser/node_modules/playwright'),TESSDATA_PREFIX=str(BASE/'qa/tools/tesseract/tessdata'))
    env['PATH']=str(BASE/'qa/tools/tesseract')+os.pathsep+env['PATH']
    java='C:/Program Files/Android/openjdk/jdk-21.0.8/bin/java.exe'
    node=str(BASE/'qa/tools/node/node-v22.14.0-win-x64/node.exe')
    process=None;report={'scope':'Fresh synthetic restore copy only; no hosted/institutional records or deployment changes','source_collections':counts,'checks':[]}
    def stop():
        nonlocal process
        if process:
            process.terminate()
            try:process.wait(timeout=10)
            except subprocess.TimeoutExpired:process.kill();process.wait(timeout=5)
            process=None
    def start(jar,label):
        nonlocal process
        log=open(work/(label+'.log'),'wb');started=time.perf_counter()
        process=subprocess.Popen([java,'-jar',str(jar),'--server.address=127.0.0.1','--server.port=18105','--assessment.storage='+str(storage)],env=env,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
        while time.perf_counter()-started<50:
            if process.poll() is not None:raise RuntimeError('Rehearsal app failed: '+label)
            try:
                with urllib.request.urlopen('http://127.0.0.1:18105/login',timeout=1) as r:
                    if r.status==200:return round(time.perf_counter()-started,3)
            except OSError:time.sleep(.25)
        raise TimeoutError('Rehearsal app startup exceeded bound')
    def probe(label,mode='verify'):
        run=subprocess.run([node,str(ROOT/'qa/recovery-check.cjs'),mode],cwd=ROOT,env=env,capture_output=True,timeout=45)
        (work/(label+'.txt')).write_bytes(run.stdout+run.stderr)
        if run.returncode:raise RuntimeError('Rehearsal check failed: '+label)
        report['checks'].append({'name':label,'status':'PASS','detail':run.stdout.decode().strip()})
    try:
        report['baseline_startup_seconds']=start(BASE/'target/answer-assessment-0.1.0.jar','baseline-boot3');probe('baseline-existing-artifacts');stop()
        report['upgrade_startup_seconds']=start(ROOT/'target/answer-assessment-0.1.0.jar','candidate-boot4');probe('upgrade-existing-artifacts')
        dart=BASE/'qa/tools/flutter/bin/cache/dart-sdk/bin/dart.exe'
        run=subprocess.run([str(dart),'run','tool/verify_backend.dart','http://127.0.0.1:18105'],cwd=ROOT.parent/'product33-mobile-readiness/mobile',env=env,capture_output=True,timeout=100)
        (work/'candidate-mobile-lifecycle.txt').write_bytes(run.stdout+run.stderr)
        if run.returncode:raise RuntimeError('Candidate mobile lifecycle failed')
        report['checks'].append({'name':'candidate-new-review-approval-appeal-export','status':'PASS'})
        probe('candidate-postwrite-capture','capture');stop()
        report['rollback_startup_seconds']=start(BASE/'target/answer-assessment-0.1.0.jar','rollback-boot3');probe('rollback-candidate-data-and-signatures')
        report['status']='PASS'
        if port == 27293:
            stop()
            target.audit_events.insert_many([
                dict(tenant=t, position=i, record=dict(id=f'fixture-{i}', action='TEST'))
                for t in ('school','_assessment_demo') for i in range(10000,15000)])
            start(ROOT/'target/answer-assessment-0.1.0.jar','load')
            result=subprocess.run([node,str(ROOT/'qa/rc-load.cjs')],cwd=ROOT,env=env,capture_output=True,timeout=240)
            (work/'load-errors.txt').write_bytes(result.stderr)
            if result.returncode:
                raise RuntimeError('Synthetic load failed')
            (ROOT/'qa/evidence/rc-load.json').write_bytes(result.stdout)
    except Exception as ex:
        report.update(status='FAIL',error=str(ex));raise
    finally:
        stop();mongo.close()
        (ROOT/'qa/evidence'/evidence).write_text(json.dumps(report,indent=2)+'\n')
        print(json.dumps(report,indent=2))

if __name__=='__main__':main()
