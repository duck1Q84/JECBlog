// Dependency-free UI smoke test against the built app and fixture APIs only.
// Run after npm.cmd run build: node tests/admin-articles.browser.mjs
import { createServer } from 'node:http'
import { readFile, writeFile, mkdtemp, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../', import.meta.url))
const artifacts = resolve(root, '../backend/target/admin-articles-browser')
await mkdir(artifacts, { recursive: true })
let role='ADMIN',apiStatus=200,pauseApi=false,changes=0,queries=[],publicCalls=0
let articles=Array.from({length:12},(_,i)=>({id:i+1,title:'記事'+(i+1),content:'# Markdown本文\n\n<script>bad()</script>',author:{id:2,displayName:'投稿者'},category:{id:1,name:'バックエンド'},tags:[{id:1,name:'Java'}],status:i===0?'DRAFT':'PUBLISHED',createdAt:'2026-11-30T00:00:00',updatedAt:'2026-11-30T00:00:00',adminDeletedAt:null,coverImageUrl:null}))
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/fixture-image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if(url.pathname==='/api/users/me')return res.end(JSON.stringify({id:1,displayName:'管理者',role}))
    if(url.pathname==='/api/categories')return res.end(JSON.stringify([{id:1,name:'バックエンド'}]))
    if(url.pathname.startsWith('/api/articles/'))publicCalls++
    if(url.pathname.startsWith('/api/admin/articles')){
      if(pauseApi)await new Promise(r=>setTimeout(r,600));res.statusCode=apiStatus
      if(apiStatus!==200)return res.end(JSON.stringify({code:apiStatus===403?'FORBIDDEN':apiStatus===404?'ARTICLE_NOT_FOUND':'INTERNAL_ERROR'}))
      if(url.pathname==='/api/admin/articles'){
        queries.push(Object.fromEntries(url.searchParams));const q=url.searchParams.get('q')||'',st=url.searchParams.get('status'),cat=url.searchParams.get('categoryId'),sort=url.searchParams.get('sort');
        const del=url.searchParams.get('deleted')==='true';let list=articles.filter(a=>(del?!!a.adminDeletedAt:!a.adminDeletedAt)&&(a.title.includes(q)||a.author.displayName.includes(q))&&(!st||a.status===st)&&(!cat||String(a.category.id)===cat));if(sort==='oldest')list.reverse();if(sort==='deleted'){if(!del){res.statusCode=400;return res.end('{}')}list.sort((x,y)=>y.adminDeletedAt.localeCompare(x.adminDeletedAt))};const page=Number(url.searchParams.get('page')||0)
        return res.end(JSON.stringify({content:list.slice(page*10,page*10+10),totalElements:list.length,totalPages:Math.ceil(list.length/10),number:page,size:10}))
      }
      const a=articles.find(a=>a.id===Number(url.pathname.split('/')[4]));if(!a){res.statusCode=404;return res.end(JSON.stringify({code:'ARTICLE_NOT_FOUND'}))}
      if(req.method==='PATCH'){let body='';for await(const part of req)body+=part;a.status=JSON.parse(body).status;changes++}
      if(req.method==='DELETE'){a.adminDeletedAt='2026-11-30T01:00:00';changes++;res.statusCode=204;return res.end()}
      return res.end(JSON.stringify(a))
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
  const listReady=()=>until(()=>evaluate("!!document.querySelector('.admin-user-list')"),'article list')
  const detailReady=()=>until(()=>evaluate("!!document.querySelector('.admin-article-detail .user-actions')"),'detail')
  await navigate('/admin/articles');await until(()=>evaluate("location.pathname==='/login'"),'guest');await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")
  role='USER';await navigate('/admin/articles');await until(()=>evaluate("document.body.innerText.includes('403')"),'USER denied');role='ADMIN';pauseApi=true;await navigate('/admin/articles');await until(()=>evaluate("document.body.innerText.includes('記事を読み込み中')"),'loading');await listReady();pauseApi=false
  assert.equal(await evaluate("document.querySelectorAll('.admin-user-list li').length"),10)
  await click("document.querySelector('.user-pagination button:last-child')");await until(()=>evaluate("document.querySelectorAll('.admin-user-list li').length===2"),'pagination')
  await evaluate("document.querySelector('[name=q]').value='記事1';document.querySelector('[name=q]').dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('[name=status]').value='DRAFT';document.querySelector('[name=status]').dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('[name=categoryId]').value='1';document.querySelector('[name=categoryId]').dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("document.querySelectorAll('.admin-user-list li').length===1"),'filters');assert.equal(queries.at(-1).categoryId,'1');assert.equal(queries.at(-1).page,'0')
  await evaluate("document.querySelector('[name=q]').value='no match';document.querySelector('[name=q]').dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("document.body.innerText.includes('該当する記事はありません')"),'empty');await click("document.querySelector('.admin-filter button[type=button]')");await listReady()
  for(const width of [1440,1280,768,390]){await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'));await screenshot('articles-'+width)}
  await navigate('/admin/articles/1');await detailReady();assert.ok(await evaluate("document.querySelector('.markdown-content h1')?.textContent==='Markdown本文'"));assert.equal(publicCalls,0)
  await click("document.querySelector('section.user-actions button')");await until(()=>evaluate("document.querySelector('dialog').open"),'dialog');await click("document.querySelector('dialog button')");assert.equal(changes,0)
  await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>changes===1,'publish');await until(()=>evaluate("document.body.innerText.includes('公開状態を変更しました')"),'success')
  apiStatus=500;await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>evaluate("!!document.querySelector('[role=alert]')"),'failure');assert.equal(articles[0].status,'PUBLISHED');apiStatus=200
  for(const width of [1440,1280,768,390]){await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'));await screenshot('detail-'+width)}
  await click("document.querySelector('section.user-actions .admin-danger')");await until(()=>evaluate("document.querySelector('dialog').open"),'delete confirmation');assert.ok(await evaluate("document.querySelector('dialog').innerText.includes('元に戻すことはできません')"));pauseApi=true;await click("document.querySelector('dialog button:last-child')");assert.ok(await evaluate("document.querySelector('dialog button:last-child').disabled"));await until(()=>evaluate("document.body.innerText.includes('再公開・再削除はできません')"),'deleted');pauseApi=false;assert.equal(publicCalls,0)
  for(const code of [403,404,500]){apiStatus=code;await navigate('/admin/articles/1');await until(()=>evaluate("!!document.querySelector('[role=alert]')"),'error '+code)}
  apiStatus=200;await navigate('/admin/articles');await listReady();assert.equal(queries.at(-1).page,'0')
  // 削除済み: the deleted article is gone from the normal list and listed only under the deleted filter.
  assert.ok(await evaluate("document.body.innerText.includes('11 件の記事')"))
  assert.ok(!(await evaluate("[...document.querySelectorAll('.admin-user-list h2')].some(h=>h.textContent==='記事1')")))
  assert.ok(await evaluate("document.querySelector('.admin-users > .muted').innerText.includes('「削除済み」を選ぶと確認できます')"))
  assert.ok(!(await evaluate("!!document.querySelector('[name=sort] option[value=deleted]')")),'no deletion sort on the normal list')
  await evaluate("document.querySelector('[name=status]').value='DELETED';document.querySelector('[name=status]').dispatchEvent(new Event('change',{bubbles:true}))")
  await until(()=>evaluate("!!document.querySelector('[name=sort] option[value=deleted]')"),'deletion sort option')
  await evaluate("document.querySelector('[name=sort]').value='deleted';document.querySelector('[name=sort]').dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("location.search.includes('status=DELETED') && document.body.innerText.includes('1 件の削除済み記事')"),'deleted list')
  assert.equal(queries.at(-1).deleted,'true');assert.equal(queries.at(-1).status,undefined);assert.equal(queries.at(-1).sort,'deleted')
  const deletedItem=await evaluate("document.querySelector('.admin-user-list li').innerText")
  for(const part of ['記事1','管理者による削除済み','削除前：公開中','削除：2026/11/30 10:00:00 JST'])assert.ok(deletedItem.includes(part),part)
  assert.equal(await evaluate("document.querySelector('.admin-user-list li a').getAttribute('href')"),'/admin/articles/1')
  for(const width of [1440,1280,768,390]){await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'),'deleted overflow '+width);await screenshot('deleted-'+width)}
  await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})
  await evaluate("history.back()");await until(()=>evaluate("!location.search.includes('DELETED') && document.body.innerText.includes('11 件の記事')"),'back to normal list')
  // Leaving the deleted filter drops the deletion sort instead of sending an invalid request.
  await navigate('/admin/articles?status=DELETED&sort=deleted');await listReady()
  await evaluate("document.querySelector('[name=status]').value='PUBLISHED';document.querySelector('[name=status]').dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("location.search.includes('status=PUBLISHED')"),'leave deleted');await listReady()
  assert.equal(queries.at(-1).sort,'newest');assert.equal(queries.at(-1).deleted,undefined)
  await navigate('/admin/articles/1');await detailReady();assert.ok(await evaluate("document.body.innerText.includes('再公開・再削除はできません')"))
  assert.equal(errors.length,0,JSON.stringify(errors))
  console.log('PASS: admin article permissions, server filters/page, loading/empty/errors, safe Markdown, no public detail API, status/delete confirmations, 削除済み filter/deletion sort, preservation on failure, 1440/1280/768/390. Mock APIs only.')

} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
