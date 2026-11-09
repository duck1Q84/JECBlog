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
const artifacts = resolve(root, '../backend/target/register-browser')
await mkdir(artifacts, { recursive: true })
let requests=0, conflict=false, payload;
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type','application/json');
    if(url.pathname==='/api/auth/register' && req.method==='POST') {
      requests++;let body='';for await(const chunk of req)body+=chunk;payload=JSON.parse(body);
      await new Promise(r=>setTimeout(r,250));res.statusCode=conflict?409:201;
      return res.end(JSON.stringify(conflict?{message:'Duplicate'}:{id:1,email:payload.email,displayName:payload.displayName,role:'USER'}));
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
  const readyRegister=()=>until(()=>evaluate('!!document.querySelector("#register-email")'),'register');
  const fill=async values=>evaluate('(()=>{const values='+JSON.stringify(values)+';for(const [name,value] of Object.entries(values)){const e=document.querySelector("main [name="+name+"]");e.value=value;e.dispatchEvent(new Event("input",{bubbles:true}));}})()');
  const submit=()=>evaluate('document.querySelector("main form").requestSubmit()');
  const error=()=>until(()=>evaluate('!!document.querySelector("[role=alert]")'),'validation error');
  await navigate('/register');await readyRegister();assert.equal(await evaluate('location.pathname'),'/register');
  await submit();await error();assert.equal(requests,0);
  await fill({displayName:'Alice',email:'invalid',password:'fixturePass8',confirmation:'fixturePass8'});await submit();await error();assert.equal(requests,0);
  await fill({email:'alice@example.com',password:'short',confirmation:'short'});await submit();await error();assert.equal(requests,0);
  await fill({password:'a'.repeat(73),confirmation:'a'.repeat(73)});await submit();await error();assert.equal(requests,0);
  await fill({password:'あ'.repeat(25),confirmation:'あ'.repeat(25)});await submit();await error();assert.equal(requests,0);
  await fill({password:'fixturePass8',confirmation:'different'});await submit();await error();assert.equal(requests,0);
  await fill({confirmation:'fixturePass8'});await click('document.querySelector(".visibility")');
  assert.equal(await evaluate('document.querySelector("#register-password").type'),'text');
  assert.equal(await evaluate('document.querySelector("#password-confirmation").type'),'text');
  await click('document.querySelector(".visibility")');assert.equal(await evaluate('document.querySelector("#register-password").type'),'password');
  conflict=true;await submit();await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("既に登録")'),'409');assert.equal(requests,1);
  assert.equal(await evaluate('document.querySelector("#register-email").value'),'alice@example.com');
  await screenshot('duplicate-email');
  conflict=false;await evaluate('const form=document.querySelector("main form");form.requestSubmit();form.requestSubmit()');
  await until(()=>evaluate('document.querySelector("main fieldset")?.disabled'),'busy');
  await until(()=>evaluate('location.pathname==="/login" && !!document.querySelector("main [role=status]")'),'success redirect');
  assert.equal(requests,2);assert.deepEqual(Object.keys(payload).sort(),['displayName','email','password']);
  assert.equal(await evaluate('sessionStorage.getItem("jecblog.accessToken")'),null);
  await screenshot('success-login');
  await click('document.querySelector("main a[href*=register]")');await readyRegister();
  assert.equal(await evaluate('document.querySelector("#register-password").value'),'');
  await click('document.querySelector(".login-link a")');await until(()=>evaluate('location.pathname==="/login"'),'login link');
  await click('document.querySelector(".header-links a:last-child")');await readyRegister();
  await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});await screenshot('mobile');
  assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'));assert.equal(errors.length,0,JSON.stringify(errors));
  console.log('PASS: guest route, required/email/password/UTF8/confirmation validation, visibility, 409, duplicate-submit guard, success login notice, no automatic login, navigation, mobile. Fixture API only.');
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
