// Disposable rehearsal database only
const assert = require('node:assert/strict');
const {request} = require(process.env.PLAYWRIGHT_MODULE);
const baseURL = process.env.P33_BROWSER_URL;
assert.equal(baseURL, 'http://127.0.0.1:18105');
assert.equal(process.env.P33_PERF_ISOLATED, '1');
(async () => {
  const clients = [];
  const results = [];
  try {
    for(let i=0;i<10;i++){
      const c = await request.newContext({baseURL});
      clients.push(c);
      const html = await (await c.get('/login')).text();
      const _csrf = html.match(/name="csrf-token" content="([^"]+)"/)[1];
      const form = i%2 ? {_csrf, demoRole:'TEACHER'} :
        {_csrf, username:'teacher@school.local',password:process.env.TEACHER_PASSWORD};
      await c.post('/login',{form});
      const records = await (await c.get('/api/audit?limit=25')).json();
      assert.equal(records.length,25);
    }
    for(const concurrency of [10,25,50,100]){
      const times = [];
      let errors = 0;
      for(let wave=0;wave<4;wave++){
        await Promise.all(Array.from({length:concurrency},async (_,i)=>{
          const t = performance.now();
          try {
            const audit = (i+wave)%2;
            const r = await clients[i%10].get(audit?'/api/audit?limit=25':'/api/workspace');
            const body = await r.json();
            if(!r.ok() || !(audit?body.length===25:Array.isArray(body.scripts))) errors++;
            await r.dispose();
          } catch { errors++; }
          times.push(performance.now()-t);
        }));
      }
      times.sort((a,b)=>a-b);
      const pct = q => +times[Math.ceil(q*times.length)-1].toFixed(1);
      results.push({concurrency,requests:times.length,errors,p50:pct(.5),p95:pct(.95),p99:pct(.99)});
    }
    console.log(JSON.stringify(results,null,2));
  } finally {
    for(const c of clients) await c.dispose();
  }
})().catch(e=>{console.error(e.message);process.exitCode=1});
