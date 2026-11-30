// Dependency-free UI smoke test against the built app and fixture APIs only.
// Run after npm.cmd run build: node tests/admin-users.browser.mjs
import { createServer } from 'node:http'
import { readFile, writeFile, mkdtemp, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../', import.meta.url))
const artifacts = resolve(root, '../backend/target/admin-users-browser')
await mkdir(artifacts, { recursive: true })
let role='ADMIN', apiStatus=200, pauseApi=false, changes=0, queries=[]
let users=Array.from({length:12},(_,i)=>({id:i+1,displayName:i===0?'管理者':'ユーザー'+(i+1),email:'user'+(i+1)+'@example.test',role:i===0?'ADMIN':'USER',enabled:true,bio:'技術について学んでいます。',avatarUrl:null,createdAt:'2026-11-26T00:00:00',articleCount:i}))
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/fixture-image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if(url.pathname === '/api/users/me') return res.end(JSON.stringify({...users[0],role}))
    if(url.pathname.startsWith('/api/admin/users')) {
      if(pauseApi) await new Promise(r=>setTimeout(r,600))
      res.statusCode=apiStatus
      if(apiStatus!==200) return res.end(JSON.stringify({code:apiStatus===403?'FORBIDDEN':apiStatus===404?'USER_NOT_FOUND':'INTERNAL_ERROR'}))
      if(url.pathname==='/api/admin/users') {
        queries.push(Object.fromEntries(url.searchParams));const q=url.searchParams.get('q')||'',r=url.searchParams.get('role'),e=url.searchParams.get('enabled');
        const list=users.filter(u=>(u.displayName.includes(q)||u.email.includes(q))&&(!r||u.role===r)&&(!e||String(u.enabled)===e));const page=Number(url.searchParams.get('page')||0);
        return res.end(JSON.stringify({content:list.slice(page*10,page*10+10),totalElements:list.length,totalPages:Math.ceil(list.length/10),number:page,size:10}))
      }
      const id=Number(url.pathname.split('/')[4]),u=users.find(u=>u.id===id)
      if(!u){res.statusCode=404;return res.end(JSON.stringify({code:'USER_NOT_FOUND'}))}
      if(req.method==='PATCH'){let body='';for await(const part of req)body+=part;const value=JSON.parse(body);Object.assign(u,value);changes++}
      return res.end(JSON.stringify(u))
    }
    res.statusCode = 404; return res.end('{}')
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
  await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})
  const navigate = async path => {await send('Page.navigate',{url:origin+path})}
  const listReady=()=>until(()=>evaluate("!!document.querySelector('.admin-user-list')"),'user list')
  const detailReady=()=>until(()=>evaluate("!!document.querySelector('.user-profile')"),'user detail')
  await navigate('/admin/users');await until(()=>evaluate("location.pathname==='/login'"),'guest redirect')
  assert.equal(await evaluate("new URLSearchParams(location.search).get('redirect')"),'/admin/users')
  await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")
  role='USER';await navigate('/admin/users');await until(()=>evaluate("document.body.innerText.includes('403')"),'USER denied')
  role='ADMIN';pauseApi=true;await navigate('/admin/users');await until(()=>evaluate("document.body.innerText.includes('ユーザーを読み込み中')"),'loading');await listReady();pauseApi=false
  assert.equal(await evaluate("document.querySelectorAll('.admin-user-list li').length"),10)
  await click("document.querySelector('.user-pagination button:last-child')");await until(()=>evaluate("document.querySelectorAll('.admin-user-list li').length===2"),'pagination')
  assert.equal(queries.at(-1).page,'1')
  await evaluate("document.querySelector('[name=q]').value='user2';document.querySelector('[name=q]').dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("document.querySelectorAll('.admin-user-list li').length===1"),'search');assert.equal(queries.at(-1).q,'user2');assert.equal(queries.at(-1).page,'0')
  await evaluate("document.querySelector('[name=q]').value='';document.querySelector('[name=q]').dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('[name=role]').value='ADMIN';document.querySelector('[name=role]').dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>queries.at(-1)?.role==='ADMIN','role filter');await listReady()
  await evaluate("document.querySelector('[name=enabled]').value='false';document.querySelector('[name=enabled]').dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("document.body.innerText.includes('該当するユーザーはいません')"),'empty');assert.equal(queries.at(-1).enabled,'false')
  await click("document.querySelector('.admin-filter button[type=button]')");await listReady()
  for(const width of [1440,1280,768,390]) {await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'),'list overflow '+width);await screenshot('users-'+width)}
  await navigate('/admin/users/2');await detailReady();assert.ok(await evaluate("document.querySelector('.user-profile').innerText.includes('user2@example.test')"))
  await click("document.querySelector('section.user-actions button')");await until(()=>evaluate("document.querySelector('dialog').open"),'role dialog')
  assert.equal(changes,0);await click("document.querySelector('dialog button')");assert.equal(changes,0)
  await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>evaluate("document.querySelector('.user-profile').innerText.includes('ADMIN')"),'promotion');assert.equal(changes,1)
  pauseApi=true;await click("document.querySelector('section.user-actions button:last-child')");await click("document.querySelector('dialog button:last-child')");assert.ok(await evaluate("document.querySelector('dialog button:last-child').disabled"));await until(()=>evaluate("document.querySelector('.user-profile').innerText.includes('無効')"),'disable');pauseApi=false
  await click("document.querySelector('section.user-actions button:last-child')");await click("document.querySelector('dialog button:last-child')");await until(()=>changes===3,'reenable');await until(()=>evaluate("!document.querySelector('dialog').open"),'modal closed')
  apiStatus=500;await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>evaluate("!!document.querySelector('.admin-users [role=alert]')"),'mutation failure');assert.equal(changes,3);assert.ok(await evaluate("document.querySelector('.user-profile').innerText.includes('ADMIN')"),'failure preserves state')
  apiStatus=200;await navigate('/admin/users/2');await detailReady()
  for(const width of [1440,1280,768,390]) {await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'),'detail overflow '+width);await screenshot('detail-'+width)}
  await navigate('/admin/users/1');await detailReady();assert.equal(await evaluate("document.querySelectorAll('section.user-actions button:disabled').length"),2)
  for(const status of [403,404,500]) {apiStatus=status;await navigate('/admin/users/2');await until(()=>evaluate("!!document.querySelector('.admin-users [role=alert]')"),'detail '+status);assert.equal(await evaluate("document.querySelectorAll('.user-profile').length"),0)}
  apiStatus=500;await navigate('/admin/users');await until(()=>evaluate("!!document.querySelector('.admin-users [role=alert]')"),'list failure')
  apiStatus=200;await click("[...document.querySelectorAll('.admin-users button')].find(b=>b.textContent==='再試行')");await listReady()
  assert.equal(errors.length,0,JSON.stringify(errors))
  console.log('PASS: admin users guest/USER guard; list/search/role/status/page/empty/loading; detail; confirmation/cancel/promote/disable/enable; failure preserves state; 403/404/500; 1440/1280/768/390. Mock APIs only.')

} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
