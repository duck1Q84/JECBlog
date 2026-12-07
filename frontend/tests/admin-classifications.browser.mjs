// Dependency-free UI smoke test against the built app and fixture APIs only.
// Run after npm.cmd run build: node tests/admin-classifications.browser.mjs
import { createServer } from 'node:http'
import { readFile, writeFile, mkdtemp, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'
const root = fileURLToPath(new URL('../', import.meta.url))
const artifacts = resolve(root, '../backend/target/admin-classifications-browser')
await mkdir(artifacts, { recursive: true })
let role = 'ADMIN', apiStatus = 200, pauseApi = false, writes = [], queries = [], nextId = 101
const now = '2026-12-03T03:00:00'
let deleteCode = ''
const data = {
  categories: Array.from({ length: 25 }, (_, i) => ({ id: i + 1, name: i === 0 ? 'バックエンド' : i === 24 ? 'その他' : 'カテゴリ' + (i + 1), slug: i === 0 ? 'backend' : i === 24 ? 'other' : 'category-' + (i + 1), description: i === 0 ? 'サーバー側の開発技術、API、認証処理などに関する記事' : null, articleCount: i, createdAt: now, updatedAt: now, fallback: i === 24 })),
  tags: [{ id: 1, name: 'Spring Boot', slug: 'spring-boot', articleCount: 72, createdAt: now, updatedAt: now }, { id: 2, name: 'スパム', slug: 'spam', articleCount: 3, createdAt: now, updatedAt: now }],
}
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if (url.pathname === '/api/users/me') return res.end(JSON.stringify({ id: 1, displayName: '管理者', role }))
    const match = url.pathname.match(/^\/api\/admin\/(categories|tags)(?:\/(\d+))?$/)
    if (match) {
      if (pauseApi) await new Promise(r => setTimeout(r, 600))
      res.statusCode = apiStatus
      if (apiStatus !== 200) return res.end(JSON.stringify({ code: apiStatus === 403 ? 'FORBIDDEN' : apiStatus === 404 ? 'TAG_NOT_FOUND' : 'INTERNAL_ERROR' }))
      const list = data[match[1]], id = Number(match[2])
      let body = ''; for await (const part of req) body += part
      if (req.method === 'GET' && !match[2]) {
        queries.push(Object.fromEntries(url.searchParams))
        const q = url.searchParams.get('q') || '', page = Number(url.searchParams.get('page') || 0)
        const found = list.filter(c => c.name.includes(q) || c.slug.includes(q))
        return res.end(JSON.stringify({ content: found.slice(page * 20, page * 20 + 20), totalElements: found.length, totalPages: Math.ceil(found.length / 20), number: page, size: 20 }))
      }
      if (req.method === 'POST' || req.method === 'PUT') {
        const input = JSON.parse(body); writes.push({ method: req.method, kind: match[1], input })
        const prefix = match[1] === 'tags' ? 'TAG' : 'CATEGORY'
        if (list.some(c => c.id !== id && c.slug === input.slug)) { res.statusCode = 409; return res.end(JSON.stringify({ code: prefix + '_SLUG_EXISTS' })) }
        if (list.some(c => c.id !== id && c.name === input.name)) { res.statusCode = 409; return res.end(JSON.stringify({ code: prefix + '_NAME_EXISTS' })) }
        if (req.method === 'POST') { const created = { id: nextId++, articleCount: 0, createdAt: now, updatedAt: now, ...input }; list.push(created); res.statusCode = 201; return res.end(JSON.stringify(created)) }
      }
      const item = list.find(c => c.id === id)
      if (!item) { res.statusCode = 404; return res.end(JSON.stringify({ code: match[1] === 'tags' ? 'TAG_NOT_FOUND' : 'CATEGORY_NOT_FOUND' })) }
      if (req.method === 'PUT') { Object.assign(item, JSON.parse(body), { updatedAt: '2026-12-03T04:00:00' }); return res.end(JSON.stringify(item)) }
      if (req.method === 'DELETE' && item.fallback) { res.statusCode = 409; return res.end(JSON.stringify({ code: 'CATEGORY_PROTECTED' })) }
      if (req.method === 'DELETE' && deleteCode) { res.statusCode = 409; return res.end(JSON.stringify({ code: deleteCode })) }
      if (req.method === 'DELETE') { writes.push({ method: 'DELETE', kind: match[1], id }); list.splice(list.indexOf(item), 1); res.statusCode = 204; return res.end() }
      return res.end(JSON.stringify(item))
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
const click = expression => evaluate(expression + '.click()')
const text = value => evaluate('document.body.innerText.includes(' + JSON.stringify(value) + ')')
const setValue = (selector, value) => evaluate(`(()=>{const e=document.querySelector(${JSON.stringify(selector)});e.value=${JSON.stringify(value)};e.dispatchEvent(new Event('input',{bubbles:true}))})()`)
const value = selector => evaluate(`document.querySelector(${JSON.stringify(selector)}).value`)
const screenshot = async name => {
  const shot = await send('Page.captureScreenshot', { format: 'png' })
  await writeFile(join(artifacts, name + '.png'), Buffer.from(shot.data, 'base64'))
}
const widths = async name => {
  for (const width of [1440, 1280, 768, 390]) {
    await send('Emulation.setDeviceMetricsOverride', { width, height: 1000, deviceScaleFactor: 1, mobile: false })
    assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'), name + ' overflows at ' + width)
    await screenshot(name + '-' + width)
  }
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1000, deviceScaleFactor: 1, mobile: false })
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
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1000, deviceScaleFactor: 1, mobile: false })
  const navigate = async path => { await send('Page.navigate', { url: origin + path }) }
  const listReady = () => until(() => evaluate("!!document.querySelector('.admin-classifications .admin-user-list')"), 'list')
  const formReady = () => until(() => evaluate("!!document.querySelector('.classification-form')"), 'form')

  // Permissions: guest goes to login, USER sees 403.
  await navigate('/admin/categories'); await until(() => evaluate("location.pathname==='/login'"), 'guest redirect')
  await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")
  role = 'USER'; await navigate('/admin/categories'); await until(() => text('403'), 'USER denied'); role = 'ADMIN'

  // Category list: menu, loading, paging, search, empty state.
  pauseApi = true; await navigate('/admin/categories'); await until(() => text('カテゴリを読み込み中'), 'loading'); await listReady(); pauseApi = false
  assert.ok(await evaluate("document.querySelector('.categories-link').classList.contains('router-link-active')"))
  assert.ok(!(await text('準備中')))
  assert.equal(await evaluate("document.querySelectorAll('.admin-user-list li').length"), 20)
  assert.ok(await text('記事数：0 件'))
  await click("document.querySelector('.user-pagination button:last-child')"); await until(() => evaluate("document.querySelectorAll('.admin-user-list li').length===5"), 'page 2')
  await setValue('[name=q]', 'backend'); await evaluate("document.querySelector('.admin-filter').requestSubmit()")
  await until(() => evaluate("document.querySelectorAll('.admin-user-list li').length===1"), 'search'); assert.equal(queries.at(-1).q, 'backend'); assert.equal(queries.at(-1).page, '0')
  await setValue('[name=q]', 'no match'); await evaluate("document.querySelector('.admin-filter').requestSubmit()")
  await until(() => text('該当するカテゴリはありません'), 'empty'); await click("document.querySelector('.admin-filter button[type=button]')"); await listReady()
  await widths('categories')

  // Create: slug suggestion, client validation, server 409 on slug, then success.
  await click("document.querySelector('.new-link')"); await formReady()
  assert.ok(await text('カテゴリの新規作成')); assert.ok(!(await evaluate("!!document.querySelector('.admin-danger')")))
  await setValue('[name=name]', 'Spring Boot'); await until(async () => (await value('[name=slug]')) === 'spring-boot', 'slug suggestion')
  await setValue('[name=name]', 'サーバー'); await until(async () => (await value('[name=slug]')) === '', 'no ASCII slug')
  await evaluate("document.querySelector('.classification-form').requestSubmit()")
  await until(() => text('slug を入力してください'), 'client validation'); assert.equal(writes.length, 0)
  assert.equal(await evaluate("document.activeElement.name"), 'slug')
  await setValue('[name=slug]', 'backend'); await setValue('[name=name]', 'バックエンド3')
  assert.equal(await value('[name=slug]'), 'backend', 'manual slug is not overwritten')
  await setValue('[name=description]', '説明文'); await evaluate("document.querySelector('.classification-form').requestSubmit()")
  await until(() => text('この slug は既に使われています'), 'slug conflict'); assert.equal(await value('[name=name]'), 'バックエンド3')
  assert.deepEqual(writes.at(-1).input, { name: 'バックエンド3', slug: 'backend', description: '説明文' })
  await setValue('[name=slug]', 'backend-3'); await evaluate("document.querySelector('.classification-form').requestSubmit()")
  await until(() => evaluate("location.pathname==='/admin/categories/101'"), 'created'); await until(() => text('カテゴリを作成しました'), 'created notice')
  await until(async () => (await value('[name=name]')) === 'バックエンド3', 'loaded created')

  // Edit: slug-change warning, save, failure keeps input.
  await navigate('/admin/categories/1'); await formReady(); await until(async () => (await value('[name=slug]')) === 'backend', 'edit loaded')
  assert.ok(await text('0 件（公開・下書き、参照のみ）'))
  await setValue('[name=slug]', 'server-side'); await until(() => text('既存の URL は使えなくなります'), 'slug warning')
  await evaluate("document.querySelector('.classification-form').requestSubmit()"); await until(() => text('変更を保存しました'), 'saved')
  assert.equal(data.categories[0].slug, 'server-side')
  apiStatus = 500; await setValue('[name=name]', '失敗する名前'); await evaluate("document.querySelector('.classification-form').requestSubmit()")
  await until(() => evaluate("!!document.querySelector('[role=alert]')"), 'save failure'); assert.equal(await value('[name=name]'), '失敗する名前'); apiStatus = 200
  await widths('category-form')

  // Category delete: articles move to その他; その他 itself is protected.
  await navigate('/admin/categories/25'); await formReady(); await until(async () => (await value('[name=name]')) === 'その他', 'fallback loaded')
  assert.ok(await evaluate("document.querySelector('[name=name]').readOnly"))
  assert.ok(await text('名前の変更と削除はできません'))
  assert.ok(!(await evaluate("!!document.querySelector('.admin-danger') || !!document.querySelector('dialog')")))
  await navigate('/admin/categories?q=その他'); await listReady()
  assert.ok(await evaluate("document.querySelector('.admin-user-list li').innerText.includes('記事の移動先')"))
  assert.equal(await evaluate("document.querySelectorAll('.fallback-badge').length"), 1)
  await navigate('/admin/categories/3'); await formReady(); await until(async () => (await value('[name=name]')) === 'カテゴリ3', 'category loaded')
  assert.ok(!(await evaluate("document.querySelector('[name=name]').readOnly")))
  await click("document.querySelector('section.user-actions .admin-danger')"); await until(() => evaluate("document.querySelector('dialog').open"), 'category dialog')
  const dialogText = await evaluate("document.querySelector('dialog').innerText")
  assert.ok(dialogText.includes('カテゴリを削除しますか') && dialogText.includes('2 件の記事') && dialogText.includes('「その他」カテゴリに移動します'), dialogText)
  await widths('category-delete')
  await click("document.querySelector('dialog button')"); assert.ok(!(await evaluate("document.querySelector('dialog').open")))
  deleteCode = 'FALLBACK_SLUG_TAKEN'
  await click("document.querySelector('section.user-actions .admin-danger')"); await click("document.querySelector('dialog .admin-danger')")
  await until(() => text('slug「other」を別のカテゴリが使っています'), 'fallback slug conflict'); deleteCode = ''
  assert.equal(writes.filter(w => w.method === 'DELETE').length, 0)
  await click("document.querySelector('section.user-actions .admin-danger')"); await click("document.querySelector('dialog .admin-danger')")
  await until(() => evaluate("location.pathname==='/admin/categories'"), 'category deleted')
  await until(() => text('カテゴリ「カテゴリ3」を削除しました。2 件の記事を「その他」に移動しました。'), 'category delete notice')
  assert.deepEqual(writes.at(-1), { method: 'DELETE', kind: 'categories', id: 3 })

  // Tags: menu, edit form without description, delete confirmation.
  await navigate('/admin/tags'); await listReady()
  assert.ok(await evaluate("document.querySelector('.tags-link').classList.contains('router-link-active')"))
  await navigate('/admin/tags/2'); await formReady(); await until(async () => (await value('[name=name]')) === 'スパム', 'tag loaded')
  assert.ok(!(await evaluate("!!document.querySelector('[name=description]')")))
  await widths('tag-form')
  await click("document.querySelector('section.user-actions .admin-danger')"); await until(() => evaluate("document.querySelector('dialog').open"), 'dialog')
  assert.ok(await evaluate("document.querySelector('dialog').innerText.includes('3 件の記事')"))
  await click("document.querySelector('dialog button')"); assert.ok(!(await evaluate("document.querySelector('dialog').open")))
  assert.equal(writes.filter(w => w.method === 'DELETE' && w.kind === 'tags').length, 0)
  apiStatus = 500; await click("document.querySelector('section.user-actions .admin-danger')"); await click("document.querySelector('dialog .admin-danger')")
  await until(() => evaluate("!!document.querySelector('[role=alert]')"), 'delete failure'); assert.equal(data.tags.length, 2); apiStatus = 200
  await click("document.querySelector('section.user-actions .admin-danger')"); pauseApi = true; await click("document.querySelector('dialog .admin-danger')")
  assert.ok(await evaluate("document.querySelector('dialog .admin-danger').disabled"))
  await until(() => evaluate("location.pathname==='/admin/tags'"), 'back to list'); pauseApi = false
  await until(() => text('タグ「スパム」を削除しました'), 'delete notice'); await listReady()
  assert.equal(await evaluate("document.querySelectorAll('.admin-user-list li').length"), 1)

  // Load errors on the edit page.
  for (const code of [403, 404, 500]) { apiStatus = code; await navigate('/admin/tags/1'); await until(() => evaluate("!!document.querySelector('[role=alert]')"), 'error ' + code) }
  apiStatus = 200
  assert.equal(errors.length, 0, JSON.stringify(errors))
  console.log('PASS: admin categories/tags permissions, menu, list paging/search/empty, slug suggestion, validation, 409 field errors, create/edit, category delete to その他 and protected fallback, tag delete confirmation and failure, load errors, 1440/1280/768/390. Mock APIs only.')
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
