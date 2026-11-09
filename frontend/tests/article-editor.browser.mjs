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
const artifacts = resolve(root, '../backend/target/article-editor-browser')
await mkdir(artifacts, { recursive: true })
const categories=[{id:7,name:'Backend',slug:'backend'}], tags=[{id:9,name:'Java',slug:'java'},{id:10,name:'Vue',slug:'vue'}];
let stored={id:42,title:'Existing',content:'# Existing',status:'PUBLISHED',author:{id:1,displayName:'Alice'},category:categories[0],tags:[tags[0]],createdAt:'2026-11-09',updatedAt:'2026-11-09'};
let writes=[], failSave=false, expired=false;
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type','application/json');
    const json=(value,status=200)=>{res.statusCode=status;res.end(JSON.stringify(value))};
    if(url.pathname==='/api/categories')return json(categories);
    if(url.pathname==='/api/tags')return json(tags);
    if(url.pathname==='/api/users/me')return json({id:1,displayName:'Alice',role:'USER'});
    if(url.pathname==='/api/auth/login')return json({accessToken:'fixture-token',user:{id:1,displayName:'Alice'}});
    if(url.pathname==='/api/articles/search')return json({content:[],totalElements:0,totalPages:0,page:0,size:10});
    if(req.method==='POST'||req.method==='PUT'){
      if(expired)return json({message:'Session expired'},401);
      if(failSave)return json({message:'Test save failure'},500);
      let body='';for await(const chunk of req)body+=chunk;
      const data=JSON.parse(body);writes.push(data);
      assert.equal(data.authorId,undefined);assert.equal(data.userId,undefined);
      assert.equal(new Set(data.tagIds).size,data.tagIds.length);
      stored={...stored,...data,category:categories.find(c=>c.id===data.categoryId)??null,tags:tags.filter(t=>data.tagIds.includes(t.id))};return json(stored,req.method==='POST'?201:200);
    }
    if(url.pathname==='/api/articles/99')return json({...stored,id:99,author:{id:2,displayName:'Bob'}});
    if(url.pathname==='/api/articles/42'){
      if(stored.status==='DRAFT'&&!req.headers.authorization)return json({message:'Not found'},404);
      return json(stored);
    }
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
  const navigate=async path=>{await send('Page.navigate',{url:origin+path})};
  const input=async (name,value)=>evaluate('(()=>{const e=document.querySelector('+JSON.stringify('[data-testid="'+name+'"]')+');e.value='+JSON.stringify(value)+';e.dispatchEvent(new Event("input",{bubbles:true}));})()');
  const editor=()=>until(()=>evaluate('!!document.querySelector("[data-testid=title]")'),'editor');
  await navigate('/articles/new');
  await until(()=>evaluate('location.pathname==="/login" && location.search.includes("redirect")'),'guest guard');
  await evaluate('sessionStorage.setItem("jecblog.accessToken","fixture-token")');
  await navigate('/articles/new');await editor();
  assert.equal(await evaluate('document.querySelector("[data-testid=category]").options[1].textContent'),'Backend');
  await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('!!document.querySelector("[role=alert]")'),'required validation');assert.equal(writes.length,0);
  const markdown='# Heading\n\n- Item\n\n| A | B |\n|---|---|\n| 1 | 2 |\n\n[Safe](https://example.com)\n\n~~~js\nconst x = 1;\n~~~\n\n<script>window.pwned=true</script>\n<img src=x onerror="window.pwned=true">\n[Bad](javascript:alert(1))';
  await input('title','New article');await input('content',markdown);
  await evaluate('const sel=document.querySelector("[data-testid=category]");sel.value="7";sel.dispatchEvent(new Event("change",{bubbles:true}))');
  await click('document.querySelectorAll(".tag-options input")[0]');await click('document.querySelectorAll(".tag-options input")[1]');
  await click('document.querySelectorAll(".editor-tabs button")[1]');
  await until(()=>evaluate('!!document.querySelector(".preview table")'),'preview table');
  assert.ok(await evaluate('!!document.querySelector(".preview h1") && !!document.querySelector(".preview li") && !!document.querySelector(".preview .hljs-keyword")'));
  assert.ok(await evaluate('!window.pwned && !document.querySelector(".preview script,.preview img,.preview a[href^=javascript]")'));
  await screenshot('editor-preview');
  failSave=true;await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("Test save failure")'),'save failure');
  assert.equal(await evaluate('document.querySelector("[data-testid=title]").value'),'New article');
  failSave=false;await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('location.pathname==="/articles/42" && !!document.querySelector("article .markdown-content h1")'),'draft saved');
  assert.equal(writes.at(-1).status,'DRAFT');assert.deepEqual(writes.at(-1).tagIds,[9,10]);
  await navigate('/articles/42/edit');await editor();
  assert.equal(await evaluate('document.querySelectorAll(".tag-options input:checked").length'),2);
  await input('title','Updated');await click('document.querySelectorAll(".tag-options input")[0]');
  await click('document.querySelector("[data-testid=publish]")');
  await until(()=>evaluate('location.pathname==="/articles/42" && document.querySelector("article h1")?.textContent==="Updated"'),'publish');
  assert.equal(writes.at(-1).status,'PUBLISHED');assert.deepEqual(writes.at(-1).tagIds,[10]);
  await navigate('/articles/99/edit');await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("403")'),'owner protection');
  assert.equal(await evaluate('document.querySelector("[data-testid=title]")'),null);
  await evaluate('sessionStorage.removeItem("jecblog.accessToken")');await navigate('/articles/42');
  await until(()=>evaluate('!!document.querySelector("article .markdown-content h1")'),'guest detail');
  stored.status='DRAFT';await navigate('/articles/42');await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("Not found")'),'guest draft denied');
  await evaluate('sessionStorage.setItem("jecblog.accessToken","fixture-token")');await navigate('/articles/new');await editor();
  await input('title','Unsaved');await evaluate('window.confirm=()=>false');await click('document.querySelector(".logo")');
  assert.equal(await evaluate('location.pathname'),'/articles/new');
  await input('content','Body');expired=true;await click('document.querySelector("[data-testid=publish]")');
  await until(()=>evaluate('location.pathname==="/login"'),'expired redirect');
  expired=false;
  await evaluate('const fields=document.querySelectorAll("main input");fields[0].value="alice@example.com";fields[0].dispatchEvent(new Event("input",{bubbles:true}));fields[1].value="fixture-only";fields[1].dispatchEvent(new Event("input",{bubbles:true}));document.querySelector("main form").requestSubmit()');
  await editor();assert.equal(await evaluate('document.querySelector("[data-testid=title]").value'),'Unsaved');
  await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});await screenshot('editor-mobile');
  assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'));
  assert.equal(errors.length,0,JSON.stringify(errors));
  console.log('PASS: editor guards, API classifications, validation, Markdown/XSS, draft, publish/edit, failure retention, owner protection, guest visibility, unsaved guard, session recovery, mobile. Fixture APIs only.');
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
