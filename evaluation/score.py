"""Aggregate paired institutional JSONL locally. Never print answers or writer IDs."""
import json
import math
import sys
import argparse
import re
import unicodedata
from statistics import mean
from pathlib import Path


def ratio(n, d):
    return n/d if d else None


COUNTS = ('numbers', 'negations', 'lines')
TIMES = ('manual_seconds', 'assisted_seconds', 'correction_seconds', 'ocr_seconds')
LISTS = ('evidence', 'predicted_evidence', 'regions', 'predicted_regions')
IDS = ('writer', 'script', 'question', 'permission')
FIELDS = set(IDS + TIMES + LISTS) | {
    'split', 'image_sha256', 'page', 'predicted_question', 'verified', 'raw', 'moderated',
    'suggestion', 'maximum', 'iou', 'override', 'corrected', 'auto_finalized',
} | {k + suffix for k in COUNTS for suffix in ('_total', '_correct')}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def number(x, low=0, high=1e12):
    return type(x) in (int, float) and low <= x <= high and math.isfinite(x)


def identifier(x):
    return (isinstance(x, str) and 0 < len(x) <= 128 and x.isprintable()
            and x == x.strip() and not any(c.isspace() for c in x)
            and unicodedata.normalize('NFKC', x) == x)


def validate(r, permissions):
    require(type(r) is dict and set(r) == FIELDS, 'Missing or unexpected annotation field')
    require(all(identifier(r[k]) for k in IDS), 'Invalid identifier')
    require(r['split'] in ('train', 'validation', 'test'), 'Invalid split')
    require(re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9_.:-]{2,127}', r['permission'])
            and r['permission'] in permissions, 'Unrecognized permission reference')
    require(type(r['image_sha256']) is str and re.fullmatch('[0-9a-f]{64}', r['image_sha256']),
            'Expected lowercase SHA-256')
    require(type(r['page']) is int and 1 <= r['page'] <= 500, 'Invalid page')
    require(r['predicted_question'] is None or identifier(r['predicted_question']), 'Invalid prediction')
    for k in LISTS:
        values = r[k]
        require(type(values) is list and all(identifier(x) for x in values)
                and len(values) == len(set(values)), 'Invalid or duplicate span/region')
    require(all(type(r[k]) is str and len(r[k]) <= 100000 for k in ('raw', 'verified')),
            'Invalid transcription')
    require(all(type(r[k]) is bool for k in ('override', 'corrected', 'auto_finalized')), 'Expected boolean')
    require(number(r['maximum']) and r['maximum'] > 0 and number(r['moderated'], 0, r['maximum']),
            'Invalid reference marks')
    # Out-of-rubric predictions are observed failures. Never clip or discard them.
    require(r['suggestion'] is None or number(r['suggestion'], -1e12), 'Invalid predicted value')
    require(number(r['iou'], 0, 1) and all(number(r[k]) for k in TIMES), 'Invalid IoU or time')
    for k in COUNTS:
        a, b = r[k+'_correct'], r[k+'_total']
        require(type(a) is int and type(b) is int and 0 <= a <= b <= 10**9, 'Invalid count')


def score(rows, permissions=None):
    require(isinstance(permissions, (set, frozenset)) and permissions, 'Permission registry required')
    seen, writers, images, scripts, pages = set(), {}, {}, {}, {}
    splits = {}
    for r in rows:
        validate(r, permissions)
        writer, script, question = (r[k].casefold() for k in ('writer','script','question'))
        page = (script, r['page'])
        key = (*page, question)
        require(key not in seen, 'Duplicate question-page')
        seen.add(key)
        partition = (writer, r['split'])
        require(writers.setdefault(writer, r['split']) == r['split'], 'Writer overlap')
        require(scripts.setdefault(script, partition) == partition, 'Script overlap')
        digest = r['image_sha256']
        require(images.setdefault(digest, page) == page, 'Duplicate image')
        require(pages.setdefault(page, digest) == digest, 'Conflicting page hashes')
        splits.setdefault(r['split'], []).append(r)
    require(splits, 'Empty dataset')
    return {name: aggregate(group) for name, group in splits.items()}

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
    out.update(writers=len({r['writer'].casefold() for r in rows}),
               missing_line_rate=1-out['lines_accuracy'] if out['lines_accuracy'] is not None else None,
               segmentation_f1=out['segments']['f1'], evidence_f1=out['evidence']['f1'],
               normalized_mae=mean(abs(r['suggestion']-r['moderated'])/r['maximum'] for r in scored) if scored else None,
               invalid_scores=sum(not 0<=r['suggestion']<=r['maximum'] for r in scored),
               review_time_saving=1-out['assisted_seconds']/out['manual_seconds'] if out['manual_seconds'] else None,
               auto_finalized=sum(r['auto_finalized'] for r in rows))
    return out


# Every listed metric is mandatory. No automatic relaxation for empty denominators.
LIMITS = {
    'min_writers': ('writers', 1, 10**9),
    'max_cer': ('cer', 0, 1),
    'max_wer': ('wer', 0, 1),
    'min_number_accuracy': ('numbers_accuracy', 0, 1),
    'min_negation_accuracy': ('negations_accuracy', 0, 1),
    'max_missing_line_rate': ('missing_line_rate', 0, 1),
    'min_segmentation_f1': ('segmentation_f1', 0, 1),
    'min_evidence_f1': ('evidence_f1', 0, 1),
    'max_normalized_mae': ('normalized_mae', 0, 1),
    'max_invalid_scores': ('invalid_scores', 0, 0),
    'min_review_time_saving': ('review_time_saving', 0, 1),
    'max_auto_finalized': ('auto_finalized', 0, 0),
}


def acceptance(results, targets):
    metrics = results.get('test') if type(results) is dict else None
    if not isinstance(metrics, dict) or type(targets) is not dict:
        return {'passed': False, 'failures': ['missing test or targets']}
    failures = []
    if (targets.get('approved') is not True or not identifier(targets.get('approval_ref'))
            or not isinstance(targets.get('scope'), str) or not targets['scope'].strip()
            or set(targets) != set(LIMITS) | {'approved', 'approval_ref', 'scope'}):
        failures.append('unapproved or incomplete targets')
    for key, (metric, lo, hi) in LIMITS.items():
        limit, value = targets.get(key), metrics.get(metric)
        counts = metric in ('writers', 'invalid_scores', 'auto_finalized')
        if (not number(limit, lo, hi) or not number(value, lo, hi)
                or counts and (type(limit) is not int or type(value) is not int)
                or (value < limit if key.startswith('min_') else value > limit)):
            failures.append(key)
    return {'passed': not failures, 'failures': failures}


def unique_pairs(pairs):
    require(len(dict(pairs)) == len(pairs), 'Duplicate JSON key')
    return dict(pairs)


def decode(text):
    return json.loads(text, object_pairs_hook=unique_pairs)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('annotations', type=Path)
    parser.add_argument('--permissions', required=True, type=Path)
    parser.add_argument('--targets', type=Path, default=Path(__file__).with_name('PROPOSED_ACCEPTANCE_TARGETS.json'))
    args = parser.parse_args()
    try:
        registry = decode(args.permissions.read_text(encoding='utf8'))
        require(type(registry) is list and all(identifier(x) for x in registry)
                and len(set(registry)) == len(registry), 'Invalid permission registry')
        with args.annotations.open(encoding='utf8') as stream:
            results = score((decode(line) for line in stream), set(registry))
        decision = acceptance(results, decode(args.targets.read_text(encoding='utf8')))
        print(json.dumps(dict(metrics=results, acceptance=decision), allow_nan=False, indent=2))
        return 0 if decision['passed'] else 1
    except (ValueError, TypeError, OverflowError, OSError, RecursionError):
        print('Evaluation blocked by invalid or unavailable input', file=sys.stderr)
        return 2


if __name__ == '__main__':
    sys.exit(main())
