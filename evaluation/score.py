"""Aggregate paired institutional JSONL locally. Never print answers or writer IDs."""
import json
import math
import sys
from statistics import mean
from pathlib import Path


def ratio(n, d):
    return n/d if d else None


def score(rows):
    seen = set()
    writers = {}
    images = set()
    for r in rows:
        key = (r['script'], r['page'], r['question'])
        if key in seen or not r['permission'] or r['split'] not in ('train','validation','test'):
            raise ValueError('Duplicate question-page or invalid permission/split')
        seen.add(key)
        if writers.setdefault(r['writer'], r['split']) != r['split']:
            raise ValueError('Writer overlap')
        images.add((r['image_sha256'],r['split']))
    if len(images) != len({h for h,_ in images}):
        raise ValueError('Image overlap')
    return {split: aggregate([r for r in rows if r['split']==split]) for split in sorted(set(writers.values()))}


def aggregate(rows):
    from rapidfuzz.distance import Levenshtein
    from unicodedata import normalize
    def rate(key):
        return mean(float(r[key]) for r in rows)
    def error(words):
        edits = count = 0
        for r in rows:
            a,b = (normalize('NFC',r[k]) for k in ('verified','raw'))
            if words:
                a,b = a.split(),b.split()
            edits += Levenshtein.distance(a,b)
            count += len(a)
        return ratio(edits,count)
    def micro(key):
        tp = n = m = 0
        for row in rows:
            a,b = (set(row[k]) for k in (key,'predicted_'+key))
            tp += len(a & b)
            n += len(a)
            m += len(b)
        return dict(precision=ratio(tp,m),recall=ratio(tp,n),f1=ratio(2*tp,m+n))
    scored = [r for r in rows if r['suggestion'] is not None]
    diffs = [r['suggestion']-r['moderated'] for r in scored]
    if any(not math.isfinite(x) for x in diffs):
        raise ValueError('Nonfinite score')
    out = dict(n=len(rows),cer=error(False),wer=error(True),empty=mean(not r['raw'].strip() for r in rows),
               abstention=1-len(scored)/len(rows),evidence=micro('evidence'),segments=micro('regions'),
               question_accuracy=mean(r['question']==r['predicted_question'] for r in rows),
               missing_answer=mean(not r['predicted_regions'] for r in rows),
               invalid=ratio(sum(not 0<=r['suggestion']<=r['maximum'] for r in scored),len(scored)),
               mae=mean(map(abs,diffs)) if diffs else None,rmse=math.sqrt(mean(x*x for x in diffs)) if diffs else None,
               bias=mean(diffs) if diffs else None)
    for k in ('manual_seconds','assisted_seconds','correction_seconds','ocr_seconds','iou','override','corrected'):
        out[k] = rate(k)
    for k in ('numbers','negations','lines'):
        out[k+'_accuracy']=ratio(sum(r[k+'_correct'] for r in rows),sum(r[k+'_total'] for r in rows))
    return out


if __name__ == '__main__':
    data = [json.loads(line) for line in Path(sys.argv[1]).read_text(encoding='utf8').splitlines()]
    print(json.dumps(score(data), allow_nan=False, indent=2))
