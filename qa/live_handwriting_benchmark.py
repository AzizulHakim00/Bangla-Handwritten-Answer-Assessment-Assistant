"""One-pass bounded vision comparison. Key in memory; labels never sent to provider."""
import argparse,base64,getpass,hashlib,json,os,re,runpy,time
from datetime import datetime,timezone
from pathlib import Path
from live_provider_smoke import ROOT,MODEL,INSTRUCTIONS,call,valid_blocks

def duration(value):
    try:return float(value)
    except (TypeError,ValueError):
        return sum(float(n)*{'ms':.001,'s':1,'m':60,'h':3600}[u] for n,u in re.findall(r'([\d.]+)(ms|s|m|h)',value or ''))

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--resume',action='store_true',help='Continue only cases not executed in the saved bounded run')
    parser.add_argument('--retry-quota-cases',action='store_true',help='On resume, retry only transport quota failures; never retry based on accuracy')
    args=parser.parse_args()
    key=os.environ.get('GROQ_API_KEY') or getpass.getpass('Provider key (hidden): ')
    if not key.startswith('gsk_'):raise SystemExit('No credential supplied')
    originals=[json.loads(x) for x in (ROOT/'qa/runtime/handwriting/candidate.jsonl').read_text(encoding='utf-8').splitlines()]
    baseline=json.loads((ROOT/'qa/evidence/handwriting-public-benchmark.json').read_text())
    hashes={x['case_id']:x['image_sha256'] for x in baseline['cases']}
    assert len(originals)==53 and len({x['writer']for x in originals})==46
    evaluator=runpy.run_path(str(ROOT/'scripts/evaluate.py'))
    predictions=[];details=[];usage={'prompt_tokens':0,'completion_tokens':0};requests=0;next_wait=0;start=time.monotonic();stop_reason=None
    previous={};previous_details={};previous_elapsed=0
    if args.resume:
        saved=json.loads((ROOT/'qa/evidence/live-handwriting-benchmark.json').read_text())
        assert saved['revision']==baseline['revision'] and saved['model']==MODEL
        previous_details={x['case_id']:x for x in saved['cases'] if x['status']!='NOT_EXECUTED' and not(args.retry_quota_cases and x.get('http_status')==429)}
        previous={x['case_id']:x for x in (json.loads(line)for line in (ROOT/'qa/runtime/live-vision-candidate.jsonl').read_text(encoding='utf-8').splitlines()) if x['case_id']in previous_details}
        usage=dict(saved['usage']);requests=saved['requests'];previous_elapsed=saved['elapsed_seconds']
    for row in originals:
        case_id=row['case_id'];name=case_id.removeprefix('HF-')+'.jpg'
        assert hashlib.sha256((ROOT/'qa/runtime/handwriting'/name).read_bytes()).hexdigest()==hashes[case_id]
        if case_id in previous:
            predictions.append(previous[case_id]);details.append(previous_details[case_id])
            print('Reused completed case:',case_id,flush=True)
            continue
        prediction='';uncertain=True;detail={'case_id':case_id,'status':'NOT_EXECUTED'}
        if requests>=100 or time.monotonic()-start>1800:stop_reason=stop_reason or 'Bounded request/time budget reached'
        if not stop_reason:
            image=(ROOT/'qa/runtime/vision-images'/name).read_bytes()
            payload={'model':MODEL,'temperature':0,'max_completion_tokens':1500,'response_format':{'type':'json_object'},'messages':[{'role':'system','content':INSTRUCTIONS},{'role':'user','content':[{'type':'text','text':INSTRUCTIONS+' Read only the visible handwriting. Return one JSON object.'},{'type':'image_url','image_url':{'url':'data:image/jpeg;base64,'+base64.b64encode(image).decode()}}]}]}
            for attempt in range(2):
                if next_wait:
                    print('Respecting provider token reset:',round(next_wait,1),'seconds',flush=True)
                    while next_wait>0:
                        pause=min(30,next_wait);time.sleep(pause);next_wait-=pause
                detail,result=call(key,payload);requests+=1
                limits=detail.pop('_limits',{});retry=detail.pop('_retry_after','')
                if detail.get('http_status')==429 and detail.get('quota',{}).get('kind')=='daily_tokens':
                    stop_reason='Provider daily token quota reached';break
                if detail.get('http_status')==429 and detail.get('quota',{}).get('requested',0)>detail.get('quota',{}).get('limit',10**9):
                    stop_reason='A single request exceeds the provider token-rate allowance';break
                if detail.get('http_status')==429 and attempt==0 and requests<100:
                    quota=detail.get('quota',{})
                    refill=60*max(0,quota.get('used',0)+quota.get('requested',0)-quota.get('limit',0))/max(1,quota.get('limit',1))
                    next_wait=max(65,min(90,max(duration(retry),refill)+2));continue
                break
            detail['case_id']=case_id;detail['image_sha256']=hashlib.sha256(image).hexdigest()
            if result is not None and valid_blocks(result):
                prediction='\n'.join(x['text'].strip()for x in result['blocks']);uncertain=any(x['uncertain']for x in result['blocks'])
                detail.update(schema_valid=True,uncertain=uncertain)
            elif result is not None:detail.update(status='FAIL',schema_valid=False)
            for name in usage:usage[name]+=detail.get('usage',{}).get(name,0)
            if detail.get('http_status')in(401,403,404):stop_reason='Provider credential/model access rejected'
            if detail.get('http_status')==429:stop_reason=stop_reason or 'Quota still unavailable after bounded retry'
            if (usage['prompt_tokens']*.8+usage['completion_tokens']*4)/1_000_000>.75:stop_reason='Conservative estimated token-cost budget reached'
            try:
                if int(limits.get('remaining_tokens')or 100000)<4000:next_wait=min(60,max(1,duration(limits.get('reset_tokens'))))
            except ValueError:pass
        output=dict(row,ocr_transcription=prediction,abstained=not bool(prediction)or uncertain)
        predictions.append(output);details.append(detail)
        print('Completed',len(predictions),'/ 53:',case_id,detail['status'],flush=True)
        (ROOT/'qa/runtime/live-vision-candidate.jsonl').write_text(''.join(json.dumps(x,ensure_ascii=False)+'\n'for x in predictions),encoding='utf-8')
    metrics=evaluator['evaluate'](predictions)
    metrics['word_error_rate']=evaluator['divide'](sum(evaluator['edit_distance'](evaluator['normalized'](r['reference_transcription']).split(),evaluator['normalized'](r['ocr_transcription']).split())for r in predictions),sum(len(evaluator['normalized'](r['reference_transcription']).split())for r in predictions))
    report={'checked_at_utc':datetime.now(timezone.utc).isoformat(),'scope':'One-pass vision recognition with existing app prompt and 1600px bicubic/JPEG policy; no ground-truth text sent to provider, no tuning/retries on labels, no grading accuracy claim','dataset':baseline['dataset'],'revision':baseline['revision'],'license':baseline['license'],'model':MODEL,'model_status':'Provider lists Qwen as preview; evaluation only','max_completion_tokens':1500,'requests':requests,'usage':usage,'estimated_token_cost_usd':round((usage['prompt_tokens']*.8+usage['completion_tokens']*4)/1_000_000,6),'cost_basis':'Published $0.80 input / $4 output per million tokens; estimate, not invoice','credential':'Memory only; not stored','metrics':metrics,'baseline_tesseract_metrics':baseline['metrics'],'completed_schema_valid_cases':sum(x.get('schema_valid')is True for x in details),'stop_reason':stop_reason,'cases':details,'elapsed_seconds':round(previous_elapsed+time.monotonic()-start,3)}
    (ROOT/'qa/evidence/live-handwriting-benchmark.json').write_text(json.dumps(report,indent=2)+'\n')
    key='';print(json.dumps({k:v for k,v in report.items()if k!='cases'},indent=2),flush=True)

if __name__=='__main__':main()
