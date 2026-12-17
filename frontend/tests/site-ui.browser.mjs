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
const artifacts = resolve(root, '../backend/target/site-ui-browser')
await mkdir(artifacts, { recursive: true })
const categories = [{ id: 1, name: 'バックエンド', slug: 'backend' }, { id: 2, name: 'フロントエンド', slug: 'frontend' }]
const tags = [{ id: 1, name: 'Java', slug: 'java' }, { id: 2, name: 'SpringBoot', slug: 'springboot' },
  ...Array.from({ length: 38 }, (_, i) => ({ id: i + 3, name: 'Tag ' + i, slug: 'tag-' + i }))]
const articles = Array.from({ length: 13 }, (_, i) => ({
  id: i + 1, title: 'Spring BootでJWT認証を実装する方法 ' + (i + 1), content: 'JWT sample body',
  status: 'PUBLISHED', author: { id: 1, displayName: 'Alice' },
  category: categories[i % 2], tags: i % 3 ? tags.slice(0, 2) : tags.slice(0, 1),
  createdAt: '2026-10-22T10:00:00', updatedAt: '2026-10-22T10:00:00',
}))
let fail = false, latestQuery = null
let profileFailure = false
const imageUploads = []
let user = {id:1,email:'alice@example.test',displayName:'Alice',bio:'技術の学びを共有しています。',avatarUrl:null,role:'USER'}
const comments = [{id:1,articleId:1,content:'[deleted]',hidden:true,author:null,parentCommentId:null,createdAt:'2026-11-19T09:00:00'}, {id:2,articleId:1,content:'返信は引き続き表示されます。',hidden:false,author:{id:2,displayName:'Bob'},parentCommentId:1,createdAt:'2026-11-19T10:00:00'}]
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/fixture-image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if(url.pathname==='/api/images/'+'cd'.repeat(16)) { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if (url.pathname === '/api/images' && req.method === 'POST') {
      for await (const chunk of req) imageUploads.push({auth:req.headers.authorization,type:req.headers['content-type'],size:chunk.length})
      res.statusCode=201;return res.end(JSON.stringify({url:'/api/images/'+'cd'.repeat(16),contentType:'image/png',size:68}))
    }
    if (url.pathname === '/api/users/me') {
      if(req.method === 'PUT') {let body='';for await(const chunk of req)body+=chunk;if(profileFailure){res.statusCode=500;return res.end('{}')}user={...user,...JSON.parse(body)}}
      return res.end(JSON.stringify(user))
    }
    if (url.pathname === '/api/users/me/articles') return res.end(JSON.stringify({content:[articles[0],{...articles[1],status:'DRAFT'}],page:0,totalPages:1,totalElements:2}))
    if(url.pathname.endsWith('/likes/count')) return res.end('{"count":2}')
    if(url.pathname.endsWith('/likes/me')) return res.end('{"liked":true}')
    if(url.pathname.endsWith('/comments')) return res.end(JSON.stringify(comments))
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
  const pages = [ ['/', '.article-card'], ['/login','main form'], ['/register','.register-submit'], ['/articles/1','.comment-list li'], ['/mypage','.profile-card'], ['/profile/edit','.profile-preview'], ['/articles/new','.editor-form'], ['/articles/1/edit','.editor-form'], ['/missing-page','.not-found-page'] ]
  for (const width of [1440,1280,768,390]) {
    await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false})
    for (const [path,selector] of pages) {
      await send('Page.navigate',{url:origin+path})
      if(path === '/') {await ready(); await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")}
      await until(()=>evaluate('!!document.querySelector('+JSON.stringify(selector)+')'),path+' ready')
      await delay(100)
      assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'),path+' overflows at '+width)
      assert.equal(await evaluate('document.documentElement.lang'),'ja')
      assert.equal(await evaluate("document.querySelectorAll('.site-header').length"),1)
      if(path === '/register') assert.equal(await evaluate("getComputedStyle(document.querySelector('.register-submit')).backgroundColor"),'rgb(23, 105, 255)')
      if(path === '/articles/1') {
        assert.equal(await evaluate("document.querySelectorAll('.comment-list li').length"),2)
        assert.equal(await evaluate("document.querySelector('.is-hidden .comment-body').textContent"),'このコメントは削除されました。')
      }
      await screenshot(width+'-'+(path.replaceAll('/','-')||'top'))
    }
  }
  await send('Page.navigate',{url:origin+'/profile/edit'})
  await until(()=>evaluate('!!document.querySelector(".profile-preview")'),'profile loaded')
  await evaluate("const field=document.querySelector('main input');field.value='変更した表示名';field.dispatchEvent(new Event('input',{bubbles:true}))")
  profileFailure=true
  await evaluate("document.querySelector('main form').requestSubmit()")
  await until(()=>evaluate('!!document.querySelector("main [role=alert]")'),'profile error')
  assert.equal(await evaluate("document.querySelector('main input').value"),'変更した表示名')
  profileFailure=false
  await evaluate("document.querySelector('main form').requestSubmit()")
  await until(()=>evaluate("location.pathname === '/mypage' && !!document.querySelector('.profile-card')"),'profile saved')
  assert.ok(await evaluate("document.querySelector('.profile-card').textContent.includes('変更した表示名')"))
  // Avatar upload: the returned server path fills the field, previews, saves and shows on My Page.
  const avatarFile=join(profile,'avatar.png');await writeFile(avatarFile,Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64'))
  await send('Page.navigate',{url:origin+'/profile/edit'})
  await until(()=>evaluate('!!document.querySelector("[data-testid=image-file]")'),'profile upload ready')
  const fileInput=await send('Runtime.evaluate',{expression:'document.querySelector("[data-testid=image-file]")'})
  await send('DOM.setFileInputFiles',{files:[avatarFile],objectId:fileInput.result.objectId})
  await until(()=>evaluate('document.querySelector("[data-testid=avatar-url]").value==="/api/images/'+'cd'.repeat(16)+'"'),'avatar uploaded')
  await until(()=>evaluate('document.querySelector(".profile-preview img")?.naturalWidth>0'),'avatar preview')
  assert.equal(imageUploads.length>0,true);assert.equal(imageUploads[0].auth,'Bearer fixture-token');assert.match(imageUploads[0].type,/^multipart\/form-data; boundary=/)
  await evaluate("document.querySelector('main form').requestSubmit()")
  await until(()=>evaluate("location.pathname === '/mypage' && document.querySelector('.profile-card img.avatar')?.naturalWidth>0"),'avatar on my page')
  assert.equal(user.avatarUrl,'/api/images/'+'cd'.repeat(16))
  // Role label on My Page: USER and ADMIN both have a Japanese name (ADMIN used to show 「不明」).
  assert.equal(await evaluate("document.querySelector('[data-testid=mypage-role]').textContent.trim()"),'権限：一般ユーザー')
  user={...user,role:'ADMIN'}
  await send('Page.navigate',{url:origin+'/mypage'})
  await until(()=>evaluate("!!document.querySelector('.profile-card .admin-entry')"),'admin entry on my page')
  assert.equal(await evaluate("document.querySelector('[data-testid=mypage-role]').textContent.trim()"),'権限：管理者')
  assert.equal(errors.length,0,JSON.stringify(errors))
  console.log('PASS: 9 pages at 1440/1280/768/390; no horizontal overflow; single Header; deleted reply retained; profile save/error retention, avatar upload, role label. Fixture APIs only.')
  console.log('Screenshots: '+artifacts)
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
