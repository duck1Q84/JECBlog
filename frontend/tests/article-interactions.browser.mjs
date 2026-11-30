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
const artifacts = resolve(root, '../backend/target/article-interactions-browser')
await mkdir(artifacts, { recursive: true })
const alice={id:1,displayName:'Alice'},bob={id:2,displayName:'Bob'};
const article={id:42,title:'Interaction test',content:'# Safe Markdown',status:'PUBLISHED',author:alice,tags:[],createdAt:'2026-11-09'};
let liked=false, failLike=false, failComments=false, writes=0, commentWrites=0, posted;
let comments=[{id:1,content:'Parent',author:alice,parentCommentId:null,hidden:false,createdAt:'2026-11-09T12:00:00'}, {id:2,content:'Bob reply',author:bob,parentCommentId:1,hidden:false,createdAt:'2026-11-09T12:01:00'}];
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type','application/json');const json=(data,status=200)=>{res.statusCode=status;res.end(JSON.stringify(data))};
    if(url.pathname==='/api/users/me')return json(alice);
    if(url.pathname==='/api/articles/42')return json(article);
    if(url.pathname==='/api/articles/404')return json({message:'Article not found'},404);
    if(url.pathname==='/api/articles/42/likes/count')return json({count:liked?1:0});
    if(url.pathname==='/api/articles/42/likes/me')return json({liked});
    if(url.pathname==='/api/articles/42/likes'){
      if(failLike)return json({message:'Like failed'},500);
      writes++;await new Promise(r=>setTimeout(r,100));liked=req.method==='POST';res.statusCode=204;return res.end();
    }
    if(url.pathname==='/api/articles/42/comments'){
      if(failComments)return json({message:'Comments failed'},500);
      if(req.method==='POST'){
        let body='';for await(const chunk of req)body+=chunk;posted=JSON.parse(body);commentWrites++;
        assert.equal(posted.userId,undefined);await new Promise(r=>setTimeout(r,100));
        const comment={...posted,id:comments.length+1,author:alice,hidden:false,createdAt:'2026-11-09T12:02:00'};comments.push(comment);return json(comment,201);
      }return json(comments);
    }
    if(url.pathname.startsWith('/api/comments/')){
      const c=comments.find(c=>c.id===Number(url.pathname.split('/').at(-1)));
      if(!c || c.hidden)return json({message:'Comment not found'},404);
      if(c.author.id!==1)return json({},403);c.hidden=true;c.content='[deleted]';c.author=null;res.statusCode=204;return res.end();
    }
    if(url.pathname==='/api/categories'||url.pathname==='/api/tags')return json([]);
    if(url.pathname==='/api/articles/search')return json({content:[],totalElements:0,totalPages:0});
    return json({},404);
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
  const navigate=path=>send('Page.navigate',{url:origin+path});
  const loaded=()=>until(()=>evaluate('document.querySelectorAll(".comment-list li").length===2 && document.querySelector(".like-count")?.textContent.includes("0")'),'guest interactions');
  const type=async text=>evaluate('(()=>{const e=document.querySelector("#comment-input");e.value='+JSON.stringify(text)+';e.dispatchEvent(new Event("input",{bubbles:true}));})()');
  await navigate('/articles/42');await loaded();
  assert.equal(await evaluate('document.querySelector("#comment-input")'),null);
  assert.equal(await evaluate('document.querySelectorAll(".delete-comment").length'),0);
  await click('document.querySelector(".article-likes button")');await until(()=>evaluate('!!document.querySelector(".article-likes a[href*=login]")'),'guest login prompt');
  await screenshot('guest');
  await evaluate('sessionStorage.setItem("jecblog.accessToken","fixture-token")');await navigate('/articles/42');await loaded();
  await until(()=>evaluate('document.querySelectorAll(".delete-comment").length===1'),'own delete only');
  await evaluate('const b=document.querySelector(".article-likes button");b.click();b.click()');
  await until(()=>evaluate('document.querySelector(".article-likes button").getAttribute("aria-pressed")==="true"'),'like');assert.equal(writes,1);
  await send('Page.reload');await until(()=>evaluate('document.querySelector(".article-likes button")?.getAttribute("aria-pressed")==="true"'),'persisted like');
  await click('document.querySelector(".article-likes button")');await until(()=>evaluate('document.querySelector(".like-count").textContent.includes("0")'),'unlike');
  failLike=true;await click('document.querySelector(".article-likes button")');await until(()=>evaluate('document.querySelector(".article-likes [role=alert]")?.textContent.includes("処理に失敗")'),'like error');
  assert.equal(await evaluate('document.querySelector(".article-likes button").getAttribute("aria-pressed")'),'false');
  failLike=false;await click('document.querySelector(".article-likes [role=alert] button")');
  await type('My comment');await evaluate('const f=document.querySelector(".article-comments form");f.requestSubmit();f.requestSubmit()');
  await until(()=>evaluate('document.querySelectorAll(".comment-list li").length===3'),'post');assert.equal(commentWrites,1);assert.equal(posted.parentCommentId,null);
  await click('document.querySelectorAll(".comment-actions button")[2]');await type('Nested reply');
  await evaluate('document.querySelector(".article-comments form").requestSubmit()');
  await until(()=>evaluate('document.querySelectorAll(".comment-list li").length===4'),'reply');assert.equal(posted.parentCommentId,2);
  await evaluate('window.confirm=()=>true');await click('document.querySelector(".delete-comment")');
  await until(()=>evaluate('document.querySelector(".comment-body").textContent==="このコメントは削除されました。"'),'delete parent');
  assert.equal(await evaluate('document.querySelectorAll(".comment-list li").length'),4);
  const hidden = await evaluate('(()=>{const c=document.querySelector(".comment-list li");return {text:c.textContent,author:!!c.querySelector("strong"),buttons:c.querySelectorAll("button").length,time:c.querySelector("time").dateTime}})()');
  assert.equal(hidden.text.split('このコメントは削除されました。').length-1,1);
  assert.ok(!hidden.text.includes('[deleted]'));assert.equal(hidden.author,false);assert.equal(hidden.buttons,0);
  assert.equal(hidden.time,'2026-11-09T12:00:00');
  assert.equal(await evaluate('document.querySelectorAll(".comment-list li")[1].querySelector(".comment-actions button").textContent'),'返信');
  assert.ok(await evaluate('document.querySelector(".comment-list").textContent.includes("Bob reply")'));
  failComments=true;await type('Retain input');await evaluate('document.querySelector(".article-comments form").requestSubmit()');
  await until(()=>evaluate('document.querySelector(".article-comments [role=alert]")?.textContent.includes("処理に失敗")'),'comment error');
  assert.equal(await evaluate('document.querySelector("#comment-input").value'),'Retain input');failComments=false;
  await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});await screenshot('mobile');assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'));
  comments[1].adminHidden=true;comments[1].content='[hidden]';comments[1].author=null;
  await navigate('/articles/42');await until(()=>evaluate('document.querySelectorAll(".comment-list li").length===4'),'moderated thread');
  const moderated=await evaluate('(()=>{const c=Array.from(document.querySelectorAll("[data-comment-id]")).find(c=>Number(c.dataset.commentId)===2);return {text:c.textContent,author:!!c.querySelector("strong"),buttons:c.querySelectorAll("button").length}})()');
  assert.ok(moderated.text.includes('このコメントは管理者により非表示にされています。'));assert.ok(!moderated.text.includes('[hidden]'));assert.equal(moderated.author,false);assert.equal(moderated.buttons,0);
  assert.ok(await evaluate('Array.from(document.querySelectorAll(".comment-body")).some(c=>c.textContent==="Nested reply")'));
  comments=[];await navigate('/articles/42');await until(()=>evaluate('!!document.querySelector(".empty-comments")'),'empty');
  await navigate('/articles/404');await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("見つかりません")'),'404');assert.equal(await evaluate('document.querySelector(".article-comments")'),null);
  assert.equal(errors.length,0,JSON.stringify(errors));console.log('PASS: guest/count/login, like/unlike/reload/error, comment/reply/own-delete/soft-delete, duplicate protection, empty/error/404/mobile. Fixture APIs only.');
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
