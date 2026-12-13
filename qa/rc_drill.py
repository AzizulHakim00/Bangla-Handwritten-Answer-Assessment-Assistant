"""Run the Product 33 synthetic restore test with a fresh loopback Docker replica set."""
from pathlib import Path
import os
import shutil
import socket
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]


def check_report():
    report = ET.parse(ROOT / 'target/surefire-reports/TEST-com.assessment.ProductAcceptanceTest.xml')
    case = report.find(".//testcase[@name='signedAssessmentCanBeReviewedAppealedAndVerified']")
    if case is None or any(case.find(tag) is not None for tag in ('skipped','failure','error')):
        raise RuntimeError('Required recovery test did not pass')
    if 'RECOVERY PASS fresh MongoDB' not in case.findtext('system-out', ''):
        raise RuntimeError('Recovery evidence missing')
    print('Verified the clean restore and historical trust checks')


def run():
    docker = shutil.which('docker')
    maven = shutil.which('mvn')
    if not docker or not maven:
        raise RuntimeError('Install Docker, Java 21 and Maven first')
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = str(sock.getsockname()[1])
    container = subprocess.check_output([
        docker, 'run', '--rm', '-d', '-p', f'127.0.0.1:{port}:{port}', 'mongo:8.0.4',
        '--port', port, '--replSet', 'p33', '--bind_ip_all'
    ], text=True).strip()
    try:
        command = [docker,'exec',container,'mongosh','--port',port,'--quiet','--eval']
        def wait(js):
            for _ in range(45):
                if subprocess.run(command+[js], capture_output=True, timeout=15).returncode == 0:
                    return
                time.sleep(1)
            raise RuntimeError('Replica set startup timed out')

        wait('quit(db.adminCommand({ping:1}).ok ? 0 : 1)')
        subprocess.run(command+[f'rs.initiate({{_id:"p33",members:[{{_id:0,host:"localhost:{port}"}}]}})'], check=True)
        wait('quit(db.hello().isWritablePrimary ? 0 : 1)')
        env = {k:v for k,v in os.environ.items() if not k.startswith(('ASSESSMENT_', 'GROQ_', 'SPRING_'))}
        env['P33_TEST_MONGO_URI'] = f'mongodb://localhost:{port}/assessment_ci?replicaSet=p33'
        subprocess.run([maven,'-B','-Dtest=ProductAcceptanceTest','test'],cwd=ROOT,env=env,check=True)
        check_report()
    finally:
        subprocess.run([docker,'stop',container],check=True)


if __name__ == '__main__':
    if sys.argv[1:] == ['--check-report']:
        check_report()
    elif len(sys.argv) == 1:
        run()
    else:
        raise SystemExit('Usage: python qa/rc_drill.py [--check-report]')
