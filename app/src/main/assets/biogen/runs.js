'use strict'
const $=id=>document.getElementById(id),esc=v=>String(v).replace(/[&<>"']/g,c=>({'<':'&lt;','>':'&gt;','&':'&amp;','"':'&quot;',"'":'&#39;'}[c]))
const now=()=>new Date().toISOString(),steps=['Validate table & adjust p-values','Review quality','Document results']
const notes={sensitivity:'Compare selected counts at fixed FDR thresholds.',provenance:'Verify upstream normalization, model and the full testing universe.',independent_validation:'Confirm findings in an independent cohort.'}
let serial=0
const requests=new Map()
window.receiveRun=(id,text)=>{
 const pending=requests.get(id);if(!pending)return
 clearTimeout(pending.timer);requests.delete(id)
 try{const value=JSON.parse(text);if(value.error)throw Error(value.error);pending.resolve(value)}catch(e){pending.reject(e)}
}
function native(action,data={}){
 return new Promise((resolve,reject)=>{
  if(!window.RunsNative)return reject(Error('Open the Android Runs tab for remote connections.'))
  const id=++serial
  const timer=setTimeout(()=>{requests.delete(id);reject(Error('Timed out. Check Galaxy Jobs before retrying.'))},60000)
  requests.set(id,{resolve,reject,timer})
  window.RunsNative.send(id,action,JSON.stringify(data))
 })
}
function message(text='',error=false){
 $('alert').hidden=!text;$('alert').textContent=text;$('alert').classList.toggle('error',error)
}
function uniqueId(){return Array.from(crypto.getRandomValues(new Uint8Array(16)),v=>v.toString(16).padStart(2,'0')).join('')}
const guard=fn=>async(...args)=>{try{await fn(...args)}catch(e){message(e.message||'Operation failed',true);$('alert').scrollIntoView()}}
const db=new Promise((ok,no)=>{
 const req=indexedDB.open('stark-research-v1',1)
 req.onupgradeneeded=()=>{for(const name of ['meta','inputs','outputs'])req.result.createObjectStore(name)}
 req.onerror=()=>no(req.error);req.onsuccess=()=>ok(req.result)
})
async function store(name,action,...args){
 const database=await db
 return new Promise((ok,no)=>{
  const tx=database.transaction(name,action.startsWith('get')?'readonly':'readwrite')
  const op=tx.objectStore(name)[action](...args)
  tx.oncomplete=()=>ok(op.result);tx.onabort=()=>no(tx.error||Error('Check free storage.'))
 })
}
const put=run=>store('meta','put',run,run.id)
async function remove(id){
 const database=await db
 return new Promise((ok,no)=>{
  const names=['meta','inputs','outputs'],tx=database.transaction(names,'readwrite')
  names.forEach(n=>tx.objectStore(n).delete(id))
  tx.oncomplete=ok;tx.onabort=()=>no(tx.error)
 })
}
let active=null,source=null,parent=null,visible=null,dbReady=false
function show(page){
 for(const k of ['lab','statistics','runs','cloud','skills','directory'])$(k).hidden=k!==page
 document.querySelectorAll('[data-tab]').forEach(b=>{
  const selected=b.dataset.tab===page
  b.classList.toggle('active',selected)
  if(selected)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')
 })
 message();window.scrollTo(0,0)
 if(page==='runs')guard(past)()
 if(page==='directory')guard(directory)()
 if(page==='skills')window.SkillLibrary?.open()
}
document.querySelectorAll('[data-tab]').forEach(b=>b.onclick=()=>show(b.dataset.tab))
function stage(text,title,demo=false,previous=null){
 if(active)throw Error('Wait for this run or pause it first.')
 if(!text.trim()||new Blob([text]).size>4000000)throw Error('Choose a nonempty UTF-8 table up to 4 MB.')
 source={text,title,demo};parent=previous
 $('origin').textContent=(demo?'SIMULATED · ':'')+title+(previous?' · Revision of '+previous.id.slice(0,8):'')
 $('source').value=previous?.source||title
 $('goal').value=previous?.goal||'Review effect directions and sensitivity to the FDR cutoff.'
 $('alpha').value=previous?.alpha||.05
 $('ai').checked=false
 $('start').textContent=previous?'Run revision →':'Start analysis →'
 $('upload').value=''
 show('lab');render(null)
}
$('demo').onclick=guard(()=>stage('feature,log2fc,pvalue\nF01,2,0.001\nF02,-1.2,0.012\nF03,0.5,0.03\nF04,0.1,0.82\nF05,-0.2,0.4\nF06,-2,0.003','Synthetic teaching table · fixed values',true))
$('upload').onchange=guard(async()=>{
 const file=$('upload').files[0];if(!file)return
 source=null;parent=null;$('origin').textContent='Reading table…';$('source').value='';render(null)
 lock(true)
 try{
  if(file.size>4000000)throw Error('Maximum size is 4 MB.')
  stage(new TextDecoder('utf-8',{fatal:true}).decode(await file.arrayBuffer()),file.name)
  $('source').value=''
 }catch(e){$('origin').textContent='No table selected';$('upload').value='';throw e}
 finally{lock(false)}
})
$('reset').onclick=()=>{source=parent=null;$('source').value='';$('origin').textContent='No table selected';$('alpha').value=.05;$('ai').checked=false;$('start').textContent='Start analysis →';$('upload').value='';render(null);message()}
function plot(rows,alpha){
 const canvas=$('volcano'),ctx=canvas.getContext('2d'),w=canvas.width=940,h=canvas.height=480
 let a=.1,b=-Math.log10(alpha)
 for(const row of rows){a=Math.max(a,Math.abs(row[1]));b=Math.max(b,-Math.log10(Math.max(1e-300,row[3])))}
 const x=v=>115+(v/a+1)*390,y=v=>388-v/b*318
 ctx.fillStyle='#496367';ctx.font='24px system-ui';ctx.textAlign='center'
 for(let i=-1;i<=1;i++)ctx.fillText((i*a).toPrecision(3),x(i*a),420)
 ctx.fillText('log₂ fold change',505,464)
 ctx.fillText('−log₁₀ BH-adjusted p · capped at 300',478,31)
 ctx.fillText(b.toPrecision(3),51,82);ctx.fillText('0',65,387)
 ctx.strokeStyle='#b0c1c3';ctx.beginPath();ctx.moveTo(108,56);ctx.lineTo(108,389);ctx.lineTo(908,389);ctx.stroke()
 ctx.fillStyle='#c77842';ctx.fillRect(108,y(-Math.log10(alpha)),800,3)
 for(const row of rows){ctx.fillStyle=row[3]<=alpha?'#087769':'#a6b7bb';ctx.beginPath();ctx.arc(x(row[1]),y(-Math.log10(Math.max(1e-300,row[3]))),rows.length>5000?2:6,0,Math.PI*2);ctx.fill()}
}
function render(r,rows){
 visible=r?.id
 const n=r?.done||0
 $('steps').innerHTML='<progress max="3" value="'+n+'"></progress>'+steps.map((t,i)=>'<div class="step '+(i<n?'done':'')+'">'+(i<n?'✓ ':i+1+'. ')+t+'</div>').join('')
 const area=$('details')
 area.innerHTML=''
 if(!r)return
 area.innerHTML='<div class="notice">'+esc(r.demo?'SIMULATED · ':'')+esc(r.state)+' · '+r.id.slice(0,8)+' · '+esc(r.title)+'</div>'
 if(r.error)area.innerHTML+='<p>'+esc(r.error)+'</p>'
 if(r.metrics){
  const m=r.metrics
  area.innerHTML+='<div class="row">'+['tested','selected','positive','negative'].map(k=>'<div class="metric"><div class="num">'+m[k]+'</div>'+k+'</div>').join('')+'</div><p>Selected at BH ≤ '+r.alpha+'. Positive and negative counts use the supplied direction.</p>'
  if(rows){
   area.innerHTML+='<canvas id="volcano" aria-label="Volcano plot"></canvas><small>Green points meet the selected BH cutoff. The orange line marks the cutoff.</small>'
  }
 }
 if(r.report)area.innerHTML+='<small>'+esc(r.report)+'</small>'
 if(r.review)area.innerHTML+='<p><b>'+esc(r.review.provider)+'</b> · '+esc(notes[r.review.action])+'</p>'+ (r.review.sensitivity?'<small>Selected at 1%, 5%, 10% · '+r.review.sensitivity.join(' / ')+'</small>':'')
 if(r.review?.tokens>=0)area.innerHTML+='<small>'+r.review.tokens+' total provider tokens</small>'
 if(r.parent)area.innerHTML+='<p>Previous run '+r.parent.id.slice(0,8)+' · '+esc(r.parent.selected)+' selected at '+r.parent.alpha+'</p>'
 if(r.state==='Running'){
  area.innerHTML+='<button id="pause">Pause after step</button>'
  $('pause').onclick=()=>{r.pause=true;$('pause').textContent='Pause requested'}
 }
 if(r.state==='Paused'){
  area.innerHTML+='<button id="resume">Resume</button>'
  $('resume').onclick=guard(()=>execute(r))
 }
 if(r.state==='Complete'||r.state==='Failed'){
  area.innerHTML+='<div class="row"><button id="revise">Revise</button>'+(r.state==='Complete'?'<button id="export" class="primary">Export JSON</button>':'')+'</div>'
  $('revise').onclick=guard(async()=>{
   lock(true)
   try{stage(await store('inputs','get',r.id),r.title,r.demo,r)}finally{lock(false)}
  })
  if($('export'))$('export').onclick=guard(async()=>{
   const bundle={run:r,columns:['feature','log2fc','pvalue','BH'],results:rows}
   if(window.RunsNative)return native('save',bundle)
   const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([JSON.stringify(bundle)],{type:'application/json'}));a.download='BioGen-'+r.id+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),2000)
  })
 }
 if(rows && r.metrics)plot(rows,r.alpha)
}
 
function calculate(text,alpha){
 return new Promise((ok,no)=>{
  const worker=new Worker('stats.js')
  worker.onmessage=e=>{worker.terminate();e.data.error?no(Error(e.data.error)):ok(e.data)}
  worker.onerror=()=>{worker.terminate();no(Error('Calculation worker failed. Update Android System WebView.'))}
  worker.postMessage({text,alpha})
 })
}
function lock(on){
 for(const id of ['start','demo','reset','upload','goal','source','alpha','ai'])$(id).disabled=on
}
async function execute(r){
 if(active)throw Error('An analysis is running.')
 active=r;lock(true);show('lab')
 try{
  r.state='Running';r.pause=false
  await put(r);render(r)
  let rows=r.done>0?await store('outputs','get',r.id):null
  while(r.done<3){
   if(r.done===0){
    const result=await calculate(await store('inputs','get',r.id),r.alpha)
    rows=result.rows;r.metrics=result.metrics;r.inputSha256=result.sha
    await store('outputs','put',rows,r.id)
   }else if(r.done===1){
    let review={provider:'Local rules',action:'sensitivity'}
    if(r.ai){
     if(r.reviewStarted){review.provider='Local fallback · previous request interrupted'}
     else{
      r.reviewStarted=true;await put(r)
      try{
       const a=await native('review',{goal:r.goal,...r.metrics})
       if(!Object.prototype.hasOwnProperty.call(notes,a.action))throw Error('Invalid action')
       review={provider:'Qwen 3.7 Flash',action:a.action,tokens:a.tokens}
      }catch(e){review.provider='Local fallback · '+e.message}
     }
    }
    if(review.action==='sensitivity')review.sensitivity=[.01,.05,.1].map(c=>rows.reduce((n,x)=>n+Number(x[3]<=c),0))
    r.review=review
   }else{
    r.report='Exploratory review of supplied log2 fold changes and raw p-values. '+r.metrics.selected+' of '+rows.length+' passed Benjamini–Hochberg correction at '+r.alpha+'. Verify completeness, study design, independence and upstream preprocessing before interpretation.'
   }
   r.events.push({step:steps[r.done++],time:now()})
   r.state=r.done===3?'Complete':r.pause?'Paused':'Running'
   await put(r);render(r,r.state==='Complete'?rows:null)
   if(r.state!=='Running')break
   await new Promise(resolve=>setTimeout(resolve,250))
  }
 }catch(e){r.error=e.message;r.state='Failed';render(r);await put(r)}
 finally{active=null;lock(false);if(!$('runs').hidden)await past()}
}
$('start').onclick=guard(async()=>{
 if(active||!dbReady)throw Error('Workspace is busy or local storage unavailable.')
 if(!source)throw Error('Select a table or use the explicit example.')
 const goal=$('goal').value.trim(),provenance=$('source').value.trim(),alpha=Number($('alpha').value)
 if(!goal||!provenance)throw Error('Provide an objective and the source of the data.')
 if(!(alpha>=.000001&&alpha<=.25))throw Error('Check the FDR cutoff.')
 const r={id:uniqueId(),created:now(),goal,source:provenance,alpha,ai:$('ai').checked,title:source.title,demo:source.demo,done:0,state:'Paused',events:[],version:'BioGen Runs 1',parent:parent?.metrics?{id:parent.id,alpha:parent.alpha,selected:parent.metrics.selected}:null}
 $('start').disabled=true
 try{await store('inputs','put',source.text,r.id);await execute(r)}finally{$('start').disabled=false}
})
async function past(){
 const rows=(await store('meta','getAll')).sort((a,b)=>b.created.localeCompare(a.created))
 $('past').innerHTML=rows.map(r=>'<article><b>'+esc(r.title)+'</b><small>'+esc(r.created)+' · '+esc(r.state)+' · '+r.done+'/3</small><p>'+esc(r.goal)+'</p><div class="row"><button data-open="'+r.id+'">View</button><button data-delete="'+r.id+'">Delete</button></div></article>').join('')||'No saved runs yet.'
}
$('past').onclick=guard(async e=>{
 const k=e.target.dataset
 if(active)throw Error('Wait for the active run or pause it.')
 if(k.open){
  const r=await store('meta','get',k.open)
  stage(await store('inputs','get',r.id),r.title,r.demo,r)
  render(r,await store('outputs','get',r.id))
  $('result').scrollIntoView()
 }
 if(k.delete&&confirm('Delete this local run, stored table and results?')){
  await remove(k.delete);if(visible===k.delete||parent?.id===k.delete)$('reset').click();await past()
 }
})
let catalog
async function directory(){
 if(!catalog){
  catalog=await (await fetch('catalog.json')).json()
  $('filter').innerHTML='<option value="">All categories</option>'+[...new Set(catalog.map(x=>x.category))].sort().map(c=>'<option>'+esc(c)+'</option>').join('')
 }
 const q=$('search').value.toLowerCase(),c=$('filter').value
 const hits=catalog.filter(t=>(!c||t.category===c)&&(t.name+' '+t.desc).toLowerCase().includes(q))
 $('matches').textContent=hits.length+' references'
 $('cards').innerHTML=hits.map(t=>'<article><small>'+esc(t.category.toUpperCase())+'</small><b>'+esc(t.name)+'</b><p>'+esc(t.desc)+'</p></article>').join('')
}
$('filter').onchange=$('search').oninput=guard(directory)
render(null)
guard(async()=>{
 for(const r of await store('meta','getAll'))if(r.state==='Running'){r.state='Paused';await put(r)}
 dbReady=true
})()
let aiClock=0
let gxPage='histories',offset=0,hist='',linked=false,remoteLock=false,refreshTimer=0,clock=0
const site=()=> $('site').value
function remoteTask(fn){
 return guard(async()=>{
  if(remoteLock)return
  remoteLock=true;clearTimeout(refreshTimer)
  $('cloud').querySelectorAll('button,select').forEach(x=>x.disabled=true)
  try{message();await fn()}catch(e){$('autopoll').checked=false;throw e}
  finally{
   remoteLock=false
   $('cloud').querySelectorAll('button,select').forEach(x=>x.disabled=false)
   $('site').disabled=linked
   poll()
  }
 })
}
function poll(){
 clearTimeout(refreshTimer)
 if(!document.hidden&&!$('cloud').hidden&&linked&&gxPage==='jobs'&&$('autopoll').checked&&!remoteLock)
  refreshTimer=setTimeout(()=>$('refresh').click(),30000)
}
document.addEventListener('visibilitychange',poll)
document.querySelectorAll('[data-tab]').forEach(x=>x.addEventListener('click',poll))
$('autopoll').onchange=poll
function clearGalaxy(){
 clearTimeout(clock);hist='';linked=false;offset=0;gxPage='histories'
 $('site').disabled=false;$('remote').textContent='';$('loginBox').hidden=false;$('linked').hidden=true
 $('login').hidden=false;$('current').textContent='';$('gkey').value='';$('autopoll').checked=false
 $('ginfo').textContent='Disconnected.'
}
$('site').onchange=clearGalaxy
$('leave').onclick=remoteTask(async()=>{
 clearTimeout(aiClock);clearGalaxy();$('qkey').value='';$('ws').value='';$('ai').checked=false;$('mode').textContent='On device'
 $('aiStatus').textContent='Disconnected.'
 await native('disconnect')
})
$('version').onclick=remoteTask(async()=>{
 const v=await native('version',{site:site()});$('ginfo').textContent=site()+' · Galaxy '+v.version+' · public API online'
})
$('configure').onclick=remoteTask(async()=>{
 const key=$('qkey').value;$('qkey').value=''
 await native('configure',{workspace:$('ws').value.trim(),key})
 $('aiStatus').textContent='Configured for 30 min. Enable AI review per run. No connection check until first use.'
 $('mode').textContent='Qwen configured'
 clearTimeout(aiClock)
 aiClock=setTimeout(()=>{
  $('mode').textContent='On device';$('ai').checked=false
  $('aiStatus').textContent='Session expired. Configure Qwen again to use AI review.'
 },1800000)
})
$('login').onclick=remoteTask(async()=>{
 const key=$('gkey').value;$('gkey').value=''
 const result=await native('login',{site:site(),key})
 linked=true;$('login').hidden=true;$('loginBox').hidden=true;$('linked').hidden=false
 $('ginfo').textContent='Connected · '+result.usage+' used · 30 min'
 clock=setTimeout(clearGalaxy,1800000)
 await list('histories')
})
async function list(kind,start=0){
 if(!hist&&kind!=='histories')throw Error('Select a history first.')
 if(kind==='histories')hist=''
 gxPage=kind;offset=Math.max(0,start)
 $('current').textContent='Loading '+kind+'…';$('remote').textContent=''
 const result=await native(kind,{site:site(),history:hist,offset})
 if(!linked)return
 $('prev').hidden=!offset;$('next').hidden=!result.more
 $('current').textContent=kind+' · page '+(offset/30+1)+' · '+new Date().toLocaleTimeString()
 $('remote').innerHTML=result.items.map(x=>'<div class="step"><b>'+esc(x.name)+'</b><small>'+esc(x.id)+' · '+esc(x.state)+' '+esc(x.type)+'</small>'+
 (kind==='histories'?'<button data-select="'+esc(x.id)+'">Select history</button>':x.usable?'<button data-import="'+esc(x.id)+'">Import contrast</button> <button data-count="'+esc(x.id)+'">Count lines</button>':'')+'</div>').join('')||'No items on this page.'
}
for(const k of ['histories','jobs','contents'])$(k).onclick=remoteTask(()=>list(k))
$('refresh').onclick=remoteTask(()=>list(gxPage,offset))
$('prev').onclick=remoteTask(()=>list(gxPage,offset-30))
$('next').onclick=remoteTask(()=>list(gxPage,offset+30))
$('remote').onclick=e=>{
 const d=e.target.dataset
 if(!d.select&&!d.import&&!d.count)return
 remoteTask(async()=>{
  if(d.select){hist=d.select;await list('contents');return}
  if(d.import){
   const result=await native('table',{site:site(),history:hist,dataset:d.import})
   stage(result.text,result.source+' · '+now())
   message('Review the table format and study design before starting. Nothing has run.')
  }
  if(d.count&&confirm('Count lines on Galaxy? This consumes account resources and adds a result to your selected history. Header lines are included.')){
   const r=await native('count',{site:site(),history:hist,dataset:d.count,confirmed:true})
   $('ginfo').textContent='Submitted job '+r.job
   await list('jobs')
  }
 })()
}

// Deep links allow only predefined local screens.
function selectInitialPage(){
 const initialPage=location.hash.slice(1)
 show(['statistics','lab','runs','cloud','skills','directory'].includes(initialPage)?initialPage:'statistics')
}
selectInitialPage()
window.addEventListener('hashchange',selectInitialPage)
