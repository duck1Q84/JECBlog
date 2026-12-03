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
const artifacts = resolve(root, '../backend/target/admin-dashboard-browser')
await mkdir(artifacts, { recursive: true })
let role = 'USER', profileStatus = 200, apiStatus = 200, apiCalls = 0, pauseApi = false, empty = false
const payload = {totalUsers:23,totalArticles:12,publishedArticles:8,draftArticles:4,totalComments:31,totalCategories:7,totalTags:19,
recentArticles:[{id:1,title:'管理画面のテスト記事',authorDisplayName:'Alice',status:'DRAFT',createdAt:'2026-11-26T00:00:00'}],
recentUsers:[{id:1,displayName:'Alice',role:'ADMIN',createdAt:'2026-11-26T00:00:00'}]}
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/fixture-image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if(url.pathname === '/api/users/me') {res.statusCode=profileStatus;return res.end(JSON.stringify(profileStatus === 200 ? {id:1,displayName:'Alice',email:'alice@example.test',role} : {code:'UNAUTHORIZED'}))}
    if(url.pathname === '/api/admin/dashboard') {
      apiCalls++; if(pauseApi) await new Promise(r=>setTimeout(r,700));
      if(apiStatus === 'network') {req.socket.destroy();return}
      res.statusCode=apiStatus;
      const value = empty ? Object.fromEntries(Object.entries(payload).map(([k,v])=>[k,Array.isArray(v)?[]:0])) : payload;
      return res.end(JSON.stringify(apiStatus===200 ? value : {code:apiStatus===403?'FORBIDDEN':'INTERNAL_ERROR'}))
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
  const dashboardReady=()=>until(()=>evaluate("!!document.querySelector('[data-stat=totalUsers]')"),'dashboard ready')
  await navigate('/admin')
  await until(()=>evaluate("location.pathname==='/login' && new URLSearchParams(location.search).get('redirect')==='/admin'"),'guest login redirect')
  await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token'); sessionStorage.setItem('role','ADMIN')")
  await navigate('/admin')
  await until(()=>evaluate("document.body.innerText.includes('403 アクセス権限がありません')"),'USER forbidden despite fake stored role')
  assert.equal(apiCalls,0)
  role='ADMIN';pauseApi=true;await navigate('/admin')
  await until(()=>evaluate("document.body.innerText.includes('統計データを読み込み中')"),'loading')
  await dashboardReady();pauseApi=false
  assert.ok(await evaluate("document.querySelector('[data-stat=totalUsers]').innerText.includes('23')"))
  assert.ok(await evaluate("document.querySelector('.recent-articles').innerText.includes('管理画面のテスト記事')"))
  assert.ok(await evaluate("document.querySelector('.recent-users').innerText.includes('管理者')"))
  assert.ok(await evaluate("document.querySelector('.recent-articles time').innerText.includes('9:00:00')"),'explicit JST display')
  assert.equal(await evaluate("document.querySelectorAll('.admin-navigation button:disabled').length"),0)
  assert.equal(await evaluate("[...document.querySelectorAll('.admin-navigation a')].filter(a=>['/admin/categories','/admin/tags'].includes(a.getAttribute('href'))).length"),2)
  assert.equal(await evaluate("document.querySelector('.dashboard-link').getAttribute('aria-current')"),'page')
  for(const width of [1440,1280,768,390]) {
    await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false})
    assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'),'overflow '+width)
    if(width<900) {
      assert.equal(await evaluate("getComputedStyle(document.querySelector('.admin-navigation')).display"),'none')
      await click("document.querySelector('.menu-toggle')")
      assert.equal(await evaluate("document.querySelector('.menu-toggle').getAttribute('aria-expanded')"),'true')
      await screenshot('menu-'+width)
      await click("document.querySelector('.menu-toggle')")
    }
    await screenshot('dashboard-'+width)
  }
  empty=true;await navigate('/admin');await dashboardReady()
  assert.ok(await evaluate("document.body.innerText.includes('記事はまだありません') && document.body.innerText.includes('ユーザーはまだいません')"))
  empty=false;apiStatus=500;await navigate('/admin')
  await until(()=>evaluate("!!document.querySelector('.admin-content [role=alert]')"),'API failure')
  assert.equal(await evaluate("document.querySelectorAll('.stat-card').length"),0)
  apiStatus=200;await click("document.querySelector('.admin-content button')");await dashboardReady()
  apiStatus='network';await navigate('/admin');await until(()=>evaluate("document.body.innerText.includes('サーバーに接続できません')"),'network error')
  apiStatus=403;await navigate('/admin');await until(()=>evaluate("document.querySelector('.admin-content')?.innerText.includes('403')"),'API forbidden')
  assert.equal(await evaluate("document.querySelectorAll('.stat-card').length"),0)
  apiStatus=401;await navigate('/admin');await until(()=>evaluate("location.pathname==='/login'"),'expired token')
  assert.equal(await evaluate("sessionStorage.getItem('jecblog.accessToken')"),null)
  assert.equal(await evaluate("new URLSearchParams(location.search).get('redirect')"),'/admin')
  await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")
  profileStatus=500;apiStatus=200;const before=apiCalls;await navigate('/admin');await until(()=>evaluate("!!document.querySelector('.admin-access [role=alert]')"),'profile unavailable')
  assert.equal(apiCalls,before)
  profileStatus=200;await click("document.querySelector('.admin-access button')");await dashboardReady()
  await click("document.querySelector('.menu-toggle')");await click("document.querySelector('.admin-nav-footer button')")
  await until(()=>evaluate("location.pathname==='/'"),'logout returns blog')
  assert.equal(await evaluate("sessionStorage.getItem('jecblog.accessToken')"),null)
  assert.equal(errors.length,0,JSON.stringify(errors))
  console.log('PASS: Guest redirect, USER forbidden despite storage role, fresh profile verification, ADMIN data, JST, loading/empty/500/network/403/401, retry, disabled menus, logout, 1440/1280/768/390. Fixture APIs only.')
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
