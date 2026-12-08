'use strict';
const $=s=>document.querySelector(s), esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const paths={home:'M3 10 12 3l9 7v11h-6v-7H9v7H3Z',file:'M6 3h8l4 4v14H6Z M14 3v5h5 M9 12h6 M9 16h6',layers:'m12 3 10 5-10 5L2 8Z m-10 10 10 5 10-5 M2 13l10 5 10-5',check:'m5 12 4 4L19 6',plus:'M12 5v14 M5 12h14',upload:'M12 16V3 m-5 5 5-5 5 5 M4 15v6h16v-6',arrow:'M5 12h14 m-6-6 6 6-6 6',back:'M19 12H5 m6-6-6 6 6 6',chevron:'m9 5 7 7-7 7',bell:'M5 17h14l-2-4V9a5 5 0 0 0-10 0v4Z M10 21h4',chart:'M4 3v18h17 M8 16v-5 M12 16V7 M16 16v-8 M20 16v-3',rubric:'M8 3h8v4H8Z M6 5H4v16h16V5h-2 M8 12h8 M8 16h5',user:'M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0 M4 21v-3a8 6 0 0 1 16 0v3',mail:'M3 5h18v14H3Z m0 0 9 8 9-8',lock:'M5 10h14v11H5Z M8 10V6a4 4 0 0 1 8 0v4',eye:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12 M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',save:'M4 3h14l3 3v15H3V3Z M7 3v7h10V3 M7 21v-7h10v7',edit:'m4 16 11-11 4 4L8 20H4Z M13 7l4 4',trash:'M4 6h16 M9 6V3h6v3 M6 6l1 15h10l1-15 M10 10v7 M14 10v7',download:'M12 3v13 m-5-5 5 5 5-5 M4 16v5h16v-5',shield:'m12 2 9 4v6c0 6-9 10-9 10S3 18 3 12V6Z m-4 10 3 3 5-6',zoom:'M10 17a7 7 0 1 1 0-14 7 7 0 0 1 0 14 m5-2 6 6 M7 10h6',expand:'M8 3H3v5 M16 3h5v5 M3 16v5h5 M21 16v5h-5',spark:'M12 2l2.5 7.5L22 12l-7.5 2.5L12 22l-2.5-7.5L2 12l7.5-2.5L12 2',down:'m6 9 6 6 6-6'};
const icon=(n,cls='')=>`<svg class="icon ${cls}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${paths[n]||paths.file}"/></svg>`;
const brand=(href='/dashboard')=>`<a class="studio-brand" href="${href}" aria-label="Lipi assessment home">
  <span class="brand-mark" lang="bn" aria-hidden="true">ল</span>
  <span><strong>Lipi</strong><small>Bangla assessment</small></span>
</a>`;
let state={exams:[],scripts:[],criteria:[],version:0};
const routeParams=new URLSearchParams(location.search);
const release='2026.12.08-r16';
const publicDemo=document.querySelector('meta[name=public-demo]')?.content==='true';
const authenticatorEnabled=document.querySelector('meta[name=authenticator-enabled]')?.content==='true';
const localDemoEnabled=document.querySelector('meta[name=local-demo-enabled]')?.content==='true';
const isolatedDemoWorkspace=document.querySelector('meta[name=isolated-demo-workspace]')?.content==='true';
let hasRendered=false;
const knownPageCounts=new Map();
const pageCount=record=>record.pages||knownPageCounts.get(record.id)||(record.mime==='application/pdf'?500:1);
const canRebind=record=>record.status==='To Review'&&!(record.answers||[record]).some(item=>
  item.reviewed||item.markRevision||String(item.ocr||'').trim()||
  item.score!=null&&(record.rubricScope!=null||Number(item.score)!==0));
let highlightedEvidence=null;
let currentScript=routeParams.get('script'),tab='OCR Text',question=1,viewerPage=null;
const scopeFromUrl=()=>routeParams.has('rubric')?Number(routeParams.get('rubric')):null;
function rememberRubric(){
  history.replaceState(null,'','/rubrics?'+new URLSearchParams({exam:rubricExam,rubric:rubricQuestion}));
  try{sessionStorage.setItem('rubric:'+state.tenant+':'+state.user,JSON.stringify([rubricExam,rubricQuestion]))}catch{}
}
let toastTimer;
const toast=t=>{
  clearTimeout(toastTimer);
  $('#toast').textContent=t;
  $('#toast').classList.add('visible');
  toastTimer=setTimeout(()=>$('#toast').classList.remove('visible'),5000);
};
let pendingOperation=false;
function beginOperation(button){
  pendingOperation=true;
  document.body.classList.add('request-pending');
  const disabled=button?.disabled;
  if(button){button.disabled=true;button.setAttribute('aria-busy','true')}
  return ()=>{
    pendingOperation=false;
    document.body.classList.remove('request-pending');
    if(button){button.disabled=disabled;button.removeAttribute('aria-busy')}
  };
}
const csrfField=()=>`<input type="hidden" name="_csrf" value="${esc(document.querySelector('meta[name=csrf-token]')?.content||'')}">`;
const btn=(text,action,ic='',secondary=false)=>`<button class="button ${secondary?'secondary':''}" data-action="${action}">${ic?icon(ic):''}${text}</button>`;
const link=(text,url,ic='',secondary=false)=>`<a class="button ${secondary?'secondary':''}" href="${url}">${ic?icon(ic):''}${text}</a>`;
const sumMarks=values=>values.reduce((sum,value)=>sum+Math.round(Number(value)*100),0)/100;
const total=()=>sumMarks(state.criteria.map(c=>c.marks));
const script=()=>currentScript?state.scripts.find(s=>s.id===currentScript):state.scripts[0];
const answer=()=>script()?.answers?.[question-1]||script();
const teacher=()=>state.role==='TEACHER';
const canManage=()=>teacher()&&!publicDemo;
const moderator=()=>state.role==='MODERATOR';
const editable=()=>Boolean(script())&&!['Approved','Pending Moderation'].includes(script().status);
const writable=()=>state.role==='MARKER'&&editable();
const canSegment=()=>!publicDemo&&editable()&&(teacher()||writable());
const roleNav=()=>[
  ['Dashboard','/dashboard','home'],
  ...(teacher()?[['Exams','/exams','file'],['Rubrics','/rubrics','rubric']]:[]),
  ['Scripts','/scripts','file'],
  ...(moderator()?[['Moderation','/moderation','shield']]:[]),
  ...(teacher()||moderator()?[['Reports','/reports','chart']]:[]),
  ...(publicDemo?[['Dataset','/dataset','layers'],['Switch role','/profile','user']]:[['Verify','/verify','shield']])
];
const statusClass=status=>({'Approved':'green','To Review':'purple','In Review':'blue','Pending Moderation':'orange','Appeal Review':'orange'}[status]||'neutral');
const badge=status=>`<span class="badge ${statusClass(status)}">${esc(status)}</span>`;
const examName=id=>esc(state.exams.find(e=>e.id===id)?.name||'Unknown exam');
const roleName=()=>demoRoles.find(([role])=>role===state.role)?.[1]||'Teacher';
const illustration=(name,extra='')=>`<span class="app-art art-${name} ${extra}" aria-hidden="true"></span>`;
function shell(content,page){
  const sampleWorkspace=state.tenant==='_assessment_demo';
  const activePage=page||(location.pathname==='/profile'?(publicDemo?'Switch role':'Profile'):'Workspace');
  return `<a class="skip-link" href="#workspace-content">Skip to workspace</a>
    <header class="workspace-sidebar studio-sidebar">
      ${brand()}
      <nav aria-label="Main navigation">${roleNav().map(([name,url,glyph])=>`<a class="${activePage===name?'active':''}" ${activePage===name?'aria-current="page"':''} href="${url}">${icon(glyph)}<span>${name}</span></a>`).join('')}</nav>
      <div class="studio-sidebar-foot"><span class="workspace-symbol">${icon('layers')}</span><div><strong>${sampleWorkspace?'Demo workspace':'School workspace'}</strong><small>${sampleWorkspace?'Sample assessment data':'Bangla answer assessment'}</small></div></div>
      <div class="studio-header-bar">
        <div class="studio-breadcrumb" aria-label="Current section"><span>Workspace</span>${icon('chevron')}<strong>${activePage}</strong></div>
        <div class="account">
          <button type="button" class="assistant-launch" aria-haspopup="dialog" aria-controls="workspace-assistant">${icon('spark')}<span>Assistant</span></button>
          <button class="icon-button notification" data-action="notifications" aria-label="Notifications">${icon('bell')}</button>
          <a href="/profile" class="studio-account" aria-label="Profile"><span class="studio-avatar" aria-hidden="true">${roleName()[0]}</span><span class="studio-account-name">${roleName()}</span>${icon('down')}</a>
        </div>
      </div>
    </header>
    <main id="workspace-content" tabindex="-1" class="studio-main${hasRendered?'':' page-enter'}">${content}</main>`;
}
const heading=(title,desc,action='')=>`<div class="page-heading"><div><h1>${title}</h1><p>${desc}</p></div>${action}</div>`;
function rubricLabel(record){
  const scope=record.rubricScope;
  const versions=[...new Set((record.answers||[]).map(item=>item.rubricVersion).filter(value=>value?.startsWith('RUB-')))];
  const label=scope===0?'Default rubric':scope>0?'Question '+scope+' rubric':'Whole exam';
  if(publicDemo)return label;
  return label+(versions.length===1?' · '+versions[0].slice(-8):versions.length>1?' · '+versions.length+' versions':' · Legacy');
}
function table(rows){
  return rows.length?`<div class="table-wrap scripts-table"><table><thead><tr><th>Script / candidate</th><th>Exam / rubric</th><th>Status</th><th>Updated</th><th>Actions</th></tr></thead><tbody>${rows.map(s=>`<tr>
    <td data-label="Script"><a class="script-link" href="/review?script=${s.id}" title="${esc(s.id)}"><span class="script-glyph">${icon('file')}</span><span>${esc(s.candidateToken||s.id)}</span></a></td>
    <td data-label="Exam / rubric" lang="bn">${examName(s.exam)}<div class="small muted">${esc(rubricLabel(s))}</div></td>
    <td data-label="Status">${badge(s.status)}</td>
    <td data-label="Updated"><time datetime="${esc(s.updated?.slice(0,10)||'')}">${esc(s.updated?.slice(0,10)||'—')}</time></td>
    <td data-label="Actions"><div class="script-actions">${link('Open','/review?script='+s.id,'',true)}${canManage()?`<button class="button secondary" data-assignment="${s.id}">Assign</button>${canRebind(s)?`<button class="button secondary" data-binding="${s.id}">Change Exam / Rubric</button>`:''}`:''}</div></td></tr>`).join('')}</tbody></table></div>`:`<div class="empty-state">${illustration('paper')}<p class="empty">No scripts match this selection.</p></div>`;
}
const assessmentStages = [
  {label:'Prepare', icon:'upload', title:'Collect the answer scripts', description:'Create the exam, publish its rubric, then upload and assign scripts.', sheet:'Answer script', detail:'Original page'},
  {label:'Assess', icon:'edit', title:'Review handwriting with OCR', description:'Check the extracted Bangla text against the original and record marks using the rubric.', sheet:'OCR review', detail:'Check the highlighted text'},
  {label:'Approve', icon:'shield', title:'Moderate and approve marks', description:'Review the evidence, approve the final result, then verify the signed marks.', sheet:'Final marks', detail:'Approved after moderation'}
];
function spatialHero(actions=[], initial=0){
  return `<section class="spatial-preview" aria-label="Interactive assessment workflow" data-stage="${initial}">
    <div class="spatial-viewport" tabindex="0" role="group" aria-label="Rotate the sample answer sheet" aria-describedby="spatial-help">
      <div class="spatial-grid" aria-hidden="true"></div>
      <span class="spatial-sample">Sample answer sheet</span>
      <div class="spatial-world" aria-hidden="true">
        <div class="spatial-base"></div>
        <div class="spatial-paper spatial-underlay"></div>
        <div class="spatial-paper spatial-sheet">
          <div class="spatial-sheet-header">${icon('file')} <span>বাংলা</span><span>01</span></div>
          <div class="spatial-handwriting" lang="bn">
            <strong>সালোকসংশ্লেষণ</strong>
            <span>উদ্ভিদ সূর্যের আলো ব্যবহার করে।</span>
            <span>পাতায় খাদ্য তৈরি হয়।</span>
          </div>
          <div class="spatial-scan"></div>
          <div class="spatial-seal">${icon('check')}</div>
          <div class="spatial-sheet-footer"><span></span><span></span><span></span></div>
        </div>
        ${assessmentStages.map((stage,index)=>`<div class="spatial-float"${index===initial?'':' hidden'}>
          <span>${icon(stage.icon)}</span><div><strong>${stage.sheet}</strong><small>${stage.detail}</small></div>
        </div>`).join('')}
      </div>
      <p class="spatial-help" id="spatial-help"><span class="spatial-pointer-help">Drag to rotate · Use arrow keys to switch stages</span><span class="spatial-touch-help">Drag or swipe to explore</span></p>
      <button type="button" class="spatial-reset" aria-label="Reset 3D view" title="Reset 3D view">↺</button>
    </div>
    <div class="spatial-stages" role="group" aria-label="Assessment stages">
      ${assessmentStages.map((stage,index)=>`<button type="button" data-spatial-stage="${index}" aria-pressed="${index===initial}" aria-controls="spatial-stage-${index}">${icon(stage.icon)}${stage.label}</button>`).join('')}
    </div>
    <div class="spatial-details">
      <span class="visually-hidden" data-spatial-announcement role="status"></span>
      ${assessmentStages.map((stage,index)=>`<div class="spatial-detail" id="spatial-stage-${index}"${index===initial?'':' hidden'}>
        <div><h3>${stage.title}</h3><p>${stage.description}</p></div>
        ${actions[index]?link(...actions[index]):''}
      </div>`).join('')}
    </div>
  </section>`;
}
function previewButton(){
  return `<button class="button secondary" type="button" data-preview-open aria-haspopup="dialog" aria-controls="workflow-preview">${icon('layers')} Workflow preview</button>`;
}
function previewDialog(actions=[], initial=0){
  return `<dialog class="studio-preview-dialog" id="workflow-preview" aria-labelledby="workflow-preview-title">
    <div class="studio-dialog-heading"><h2 id="workflow-preview-title">Assessment workflow</h2>
      <button class="icon-button" type="button" aria-label="Close workflow preview" data-preview-close>×</button>
    </div>
    ${spatialHero(actions, initial)}
  </dialog>`;
}
function dashboard(){
  const count=status=>state.scripts.filter(script=>script.status===status).length;
  const approved=count('Approved');
  const stats = [
    ['file',state.scripts.length,'Answer scripts','violet','/scripts'],
    ['edit',count('To Review'),'To review','lavender','/scripts?status=To+Review'],
    ['shield',count('Pending Moderation'),'In moderation','amber','/scripts?status=Pending+Moderation'],
    ['check',approved,'Approved','mint','/scripts?status=Approved']
  ];
  const actions = [
    teacher()?['Set up exams','/exams','file',true]:['Browse scripts','/scripts','file',true],
    ['Open review queue','/scripts?status=To+Review','edit',true],
    moderator()?['Open moderation','/moderation','shield',true]:publicDemo?['Switch to Moderator','/profile','shield',true]:['Verify a result','/verify','shield',true]
  ];
  const recent = [...state.scripts].sort((a,b)=>(b.updated||'').localeCompare(a.updated||'')).slice(0,5);
  const primary = teacher()&&!publicDemo?link('Create Exam','/exams?create=1','plus')
    :moderator()?link('Moderation Queue','/moderation','shield'):link('Open Scripts','/scripts','file');
  return shell(`<section class="studio-welcome">
    <div class="studio-welcome-copy">
      <h1>Welcome, ${roleName()}</h1>
      <p>${teacher()?'Manage your exams, rubrics and Bangla answer scripts.':moderator()?'Review marking evidence and approve final results.':'Compare answer sheets with their transcriptions and award marks.'}</p>
      <div class="studio-welcome-actions">${primary}${previewButton()}</div>
    </div>
    <div class="studio-welcome-art" aria-hidden="true">
      <div class="studio-art-sheet studio-art-under"></div>
      <div class="studio-art-sheet studio-art-face"><span lang="bn">বাংলা</span><i></i><i></i><i></i></div>
      <div class="studio-art-check">${icon('check')}</div>
    </div>
    </section>
    <section class="studio-overview" aria-label="Script status overview">
      ${stats.map(([glyph,n,label,colour,url])=>`<a href="${url}" class="studio-stat ${colour}"><span class="studio-stat-icon">${icon(glyph)}</span><span><strong>${n}</strong><small>${label}</small></span>${icon('chevron','studio-stat-arrow')}</a>`).join('')}
    </section>
    <div class="studio-dashboard-grid">
      <section id="recent-scripts" class="panel recent studio-recent" aria-labelledby="recent-title"><div class="section-heading"><div><h2 id="recent-title">Recent answer scripts</h2><p>${recent.length?'Open a script to view its answer and marking history.':'Uploaded and assigned scripts will appear here.'}</p></div><a class="button secondary" href="/scripts">All scripts ${icon('arrow')}</a></div>${table(recent)}</section>
      <aside class="studio-dashboard-aside">
        <section class="panel studio-progress">
          <div class="studio-progress-heading"><h2>Assessment progress</h2><strong>${state.scripts.length?Math.round(100*approved/state.scripts.length):0}%</strong></div>
          <progress aria-label="Scripts approved" value="${approved}" max="${state.scripts.length||1}"></progress>
          <p>${approved} of ${state.scripts.length} scripts approved</p>
          <a class="studio-text-link" href="#recent-scripts">Recent scripts ${icon('down')}</a>
        </section>
        ${publicDemo?`<section class="panel studio-quick-actions"><div class="studio-progress-heading"><h2>Switch demo role</h2>${icon('user')}</div><p>Switch roles to review, submit or approve the sample answers.</p>${demoSwitcher()}</section>`:canManage()?`<section class="panel studio-quick-actions"><h2>Quick actions</h2>${link('Publish Rubric','/rubrics','rubric',true)}${link('Upload Scripts','/upload','upload',true)}</section>`:''}
      </aside>
    </div>
    ${previewDialog(actions,teacher()?0:moderator()?2:1)}`, 'Dashboard');
}
function workflow(){
  const actions=moderator()?link('Moderation Queue','/moderation','shield',true)+link('Export Mark Sheet','/reports','download',true):teacher()?link('Export Mark Sheet','/reports','download',true):'';
  return actions?`<div class="form-actions">${actions}</div>`:'';
}
let rubricExam=routeParams.get('exam')||'',rubricQuestion=scopeFromUrl()??1;
function rubrics(){
  if(!rubricExam){
    try{
      [rubricExam,rubricQuestion]=JSON.parse(sessionStorage.getItem('rubric:'+state.tenant+':'+state.user))||['',1];
    }catch{}
  }
  const exam=state.exams.find(e=>e.id===rubricExam)||state.exams[0];
  if(!exam)return shell(heading('Rubrics','Create an exam to define its marking criteria.',link('Create Exam','/exams?create=1','plus')),'Rubrics');
  rubricExam=exam.id;
  if(!Number.isInteger(rubricQuestion)||rubricQuestion<0||rubricQuestion>exam.questions)rubricQuestion=1;
  const active=exam.rubricPointers?.[rubricQuestion];
  const inherited=rubricQuestion>0&&!active&&exam.rubricPointers?.[0];
  state.criteria=(rubricQuestion?exam.questionRubrics?.[rubricQuestion]:null)||exam.criteria||[];
  const max=exam.items?.[rubricQuestion-1]?.maximum;
  const mismatched=max!=null&&state.criteria.length>0&&sumMarks(state.criteria.map(c=>c.marks))!==Number(max);
  const editableCriteria=state.criteria.length?state.criteria:[{text:'',marks:max&&max<=100?max:1}];
  if(publicDemo)return shell(`${heading('Sample Rubrics','See how marks are distributed across the dataset questions.')}
    <div class="exam-grid">${exam.items.map(item=>`<article class="panel exam-card">
      <h2>Question ${item.question} · ${item.maximum} marks</h2><p lang="bn">${esc(item.description)}</p>
      <ul>${(exam.questionRubrics?.[item.question]||[]).map(criterion=>`<li>${esc(criterion.text)} · ${criterion.marks} marks</li>`).join('')}</ul>
    </article>`).join('')}</div>`,'Rubrics');
  const versions=(state.rubricHistory||[]).filter(r=>r.exam===exam.id&&(r.question===rubricQuestion||r.question===0));
  return shell(`${heading('Publish Rubric','Set criterion marks and evidence hints for each question.')}
    <section class="panel rubric-panel"><form id="rubric-form">
      <div class="form-grid">
        <label>Exam<select name="exam">${state.exams.map(e=>`<option value="${e.id}" ${e.id===rubricExam?'selected':''}>${esc(e.name)}</option>`).join('')}</select></label>
        <label>Question<select name="rubricQuestion"><option value="0" ${rubricQuestion===0?'selected':''}>Default for all questions</option>${Array.from({length:exam.questions},(_,i)=>`<option value="${i+1}" ${rubricQuestion===i+1?'selected':''}>Question ${i+1}</option>`).join('')}</select></label>
      </div>
      ${max!==undefined?`<p class="notice">${esc(exam.items[rubricQuestion-1].description)} · Question maximum ${max}</p>`:''}
      <p class="notice" role="status">${mismatched?'Update and publish the criterion marks to match this question maximum.':active?'Saved rubric · '+esc(active):inherited?'Using the exam default. Save to create a question-specific rubric.':'This rubric has no published version.'}</p>
      <div class="section-heading"><h2>Scoring Criteria</h2><span class="muted">Total <strong id="rubric-total">${sumMarks(editableCriteria.map(c=>c.marks))}</strong> marks</span></div>
      <div id="criteria">${editableCriteria.map(criterion).join('')}</div>
      <button type="button" class="text-button" data-action="add-criterion">${icon('plus')} Add Criterion</button>
      <div class="form-actions"><button class="button" type="submit">${icon('shield')} ${active?'Save Rubric Update':'Publish Signed Version'}</button>
        ${(active||inherited)?link('Upload for This Rubric','/upload?exam='+exam.id+'&rubric='+rubricQuestion,'upload',true):''}</div>
    </form></section>
    ${versions.length?`<section class="panel"><h2>Published Versions</h2><ul class="version-list">${versions.slice().reverse().map(r=>`<li><a href="/api/rubrics/${r.id}/signed">${esc(r.id)}</a> · ${esc(r.publishedAt?.replace('T',' ').slice(0,16)||'')}${exam.rubricPointers?.[r.question]===r.id?' · Current':''}</li>`).join('')}</ul></section>`:''}`,'Rubrics');
}
function criterion(c,i){
  return `<div class="criterion">
    <label>Criterion ${i+1}<input name="criterion" value="${esc(c.text)}" maxlength="300" required></label>
    <label>Maximum<input name="marks" type="number" min="0.01" max="100" step="0.01" value="${c.marks}" required></label>
    <label>Evidence hints<input name="hint" value="${esc(c.hint||'')}" maxlength="300" placeholder="Exact phrase or alternatives separated by |"></label>
    <button type="button" class="icon-button danger" data-action="delete-criterion" aria-label="Remove criterion">${icon('trash')}</button>
  </div>`;
}
async function loadLegacyPageCount(){
  const record=script();
  if(!record||record.pages||record.mime!=='application/pdf')return;
  const response=await fetch('/api/scripts/'+record.id+'/document-info',{cache:'no-store'});
  if(!response.ok)throw Error('Could not read the page count from the original PDF.');
  knownPageCounts.set(record.id,(await response.json()).pages);
  const draft=writable()?reviewDraft():null;
  render();
  if(draft&&writable())restoreDraft(draft);
}
function reviewControls(parent){
  if(writable())return '';
  if(!editable()){
    return `<p class="notice">${parent.status==='Approved'?'The marks have been approved.':'The marks are awaiting moderation.'}${moderator()&&parent.status==='Pending Moderation'?' <a href="/moderation">Open moderation</a>':''}</p>`;
  }
  if(!teacher())return '<p class="notice">The assigned marker can run OCR and submit marks for moderation.</p>';
  const demoMarker=isolatedDemoWorkspace?'marker@demo.local':'marker@school.local';
  const demoAssignment=parent.marker===demoMarker||(!isolatedDemoWorkspace&&!Object.hasOwn(parent,'marker')&&!Object.hasOwn(parent,'tenant'));
  const switchToMarker=localDemoEnabled&&demoAssignment;
  return `<div class="review-access"><p><strong>Teacher view</strong>${parent.marker?' · '+esc(parent.marker):''}</p>
    <div class="review-controls">
      ${switchToMarker?`<form id="demo-login-form" action="/login" method="post">
        ${csrfField()}<input type="hidden" name="reviewScript" value="${esc(parent.id)}">
        <button class="button" type="submit" name="demoRole" value="MARKER">${icon('arrow')} Open as Demo Marker</button>
      </form>`:''}
      ${canManage()?`<button class="button secondary" data-assignment="${esc(parent.id)}">Assign Script</button>`:''}
      ${canManage()&&canRebind(parent)?`<button class="button secondary" data-binding="${esc(parent.id)}">Change Exam / Rubric</button>`:''}
    </div></div>`;
}
function review(){
  const parent=script();
  const item=answer();
  if(!parent)return shell(heading(currentScript?'Script unavailable':'No answer scripts yet',currentScript?'Check the script reference and your assignment.':'Your available answer scripts will appear here.',canManage()?link('Upload Scripts','/upload'+(routeParams.has('exam')?'?exam='+encodeURIComponent(routeParams.get('exam')):''),'upload'):link('View Scripts','/scripts','file')),'Scripts');
  const s={...parent,...item};
  const regions=item.regions||(item.region?[item.region]:[]);
  const shownPage=viewerPage??item.ocrJob?.sourceSpans?.[0]?.source.page??s.page??1;
  const pages=pageCount(parent);
  const assessing=activeStatus(jobFor(parent)?.state);
  const regionOcr=hasRegionOcr(parent);
  state.criteria=item.criteria||[];
  const score=item.score??'';
  return shell(`<div class="review-heading"><a class="icon-button" href="/scripts" aria-label="Back to scripts">${icon('back')}</a><h1>Review &amp; Assess Answer</h1>
    <div>${esc(parent.candidateToken||parent.id)} <span class="divider">|</span> ${parent.rubricScope===0?'Default rubric · Entire script':`Question <strong>${item.examQuestion||question}${parent.rubricScope>0?'':' / '+(parent.answers?.length||1)}</strong>`} · ${examName(parent.exam)}</div>
    <button class="icon-button" data-action="prev-question" aria-label="Previous question" ${question<=1?'disabled':''}>${icon('back')}</button>
    <button class="icon-button" data-action="next-question" aria-label="Next question" ${question>=(parent.answers?.length||1)?'disabled':''}>${icon('chevron')}</button></div>
    ${publicDemo&&writable()?'<p class="notice">This sample includes a reference transcription. Use exact excerpts from it as evidence for each criterion you award marks to.</p>':''}
    ${reviewControls(parent)}
    <div class="review-jumps" role="group" aria-label="Review sections">
      <a href="#original-answer">${icon('file')} Original answer</a>
      <a href="#marking-workspace">${icon('edit')} Transcription &amp; marks</a>
    </div>
    <section class="panel workbench"><div class="document" id="original-answer" tabindex="-1">
      <div class="viewer-heading"><h2>${icon('file')} Original answer</h2></div>
      <div class="viewer-toolbar">
      <button class="icon-button" data-action="prev-page" aria-label="Previous Page" ${shownPage<=1?'disabled':''}>${icon('back')}</button>
      <label>Page <input id="viewer-page" type="number" min="1" max="${pages}" value="${shownPage}"></label>
      <span class="muted">of ${parent.pages||knownPageCounts.get(parent.id)||(parent.mime==='application/pdf'?'…':1)}</span>
      <button class="icon-button" data-action="next-page" aria-label="Next Page" ${shownPage>=pages?'disabled':''}>${icon('chevron')}</button>
      <button class="icon-button" data-action="expand" aria-label="Expand answer">${icon('expand')}</button></div>
      <div class="paper-scroll"><div class="evidence-page"><img id="review-image" class="original-image" data-page-url="/api/scripts/${parent.id}/pages/${shownPage}" alt="Original handwritten answer page"><div class="evidence-highlight" aria-hidden="true" hidden></div></div></div>
      <a class="sample-caption" href="/api/scripts/${parent.id}/document" target="_blank" rel="noopener">Download original document</a>
      ${regions.length?`<div class="document-tools">${regions.map((r,i)=>`<button class="button secondary" data-region="${i}">Region ${i+1} · Page ${r.page}</button>`).join('')}</div>`:''}
      ${canSegment()?`<div class="document-tools review-document-actions">
        ${btn('Add Answer Region','select-region','expand',true)}
        ${writable()&&regions.length?`<button class="button secondary" data-action="run-ocr" ${assessing||activeStatus(item.ocrJob?.status)?'disabled':''}>${icon('file')} Run Region OCR</button>`:''}
        ${writable()?`<button class="button" data-action="assess-script" ${assessing||regionOcr?'disabled':''}>${icon('layers')} Auto OCR &amp; Assess</button>`:''}
      </div>`:''}
      ${assessmentJobPanel(parent)}
    </div><div class="review-main" id="marking-workspace" tabindex="-1"><div class="transcription">
      <div class="tabs" role="tablist">${['OCR Text','Script OCR','Rubric & Score','History'].map(t=>`<button role="tab" aria-selected="${tab===t}" class="${tab===t?'active':''}" data-tab="${t}">${t}</button>`).join('')}</div>
      ${tab==='OCR Text'?`<div class="section-heading"><h2>Answer Transcription</h2>${icon('edit')}</div>`:''}
      <textarea id="ocr-text" lang="bn" aria-label="Verified transcription" ${tab==='OCR Text'?'':'hidden'} placeholder="Verify against the original handwriting">${esc(s.ocr||'')}</textarea>
      <div id="tab-content">
        ${tab==='OCR Text'?`${ocrPanel(s)}${suggestionPanel(item)}`:tab==='History'?historyPanel(parent):tab==='Script OCR'?scriptOcrPanel(parent, shownPage):`<h3>Rubric &amp; Score</h3>
          ${item.scoringMode==='CRITERIA'?'':state.criteria.map(c=>`<div class="evidence">${esc(c.text)}<strong>${c.marks} marks</strong></div>`).join('')}
          ${item.rubricVersion?.startsWith('RUB-')?`<p><a href="/api/rubrics/${item.rubricVersion}/signed">Download the signed rubric used for this answer</a></p>`:''}${suggestionPanel(item)}`}
      </div>
    </div><section class="decision" ${['Script OCR','History'].includes(tab)?'hidden':''}>
      <div class="section-heading"><h2>Marker's Decision</h2>${badge(parent.status)}</div>
      <form id="review-form">
        <label class="review-score">Question score<div class="score-input"><input id="final-score" ${s.scoringMode==='CRITERIA'?'readonly':''} type="number" step="0.01" min="0" max="${total()}" value="${score}"><span>/ ${total()}</span></div></label>
        ${criterionMarking(item)}
        <label class="review-evidence-page">Evidence page<input id="answer-page" type="number" min="1" max="${pages}" value="${s.page||1}"></label>
        <label class="check-label"><input id="manual-review" type="checkbox" ${s.manualReview?'checked':''}> Mark manually from the original</label>
        <label>Remarks<textarea id="remarks" lang="bn" maxlength="2000">${esc(s.remarks||'')}</textarea></label>
        <p class="small muted">Explain manual review and changes to suggested marks in Remarks.</p>
      </form>
      ${writable()?`<p id="review-feedback" class="form-feedback" role="alert" hidden></p>
        <div class="review-actions">${btn('Save Question','save-draft','save',true)}${btn('Submit All Questions','submit-review','arrow')}</div>`:''}
    </section></div>
    </section>${workflow()}`,'Scripts');
}
function historyPanel(parent){
  const rows=parent.history||[];
  return `<h3>Review History</h3>${rows.length?rows.map(h=>`<div class="history-item">${icon('check')}<div>${esc(h.action)}<small>${esc(h.time)} · ${esc(h.user||'')}</small><small>Score ${h.score??'—'} · ${esc(h.answers?.map(a=>`Q${a.question} ${a.score??'—'}/${a.maximum}`).join(' · ')||'')}</small></div></div>`).join(''):'<p class="muted">No saved revisions yet.</p>'}`;
}
function scriptOcrPanel(parent, shownPage){
  if(publicDemo)return '<p>This sample includes a reference transcription in the OCR Text tab.</p>';
  const pages=parent.automationPages||[];
  return pages.length?`<h3>Extracted Script Pages</h3><p>Use the page text to check which answer it belongs to.</p>
    ${pages.map(page=>`<details class="ocr-panel" data-ocr-page="${page.page}" ${page.page===shownPage?'open':''}><summary>Page ${page.page} · ${page.text?'OCR available':'Needs manual review'}</summary>
      ${ocrConfidenceLabel(page)}${page.text?`<textarea readonly lang="bn" aria-label="Page ${page.page} OCR text">${esc(page.text)}</textarea>`:''}
      <div class="document-tools"><button class="button secondary" data-source-page="${page.page}">View Page ${page.page}</button>
      ${writable()&&page.text?`<button class="button secondary" data-copy-page="${page.page}">Append to Current Answer</button>`:''}</div></details>`).join('')}`
    :'<p>Page transcriptions appear here as Auto OCR &amp; Assess processes the script.</p>';
}
function suggestionPanel(item){
  if(publicDemo)return '';
  const result=item.suggestion;
  return `<section class="suggestion"><h3>Rubric Suggestions</h3>
    ${result?`<p>${badge(result.status==='ADVISORY'?(result.provisional?'Provisional OCR suggestions':'Advisory only'):'Needs marker review')}</p>
    <ul class="suggestion-list">${result.criteria.map(row=>`<li><strong>${esc(row.label)}</strong>${row.score!==undefined?` · ${row.score} suggested marks
      <blockquote lang="bn">${esc(row.evidence)}</blockquote><button class="text-button" data-source-page="${row.source.page}" data-evidence-criterion="${row.criterion}">View original page ${row.source.page}</button>${ocrConfidenceLabel(row)}`:' · No suggestion'}
      <p class="small">${esc(row.rationale)}</p></li>`).join('')}</ul>`:'<p>Run automatic assessment or save verified text to generate suggestions.</p>'}
    ${writable()?btn('Generate Suggestions','suggestion','rubric',true):''}
    ${writable()&&result?.status==='ADVISORY'&&item.scoringMode==='CRITERIA'?btn('Use Matched Suggestions','apply-suggestions','rubric',true):''}</section>`;
}
function exams(){
  return shell(`${heading('Exams',publicDemo?'Browse the sample assessment.':'Organize examinations and their assessment criteria.',canManage()?btn('Create Exam','create-exam','plus'):'')}
    <div class="exam-grid">${state.exams.map(e=>`<article class="panel exam-card">
      <span class="stat-icon lavender">${icon('file')}</span><h2 lang="bn">${esc(e.name)}</h2>
      <p>${esc(e.subject)} · ${e.questions} questions</p><p class="muted">${esc(e.date)}</p>
      <div class="form-actions">
        ${canManage()?`<button class="button secondary" data-edit-exam="${e.id}">Edit Exam</button>`:''}
        ${link(publicDemo?'View Rubrics':'Set Rubric','/rubrics?exam='+e.id,'rubric',true)}
        ${canManage()?link('Upload','/upload?exam='+e.id,'upload',true):''}
        ${link('View Scripts','/scripts?exam='+e.id,'file')}
      </div></article>`).join('')}</div>`,'Exams');
}
function scripts(){return shell(`${heading('Answer Scripts',publicDemo?'Review the practice scripts and follow them through assessment.':'Upload, review and follow each script through assessment.',canManage()?link('Upload Scripts','/upload'+(routeParams.has('exam')?'?exam='+encodeURIComponent(routeParams.get('exam')):''),'upload'):'')}<section class="panel"><div class="filters"><label class="search-label">Search scripts<input id="search" type="search" placeholder="Search by script ID or candidate token"></label><label>Status<select id="status-filter"><option value="">All statuses</option>${['To Review','In Review','Pending Moderation','Approved','Appeal Review'].map(s=>`<option ${routeParams.get('status')===s?'selected':''}>${s}</option>`).join('')}</select></label></div><div id="script-table">${table(filteredScripts())}</div></section>`,'Scripts')}
function filteredScripts(){
  const exam=routeParams.get('exam');
  const status=$('#status-filter')?.value??routeParams.get('status');
  const query=($('#search')?.value||'').toLowerCase();
  return state.scripts.filter(record=>(!exam||record.exam===exam)&&(!status||record.status===status)&&
    [record.id,record.candidateToken||''].some(value=>value.toLowerCase().includes(query)));
}
function assigneeSelect(role,value=''){
  const choices=(state.assignees||[]).filter(a=>a.role===role.toUpperCase());
  return `<label>${role}<select name="${role.toLowerCase()}" required><option value="">Select ${role.toLowerCase()}</option>
    ${choices.map(a=>`<option value="${esc(a.email)}" ${a.email===value||!value&&choices.length===1?'selected':''}>${esc(a.email)}</option>`).join('')}</select></label>`;
}
function examPicker(id,selected){
  return `<label>Exam<select id="${id}" name="exam" required>
    <option value="">Select exam</option>${state.exams.map(e=>`<option value="${e.id}" ${e.id===selected?'selected':''}>${esc(e.name)}${e.reference?' · '+esc(e.reference):''}</option>`).join('')}</select></label>`;
}
function rubricOptions(examId,selected){
  const exam=state.exams.find(e=>e.id===examId);
  if(!exam)return '<option value="">Select the exam first</option>';
  const pointers=exam.rubricPointers||{};
  const versionFor=q=>{
    const specific=exam.questionRubrics?.[q];
    const maximum=exam.items?.[q-1]?.maximum;
    const criteria=specific||exam.criteria||[];
    const version=pointers[q]||(!specific&&pointers[0]);
    return maximum==null||sumMarks(criteria.map(criterion=>criterion.marks))===Number(maximum) ? version : null;
  };
  const options=[];
  if(Array.from({length:exam.questions},(_,i)=>versionFor(i+1)).every(Boolean))
    options.push({scope:'all',label:'Whole exam · all question rubrics'});
  if(pointers[0])options.push({scope:'0',label:'Default rubric only',version:pointers[0]});
  for(let q=1;q<=exam.questions;q++){
    const version=versionFor(q);
    if(version)options.push({scope:String(q),label:`Question ${q} only${exam.items?.[q-1]?.description?' · '+exam.items[q-1].description:''}`,version});
  }
  return `<option value="">${options.length?'Select a published rubric':'Publish a rubric for this exam first'}</option>`+
    options.map(option=>`<option value="${option.scope}" data-version="${option.version||''}"
      ${String(selected)===option.scope?'selected':''}>${esc(option.label)}</option>`).join('');
}
function rubricPicker(exam,selected){
  return `<label>Assessment rubric<select name="rubricScope" required>${rubricOptions(exam,selected)}</select></label>`;
}
function bindingPayload(form){
  const option=form.elements.rubricScope.selectedOptions[0];
  if(!option?.value)throw Error('Select a published rubric for the chosen exam.');
  return {exam:form.elements.exam.value,rubricQuestion:option.value==='all'?null:Number(option.value),
    rubricVersion:option.dataset.version||null};
}
function upload(){
  if(publicDemo)return shell(heading('Sample Answer Scripts','Practice with the published sample sheets.',link('Browse Dataset','/dataset','layers')),'Scripts');
  const selected=routeParams.get('exam')||'';
  return shell(`${heading('Upload Answer Scripts','Choose the exam and the published rubric that will be used for these files.')}
    <section class="panel narrow"><form id="upload-form">${examPicker('upload-exam',selected)}${rubricPicker(selected,scopeFromUrl())}
      <div class="form-grid">${assigneeSelect('Marker')}${assigneeSelect('Moderator')}</div>
      <label class="dropzone" id="dropzone">${icon('upload')}<strong>Drop answer scripts here or browse</strong><span class="muted">PDF, JPG or PNG · Up to 20 MB per file</span>
      <input id="files" type="file" accept=".pdf,.jpg,.jpeg,.png" multiple required></label>
      <div id="file-list"></div><p class="notice">Use candidate codes and remove student names from the scans.</p>
      <div class="form-actions">${link('Cancel','/scripts','',true)}<button class="button" type="submit">${icon('upload')} Upload Scripts</button></div>
    </form></section>`,'Scripts');
}
function changeBinding(id){
  const selected=state.scripts.find(script=>script.id===id);
  const modal=$('#modal');
  const scope=selected.rubricScope??-1;
  modal.innerHTML=`<form id="binding-form" data-script="${id}"><h2>Change Exam or Rubric</h2>
    <p>Saved OCR drafts and regions will be cleared so the script can be assessed against the selected rubric.</p>
    ${examPicker('binding-exam',selected.exam)}${rubricPicker(selected.exam,scope===-1?'all':scope)}
    <div class="form-actions"><button type="button" class="button secondary" data-action="close-modal">Cancel</button>
    <button class="button">Save Exam and Rubric</button></div></form>`;
  modal.showModal();
}
function assignment(id){
  const selected=state.scripts.find(s=>s.id===id);
  const modal=$('#modal');
  modal.innerHTML=`<form id="assignment-form" data-script="${id}"><h2>Assign Script</h2>
    <p>${esc(selected.candidateToken||id)}</p>${assigneeSelect('Marker',selected.marker)}${assigneeSelect('Moderator',selected.moderator)}
    <div class="form-actions"><button type="button" class="button secondary" data-action="close-modal">Cancel</button>
    <button class="button">Save Assignment</button></div></form>`;
  modal.showModal();
}
function moderation(){const pending=state.scripts.filter(s=>s.status==='Pending Moderation');return shell(`${heading('Moderation & Approval','Review submitted marks before approving the final result.')}<section class="panel">${pending.length?pending.map(s=>`<article class="moderation-row"><div><h2>${s.id}</h2><p>${examName(s.exam)} · Reviewed score: ${s.score} / ${s.maximum}</p><p>${esc(s.remarks)}</p></div>${link('Inspect Answer','/review?script='+s.id,'eye',true)}${state.role==='MODERATOR'?`<button class="button secondary" data-return="${s.id}">Return for Correction</button><button class="button" data-approve="${s.id}">${icon('shield')} Approve Final Marks</button>`:''}</article>`).join(''):'<div class="empty">'+icon('shield')+'<h2>No marks awaiting approval</h2><p>Submit a reviewed answer to see it here.</p>'+link('Review Answers','/review','rubric')+'</div>'}</section><p class="notice">Approval requires the moderator account. Submitted revisions are preserved and approved marks cannot be edited.</p>`,'Moderation')}
let reportExam=routeParams.get('exam')||'';
function reports(){
  const approved=state.scripts.filter(row=>(!reportExam||row.exam===reportExam)&&(row.status==='Approved'||row.approvedSnapshot));
  const signed=approved.some(row=>(row.approvedSnapshot||row).seal);
  const actions=`<div class="export-actions">${teacher()?link('Audit Log','/audit','file',true):''}
    <button class="button secondary" data-action="export" ${approved.length?'':'disabled'}>CSV</button>
    <button class="button secondary" data-action="export-pdf" ${approved.length?'':'disabled'}>PDF</button>
    <button class="button" data-action="export-signed" ${signed?'':'disabled'}>${icon('download')} Signed Bundle</button></div>`;
  return shell(`${heading('Reports & Export','Download approved marks for the selected exam.',actions)}
    <section class="panel"><div class="form-grid">
    <label><span id="report-exam-label">Examination</span><select id="report-exam" aria-labelledby="report-exam-label"><option value="">All examinations</option>
      ${state.exams.map(exam=>`<option value="${esc(exam.id)}" ${reportExam===exam.id?'selected':''}>${esc(exam.name)}</option>`).join('')}</select></label>
    </div><div class="section-heading"><h2>Approved Mark Sheet</h2>${moderator()?link('Moderation Queue','/moderation','shield',true):''}</div>
    ${table(approved)}
    ${approved.some(row=>!(row.approvedSnapshot||row).seal)?'<p class="small muted">Legacy approvals without a signature are available in CSV and PDF.</p>':''}
    <div class="appeals-list">${approved.map(s=>`<article class="moderation-row"><div><h3>${esc(s.candidateToken||s.id)}</h3>
      <p>Approved score: ${s.approvedSnapshot?.score??s.score} / ${s.approvedSnapshot?.maximum??s.maximum}</p>
      ${(s.appeals||[]).map(a=>`<p class="small">Appeal ${esc(a.status)} · ${esc(a.reason)} ${a.decisionReason?'· '+esc(a.decisionReason):''}</p>`).join('')}</div>
      ${!publicDemo&&s.status==='Approved'&&(teacher()||moderator())?`<button class="button secondary" data-appeal="${s.id}">Open Appeal</button>`:''}
      ${moderator()&&s.activeAppeal?`<button class="button secondary" data-uphold="${s.id}">Uphold Prior Decision</button>`:''}</article>`).join('')}</div></section>`,'Reports');
}
async function downloadReport(extension){
  const suffix=reportExam?'?'+new URLSearchParams({exam:reportExam}):'';
  const response=await fetch('/api/exports/marks.'+extension+suffix,{cache:'no-store'});
  if(!response.ok){
    const error=await response.json().catch(()=>null);
    throw Error(error?.message||'The report could not be downloaded.');
  }
  const url=URL.createObjectURL(await response.blob());
  const download=document.createElement('a');
  download.href=url;
  download.download='approved-mark-sheet.'+extension;
  download.click();
  setTimeout(()=>URL.revokeObjectURL(url),1000);
}
const auditBatch=50;
const auditOffset=Math.max(0, Math.floor(Number(routeParams.get('offset')))||0);
let auditRows=null;
let auditError='';
function auditPage(){
  const rows=auditRows?.slice(0,auditBatch);
  return shell(`${heading('Audit Log','Review changes to exams, rubrics, scripts and approvals.',link('Reports','/reports','back',true))}
    <section class="panel">${auditError?`<p role="alert" class="notice">${esc(auditError)}</p>`:!rows?'<p role="status">Loading audit events…</p>':!rows.length?'<p>No events on this page.</p>':`<div class="table-wrap"><table>
    <thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Object</th><th>Revision</th><th>Version</th></tr></thead>
    <tbody>${rows.map(event=>`<tr><td>${esc(event.time)}</td><td>${esc(event.actor)}</td><td>${esc(String(event.action).replaceAll('_',' '))}</td><td>${esc(event.object)}</td><td>${esc(event.revision||'—')}</td><td>${esc(event.version)}</td></tr>`).join('')}</tbody></table></div>`}
    <div class="form-actions">${auditOffset?link('Previous Events','/audit?offset='+Math.max(0,auditOffset-auditBatch),'back',true):''}
    ${auditRows?.length>auditBatch?link('Older Events','/audit?offset='+(auditOffset+auditBatch),'arrow',true):''}</div></section>`,'Reports');
}
async function loadAudit(){
  const response=await fetch('/api/audit?'+new URLSearchParams({offset:auditOffset,limit:auditBatch+1}),{cache:'no-store'});
  if(response.ok)auditRows=await response.json();
  else auditError='Could not load the audit events.';
  render();
}
function verifyPage(){
  if(publicDemo)return shell(heading('Signed Reports','Approve a sample as Moderator to download your signed demo report.',link('Switch Demo Role','/profile','user')),'');
  return shell(`${heading('Verify Signed Artifact','Check a signed rubric or approved mark sheet against your institution’s trusted keys.')}
    <section class="panel narrow"><form id="verify-form"><label>Signed ZIP bundle<input name="file" type="file" accept=".zip,application/zip" required></label>
    <div class="form-actions"><button class="button">${icon('shield')} Verify Bundle</button></div>
    <p id="verify-result" role="status"></p></form></section>`,'Verify');
}
const demoRoles=[
  ['TEACHER','Teacher','rubric','Browse exams and rubrics'],
  ['MARKER','Marker','edit','Score sample answers'],
  ['MODERATOR','Moderator','shield','Approve submitted marks']
];
function demoSwitcher(){
  return `<form id="demo-login-form" class="demo-switcher" action="/login" method="post" aria-label="Switch demo role">
    ${csrfField()}
    ${demoRoles.filter(([role])=>role!==state.role).map(([role,label])=>`<button class="button secondary" name="demoRole" value="${role}">Switch to ${label}</button>`).join('')}
  </form>`;
}
function login(){
  const accountLogin = `
      <form id="login-form" action="/login" method="post">
        ${csrfField()}
        <label for="login-email">Email address</label>
        <div class="input-icon">
          ${icon('mail')}
          <input id="login-email" name="username" type="email" autocomplete="username" autocapitalize="none" spellcheck="false" required>
        </div>
        <label for="password">Password</label>
        <div class="input-icon">
          ${icon('lock')}
          <input id="password" name="password" type="password" autocomplete="current-password" minlength="4" required>
          <button type="button" class="icon-button" data-action="toggle-password" aria-controls="password" aria-label="Show password">${icon('eye')}</button>
        </div>
        ${authenticatorEnabled ? `<label for="login-otp">Authenticator code (if assigned)</label>
        <input id="login-otp" name="otp" autocomplete="one-time-code" inputmode="numeric" pattern="[0-9]{6}" maxlength="6">` : ''}
        <button class="button" type="submit">Sign In ${icon('arrow')}</button>
      </form>`;
  return `<div class="studio-entry">
    <header class="studio-public-header">${brand('/login')}${publicDemo?link('Dataset','/dataset','layers',true):''}</header>
    <main class="login-page studio-login">
      <section class="studio-login-showcase" aria-labelledby="login-intro-title">
        <h1 id="login-intro-title">Bangla answer assessment</h1>
        <p>Review answer sheets, apply rubrics and approve marks in one workspace.</p>
        <div class="studio-login-art">
          <div class="studio-login-sheet">
            <div class="studio-sheet-top"><span>${icon('file')} Answer script</span><span>Sample</span></div>
            <img src="/samples/photosynthesis.png" width="900" height="560" alt="Sample Bangla science answer sheet">
          </div>
          <div class="studio-login-annotation"><span>${icon('shield')}</span>Rubric-based marking</div>
        </div>
        ${previewButton()}
      </section>
    <section class="login-card" id="account-sign-in" tabindex="-1">
      <h1>${publicDemo?'Try the assessment demo':'Sign In'}</h1>
      <p>${publicDemo?'Work through a sample assessment as Teacher, Marker, or Moderator. Progress resets when you sign out or your session expires.':'Access your academic assessment account.'}</p>
      ${publicDemo?'':accountLogin}
      ${localDemoEnabled ? `
        <section class="login-demo" aria-labelledby="demo-title">
          <h2 id="demo-title">${publicDemo?'Choose a role':'Try the demo'}</h2>
          ${publicDemo?'':`<p>${isolatedDemoWorkspace ? 'Choose a role in the shared test workspace.' : 'Choose a role for local testing.'}</p>`}
          <form id="demo-login-form" class="login-demo-roles" action="/login" method="post">
            ${csrfField()}
            ${demoRoles.map(([role,label,glyph,task])=>`
              <button class="button secondary demo-role" type="submit" name="demoRole" value="${role}" aria-label="Demo ${label}" aria-describedby="demo-detail-${role}">
                <span class="studio-role-icon">${icon(glyph)}</span><span><strong>Demo ${label}</strong><small id="demo-detail-${role}">${publicDemo?task:role.toLowerCase()+'@'+(isolatedDemoWorkspace?'demo':'school')+'.local'}</small></span>${icon('arrow')}
              </button>`).join('')}
          </form>
        </section>` : ''}
      ${publicDemo?'':'<button class="text-button" data-action="forgot">Forgot password?</button>'}
      ${publicDemo?'':`<p class="small muted">Build ${release}</p>`}
    </section>
    </main>
    ${previewDialog()}
  </div>`;
}
function profile(){return shell(`${heading('Your Profile','Manage your assessment workspace.')}<section class="panel narrow"><div class="studio-profile-avatar" aria-hidden="true">${roleName()[0]}</div><h2>${esc(state.user||"School account")}</h2><p class="muted">${esc(state.role||"")} · Academic assessment workspace</p>${publicDemo?demoSwitcher():''}<div class="form-actions">${btn(publicDemo?'Sign Out and Reset':'Sign Out','logout','',true)}</div></section>`,'')}
function render(){
  const path=location.pathname;
  const previousPage=path==='/review'?$('#review-image'):null;
  const previousScroll=previousPage?.closest('.paper-scroll').scrollTop||0;
  $('#app').innerHTML=({'/login':login,'/rubrics':rubrics,'/review':review,'/exams':exams,'/scripts':scripts,'/upload':upload,'/moderation':moderation,'/reports':reports,'/audit':auditPage,'/profile':profile,'/verify':verifyPage}[path]||dashboard)();
  hasRendered=true;
  document.title=(`${path.slice(1)||'Dashboard'} · Answer Assessment Assistant`);
  if(path!=='/review')return;
  const page=$('#review-image');
  if(page){
    if(previousPage?.getAttribute('src')===page.dataset.pageUrl&&previousPage.naturalWidth>0){
      page.replaceWith(previousPage);
      previousPage.closest('.paper-scroll').scrollTop=previousScroll;
    }else page.src=page.dataset.pageUrl;
    paintEvidence();
  }
  if(!writable())document.querySelectorAll('#review-form input,#review-form textarea,#review-form select,#ocr-text').forEach(el=>el.disabled=true);
}
async function api(path,body,extraHeaders={}){
  const form=body instanceof FormData;
  const payload=form?body:JSON.stringify({...body,version:state.version});
  const csrfResponse=await fetch('/api/csrf');
  if(csrfResponse.status===401)throw Error('Your session expired. Sign in again before retrying.');
  if(!csrfResponse.ok)throw Error('Could not start the request. Try again.');
  const c=await csrfResponse.json();
  const headers={[c.headerName]:c.token,...extraHeaders};
  if(!form)headers['Content-Type']='application/json';
  const r=await fetch('/api'+path,{method:'POST',headers,body:payload});
  if(!r.ok){
    let data;
    try{data=await r.json()}catch{}
    const error=Error(data?.message||(r.status===409?'This record changed while you were working. Refresh its status and try again.':`Request failed (${r.status}).`));
    error.status=r.status;
    throw error;
  }
  return r.json();
}
function reasonDialog(id,action){const m=$('#modal');m.innerHTML=`<form id="reason-form" data-script="${esc(id)}" data-endpoint="${action}"><h2>${action==='appeals'?'Open an Appeal':action==='appeals/resolve'?'Uphold Prior Approval':'Return for Correction'}</h2><label>Reason<textarea name="reason" required maxlength="2000"></textarea></label><div class="form-actions"><button type="button" class="button secondary" data-action="close-modal">Cancel</button><button class="button">Confirm</button></div></form>`;m.showModal()}
async function refresh(preserveDraft=false){
  const response=await fetch('/api/workspace',{cache:'no-store'});
  if(response.status===401){location.href='/login';return}
  if(!response.ok)throw Error('Cannot load workspace. Check the database connection.');
  const latest=await response.json();
  if(latest.version<state.version)return;
  const draft=preserveDraft&&writable()&&$('#review-form')?reviewDraft():null;
  const previousRegions=draft?.awards?evidenceRegions(answer()):[];
  state=latest;
  render();
  if(draft&&writable()){
    const available=evidenceRegions(answer());
    draft.awards?.forEach(award=>{
      const index=available.findIndex(region=>sameRegion(region,previousRegions[award.region]));
      award.region=index<0?null:index;
    });
    restoreDraft(draft);
  }
}
function reviewDraft(){
  return {question,page:Number($('#answer-page').value),ocr:$('#ocr-text').value,remarks:$('#remarks').value,
    score:$('#final-score').value===''?null:Number($('#final-score').value),
    awards:answer().scoringMode==='CRITERIA'?captureAwards():null,manualReview:$('#manual-review').checked};
}
async function saveReview(submit,notice=true){
  $('#review-feedback').hidden=true;
  if(!$('#review-form').reportValidity())throw Error('Check the evidence page and the criterion marks.');
  const body=reviewDraft();
  if(submit&&body.score===null)throw Error('Enter the question score before submitting.');
  if(body.score!==null&&evidenceRegions(answer()).length>1&&body.awards?.some(award=>award.marks>0&&award.region===null))
    throw Error('Choose a source region for each criterion with positive marks.');
  try{
    await api('/scripts/'+script().id+'/review',{...body,submit});
  }catch(error){
    if(error.status!==409)throw error;
    await refresh(true);
    if(!writable())throw Error('The script status changed. Refresh the review before retrying.');
    throw Error('The script changed while you were marking. Your draft is still here. Check the sources and try saving again.');
  }
  await refresh(!submit);
  if(notice)toast(submit?'Submitted for moderation.':'Question draft saved.');
}
function createExam(exam=null){
  const modal=$('#modal');
  modal.innerHTML=`<form id="exam-form" data-exam="${exam?.id||''}"><div class="section-heading"><h2>${exam?'Edit Exam':'Create Exam'}</h2>
    <button type="button" class="icon-button" data-action="close-modal" aria-label="Close">×</button></div>
    <label>Exam name<input name="name" placeholder="বাংলা পরীক্ষা" required maxlength="120"></label>
    <div class="form-grid"><label>Subject<input name="subject" required maxlength="80"></label><label>Exam reference<input name="reference" pattern="[A-Za-z0-9][A-Za-z0-9_\\-]{0,63}" required placeholder="BAN-08"></label></div>
    <div class="form-grid"><label>Questions<input id="exam-questions" name="questions" type="number" min="1" max="100" value="1" required></label>
    <label>Exam date<input name="date" type="date" required></label></div><div id="exam-items"></div>
    <div class="form-actions"><button type="button" class="button secondary" data-action="close-modal">Cancel</button>
    <button class="button">${exam?'Save Exam Update':'Create Exam'}</button></div></form>`;
  const fields=$('#exam-form').elements;
  for(const name of ['name','subject','reference','questions','date']){
    if(exam)fields[name].value=exam[name]??(name==='reference'?exam.id:'');
  }
  showExamItems();
  if(exam&&!exam.items?.length){
    [...$('#exam-items').children].forEach((row,index)=>{
      const criteria=exam.questionRubrics?.[index+1]||exam.criteria;
      row.querySelector('[name=description]').value=criteria?.[0]?.text||('Question '+(index+1));
      if(criteria?.length)row.querySelector('[name=maximum]').value=sumMarks(criteria.map(item=>item.marks));
    });
  }
  if(exam?.items)exam.items.forEach((item,index)=>{
    const row=$('#exam-items').children[index];
    if(!row)return;
    row.querySelector('[name=description]').value=item.description;
    row.querySelector('[name=maximum]').value=item.maximum;
  });
  modal.showModal();
}
function showExamItems(){
  const list=$('#exam-items');
  const count=Number($('#exam-questions').value);
  if(!Number.isInteger(count)||count<1||count>100)return;
  while(list.children.length>count)list.lastElementChild.remove();
  for(let i=list.children.length;i<count;i++)list.insertAdjacentHTML('beforeend',`<div class="form-grid item-fields">
    <label>Question ${i+1} description<input name="description" maxlength="1000" required></label>
    <label>Maximum marks<input name="maximum" type="number" min="0.01" max="3000" step="0.01" value="10" required></label></div>`);
}
const assessmentJobs=new Map();
const activeStatus=status=>['PENDING','RUNNING'].includes(status);
const hasRegionOcr=parent=>(parent.answers||[parent]).some(item=>activeStatus(item.ocrJob?.status));
const jobFor=parent=>assessmentJobs.get(parent.id)||state.jobs?.findLast(job=>job.script_id===parent.id);
let pollTimer;
function scheduleReviewPoll(){
  clearTimeout(pollTimer);
  if(location.pathname!=='/review'||!script())return;
  if(!activeStatus(jobFor(script())?.state)&&!hasRegionOcr(script()))return;
  pollTimer=setTimeout(async()=>{
    if($('#modal').open||document.activeElement?.matches('textarea,input,select')){scheduleReviewPoll();return}
    try{
      if(activeStatus(jobFor(script())?.state))await refreshJob(true);
      else await refresh(true);
    }catch(error){toast(error.message)}
    finally{scheduleReviewPoll()}
  },2500);
}
function paintEvidence(){
  const highlight=$('.evidence-highlight');
  if(!highlight)return;
  const region=highlightedEvidence;
  highlight.hidden=!region||Number(region.page)!==Number($('#viewer-page').value);
  if(highlight.hidden)return;
  for(const [property,field] of [['left','x'],['top','y'],['width','width'],['height','height']]){
    highlight.style[property]=Number(region[field])*100+'%';
  }
}
function showPage(page, evidence=null){
  const max=Number($('#viewer-page').max);
  if(!Number.isInteger(page)||page<1||page>max)return;
  viewerPage=page;
  highlightedEvidence=evidence;
  $('#viewer-page').value=page;
  const image=$('#review-image'), url='/api/scripts/'+script().id+'/pages/'+page;
  const reveal=()=>{
    if(!image.isConnected||highlightedEvidence!==evidence)return;
    paintEvidence();
    const viewer=$('.paper-scroll');
    viewer.scrollTop=evidence?Math.max(0,image.clientHeight*Number(evidence.y)-viewer.clientHeight/4):0;
    if(evidence)viewer.closest('.document').scrollIntoView({block:'nearest'});
  };
  if(image.getAttribute('src')===url&&image.complete)reveal();
  else {
    $('.evidence-highlight').hidden=true;
    image.addEventListener('load',reveal,{once:true});
    image.src=url;
  }
  const pageText=$('[data-ocr-page="'+page+'"]');
  if(pageText)pageText.open=true;
  $('[data-action=prev-page]').disabled=page<=1;
  $('[data-action=next-page]').disabled=page>=max;
}
function applySuggestions(){
  const item=answer();
  const fields=[...document.querySelectorAll('.criterion-award')];
  const text=$('#ocr-text');
  if(!text.value.trim())text.value=item.ocrJob?.candidate||'';
  let matched=0;
  for(const row of item.suggestion?.criteria||[]){
    if(row.score===undefined||!text.value.includes(row.evidence))continue;
    const field=fields[row.criterion-1];
    if(!field)continue;
    const region=evidenceRegions(item).findIndex(source=>sameRegion(source,row.source));
    if(region<0)continue;
    field.querySelector('.award-score').value=row.score;
    field.querySelector('.award-evidence').value=row.evidence;
    field.querySelector('.award-region').value=region;
    matched++;
  }
  updateReviewTotal();
  toast(matched?`Applied ${matched} suggestion(s) to the draft. Check the source before saving.`:'No suggestion matches the current draft.');
}
function assessmentJobPanel(parent){
  const job=jobFor(parent);
  const progress=Math.min(100,Math.max(0,Number(job?.progress)||0));
  const labels={PENDING:'Queued',RUNNING:'Processing',NEEDS_REVIEW:'Ready to verify',MANUAL_REVIEW:'Needs manual review',STALE:'Outdated',FAILED:'Failed'};
  return job?`<div class="notice assessment-progress${activeStatus(job.state)?' work-in-progress':''}" role="status"><p>${esc(labels[job.state]||job.state)} · ${progress}%</p><progress max="100" value="${progress}" aria-label="Assessment progress">${progress}%</progress>
    ${job.retry_at?'<p>Waiting for AI provider quota. This job will resume automatically.</p>':job.state==='MANUAL_REVIEW'?'<p>Check Script OCR for available page text and review any unmatched answers.</p>':job.state==='STALE'?'<p>This assessment is out of date. Run Auto OCR &amp; Assess again.</p>':''}
    ${btn('Refresh Job','refresh-job','',true)}</div>`:'';
}
async function refreshJob(onlyChanges=false){
  const id=script().id,job=jobFor(script());
  if(!job)return;
  const response=await fetch('/api/v1/jobs/'+job.job_id,{cache:'no-store'});
  if(!response.ok)throw Error('Assessment job could not be loaded.');
  const latest=await response.json();
  if(onlyChanges&&job.state===latest.state&&job.progress===latest.progress&&job.retry_at===latest.retry_at)return;
  assessmentJobs.set(id,latest);
  await refresh(true);
}
document.addEventListener('click',async event=>{
  const target=event.target.closest('[data-action],[data-tab],[data-approve],[data-return],[data-appeal],[data-region],[data-assignment],[data-uphold],[data-edit-exam],[data-binding],[data-source-page],[data-copy-page]');
  if(!target||target.disabled)return;
  if(pendingOperation){event.preventDefault();return}
  const asyncActions=['save-draft','submit-review','next-question','prev-question','select-region','load-region-page','remove-region','run-ocr','suggestion','assess-script','refresh-job','refresh-ocr','export','export-pdf','export-signed','logout'];
  const finish=target.dataset.approve||target.dataset.region!==undefined||asyncActions.includes(target.dataset.action)
    ?beginOperation(target):()=>{};
  try{
    if(target.dataset.tab){
      const draft=writable()?reviewDraft():null;
      tab=target.dataset.tab;render();
      if(draft)restoreDraft(draft);
      return;
    }
    if(target.dataset.sourcePage){
      const evidence=answer().suggestion?.criteria?.find(row=>row.criterion===Number(target.dataset.evidenceCriterion))?.source;
      showPage(Number(target.dataset.sourcePage),evidence);
      return;
    }
    if(target.dataset.copyPage){
      const draft=reviewDraft();
      const page=(script().automationPages||[]).find(p=>p.page===Number(target.dataset.copyPage));
      draft.ocr=[draft.ocr.trim(),page.text].filter(Boolean).join('\n');
      draft.page=page.page; viewerPage=page.page; tab='OCR Text'; render(); restoreDraft(draft);return;
    }
    if(target.dataset.region!==undefined){await openRegion(Number(target.dataset.region));return}
    if(target.dataset.editExam){createExam(state.exams.find(exam=>exam.id===target.dataset.editExam));return}
    if(target.dataset.binding){changeBinding(target.dataset.binding);return}
    if(target.dataset.assignment){assignment(target.dataset.assignment);return}
    if(target.dataset.return){reasonDialog(target.dataset.return,'return');return}
    if(target.dataset.uphold){reasonDialog(target.dataset.uphold,'appeals/resolve');return}
    if(target.dataset.appeal){reasonDialog(target.dataset.appeal,'appeals');return}
    if(target.dataset.approve){
      await api('/v1/reviews',{resource_id:target.dataset.approve,expected_version:state.version,decision:'APPROVE'});
      await refresh();toast('Final marks approved.');return;
    }
    switch(target.dataset.action){
      case 'create-exam': createExam();break;
      case 'close-modal': $('#modal').close();break;
      case 'toggle-password': {
        const password = $('#password');
        const showPassword = password.type === 'password';
        password.type = showPassword ? 'text' : 'password';
        target.setAttribute('aria-label', showPassword ? 'Hide password' : 'Show password');
        break;
      }
      case 'forgot': toast('Contact your institutional account operator.');break;
      case 'notifications': toast(`${state.scripts.filter(s=>s.status==='To Review').length} scripts are waiting for review.`);break;
      case 'add-criterion': $('#criteria').insertAdjacentHTML('beforeend',criterion({text:'',marks:1},$('#criteria').children.length));updateTotal();break;
      case 'delete-criterion':
        if($('#criteria').children.length>1){target.closest('.criterion').remove();updateTotal()}
        else toast('Keep at least one criterion.');
        break;
      case 'save-draft': await saveReview(false);break;
      case 'submit-review': await saveReview(true);break;
      case 'next-question':
      case 'prev-question': {
        const next=question+(target.dataset.action==='next-question'?1:-1);
        if(next<1||next>(script().answers?.length||1))break;
        if(writable()&&changedDraft())await saveReview(false,false);
        question=next;viewerPage=null;render();break;
      }
      case 'prev-page': showPage(Number($('#viewer-page').value)-1);break;
      case 'next-page': showPage(Number($('#viewer-page').value)+1);break;
      case 'apply-suggestions': applySuggestions();break;
      case 'expand': $('.document').classList.toggle('expanded');break;
      case 'select-region': await openRegion(regionList().length);break;
      case 'load-region-page': await loadRegionPage();break;
      case 'remove-region': await saveRegion(true);break;
      case 'run-ocr': {
        await api('/scripts/'+script().id+'/ocr',{question});
        await refresh(true);scheduleReviewPoll();toast('OCR queued.');break;
      }
      case 'suggestion':
        if(changedDraft())await saveReview(false,false);
        await api('/scripts/'+script().id+'/suggestion',{question});
        await refresh(true);break;
      case 'assess-script': {
        const parent=script();
        if(activeStatus(jobFor(parent)?.state)){toast('Assessment is already running.');break}
        const reference=parent.rubricSetVersion||'legacy';
        const key=crypto.randomUUID();
        const job=await api('/v1/p33/script-assessments',{script_id:parent.id,rubric_version:reference},{'Idempotency-Key':key});
        assessmentJobs.set(parent.id,job);await refresh(true);scheduleReviewPoll();toast('Assessment queued.');break;
      }
      case 'refresh-job': await refreshJob();break;
      case 'refresh-ocr': await refresh(true);break;
      case 'use-ocr': if($('#ocr-text')){$('#ocr-text').value=answer().ocrJob?.candidate||'';toast('OCR draft copied. Verify it against the original before saving.')}break;
      case 'export': await downloadReport('csv');break;
      case 'export-pdf': await downloadReport('pdf');break;
      case 'export-signed': await downloadReport('zip');break;
      case 'logout': {
        const c=await fetch('/api/csrf').then(r=>r.json());
        await fetch('/logout',{method:'POST',headers:{[c.headerName]:c.token}});
        location.href='/login';break;
      }
    }
  }catch(error){
    const feedback=$('#review-feedback');
    if(feedback&&['save-draft','submit-review'].includes(target.dataset.action)){
      feedback.textContent=error.message;
      feedback.hidden=false;
    }else toast(error.message);
  }finally{finish()}
});
function updateReviewTotal(){
  const awards=captureAwards();
  $('#final-score').value=awards.some(a=>a.marks===null)?'':sumMarks(awards.map(a=>a.marks));
}
function updateTotal(){
  if($('#rubric-total'))$('#rubric-total').textContent=sumMarks([...document.querySelectorAll('[name=marks]')].map(input=>input.value));
}
document.addEventListener('input',event=>{
  const target=event.target;
  if(target.name==='marks')updateTotal();
  if(target.classList.contains('award-score'))updateReviewTotal();
  if(target.id==='search')$('#script-table').innerHTML=table(filteredScripts());
});
document.addEventListener('change',event=>{
  const target=event.target;
  if(location.pathname==='/rubrics'&&target.name==='exam'){rubricExam=target.value;rubricQuestion=1;rememberRubric();render()}
  if(target.id==='report-exam'){
    reportExam=target.value;
    history.replaceState(null,'','/reports'+(reportExam?'?'+new URLSearchParams({exam:reportExam}):''));
    render();
    $('#report-exam').focus();
  }
  if(target.name==='rubricQuestion'){rubricQuestion=Number(target.value);rememberRubric();render()}
  if(target.id==='upload-exam'||target.id==='binding-exam')
    target.form.elements.rubricScope.innerHTML=rubricOptions(target.value,null);
  if(target.id==='exam-questions')showExamItems();
  if(target.id==='status-filter'){
    if(target.value)routeParams.set('status',target.value);else routeParams.delete('status');
    history.replaceState(null,'','/scripts'+(routeParams.size?'?'+routeParams:''));
    $('#script-table').innerHTML=table(filteredScripts());
  }
  if(target.id==='viewer-page'&&target.reportValidity())showPage(Number(target.value));
  if(target.id==='files')$('#file-list').innerHTML=[...target.files].map((f,i)=>`<div class="file-item">
    <span>${esc(f.name)} · ${(f.size/1024/1024).toFixed(2)} MB</span>
    <label>Candidate code for file ${i+1}<input name="candidate-token" maxlength="40" placeholder="Automatically generated if blank"></label></div>`).join('');
});
document.addEventListener('submit',async event=>{
  const form=event.target;
  if(form.id==='login-form'||form.id==='demo-login-form')return;
  event.preventDefault();
  if(pendingOperation)return;
  const finish=beginOperation(event.submitter||form.querySelector('button:not([type=button])'));
  try{
    switch(form.id){
      case 'region-form': await saveRegion(false);break;
      case 'reason-form': {
        const id=form.dataset.script,reason=form.elements.reason.value;
        if(form.dataset.endpoint==='return')await api('/v1/reviews',{resource_id:id,expected_version:state.version,decision:'RECHECK',reason});
        else await api('/scripts/'+id+'/'+form.dataset.endpoint,{reason});
        $('#modal').close();await refresh();toast('Saved with history preserved.');break;
      }
      case 'assignment-form':
        await api('/scripts/'+form.dataset.script+'/assignment',{marker:form.elements.marker.value,moderator:form.elements.moderator.value});
        $('#modal').close();await refresh();toast('Assignment saved.');break;
      case 'exam-form': {
        const d=new FormData(form);
        const maxima=d.getAll('maximum');
        const items=d.getAll('description').map((description,i)=>({description,maximum:Number(maxima[i])}));
        const existing=form.dataset.exam;
        await api('/exams'+(existing?'/'+existing:''),{name:d.get('name'),subject:d.get('subject'),reference:d.get('reference'),questions:items.length,date:d.get('date'),items});
        $('#modal').close();await refresh();toast(existing?'Exam updated.':'Exam created.');break;
      }
      case 'rubric-form': {
        const criteria=[...form.querySelectorAll('.criterion')].map(row=>({
          text:row.querySelector('[name=criterion]').value,marks:Number(row.querySelector('[name=marks]').value),hint:row.querySelector('[name=hint]').value
        }));
        const exam=state.exams.find(item=>item.id===form.elements.exam.value);
        const scope=Number(form.elements.rubricQuestion.value);
        const updating=Boolean(exam?.rubricPointers?.[scope]);
        await api('/rubrics',{exam:exam.id,question:scope,criteria});
        rememberRubric();await refresh();toast(updating?'Rubric update saved and signed.':'Rubric saved and signed.');break;
      }
      case 'binding-form': {
        await api('/scripts/'+form.dataset.script+'/binding',bindingPayload(form));
        $('#modal').close();
        location.href='/review?script='+encodeURIComponent(form.dataset.script);break;
      }
      case 'upload-form': {
        const d=new FormData();
        const binding=bindingPayload(form);
        d.append('version',state.version);d.append('exam',binding.exam);
        if(binding.rubricQuestion!==null){
          d.append('rubricQuestion',binding.rubricQuestion);d.append('rubricVersion',binding.rubricVersion);
        }
        d.append('marker',form.elements.marker.value);d.append('moderator',form.elements.moderator.value);
        [...$('#files').files].forEach(file=>d.append('files',file));
        const tokens=[...form.querySelectorAll('[name=candidate-token]')].map(input=>input.value.trim());
        if(tokens.some(Boolean))tokens.forEach(token=>d.append('candidateTokens',token));
        await api('/uploads',d);location.href='/scripts?exam='+encodeURIComponent(binding.exam);break;
      }
      case 'verify-form': {
        const result=$('#verify-result');
        result.textContent='Checking bundle…';
        const verified=await api('/verify',new FormData(form));
        const labels={VALID:'Valid signature and current revision.',SUPERSEDED:'Valid signature. A newer revision is current.',
          ALTERED:'The bundle is altered, incomplete or unsupported.',UNKNOWN_KEY:'The issuer key is unknown to this institution.',
          REVOKED_KEY:'The issuer key has been revoked.',UNAVAILABLE:'Your account cannot verify this revision.'};
        result.textContent=labels[verified.status]||verified.status;break;
      }
    }
  }catch(error){if(form.id==='verify-form')$('#verify-result').textContent=error.message;toast(error.message)}
  finally{finish()}
});
if(location.pathname==='/login'){
  render();
  if(location.search.includes('error')){
    toast(authenticatorEnabled ? 'Check your sign-in details and any required authenticator code.' : 'Check your email address and password.');
  }
}else refresh().then(()=>{
  if(location.pathname==='/review')loadLegacyPageCount().catch(error=>toast(error.message));
  scheduleReviewPoll();if(location.pathname==='/audit')return loadAudit();if(canManage()&&location.pathname==='/exams'&&location.search.includes('create=1'))createExam()}).catch(err=>{$('#app').innerHTML='<main><h1>Workspace unavailable</h1><p>'+esc(err.message)+'</p><a href="/login">Sign in</a></main>'});

// File selection and drag/drop share the same validated server upload path.
document.addEventListener('dragover', e=>{if(e.target.closest('#dropzone'))e.preventDefault()});
document.addEventListener('drop', e=>{if(e.target.closest('#dropzone')){e.preventDefault();const input=$('#files');input.files=e.dataTransfer.files;input.dispatchEvent(new Event('change',{bubbles:true}))}});

function ocrConfidenceLabel(source){
  const estimate=source.ocrConfidence;
  return Number.isFinite(estimate)&&estimate>=0&&estimate<=100?`<p class="small muted">Source OCR confidence: ${estimate}% (engine estimate)</p>`:'';
}
function ocrPanel(item){
  const job=item.ocrJob;
  if(!job)return '';
  const labels={PENDING:'Queued',RUNNING:'Running',NEEDS_REVIEW:'Ready for review',FAILED:'Could not read',MANUAL_REVIEW:'Manual review needed'};
  const actions=writable()?btn('Refresh OCR','refresh-ocr','',true)+(job.candidate?btn('Copy Draft for Correction','use-ocr','edit',true):''):'';
  return `<section class="ocr-panel"><h3>OCR · ${esc(labels[job.status]||job.status)}</h3>
    ${job.candidate?`<label>Unverified OCR draft<textarea readonly lang="bn">${esc(job.candidate)}</textarea></label>`:''}
    ${(job.sourceSpans||[]).some(span=>Number.isFinite(span.ocrConfidence))?`<ul class="small muted">${job.sourceSpans.filter(span=>Number.isFinite(span.ocrConfidence)).map(span=>`<li>Page ${esc(span.source.page)} OCR confidence: ${span.ocrConfidence}% (engine estimate)</li>`).join('')}</ul>`:''}
    ${job.message?`<p>${esc(job.message)}</p>`:''}<div class="document-tools">${actions}</div></section>`;
}
const regionList=()=>answer().regions||(answer().region?[answer().region]:[]);
async function openRegion(index){
  const regions=regionList(),saved=regions[index];
  const region=saved||{x:0,y:0,width:1,height:1,page:viewerPage??answer().page??1};
  if(!canSegment()){showPage(region.page);return;}
  const modal=$('#modal');
  modal.innerHTML=`<form id="region-form" data-index="${index}"><h2>${saved?'Edit':'Add'} Answer Region</h2>
    <p class="small muted">Drag across the answer or enter coordinates relative to the page.</p>
    <label>Original page<input id="region-page" type="number" min="1" max="${pageCount(script())}" value="${region.page}" required></label>
    <button type="button" class="button secondary" data-action="load-region-page">Load Page</button>
    <canvas id="region-canvas" aria-label="Draw an answer region on the document"></canvas>
    <div class="region-fields">${['x','y','width','height'].map(name=>`<label>${name}<input name="${name}" type="number" step="0.0001" min="0" max="1" value="${region[name]}" required></label>`).join('')}</div>
    <div class="form-actions"><button type="button" class="button secondary" data-action="close-modal">Cancel</button>
    ${saved?'<button type="button" class="button secondary" data-action="remove-region">Remove Region</button>':''}
    <button class="button">Save Region</button></div></form>`;
  modal.showModal();
  await loadRegionPage();
}
async function loadRegionPage(){
  const input=$('#region-page'),page=Number(input.value);
  if(!input.reportValidity()||!Number.isInteger(page))return;
  const image=new Image();
  await new Promise((resolve,reject)=>{
    image.onload=resolve;image.onerror=()=>reject(Error('The original page could not be loaded.'));
    image.src='/api/scripts/'+script().id+'/pages/'+page;
  });
  const canvas=$('#region-canvas');
  if(!canvas)return;
  canvas.width=image.naturalWidth;canvas.height=image.naturalHeight;
  $('#modal').dataset.loadedPage=page;
  const ctx=canvas.getContext('2d'),fields=$('#region-form').elements;
  const draw=()=>{
    ctx.drawImage(image,0,0);ctx.strokeStyle='#5031e8';ctx.lineWidth=4;
    ctx.strokeRect(Number(fields.x.value)*canvas.width,Number(fields.y.value)*canvas.height,
      Number(fields.width.value)*canvas.width,Number(fields.height.value)*canvas.height);
  };
  let start=null;
  const point=e=>{
    const box=canvas.getBoundingClientRect();
    return {x:Math.max(0,Math.min(1,(e.clientX-box.left)/box.width)),y:Math.max(0,Math.min(1,(e.clientY-box.top)/box.height))};
  };
  canvas.onpointerdown=e=>{start=point(e);canvas.setPointerCapture(e.pointerId)};
  canvas.onpointermove=e=>{
    if(!start)return;
    const end=point(e),next={x:Math.min(start.x,end.x),y:Math.min(start.y,end.y),width:Math.abs(end.x-start.x),height:Math.abs(end.y-start.y)};
    for(const key of Object.keys(next))fields[key].value=next[key].toFixed(4);
    draw();
  };
  canvas.onpointerup=canvas.onpointercancel=()=>{start=null};
  for(const name of ['x','y','width','height'])fields[name].oninput=draw;
  draw();
}
async function saveRegion(remove){
  const form=$('#region-form'),page=Number($('#region-page').value);
  if(!remove&&page!==Number($('#modal').dataset.loadedPage))throw Error('Load this page before saving.');
  const body={question,page,index:Number(form.dataset.index),remove};
  for(const name of ['x','y','width','height'])body[name]=Number(form.elements[name].value);
  const draft=writable()?reviewDraft():null;
  await api('/scripts/'+script().id+'/region',body);
  $('#modal').close();
  await refresh();
  if(draft){draft.awards?.forEach(award=>award.region=null);restoreDraft(draft)}
  toast(remove?'Region removed.':'Answer region saved.');
}
function captureAwards(){
  return [...document.querySelectorAll('.criterion-award')].map(el=>{
    const value=el.querySelector('.award-score').value,region=el.querySelector('.award-region');
    return {marks:value===''?null:Number(value),evidence:el.querySelector('.award-evidence').value,region:region?.value?Number(region.value):null};
  });
}
const sameRegion=(a,b)=>b&&['page','x','y','width','height'].every(key=>Number(a[key])===Number(b[key]));
function evidenceRegions(item){
  const regions=[...(item.regions||(item.region?[item.region]:[]))];
  for(const {source} of item.ocrJob?.sourceSpans||[]){
    if(!regions.some(region=>sameRegion(region,source)))regions.push(source);
  }
  return regions;
}
function criterionMarking(item){
  if(item.scoringMode!=='CRITERIA')return '';
  const regions=evidenceRegions(item);
  return `<div class="criterion-marking">${item.criteria.map((c,i)=>{
    const award=(item.awards||item.draftAwards)?.[i];
    const source=award?.source;
    const current=source?regions.findIndex(r=>sameRegion(r,source)):regions.length===1?0:-1;
    return `<div class="criterion-award"><label class="award-label"><span>${esc(c.text)} <small>· Max ${c.marks}</small></span><input class="award-score" type="number" min="0" max="${c.marks}" step="0.01" value="${award?.marks??''}"></label>
      <details class="award-details" ${item.criteria.length===1?'open':''}><summary>Evidence${source?' · Page '+source.page:''}</summary>
        <label>Supporting excerpt<textarea class="award-evidence" maxlength="2000" placeholder="Paste the exact words from the verified transcription">${esc(award?.evidence||'')}</textarea></label>
        ${regions.length?`<label>Source region<select class="award-region"><option value="">Choose source region</option>${regions.map((r,index)=>`<option value="${index}" ${index===current?'selected':''}>Region ${index+1} · Page ${r.page}</option>`).join('')}</select></label>`:''}
      </details></div>`;
  }).join('')}</div>`;
}
function restoreDraft(draft){
  $('#ocr-text').value=draft.ocr;$('#remarks').value=draft.remarks;
  $('#final-score').value=draft.score??'';$('#manual-review').checked=draft.manualReview;
  if(draft.page<=$('#answer-page').max)$('#answer-page').value=draft.page;
  const defaultSource=evidenceRegions(answer()).length===1?'0':'';
  if(draft.awards)document.querySelectorAll('.criterion-award').forEach((el,i)=>{
    el.querySelector('.award-score').value=draft.awards[i].marks??'';
    el.querySelector('.award-evidence').value=draft.awards[i].evidence;
    const region=el.querySelector('.award-region');
    if(region)region.value=draft.awards[i].region??defaultSource;
  });
}
function changedDraft(){
  const draft=reviewDraft(),saved=answer();
  const awards=saved.awards||saved.draftAwards;
  return draft.ocr!==(saved.ocr||'')||draft.remarks!==(saved.remarks||'')||draft.score!==(saved.score??null)
    ||draft.page!==(saved.page||1)||draft.manualReview!==Boolean(saved.manualReview)
    ||Boolean(draft.awards?.some((a,i)=>a.marks!==(awards?.[i]?.marks??null)||a.evidence!==(awards?.[i]?.evidence||'')||
      a.region!==null&&a.region!==Math.max(0,evidenceRegions(saved).findIndex(region=>sameRegion(region,awards?.[i]?.source)))));
}
