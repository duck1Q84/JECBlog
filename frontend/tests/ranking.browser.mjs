// Dependency-free UI smoke test against the built app and fixture APIs only.
// Run after npm.cmd run build: node tests/ranking.browser.mjs
import { createServer } from 'node:http'
import { readFile, writeFile, mkdtemp, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../', import.meta.url))
const artifacts = resolve(root, '../backend/target/ranking-browser')
await mkdir(artifacts, { recursive: true })
const article = (id, title, extra = {}) => ({
  id, title, status: 'PUBLISHED', content: '# 見出し\n\n**強調** と [リンク](https://example.test) の本文 ' + 'とても長い本文。'.repeat(20),
  author: { id: 1, displayName: 'Alice' }, createdAt: '2026-11-30T16:00:00', updatedAt: '2026-11-30T16:00:00',
  category: { id: 1, name: 'Backend', slug: 'backend' }, tags: [{ id: 3, name: 'Java', slug: 'java' }], coverImageUrl: null, ...extra,
})
const week = Array.from({ length: 10 }, (_, i) => ({
  rank: i + 1, score: 50 - i * 4, viewCount: 20 - i, likeCount: 5, commentCount: 1,
  article: article(i + 1, i === 0 ? '週間1位の記事 ' + 'とても長いタイトル'.repeat(6) : '週間記事 ' + (i + 1)),
}))
const month = [{ rank: 1, score: 99, viewCount: 9, likeCount: 10, commentCount: 12, article: article(77, '月間1位の記事', { category: null, tags: [] }) }]
const payloads = { week, month, all: [] }
let apiStatus = 200, pausePeriod = '', requested = []
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if (url.pathname === '/api/articles/ranking') {
      const period = url.searchParams.get('period')
      requested.push(period)
      if (period === pausePeriod) await new Promise(r => setTimeout(r, 700))
      res.statusCode = apiStatus
      if (apiStatus !== 200) return res.end(JSON.stringify({ code: 'INTERNAL_ERROR' }))
      return res.end(JSON.stringify({ period, since: null, asOf: '2026-12-01T00:00:00', items: payloads[period] ?? [] }))
    }
    if (url.pathname === '/api/articles/search') return res.end(JSON.stringify({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 }))
    if (url.pathname === '/api/categories' || url.pathname === '/api/tags') return res.end('[]')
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
const click = expression => evaluate(expression + '.click()')
const screenshot = async name => {
  const shot = await send('Page.captureScreenshot', { format: 'png' })
  await writeFile(join(artifacts, name + '.png'), Buffer.from(shot.data, 'base64'))
}
const text = () => evaluate('document.body.innerText')
const ready = () => until(() => evaluate("document.querySelector('.ranking-results')?.getAttribute('aria-busy') === 'false'"), 'ranking loaded')
const current = () => evaluate("document.querySelector('.period-tabs [aria-current=page]')?.dataset.period")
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
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1000, deviceScaleFactor: 1, mobile: false })
  const navigate = async path => { await send('Page.navigate', { url: origin + path }) }

  // Guest reaches the ranking from the header; default period is week.
  await navigate('/')
  await until(() => evaluate("!!document.querySelector('.site-header .ranking-link')"), 'header link')
  await click("document.querySelector('.site-header .ranking-link')")
  await until(() => evaluate("location.pathname === '/ranking' && location.search === ''"), 'ranking route')
  await ready()
  assert.equal(await current(), 'week')
  assert.equal(requested.at(-1), 'week')
  assert.ok(await evaluate("document.querySelector('.site-header .ranking-link').classList.contains('router-link-active')"))
  assert.equal(await evaluate("document.querySelectorAll('.ranking-item').length"), 10)
  assert.equal(await evaluate("document.querySelector('.ranking-item .rank-badge').innerText"), '1')
  assert.ok((await text()).includes('週間1位の記事'))
  const firstItem = await evaluate("document.querySelector('.ranking-item').innerText")
  for (const part of ['スコア', '50', '閲覧', '20', 'いいね', 'コメント', 'Backend', 'Alice', '2026/12/01', '#Java']) assert.ok(firstItem.includes(part), part)
  const excerpt = await evaluate("document.querySelector('.ranking-item .excerpt').innerText")
  assert.ok(excerpt.startsWith('見出し 強調 と リンク の本文') && excerpt.endsWith('…'), excerpt)
  assert.equal(await evaluate("document.querySelector('.ranking-item h3 a').getAttribute('href')"), '/articles/1')
  assert.equal(await evaluate("document.querySelector('.ranking-tags a').getAttribute('href')"), '/?tag=java')

  // Period tabs update the URL and reload.
  await click("document.querySelector('[data-period=month]')")
  await until(() => evaluate("location.search === '?period=month'"), 'month url')
  await until(() => evaluate("document.body.innerText.includes('月間1位の記事')"), 'month data')
  assert.equal(await current(), 'month')
  assert.ok((await evaluate("document.querySelector('.ranking-item').innerText")).includes('未分類'))
  await click("document.querySelector('[data-period=all]')")
  await until(() => evaluate("!!document.querySelector('.empty-state')"), 'empty all-time ranking')
  assert.ok((await text()).includes('この期間に閲覧・いいね・コメントされた記事はまだありません'))
  await send('Page.navigate', { url: origin + '/ranking?period=month' }); await ready()
  await evaluate('history.back()')
  await until(() => evaluate("location.search === '?period=all' && !!document.querySelector('.empty-state')"), 'history back restores period')

  // Unknown period falls back to week.
  await navigate('/ranking?period=year'); await ready()
  assert.equal(await current(), 'week'); assert.equal(requested.at(-1), 'week')

  // A slow earlier response must not overwrite a newer period.
  pausePeriod = 'week'
  await navigate('/ranking')
  await until(() => evaluate("document.body.innerText.includes('ランキングを読み込み中')"), 'loading state')
  await click("document.querySelector('[data-period=month]')")
  await until(() => evaluate("document.body.innerText.includes('月間1位の記事')"), 'newer month response')
  await delay(900)
  assert.ok((await text()).includes('月間1位の記事'))
  assert.ok(!(await text()).includes('週間1位の記事'), 'stale week response ignored')
  pausePeriod = ''

  // Failure and retry.
  apiStatus = 500
  await navigate('/ranking'); await until(() => evaluate("!!document.querySelector('.ranking-results [role=alert]')"), 'api failure')
  assert.equal(await evaluate("document.querySelectorAll('.ranking-item').length"), 0)
  apiStatus = 200
  await click("document.querySelector('.ranking-results [role=alert] button')"); await ready()
  assert.equal(await evaluate("document.querySelectorAll('.ranking-item').length"), 10)

  // Layout for guest and signed-in headers.
  for (const signedIn of [false, true]) {
    if (signedIn) { await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')"); await navigate('/ranking'); await ready() }
    assert.ok(await evaluate("!!document.querySelector('.site-header .ranking-link')"))
    for (const width of [1440, 1280, 768, 390]) {
      await send('Emulation.setDeviceMetricsOverride', { width, height: 1000, deviceScaleFactor: 1, mobile: false })
      await delay(100)
      assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'), 'overflow ' + width + (signedIn ? ' signed-in' : ''))
      assert.ok(await evaluate("[...document.querySelectorAll('.site-header .header-links > *')].every(e => e.scrollWidth <= e.clientWidth + 1)"), 'header text clipped ' + width)
      await screenshot((signedIn ? 'user-' : 'guest-') + width)
    }
    await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1000, deviceScaleFactor: 1, mobile: false })
  }
  assert.equal(errors.length, 0, JSON.stringify(errors))
  console.log('PASS: header link, week default, 10 items with counts/JST/excerpt/tags, month/all tabs, empty, back navigation, invalid period, stale response guard, 500 retry, guest/signed-in 1440/1280/768/390. Fixture APIs only.')
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
