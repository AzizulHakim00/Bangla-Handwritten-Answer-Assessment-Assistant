"""Offline redaction and malformed-provider regression checks; no live calls."""
import io,json,unittest,urllib.error
from unittest.mock import patch
from live_provider_smoke import call,valid_blocks

class ProviderProbeTest(unittest.TestCase):
    def test_http_error_never_returns_credential_or_provider_error_message(self):
        marker='private-credential-placeholder'
        error=urllib.error.HTTPError('https://api.groq.com/openai/v1/chat/completions',401,'Rejected',{},io.BytesIO(json.dumps({'error':{'code':'invalid_api_key','message':marker}}).encode()))
        with patch('live_provider_smoke.urllib.request.urlopen',side_effect=error):
            report,result=call(marker,{'messages':[]})
        self.assertIsNone(result);self.assertEqual(401,report['http_status'])
        self.assertNotIn(marker,json.dumps(report));self.assertNotIn('message',report)

    def test_network_exception_is_sanitized(self):
        marker='private-credential-placeholder'
        with patch('live_provider_smoke.urllib.request.urlopen',side_effect=urllib.error.URLError(marker)):
            report,result=call(marker,{'messages':[]})
        self.assertIsNone(result);self.assertNotIn(marker,json.dumps(report))
        self.assertEqual('URLError',report['error_type'])

    def test_quota_diagnostics_keep_numbers_without_account_or_credential(self):
        marker='private-credential-placeholder'
        message='organization org-private-identifier on tokens per minute (TPM): Limit 6000, Used 5300, Requested 2100. '+marker
        error=urllib.error.HTTPError('https://api.groq.com/openai/v1/chat/completions',429,'Quota',{'retry-after':'12'},io.BytesIO(json.dumps({'error':{'code':'rate_limit_exceeded','message':message}}).encode()))
        with patch('live_provider_smoke.urllib.request.urlopen',side_effect=error):
            report,result=call(marker,{'messages':[]})
        self.assertIsNone(result)
        self.assertEqual({'kind':'minute_tokens','limit':6000,'used':5300,'requested':2100},report['quota'])
        self.assertNotIn(marker,json.dumps(report));self.assertNotIn('org-private-identifier',json.dumps(report))

    def test_nonfinite_or_boolean_source_coordinate_is_rejected(self):
        for value in [float('nan'),float('inf'),-float('inf'),True]:
            with self.subTest(value=value):
                block={'text':'Visible text','uncertain':False,'x':value,'y':0,'width':.5,'height':.2}
                self.assertFalse(valid_blocks({'blocks':[block]}))

    def test_nonobject_or_empty_blocks_are_rejected(self):
        for blocks in [[],[1],[None],[{}],[{'text':'','uncertain':False,'x':0,'y':0,'width':1,'height':1}]]:
            with self.subTest(blocks=blocks):self.assertFalse(valid_blocks({'blocks':blocks}))

    def test_boolean_uncertainty_and_bounded_visible_region_required(self):
        base={'text':'Visible text','uncertain':False,'x':.1,'y':.1,'width':.5,'height':.2}
        self.assertTrue(valid_blocks({'blocks':[base]}))
        for patch in [{'uncertain':1},{'width':0},{'x':-.1},{'height':1},{'text':'a'*1501}]:
            with self.subTest(patch=patch):self.assertFalse(valid_blocks({'blocks':[dict(base,**patch)]}))

if __name__=='__main__':unittest.main()
