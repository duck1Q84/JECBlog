// Dependency-free UI smoke test against the built app and fixture APIs only.
// Run after npm.cmd run build: node tests/top-page.browser.mjs
import { createServer } from 'node:http'
import { readFile, writeFile, mkdtemp, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../', import.meta.url))
const artifacts = resolve(root, '../backend/target/password-reset-browser')
await mkdir(artifacts, { recursive: true })
const VALID='A'.repeat(20)+'_b-'+'c'.repeat(20);
let requests=[], verifies=[], confirms=[], used=false, failRequest=false, failVerify=false;
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type','application/json');
    const body=async()=>{let text='';for await(const chunk of req)text+=chunk;return JSON.parse(text)};
    const invalid=()=>{res.statusCode=400;res.end(JSON.stringify({code:'RESET_TOKEN_INVALID',message:'PRIVATE_DETAIL'}))};
    if(url.pathname==='/api/auth/password-reset/request'&&req.method==='POST'){
      requests.push({body:await body(),auth:req.headers.authorization});
      if(failRequest){res.statusCode=500;return res.end('{"message":"PRIVATE_DETAIL"}')}
      res.statusCode=202;return res.end();
    }
    if(url.pathname==='/api/auth/password-reset/verify'&&req.method==='POST'){
      const data=await body();verifies.push({body:data,auth:req.headers.authorization});
      if(failVerify){res.statusCode=500;return res.end('{}')}
      if(data.token!==VALID||used)return invalid();
      res.statusCode=204;return res.end();
    }
    if(url.pathname==='/api/auth/password-reset/confirm'&&req.method==='POST'){
      const data=await body();confirms.push({body:data,auth:req.headers.authorization});
      await new Promise(r=>setTimeout(r,250));
      if(data.token!==VALID||used)return invalid();
      used=true;res.statusCode=204;return res.end();
    }
    if(url.pathname==='/api/categories'||url.pathname==='/api/tags')return res.end('[]');
    if(url.pathname==='/api/articles/search')return res.end(JSON.stringify({content:[],totalElements:0,totalPages:0}));
    res.statusCode=404;return res.end('{}');
  }
  try {
    const path = url.pathname.startsWith('/assets/') ? join(root, 'dist', url.pathname) : join(root, 'dist/index.html')
    const body = await readFile(path)
    res.setHeader('Content-Type', ({ '.js': 'application/javascript', '.css': 'text/css' })[extname(path)] ?? 'text/html')
    res.end(body)
  } catch { res.statusCode = 404; res.end() }
})
await new Promise(r => server.listen(0, '127.0.0.1', r))
const origin = 'http://127.0.0.1:' + server.address().port
const profile = await mkdtemp(join(tmpdir(), 'jecblog-ui-'))
const browser = spawn(process.env.JECBLOG_BROWSER || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', [
  '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
  '--remote-debugging-port=0', '--user-data-dir=' + profile, 'about:blank',
], { windowsHide: true, stdio: 'ignore' })
const delay = ms => new Promise(r => setTimeout(r, ms))
let ws, sequence = 0
const pending = new Map(), errors = []
async function until(check, label) {
  for (let i = 0; i < 100; i++) { if (await check()) return; await delay(100) }
  throw new Error('Timed out: ' + label)
}
async function send(method, params = {}) {
  const id = ++sequence
  const promise = new Promise((resolve, reject) => pending.set(id, { resolve, reject }))
  ws.send(JSON.stringify({ id, method, params }))
  return promise
}
async function evaluate(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
  if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails))
  return r.result.value
}
const ready = () => until(() => evaluate("!!document.querySelector('.article-card') && document.querySelector('.article-results').getAttribute('aria-busy') === 'false'"), 'article list')
const click = expression => evaluate(expression + '.click()')
const screenshot = async name => {
  const shot = await send('Page.captureScreenshot', { format: 'png' })
  await writeFile(join(artifacts, name + '.png'), Buffer.from(shot.data, 'base64'))
}
try {
  let port
  await until(async () => {
    try { port = (await readFile(join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0]; return !!port }
    catch { return false }
  }, 'browser startup')
  const targets = await (await fetch('http://127.0.0.1:' + port + '/json/list')).json()
  ws = new WebSocket(targets.find(t => t.type === 'page').webSocketDebuggerUrl)
  await new Promise((r, reject) => { ws.onopen = r; ws.onerror = reject })
  ws.onmessage = event => {
    const value = JSON.parse(event.data)
    if (value.id) {
      const item = pending.get(value.id); pending.delete(value.id)
      if (value.error) item?.reject(new Error(value.error.message)); else item?.resolve(value.result)
    } else if (value.method === 'Runtime.exceptionThrown') errors.push(value.params)
  }
  await send('Runtime.enable'); await send('Page.enable')
  await send('Emulation.setDeviceMetricsOverride', { width: 1340, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: origin })
  const navigate=async path=>send('Page.navigate',{url:origin+path});
  const text=()=>evaluate('document.querySelector("main").textContent');
  const input=async (name,value)=>evaluate('(()=>{const e=document.querySelector("[data-testid='+name+']");e.value='+JSON.stringify(value)+';e.dispatchEvent(new Event("input",{bubbles:true}));})()');
  const submit=()=>evaluate('document.querySelector("main form").requestSubmit()');
  const alertText=label=>until(()=>evaluate('!!document.querySelector("main [role=alert]")'),label).then(()=>evaluate('document.querySelector("main [role=alert]").textContent'));
  // A stale session token must not be sent to the reset endpoints.
  await evaluate('sessionStorage.setItem("jecblog.accessToken","stale-token")');
  await navigate('/login');await until(()=>evaluate('!!document.querySelector(".forgot-link a")'),'login page');
  await click('document.querySelector(".forgot-link a")');
  await until(()=>evaluate('location.pathname==="/password/forgot" && !!document.querySelector("[data-testid=reset-email]")'),'forgot page');
  await submit();assert.match(await alertText('empty email'),/メールアドレス/);assert.equal(requests.length,0);
  await input('reset-email','not-an-email');await submit();assert.match(await alertText('invalid email'),/メールアドレス/);assert.equal(requests.length,0);
  await input('reset-email','alice@example.com');failRequest=true;await submit();
  await until(()=>evaluate('document.querySelector("main [role=alert]")?.textContent.includes("処理に失敗")'),'request failure');
  assert.equal(await evaluate('document.querySelector("[data-testid=reset-email]").value'),'alice@example.com');
  assert.ok(!(await text()).includes('PRIVATE_DETAIL'));
  failRequest=false;await submit();
  await until(()=>evaluate('document.querySelector("main [role=status]")?.textContent.includes("alice@example.com が登録されている場合")'),'request sent');
  assert.equal(requests.length,2);assert.deepEqual(requests.at(-1).body,{email:'alice@example.com'});
  assert.ok(requests.every(r=>r.auth===undefined));
  await screenshot('forgot-sent');
  // Reset page: the token is removed from the address bar, validated, and used once.
  await navigate('/password/reset?token='+VALID);
  await until(()=>evaluate('!!document.querySelector("[data-testid=reset-password]")'),'reset form');
  assert.equal(await evaluate('location.pathname+location.search'),'/password/reset');
  assert.deepEqual(verifies.at(-1).body,{token:VALID});assert.equal(verifies.at(-1).auth,undefined);
  await input('reset-password','short');await input('reset-confirmation','short');await submit();
  assert.match(await alertText('short password'),/8〜72文字/);
  await input('reset-password','あ'.repeat(25));await input('reset-confirmation','あ'.repeat(25));await submit();
  assert.match(await alertText('byte length'),/72バイト/);
  await input('reset-password','NewPass456!');await input('reset-confirmation','NewPass456?');await submit();
  assert.match(await alertText('mismatch'),/一致しません/);assert.equal(confirms.length,0);
  await input('reset-confirmation','NewPass456!');
  await click('document.querySelector(".visibility")');assert.equal(await evaluate('document.querySelector("[data-testid=reset-password]").type'),'text');
  await screenshot('reset-form');
  await evaluate('const f=document.querySelector("main form");f.requestSubmit();f.requestSubmit()');
  await until(()=>evaluate('document.querySelector("main fieldset")?.disabled'),'busy');
  await until(()=>evaluate('location.pathname==="/login" && document.querySelector("main [role=status]")?.textContent.includes("パスワードを再設定しました")'),'reset success');
  assert.equal(confirms.length,1);assert.deepEqual(confirms[0].body,{token:VALID,password:'NewPass456!'});assert.equal(confirms[0].auth,undefined);
  assert.equal(await evaluate('sessionStorage.getItem("jecblog.accessToken")'),null);
  await screenshot('login-after-reset');
  // Used, missing and unknown links.
  for(const path of ['/password/reset?token='+VALID,'/password/reset','/password/reset?token=unknown']){
    await navigate(path);
    await until(()=>evaluate('document.querySelector("main [role=alert]")?.textContent.includes("無効か、有効期限")'),'invalid link '+path);
    assert.ok(await evaluate('!!document.querySelector("main a[href=\'/password/forgot\']")'));
    assert.ok(!(await text()).includes('PRIVATE_DETAIL'));
  }
  await screenshot('invalid-link');
  // Verification outage can be retried; a link that expires before submit shows the invalid state.
  used=false;failVerify=true;await navigate('/password/reset?token='+VALID);
  await until(()=>evaluate('[...document.querySelectorAll("main button")].some(b=>b.textContent==="再試行")'),'verify failure');
  failVerify=false;await click('[...document.querySelectorAll("main button")].find(b=>b.textContent==="再試行")');
  await until(()=>evaluate('!!document.querySelector("[data-testid=reset-password]")'),'retry ready');
  used=true;await input('reset-password','NewPass456!');await input('reset-confirmation','NewPass456!');await submit();
  await until(()=>evaluate('document.querySelector("main [role=alert]")?.textContent.includes("無効か、有効期限")'),'expired before submit');
  assert.equal(await evaluate('location.pathname'),'/password/reset');
  for(const width of [390,320]){
    await send('Emulation.setDeviceMetricsOverride',{width,height:844,deviceScaleFactor:1,mobile:true});
    await navigate('/password/forgot');await until(()=>evaluate('!!document.querySelector("[data-testid=reset-email]")'),'mobile forgot');
    assert.ok(await evaluate('document.documentElement.scrollWidth<=document.documentElement.clientWidth && innerWidth<=document.documentElement.clientWidth+1'));
    await screenshot('mobile-'+width);
  }
  assert.equal(errors.length,0,JSON.stringify(errors));
  console.log('PASS: login link, email validation, failure retention, generic sent message, no stale token sent, token stripped from URL, password rules, duplicate-submit guard, session cleared, login notice, used/missing/unknown links, verify retry, expiry before submit, mobile 390/320. Fixture APIs only.');
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
