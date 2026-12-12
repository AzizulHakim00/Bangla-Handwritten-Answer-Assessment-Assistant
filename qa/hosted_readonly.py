"""Bounded anonymous checks against the owner-confirmed hosted public demo."""
from datetime import datetime, timezone
import hashlib
import http.cookiejar
import json
from pathlib import Path
import time
import urllib.error
import urllib.request

BASE = "https://bangla-assessment-demo.onrender.com"
EXPECTED_JS_SHA256 = "bf3d6f3c7cd3a70d721a6295bad56f9d6fb28b1a0d1e088120f6d4458d34effd"


def main():
    cookies = http.cookiejar.CookieJar()
    client = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cookies))
    checks = []
    for route in ("/dataset", "/samples/dataset.json", "/login", "/api/workspace", "/js/app.js"):
        started = time.monotonic()
        try:
            response = client.open(BASE + route, timeout=30)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            data = response.read()
            headers, status = response.headers, response.code
            check = dict(path=route, status=status, content_type=headers.get("Content-Type"),
                         seconds=round(time.monotonic() - started, 3), final_url=response.url)
            if route == "/dataset":
                check["dataset_markup"] = "dataset-samples" in data.decode("utf-8")
            elif route == "/samples/dataset.json":
                check["sample_count"] = len(json.loads(data)["samples"])
            elif route == "/login":
                html = data.decode("utf-8")
                check.update(public_demo_metadata='name="public-demo"' in html,
                             isolated_demo_metadata='name="isolated-demo-workspace"' in html,
                             csp=headers.get("Content-Security-Policy"),
                             hsts=headers.get("Strict-Transport-Security"),
                             x_frame_options=headers.get("X-Frame-Options"))
            elif route == "/js/app.js":
                check["sha256"] = hashlib.sha256(data).hexdigest()
                check["matches_deployed_source_commit"] = check["sha256"] == EXPECTED_JS_SHA256
            checks.append(check)
    report = dict(host=BASE, checked_at_utc=datetime.now(timezone.utc).isoformat(),
                  scope="Five anonymous GET requests; no service changes or provider calls in this check",
                  source_commit="59a3171de93a373f3637893a224fe94bcb00ab19", checks=checks,
                  cookie_flags=[dict(name=c.name, secure=c.secure, http_only=c.has_nonstandard_attr("HttpOnly"),
                                     same_site=c._rest.get("SameSite")) for c in cookies])
    Path("qa/evidence/hosted-readonly.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
