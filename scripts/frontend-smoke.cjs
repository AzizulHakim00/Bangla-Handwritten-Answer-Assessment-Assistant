const fs=require('fs'),vm=require('vm'),assert=require('assert');
const app={innerHTML:''};const context={URLSearchParams,location:{pathname:'/login',search:''},document:{querySelector:s=>s==='#app'?app:s==='meta[name=csrf-token]'?{content:'test'}:null,addEventListener:()=>{},querySelectorAll:()=>[]},setTimeout:()=>{}};
vm.createContext(context);vm.runInContext(fs.readFileSync('src/main/resources/static/js/app.js','utf8'),context);
vm.runInContext(`state={exams:[{id:'EX-1',name:'à¦¬à¦¾à¦‚à¦²à¦¾',subject:'Bangla',questions:1,date:'2026-11-24',criteria:[{text:'Criterion',marks:7}]}],scripts:[{id:'SCR-1',exam:'EX-1',status:'To Review',score:0,remarks:'',ocr:'',mime:'image/png',criteria:[{text:'Criterion',marks:7}],history:[]}],criteria:[{text:'Criterion',marks:7}],user:'teacher@school.local',role:'TEACHER',version:1};`,context);
for(const route of ['/dashboard','/exams','/rubrics','/scripts','/upload','/review','/moderation','/reports','/audit','/profile','/verify','/login']){context.location.pathname=route;vm.runInContext('render()',context);assert(app.innerHTML.includes('<h1>'),route);assert(!app.innerHTML.includes('localStorage'),route);console.log('Rendered '+route)}
assert(!app.innerHTML.includes('name="otp"'), 'Password-only sign-in should omit the authenticator field');
assert(!app.innerHTML.includes('name="demoRole"'), 'Normal sign-in should omit demo roles');
context.location.pathname='/review';vm.runInContext('state.scripts=[];render()',context);assert(app.innerHTML.includes('No answer scripts yet'));console.log('Empty review handled');

function renderLoginWithFlag(...flags) {
  vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/app.js', 'utf8'), {
    ...context,
    location: { pathname: '/login', search: '' },
    document: {
      ...context.document,
      querySelector: selector => flags.some(name => selector === 'meta[name=' + name + ']')
        ? { content: 'true' }
        : context.document.querySelector(selector)
    }
  });
}
renderLoginWithFlag('authenticator-enabled');
assert(app.innerHTML.includes('name="otp"'), 'Configured sign-in should show the authenticator field');
renderLoginWithFlag('local-demo-enabled');
const demoForm = app.innerHTML.match(/<form id="demo-login-form"[\s\S]*?<\/form>/)?.[0];
assert(demoForm, 'Login should show the demo form');
for (const role of ['TEACHER', 'MARKER', 'MODERATOR']) assert(demoForm.includes('name="demoRole" value="' + role + '"'));
for (const field of ['username', 'password', 'otp']) assert(!demoForm.includes('name="' + field + '"'));
assert(app.innerHTML.indexOf('id="login-form"') < app.innerHTML.indexOf('id="demo-login-form"'),
  'Demo sign-in must follow the normal sign-in button');
assert(demoForm.includes('teacher@school.local'), 'Local demo shows the associated email');
renderLoginWithFlag('local-demo-enabled', 'isolated-demo-workspace');
assert(app.innerHTML.includes('teacher@demo.local'), 'Shared test workspace shows the demo email');
assert(!app.innerHTML.includes('teacher@school.local'), 'Shared test workspace uses separate accounts');

const checks=vm.runInContext("ocrLineChecks([{text:'<script>', confidence:77}],3,0)",context);
assert(checks.includes('ocr-flag') && checks.includes('data-source-page="3"'));
assert(checks.includes('data-span-index="0"') && checks.includes('&lt;script&gt;'));
assert(!checks.includes('<script>'));
