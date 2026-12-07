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
const categories=[{id:7,name:'Backend',slug:'backend'},{id:8,name:'Frontend',slug:'frontend'}], tags=[{id:9,name:'Java',slug:'java'},{id:10,name:'Vue',slug:'vue'}];
let stored={id:42,title:'Existing',content:'# Existing',status:'PUBLISHED',author:{id:1,displayName:'Alice'},category:categories[0],tags:[tags[0]],createdAt:'2026-11-09',updatedAt:'2026-11-09'};
let writes=[], uploads=[], deletes=[], failDelete=false, failUpload=false, failSave=false, expired=false, emptyClassifications=false, failClassifications=false, failTagCreate=false, tagReads=0, tagWrites=0;
const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  res.setHeader('Cache-Control', 'no-store')
  if(url.pathname==='/image.png') { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if(url.pathname==='/api/images/'+'ab'.repeat(16)) { res.setHeader('Content-Type','image/png');return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64')); }
  if(url.pathname.startsWith('/api/')) {
    res.setHeader('Content-Type','application/json');
    const json=(value,status=200)=>{res.statusCode=status;res.end(JSON.stringify(value))};
    if(url.pathname==='/api/images'&&req.method==='POST'){
      for await(const chunk of req);
      uploads.push({auth:req.headers.authorization,type:req.headers['content-type']});
      if(failUpload)return json({code:'IMAGE_QUOTA_EXCEEDED',message:'PRIVATE_UPLOAD_ERROR'},429);
      return json({url:'/api/images/'+'ab'.repeat(16),contentType:'image/png',size:68},201);
    }
    if(url.pathname==='/api/categories')return failClassifications?json({message:'PRIVATE_ERROR'},500):json(emptyClassifications?[]:categories);
    if(url.pathname==='/api/tags') {
      if(req.method==='POST') {
        tagWrites++;
        if(!req.headers.authorization)return json({},401);
        if(failTagCreate)return json({message:'PRIVATE_TAG_ERROR'},500);
        let body='';for await(const chunk of req)body+=chunk;
        const name=JSON.parse(body).name.normalize('NFKC').trim();
        let tag=tags.find(t=>t.name.toLowerCase()===name.toLowerCase());
        if(!tag){tag={id:100+tags.length,name,slug:'fixture-'+tags.length};tags.push(tag)}
        return json(tag);
      }
      tagReads++;
      return failClassifications?json({},500):json(emptyClassifications?[]:tags.filter(t=>t.name.toLowerCase().includes((url.searchParams.get('q')||'').toLowerCase())).slice(0,20));
    }
    if(url.pathname==='/api/users/me')return json({id:1,displayName:'Alice',role:'USER'});
    if(url.pathname==='/api/auth/login')return json({accessToken:'fixture-token',user:{id:1,displayName:'Alice'}});
    if(url.pathname==='/api/articles/search')return json({content:[],totalElements:0,totalPages:0,page:0,size:10});
    if(url.pathname==='/api/users/me/articles')return json({content:[],page:0,totalPages:0,totalElements:0});
    if(req.method==='DELETE'){
      deletes.push({path:url.pathname,auth:req.headers.authorization});
      if(failDelete)return json({message:'PRIVATE_DELETE_ERROR'},500);
      res.statusCode=204;return res.end();
    }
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
  assert.equal(await evaluate('document.querySelector("main h1").textContent'),'記事を作成');
  assert.ok(await evaluate('document.querySelector(".editor-sidebar").getBoundingClientRect().left > document.querySelector(".editor-main").getBoundingClientRect().right'));
  assert.ok(await evaluate('Math.abs(document.querySelector(".category-field").getBoundingClientRect().top - document.querySelector(".tag-picker").getBoundingClientRect().top) < 3'));
  assert.ok(await evaluate('(()=>{const logo=document.querySelector(".logo"),r=logo.getBoundingClientRect();return !!document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)?.closest(".logo")})()'));
  await screenshot('editor-desktop-ui');
  for (const width of [1024,768]) {
    await send('Emulation.setDeviceMetricsOverride',{width,height:900,deviceScaleFactor:1,mobile:false});
    assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'));
    assert.ok(await evaluate('document.querySelector(".header-links").getBoundingClientRect().right <= innerWidth'));
  assert.ok(await evaluate('(()=>{const logo=document.querySelector(".logo"),r=logo.getBoundingClientRect();return !!document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)?.closest(".logo")})()'));
    await screenshot('editor-tablet-'+width);
  }
  await send('Emulation.setDeviceMetricsOverride',{width:1340,height:900,deviceScaleFactor:1,mobile:false});
  await evaluate('window.scrollTo(0,700)');
  assert.ok(await evaluate('document.querySelector("[data-testid=publish]").getBoundingClientRect().top >= 0 && document.querySelector("[data-testid=publish]").getBoundingClientRect().bottom < innerHeight'));
  await evaluate('window.scrollTo(0,0)');
  await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('!!document.querySelector("[role=alert]")'),'required validation');assert.equal(writes.length,0);
  const markdown='# Heading\n\n- Item\n\n| A | B |\n|---|---|\n| 1 | 2 |\n\n[Safe](https://example.com)\n\n~~~js\nconst x = 1;\n~~~\n\n<script>window.pwned=true</script>\n<img src=x onerror="window.pwned=true">\n[Bad](javascript:alert(1))';
  await input('title','New article');await input('content',markdown);
  await input('cover-url',origin+'/missing-image.png');
  await until(()=>evaluate('document.querySelector(".cover-preview")?.textContent.includes("画像を読み込めませんでした")'),'broken image fallback');
  await evaluate('const sel=document.querySelector("[data-testid=category]");sel.value="7";sel.dispatchEvent(new Event("change",{bubbles:true}))');
  await click('document.querySelectorAll("[data-tag-option]")[0]');await click('document.querySelectorAll("[data-tag-option]")[1]');
  await click('document.querySelectorAll(".editor-tabs button")[1]');
  await until(()=>evaluate('!!document.querySelector(".preview table")'),'preview table');
  assert.ok(await evaluate('!!document.querySelector(".preview h1") && !!document.querySelector(".preview li") && !!document.querySelector(".preview .hljs-keyword")'));
  assert.ok(await evaluate('!window.pwned && !document.querySelector(".preview script,.preview img,.preview a[href^=javascript]")'));
  await screenshot('editor-preview');
  failSave=true;await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("処理に失敗")'),'save failure');
  assert.equal(await evaluate('document.querySelector("[data-testid=title]").value'),'New article');
  failSave=false;await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('location.pathname==="/articles/42" && !!document.querySelector("article .markdown-content h1")'),'draft saved');
  assert.equal(writes.at(-1).coverImageUrl,origin+'/missing-image.png');assert.equal(writes.at(-1).status,'DRAFT');assert.deepEqual(writes.at(-1).tagIds,[9,10]);
  await navigate('/articles/42/edit');await editor();
  assert.equal(await evaluate('document.querySelector("main h1").textContent'),'記事を編集');
  assert.equal(await evaluate('document.querySelectorAll("[data-tag-remove]").length'),2);
  assert.equal(await evaluate('document.querySelector("[data-testid=cover-url]").value'),origin+'/missing-image.png');
  await input('cover-url',origin+'/image.png');
  await evaluate('const c=document.querySelector("[data-testid=category]");c.selectedIndex=2;c.dispatchEvent(new Event("change",{bubbles:true}))');
  await input('title','Updated');await click('document.querySelectorAll("[data-tag-remove]")[0]');
  await click('document.querySelector("[data-testid=publish]")');
  await until(()=>evaluate('location.pathname==="/articles/42" && document.querySelector("article h1")?.textContent==="Updated"'),'publish');
  assert.equal(writes.at(-1).categoryId,8);assert.equal(writes.at(-1).coverImageUrl,origin+'/image.png');assert.equal(writes.at(-1).status,'PUBLISHED');assert.deepEqual(writes.at(-1).tagIds,[10]);
  await until(()=>evaluate('document.querySelector(".article-detail .article-thumbnail img")?.naturalWidth > 0'),'saved cover image');
  await navigate('/articles/42/edit');await editor();
  await input('cover-url','javascript:alert(1)');const previousWrites=writes.length;
  await click('document.querySelector("[data-testid=publish]")');assert.equal(writes.length,previousWrites);
  await input('cover-url','');
  await evaluate('const c=document.querySelector("[data-testid=category]");c.selectedIndex=0;c.dispatchEvent(new Event("change",{bubbles:true}))');
  await click('document.querySelector("[data-tag-remove]")');
  await click('document.querySelector("[data-testid=publish]")');
  await until(()=>evaluate('location.pathname==="/articles/42"'),'clear saved');
  assert.equal(writes.at(-1).categoryId,null);assert.deepEqual(writes.at(-1).tagIds,[]);assert.equal(writes.at(-1).coverImageUrl,null);
  // Cover upload: client-side type check, server rejection, then success fills the URL and is saved.
  const uploaded='/api/images/'+'ab'.repeat(16), pngFile=join(profile,'cover.png'), textFile=join(profile,'note.txt');
  await writeFile(pngFile,Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aGZkAAAAASUVORK5CYII=','base64'));await writeFile(textFile,'not an image');
  const chooseFile=async file=>{const r=await send('Runtime.evaluate',{expression:'document.querySelector("[data-testid=image-file]")'});await send('DOM.setFileInputFiles',{files:[file],objectId:r.result.objectId})};
  await navigate('/articles/42/edit');await editor();
  await chooseFile(textFile);
  await until(()=>evaluate('document.querySelector(".image-upload [role=alert]")?.textContent.includes("JPEG")'),'client type check');
  assert.equal(uploads.length,0);
  failUpload=true;await chooseFile(pngFile);
  await until(()=>evaluate('document.querySelector(".image-upload [role=alert]")?.textContent.includes("30枚まで")'),'server rejection');
  assert.equal(await evaluate('document.body.textContent.includes("PRIVATE_UPLOAD_ERROR")'),false);
  assert.equal(await evaluate('document.querySelector("[data-testid=cover-url]").value'),'');
  failUpload=false;await chooseFile(pngFile);
  await until(()=>evaluate('document.querySelector("[data-testid=cover-url]").value==='+JSON.stringify(uploaded)),'cover uploaded');
  assert.equal(await evaluate('!!document.querySelector(".image-upload [role=alert]")'),false);
  assert.equal(uploads.at(-1).auth,'Bearer fixture-token');assert.match(uploads.at(-1).type,/^multipart\/form-data; boundary=/);
  await until(()=>evaluate('document.querySelector(".cover-preview img")?.naturalWidth>0'),'uploaded cover preview');
  await click('document.querySelector("[data-testid=publish]")');
  await until(()=>evaluate('location.pathname==="/articles/42"'),'uploaded cover saved');
  assert.equal(writes.at(-1).coverImageUrl,uploaded);
  await until(()=>evaluate('document.querySelector(".article-detail .article-thumbnail img")?.naturalWidth > 0'),'uploaded cover on detail');
  // Owner-only delete with confirmation; cancel and failure keep the article.
  await navigate('/articles/99');await until(()=>evaluate('document.querySelector("article h1")?.textContent==="Updated"'),'other author article');
  assert.equal(await evaluate('!!document.querySelector("[data-testid=article-delete]")'),false);
  await navigate('/articles/42');await until(()=>evaluate('!!document.querySelector("[data-testid=article-delete]")'),'owner delete button');
  await click('document.querySelector("[data-testid=article-delete]")');
  await until(()=>evaluate('document.querySelector(".article-delete-dialog")?.open'),'delete dialog');
  assert.ok((await evaluate('document.querySelector(".article-delete-dialog").textContent')).includes('元に戻せません'));
  await click('[...document.querySelectorAll(".article-delete-dialog button")].find(b=>b.textContent==="キャンセル")');
  assert.equal(await evaluate('document.querySelector(".article-delete-dialog").open'),false);assert.equal(deletes.length,0);
  await click('document.querySelector("[data-testid=article-delete]")');
  failDelete=true;await click('document.querySelector("[data-testid=article-delete-confirm]")');
  await until(()=>evaluate('document.querySelector(".article-delete-dialog [role=alert]")?.textContent.includes("処理に失敗")'),'delete failure');
  assert.equal(await evaluate('location.pathname'),'/articles/42');
  assert.equal(await evaluate('document.body.textContent.includes("PRIVATE_DELETE_ERROR")'),false);
  await screenshot('delete-dialog');
  failDelete=false;await click('document.querySelector("[data-testid=article-delete-confirm]")');
  await until(()=>evaluate('location.pathname==="/mypage" && document.querySelector("main [role=status].success")?.textContent==="記事を削除しました。"'),'deleted redirect');
  assert.equal(deletes.length,2);assert.equal(deletes.at(-1).path,'/api/articles/42');assert.equal(deletes.at(-1).auth,'Bearer fixture-token');
  emptyClassifications=true;await navigate('/articles/new');await editor();
  assert.ok(await evaluate('!!document.querySelector(".empty-categories") && !!document.querySelector(".empty-tags")'));
  emptyClassifications=false;failClassifications=true;await navigate('/articles/new');await editor();
  assert.ok(await evaluate('document.body.textContent.includes("カテゴリ・タグの取得に失敗")'));
  assert.equal(await evaluate('document.querySelector("[data-testid=publish]").disabled'),true);
  failClassifications=false;await click('document.querySelector("[role=alert] button")');
  await until(()=>evaluate('document.querySelector("[data-testid=category]").options.length===3'),'classification retry');
  // Search debouncing, selection, creation failure retention, reuse and the 20-tag boundary.
  const readsBefore=tagReads;
  await input('tag-search','J');await input('tag-search','Ja');await input('tag-search','Java');
  await until(()=>evaluate('document.querySelectorAll("[data-tag-option]").length===1'),'tag autocomplete');
  assert.equal(tagReads-readsBefore,1);
  await click('document.querySelector("[data-tag-option]")');
  assert.equal(await evaluate('document.querySelectorAll("[data-tag-remove]").length'),1);
  assert.equal(await evaluate('document.querySelector("[data-tag-option]").disabled'),true);
  await click('document.querySelector("[data-tag-remove]")');
  await input('tag-search','New keyword');
  await until(()=>evaluate('!!document.querySelector("[data-testid=tag-create]")'),'create option');
  failTagCreate=true;await click('document.querySelector("[data-testid=tag-create]")');
  await until(()=>evaluate('document.querySelector(".tag-picker [role=alert]")?.textContent.includes("処理に失敗")'),'tag create failure');
  assert.equal(await evaluate('document.querySelector("[data-testid=tag-search]").value'),'New keyword');
  assert.equal(await evaluate('document.body.textContent.includes("PRIVATE_TAG_ERROR")'),false);
  failTagCreate=false;
  await click('document.querySelector(".tag-picker [role=alert] button")');
  await until(()=>evaluate('!!document.querySelector("[data-testid=tag-create]")'),'retry option');
  await click('document.querySelector("[data-testid=tag-create]")');
  await until(()=>evaluate('document.querySelector(".selected-tags")?.textContent.includes("New keyword")'),'created tag selected');
  assert.equal(tagWrites,2);
  await input('title','Tagged');await input('content','# Body');
  await click('document.querySelector("[data-testid=draft]")');
  await until(()=>evaluate('location.pathname==="/articles/42"'),'new tag article saved');
  assert.equal(writes.at(-1).tagIds[0],tags.at(-1).id);
  for(let i=0;i<21;i++) tags.push({id:1000+i,name:'Boundary '+i,slug:'boundary-'+i});
  stored.tags=tags.slice(-21,-1);
  await navigate('/articles/42/edit');await editor();
  assert.equal(await evaluate('document.querySelectorAll("[data-tag-remove]").length'),20);
  await input('tag-search','Boundary 20');
  await until(()=>evaluate('document.querySelectorAll("[data-tag-option]").length===1'),'limit search');
  assert.equal(await evaluate('document.querySelector("[data-tag-option]").disabled'),true);
  await click('document.querySelector("[data-tag-remove]")');
  await click('document.querySelector("[data-tag-option]")');
  assert.equal(await evaluate('document.querySelectorAll("[data-tag-remove]").length'),20);
  await input('tag-search','Another new tag');
  await until(()=>evaluate('!!document.querySelector("[data-testid=tag-create]")'),'limit create option');
  assert.equal(await evaluate('document.querySelector("[data-testid=tag-create]").disabled'),true);
  await evaluate('window.confirm=()=>true');
  stored.status='PUBLISHED';
  await navigate('/articles/99/edit');await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("403")'),'owner protection');
  assert.equal(await evaluate('document.querySelector("[data-testid=title]")'),null);
  await evaluate('sessionStorage.removeItem("jecblog.accessToken")');await navigate('/articles/42');
  await until(()=>evaluate('!!document.querySelector("article .markdown-content h1")'),'guest detail');
  stored.status='DRAFT';await navigate('/articles/42');await until(()=>evaluate('document.querySelector("[role=alert]")?.textContent.includes("見つかりません")'),'guest draft denied');
  await evaluate('sessionStorage.setItem("jecblog.accessToken","fixture-token")');await navigate('/articles/new');await editor();
  await input('title','Unsaved');await evaluate('window.confirm=()=>false');await click('document.querySelector(".logo")');
  assert.equal(await evaluate('location.pathname'),'/articles/new');
  await input('content','Body');expired=true;await click('document.querySelector("[data-testid=publish]")');
  await until(()=>evaluate('location.pathname==="/login"'),'expired redirect');
  expired=false;
  await evaluate('const fields=document.querySelectorAll("main input");fields[0].value="alice@example.com";fields[0].dispatchEvent(new Event("input",{bubbles:true}));fields[1].value="fixture-only";fields[1].dispatchEvent(new Event("input",{bubbles:true}));document.querySelector("main form").requestSubmit()');
  await editor();assert.equal(await evaluate('document.querySelector("[data-testid=title]").value'),'Unsaved');
  await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});  assert.ok(await evaluate('(()=>{const logo=document.querySelector(".logo"),r=logo.getBoundingClientRect();return !!document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)?.closest(".logo")})()'));
  await screenshot('editor-mobile');
  assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth'));
  assert.equal(await evaluate('getComputedStyle(document.querySelector(".editor-actions")).position'),'fixed');
  assert.ok(await evaluate('document.querySelector("[data-testid=publish]").getBoundingClientRect().bottom <= innerHeight'));
  assert.ok(await evaluate('document.querySelector(".editor-sidebar").getBoundingClientRect().top >= document.querySelector(".editor-main").getBoundingClientRect().bottom'));
  assert.equal(errors.length,0,JSON.stringify(errors));
  console.log('PASS: editor guards, API classifications, validation, Markdown/XSS, draft, publish/edit, failure retention, owner protection, guest visibility, unsaved guard, session recovery, cover upload, owner delete, mobile. Fixture APIs only.');
} finally {
  if (ws?.readyState === 1) { ws.send(JSON.stringify({ id: ++sequence, method: 'Browser.close' })); ws.close() }
  browser.kill()
  await new Promise(r => server.close(r))
}
