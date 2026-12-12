"""Query OSV for the Maven coordinates embedded in the built application."""
from datetime import datetime, timezone
import argparse
import io
import json
import re
import time
from pathlib import Path
import urllib.request
import zipfile


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--require-clean', action='store_true', help='Fail when OSV reports any matching advisory')
    args = parser.parse_args()
    report_path = Path("qa/evidence/dependency-osv.json")
    report_path.unlink(missing_ok=True)  # Never leave a stale successful scan after a failed request.
    packages = set()
    archive_path = Path("target/answer-assessment-0.1.0.jar")
    if archive_path.exists():
        with zipfile.ZipFile(archive_path) as app:
            for name in app.namelist():
                if not name.startswith("BOOT-INF/lib/") or not name.endswith(".jar"):
                    continue
                with zipfile.ZipFile(io.BytesIO(app.read(name))) as dependency:
                    for entry in dependency.namelist():
                        if entry.startswith("META-INF/maven/") and entry.endswith("/pom.properties"):
                            properties = dict(line.split("=", 1) for line in dependency.read(entry).decode().splitlines()
                                              if "=" in line and not line.startswith("#"))
                            packages.add((properties["groupId"] + ":" + properties["artifactId"], properties["version"]))
    queries = [{"package": {"ecosystem": "Maven", "name": name}, "version": version} for name, version in sorted(packages)]
    # Some Gradle-built JARs omit Maven pom.properties. Include Maven's resolved
    # dependency list so Spring, Tomcat and other such libraries are covered.
    dependency_list = Path("qa/evidence/dependencies.txt")
    if dependency_list.exists():
        for line in dependency_list.read_text(encoding="utf-8").splitlines():
            match = re.match(r"\s+([^\s:]+):([^:]+):jar:([^:]+):(compile|runtime)\b", line)
            if match:
                packages.add((match[1] + ":" + match[2], match[3]))
        queries = [{"package": {"ecosystem": "Maven", "name": name}, "version": version} for name, version in sorted(packages)]
    if not queries:
        raise ValueError("Build an application JAR or provide the resolved Maven dependency list")
    request = urllib.request.Request("https://api.osv.dev/v1/querybatch", data=json.dumps({"queries": queries}).encode(),
                                     headers={"Content-Type": "application/json"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                results = json.load(response)["results"]
            if len(results) != len(queries):
                raise ValueError("OSV response omitted queried packages")
            break
        except (OSError, ValueError):
            if attempt == 2:
                raise
            time.sleep(2)
    report = {"source": "OSV querybatch", "retrieved_at_utc": datetime.now(timezone.utc).isoformat(), "packages_queried": len(queries), "findings": []}
    for query, result in zip(queries, results):
        if result.get("vulns"):
            report["findings"].append({**query, "advisories": result["vulns"]})
    report_path.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))
    if args.require_clean and report['findings']:
        raise SystemExit("Dependency release gate failed: unresolved OSV advisory matches")


if __name__ == "__main__":
    main()
