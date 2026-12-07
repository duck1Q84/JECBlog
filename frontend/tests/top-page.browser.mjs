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
const artifacts = resolve(root, '../backend/target/top-page-browser')
await mkdir(artifacts, { recursive: true })
const categories = [{ id: 1, name: 'バックエンド', slug: 'backend' }, { id: 2, name: 'フロントエンド', slug: 'frontend' }]
const tags = [{ id: 1, name: 'Java', slug: 'java' }, { id: 2, name: 'SpringBoot', slug: 'springboot' },
  ...Array.from({ length: 38 }, (_, i) => ({ id: i + 3, name: 'Tag ' + i, slug: 'tag-' + i }))]
const articles = Array.from({ length: 13 }, (_, i) => ({
  id: i + 1, title: 'Spring BootでJWT認証を実装する方法 ' + (i + 1), content: i === 12 ? '# Heading\n\n**JWT** sample `body`' : 'JWT sample body',
  status: 'PUBLISHED', author: { id: 1, displayName: 'Alice' },
  category: categories[i % 2], tags: i % 3 ? tags.slice(0, 2) : tags.slice(0, 1),
  createdAt: '2026-10-22T10:00:00', updatedAt: '2026-10-22T10:00:00',
}))
let fail = false, latestQuery = null
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/fixture-image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if (url.pathname === '/api/categories') return res.end(JSON.stringify(categories))
    if (url.pathname === '/api/tags') return res.end(JSON.stringify(tags))
    if (url.pathname === '/api/articles/search') {
      articles.forEach(a => { a.coverImageUrl = 'http://' + req.headers.host + '/fixture-image.png' })
      latestQuery = url.search
      if (fail) { res.statusCode = 500; return res.end('{}') }
      assert.equal(url.searchParams.get('publicOnly'), 'true')
      const q = url.searchParams.get('q') ?? ''
      const category = url.searchParams.get('category')
      const selected = url.searchParams.getAll('tag')
      let matching = articles.filter(a => (!category || a.category.slug === category)
        && selected.every(t => a.tags.some(tag => tag.slug === t))
        && (a.title.includes(q) || a.content.includes(q)))
      matching = [...matching].sort((a, b) => url.searchParams.get('sort') === 'popular' ? a.id - b.id : b.id - a.id)
      const page = Number(url.searchParams.get('page') ?? 0), size = Number(url.searchParams.get('size') ?? 10)
      return res.end(JSON.stringify({ content: matching.slice(page * size, (page + 1) * size),
        totalElements: matching.length, totalPages: Math.ceil(matching.length / size), page, size }))
    }
    if (/^\/api\/articles\/\d+$/.test(url.pathname)) return res.end(JSON.stringify(articles[0]))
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
  await send('Emulation.setDeviceMetricsOverride', { width: 1340, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: origin })
  await ready()
  // Card excerpts are plain text, not raw Markdown.
  assert.equal(await evaluate("document.querySelector('.article-excerpt').textContent"), 'Heading JWT sample body')
  assert.equal(await evaluate("document.querySelectorAll('.article-card').length"), 10)
  assert.ok(await evaluate("document.body.innerText.includes('検索結果：13件')"))
  await until(()=>evaluate('document.querySelector(".thumbnail img")?.naturalWidth > 0'),'top thumbnail');
  assert.equal(await evaluate('document.documentElement.lang'),'ja');
  await screenshot('desktop')
  await click("document.querySelector('.category-list input')")
  await until(() => evaluate("location.search.includes('category=backend') && document.body.innerText.includes('検索結果：7件')"), 'category filter')
  await click("document.querySelectorAll('.quick-tags button')[1]")
  await until(() => evaluate("location.search.includes('tag=springboot') && document.body.innerText.includes('検索結果：4件')"), 'combined filter')
  await click("document.querySelectorAll('.quick-tags button')[0]")
  await until(() => evaluate("new URLSearchParams(location.search).getAll('tag').length === 2"), 'multiple tags')
  assert.ok(latestQuery.includes('tag=java') && latestQuery.includes('tag=springboot'))
  await evaluate("document.querySelector('.header-search input').value = 'JWT'; document.querySelector('.header-search input').dispatchEvent(new Event('input', {bubbles:true})); document.querySelector('.header-search').requestSubmit()")
  await until(() => evaluate("location.search.includes('q=JWT')"), 'keyword combination')
  await send('Page.reload')
  await ready()
  assert.equal(await evaluate("document.querySelectorAll('.quick-tags button[aria-pressed=true]').length"), 2)
  assert.equal(await evaluate("document.querySelector('.header-search input').value"), 'JWT')
  await click("document.querySelector('.all-tags')")
  await until(() => evaluate("document.querySelector('dialog').open"), 'tag dialog')
  await screenshot('tags')
  assert.ok(await evaluate("document.querySelector('.all-tag-grid').scrollHeight > document.querySelector('.all-tag-grid').clientHeight"))
  await evaluate("const field = document.querySelector('dialog input'); field.value = 'Spring'; field.dispatchEvent(new Event('input', {bubbles:true}))")
  await until(() => evaluate("document.querySelectorAll('.all-tag-grid button').length === 1"), 'tag search')
  await click("document.querySelector('.dialog-heading button')")
  await click("document.querySelector('.reset-filters')")
  await until(() => evaluate("location.search === '' && document.querySelectorAll('.article-card').length === 10"), 'clear filters')
  await click("document.querySelectorAll('.pagination button')[1]")
  await until(() => evaluate("location.search.includes('page=1') && document.querySelectorAll('.article-card').length === 3"), 'pagination')
  await evaluate('history.back()')
  await until(() => evaluate("location.search === '' && document.querySelectorAll('.article-card').length === 10"), 'back')
  await evaluate('history.forward()')
  await until(() => evaluate("location.search.includes('page=1') && document.querySelectorAll('.article-card').length === 3"), 'forward')
  await click("document.querySelector('input[value=popular]')")
  await until(() => evaluate("location.search.includes('sort=popular') && !location.search.includes('page=')"), 'sort resets page')
  await ready()
  assert.ok(latestQuery.includes('sort=popular'))
  await evaluate("document.querySelector('.header-search input').value='no-match'; document.querySelector('.header-search input').dispatchEvent(new Event('input', {bubbles:true})); document.querySelector('.header-search').requestSubmit()")
  await until(() => evaluate("document.body.innerText.includes('該当する記事はありません')"), 'empty state')
  fail = true
  await click("document.querySelector('.reset-filters')")
  await until(() => evaluate("!!document.querySelector('.article-results [role=alert]')"), 'error state')
  fail = false
  await click("document.querySelector('.article-results [role=alert] button')")
  await ready()
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await screenshot('mobile')
  assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'), 'mobile must not overflow')
  await click("document.querySelector('.article-card h3 a')")
  await until(() => evaluate("document.querySelector('main article h1')?.textContent.includes('JWT')"), 'guest detail')
  assert.ok(await evaluate("!location.pathname.includes('login')"))
  await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")
  await send('Page.navigate', { url: origin })
  await ready()
  assert.ok(await evaluate("document.querySelector('.header-links').innerText.includes('マイページ')"))
  await click("document.querySelector('.header-links button')")
  await until(() => evaluate("document.querySelector('.header-links').innerText.includes('ログイン')"), 'logout')
  assert.equal(errors.length, 0, JSON.stringify(errors))
  console.log('PASS: desktop/mobile, combination, tag panel/search, URL reload/history, pagination, sort, empty/error/retry, guest detail and auth header.')
  console.log('Fixture APIs only. Screenshots: ' + artifacts)
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
