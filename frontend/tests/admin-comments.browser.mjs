// Dependency-free UI smoke test against the built app and fixture APIs only.
// Run after npm.cmd run build: node tests/admin-comments.browser.mjs
import { createServer } from 'node:http'
import { readFile, writeFile, mkdtemp, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../', import.meta.url))
const artifacts = resolve(root, '../backend/target/admin-comments-browser')
await mkdir(artifacts, { recursive: true })
let role='ADMIN',apiStatus=200,pauseApi=false,changes=0,queries=[]
let comments=Array.from({length:12},(_,i)=>({id:i+1,content:'コメント'+(i+1),author:{id:2,displayName:'投稿者'},articleId:1,articleTitle:'テスト記事',articleStatus:'PUBLISHED',articleDeleted:i===2,parentCommentId:i===1?1:null,status:i===2?'DELETED':'VISIBLE',createdAt:'2026-11-30T00:00:00',updatedAt:'2026-11-30T00:00:00',adminHiddenAt:null}))
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/fixture-image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if (url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type', 'application/json')
    if(url.pathname==='/api/users/me')return res.end(JSON.stringify({id:1,displayName:'管理者',role}))
    if(url.pathname.startsWith('/api/admin/comments')){
      if(pauseApi)await new Promise(r=>setTimeout(r,600));res.statusCode=apiStatus
      if(apiStatus!==200)return res.end(JSON.stringify({code:apiStatus===403?'FORBIDDEN':apiStatus===404?'COMMENT_NOT_FOUND':'INTERNAL_ERROR'}))
      if(url.pathname==='/api/admin/comments'){
        queries.push(Object.fromEntries(url.searchParams));const q=url.searchParams.get('q')||'',st=url.searchParams.get('status'),au=url.searchParams.get('author')||'',ar=url.searchParams.get('article')||'';
        const list=comments.filter(c=>c.content.includes(q)&&c.author.displayName.includes(au)&&c.articleTitle.includes(ar)&&(!st||c.status===st)),page=Number(url.searchParams.get('page')||0)
        return res.end(JSON.stringify({content:list.slice(page*10,page*10+10),totalElements:list.length,totalPages:Math.ceil(list.length/10),number:page,size:10}))
      }
      const c=comments.find(c=>c.id===Number(url.pathname.split('/')[4]));if(!c){res.statusCode=404;return res.end(JSON.stringify({code:'COMMENT_NOT_FOUND'}))}
      if(req.method==='PATCH'){let body='';for await(const part of req)body+=part;c.status=JSON.parse(body).hidden?'HIDDEN':'VISIBLE';changes++;return res.end(JSON.stringify(c))}
      const replies=comments.filter(r=>r.parentCommentId===c.id)
      return res.end(JSON.stringify({comment:c,parent:comments.find(r=>r.id===c.parentCommentId)||null,replies:{content:replies,totalElements:replies.length,totalPages:replies.length?1:0,number:0,size:20}}))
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
  const listReady=()=>until(()=>evaluate("!!document.querySelector('.admin-user-list')"),'comment list')
  const detailReady=()=>until(()=>evaluate("!!document.querySelector('.admin-comment-detail section.user-actions')"),'detail')
  await navigate('/admin/comments');await until(()=>evaluate("location.pathname==='/login'"),'guest');await evaluate("sessionStorage.setItem('jecblog.accessToken','fixture-token')")
  role='USER';await navigate('/admin/comments');await until(()=>evaluate("document.body.innerText.includes('403')"),'USER denied');role='ADMIN';pauseApi=true;await navigate('/admin/comments');await until(()=>evaluate("document.body.innerText.includes('コメントを読み込み中')"),'loading');await listReady();pauseApi=false
  assert.equal(await evaluate("document.querySelectorAll('.admin-user-list li').length"),10)
  await click("document.querySelector('.user-pagination button:last-child')");await until(()=>evaluate("document.querySelectorAll('.admin-user-list li').length===2"),'pagination')
  await evaluate("for(const [k,v] of Object.entries({q:'コメント3',author:'投稿者',article:'テスト',status:'DELETED'})){const e=document.querySelector('[name='+k+']');e.value=v;e.dispatchEvent(new Event(k==='status'?'change':'input',{bubbles:true}))}document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("document.querySelectorAll('.admin-user-list li').length===1"),'filters');assert.equal(queries.at(-1).status,'DELETED');assert.equal(queries.at(-1).page,'0')
  assert.ok(await evaluate("document.body.innerText.includes('記事削除済み')"))
  await evaluate("document.querySelector('[name=q]').value='no match';document.querySelector('[name=q]').dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('.admin-filter').requestSubmit()")
  await until(()=>evaluate("document.body.innerText.includes('該当するコメントはありません')"),'empty');await click("document.querySelector('.admin-filter button[type=button]')");await listReady()
  for(const width of [1440,1280,768,390]){await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'));await screenshot('comments-'+width)}
  await navigate('/admin/comments/1');await detailReady();assert.ok(await evaluate("document.body.innerText.includes('直接の返信（1 件）')"))
  await click("document.querySelector('section.user-actions button')");await until(()=>evaluate("document.querySelector('dialog').open"),'dialog');await click("document.querySelector('dialog button')");assert.equal(changes,0)
  await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>changes===1,'hide');await until(()=>evaluate("document.body.innerText.includes('コメントを非表示にしました')"),'success')
  apiStatus=500;await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>evaluate("!!document.querySelector('[role=alert]')"),'failure');assert.equal(comments[0].status,'HIDDEN');apiStatus=200
  await click("document.querySelector('section.user-actions button')");await click("document.querySelector('dialog button:last-child')");await until(()=>changes===2,'restore');await until(()=>evaluate("document.body.innerText.includes('コメントを表示に戻しました')"),'restored')
  for(const width of [1440,1280,768,390]){await send('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'));await screenshot('detail-'+width)}
  await navigate('/admin/comments/3');await detailReady();assert.equal(await evaluate("document.querySelectorAll('section.user-actions button').length"),0);assert.ok(await evaluate("document.body.innerText.includes('記事削除済み')"));assert.equal(await evaluate("Array.from(document.links).filter(a=>a.pathname==='/articles/1').length"),0)
  for(const code of [403,404,500]){apiStatus=code;await navigate('/admin/comments/1');await until(()=>evaluate("!!document.querySelector('[role=alert]')"),'error '+code)}
  assert.equal(errors.length,0,JSON.stringify(errors))
  console.log('PASS: Admin comments permissions, DB-query parameters/page, loading/empty/errors, hide/restore confirmations, deleted states, replies, responsive 1440/1280/768/390. Mock APIs only.')

} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
