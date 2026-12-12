"""Pass the owner-approved credential to the production-class probe through private stdin."""
from pathlib import Path
import getpass,os,subprocess,sys
ROOT=Path(__file__).resolve().parent.parent
java=Path('C:/Program Files/Android/openjdk/jdk-21.0.8/bin')
cp=str(ROOT/'qa/runtime/live-probe-classes')+os.pathsep+str(ROOT/'target/classes')+os.pathsep+(ROOT/'qa/runtime/runtime-classpath.txt').read_text().strip()
key=os.environ.get('GROQ_API_KEY')or getpass.getpass('Provider key (hidden): ')
result=subprocess.run([str(java/'java.exe'),'-cp',cp,'com.assessment.controller.LiveAiPipelineProbe',str(ROOT.parent/'product33/qa/runtime/hosted-Student_01.pdf-0.png'),str(ROOT.parent/'product33/qa/runtime/hosted-synthetic-pack.zip')]+sys.argv[1:],input=(key+'\n').encode(),cwd=ROOT,capture_output=True,timeout=140)
key=''
print(result.stdout.decode('utf-8',errors='replace'),flush=True)
if result.returncode:print('Probe failed; inspect its sanitized evidence report.',flush=True)
raise SystemExit(result.returncode)
