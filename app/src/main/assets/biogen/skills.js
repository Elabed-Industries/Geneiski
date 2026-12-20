'use strict';
(()=>{
const el=id=>document.getElementById('skill'+id);
const element=(tag,text,className)=>{const e=document.createElement(tag);if(text!==undefined)e.textContent=text;if(className)e.className=className;return e};
const pretty=v=>v.replaceAll('-',' ').replace(/^./,x=>x.toUpperCase());
const routeLabels={statistics:'Related local statistics',lab:'Related local contrast analysis',studio:'Related biology tools',assistant:'Related online AI tool',external:'External runtime required',reference:'Reference only',qc:'Local sequence QC'};
const PAGE_SIZE=24,STORE='stark.bioSkills.plans.v1',states=['pending','active','verified'];
const stateLabels={pending:'Not started',active:'In progress',verified:'Verified by me'};
let data,byId=new Map(),loading=null,page=0,selected=null,guideTicket=0,parents=[];
const searchCache=new Map();
const docs=new Map(); // At most two family packs held in the renderer.
const stop=new Set(['a','an','the','of','and','or','for','with','to','in','on','my','how','can','i','please','using','want','do','help','me','analysis','data']);
const tokens=s=>String(s).toLowerCase().match(/[a-z0-9]+/g)||[];
function score(skill,query){
 const words=[...new Set(tokens(query).filter(t=>!stop.has(t)))].slice(0,30);
 if(!words.length)return 0;
 if(!searchCache.has(skill.id))searchCache.set(skill.id,{title:new Set(tokens(skill.title+' '+skill.id+' '+skill.primaryTool)),desc:new Set(tokens(skill.description))});
 const {title,desc}=searchCache.get(skill.id);
 let points=0,hits=0;
 for(const word of words){if(title.has(word)){points+=8;hits++}else if(desc.has(word)){points+=2;hits++}}
 const normalized=query.toLowerCase().trim().replace(/[^a-z0-9]+/g,' ');
 if(normalized.length>2&&[skill.title,skill.id,skill.primaryTool].some(x=>x.toLowerCase().replace(/[^a-z0-9]+/g,' ').includes(normalized)))points+=12;
 return hits?points+Math.round(hits/words.length*5):0;
}
function fail(e){el('Error').textContent=e?.message||String(e)}
async function json(url){const r=await fetch(url,{cache:'force-cache'});if(!r.ok)throw Error('The local skill asset could not be loaded.');return r.json()}
function metric(value,label){const node=element('div',undefined,'metric');node.append(element('b',value),element('small',label));return node}
async function ensure(){
 if(data)return;
 if(!loading)loading=(async()=>{
  const d=await json('skills-index.json');
  if(d.schema!==1||!Array.isArray(d.skills)||d.skills.length!==d.skillCount)throw Error('Invalid skill index.');
  byId=new Map(d.skills.map(s=>[s.id,s]));
  if(byId.size!==d.skillCount)throw Error('Duplicate skill IDs.');
  for(const [key,meta] of Object.entries(d.sources||{})){const o=element('option',meta.label+' ('+meta.count+')');o.value=key;el('Source').append(o)}
  for(const [family,count] of Object.entries(d.families)) {
   const option=element('option',pretty(family)+' ('+count+')');option.value=family;el('Family').append(option)
  }
  const linked=d.skills.filter(s=>!['external','reference'].includes(s.route)).length;
  el('Summary').replaceChildren(metric(d.skillCount,'Skills'),metric(d.familyCount,'Fields'),metric(d.workflowCount,'Workflows'),metric(linked,'Linked capabilities'));
  data=d;
 })().catch(e=>{loading=null;throw e});
 return loading;
}
function matches(){
 const q=el('Query').value.trim(),f=el('Family').value,m=el('Mode').value,src=el('Source').value;
 return data.skills.filter(s=>(!src||s.sourceKey===src)&&(!f||s.family===f)&&(!m||m==='workflow'&&s.workflow||m==='linked'&&!['external','reference'].includes(s.route)||m==='external'&&s.route==='external'))
 .map(s=>({s,score:score(s,q)}))
 .filter(x=>!q||x.score>0).sort((a,b)=>b.score-a.score||a.s.id.localeCompare(b.s.id)).map(x=>x.s)
}
function render(){
 if(!data)return;
 const list=matches(),pages=Math.max(1,Math.ceil(list.length/PAGE_SIZE));
 page=Math.min(page,pages-1);el('Hits').textContent=list.length+' matching skills';
 const frag=document.createDocumentFragment();
 for(const s of list.slice(page*PAGE_SIZE,(page+1)*PAGE_SIZE)){
  const b=element('button',undefined,'skill-card');b.type='button';b.dataset.skill=s.id;
  const badge=element('span',s.workflow?'Workflow · '+routeLabels[s.route]:routeLabels[s.route],'skill-label '+(s.workflow?'workflow':!['external','reference'].includes(s.route)?'linked':''));
  b.append(badge,element('h2',s.title),element('small',pretty(s.family)+' · '+s.primaryTool+' · '+(data.sources?.[s.sourceKey]?.label||'BioSkills')),element('p',s.description));
  b.onclick=()=>{parents=[];detail(s)};frag.append(b)
 }
 if(!list.length)frag.append(element('p','No matching skills. Try a tool name or a broader research goal.'));
 el('Cards').replaceChildren(frag);el('Page').textContent=(page+1)+' / '+pages;
 el('Prev').disabled=page===0;el('Next').disabled=page>=pages-1;
}
let searchTimer;
el('Query').oninput=()=>{clearTimeout(searchTimer);searchTimer=setTimeout(()=>{page=0;render()},100)};
for(const id of ['Family','Mode','Source'])el(id).onchange=()=>{page=0;render()};
el('Prev').onclick=()=>{page--;render()};el('Next').onclick=()=>{page++;render()};
function button(label,fn,primary=false){const b=element('button',label,primary?'primary':'');b.type='button';b.onclick=()=>Promise.resolve().then(fn).catch(fail);return b}
function back(){if(parents.length){const parent=parents.pop();detail(parent);el('Plan').hidden=false;renderPlan();el('Plan').scrollIntoView({block:'start'});return}selected=null;guideTicket++;el('Detail').hidden=true;el('Browse').hidden=false;el('Guide').open=false;el('DocText').replaceChildren();el('Error').textContent='';el('Query').focus()}
el('Back').onclick=back;
function mayLeave(){
 const stats=document.getElementById('stDesign');
 return !stats||stats.hidden||confirm('Leaving Research Runs clears the active statistics table. Export your results first. Continue?')
}
function detail(s){
 selected=s;guideTicket++;el('Back').textContent=parents.length?'‹ Back to checklist':'‹ Back to library';el('Browse').hidden=true;el('Detail').hidden=false;el('Guide').open=false;el('DocText').replaceChildren();el('Extra').hidden=true;el('RefText').replaceChildren();el('Plan').hidden=true;el('Error').textContent='';
 const body=el('DetailBody');body.replaceChildren(element('h2',s.title),element('div',routeLabels[s.route],'skill-label'),element('p',s.description),element('p','Field: '+pretty(s.family)),element('p','Documented primary tool: '+s.primaryTool+' · '+s.toolType),element('p',s.scope));
 if(s.workflow)body.append(element('p',s.dependencies.length+' component references · '+s.checkpoints.length+' QC checkpoints'));
 body.append(element('small','Source: '+(data.sources?.[s.sourceKey]?.label||'BioSkills')+' · '+s.source));
 if(s.compatibility)body.append(element('p','Documented runtime: '+s.compatibility));
 if(s.declaredLicense)body.append(element('small','Declared tool license: '+s.declaredLicense));
 const actions=el('Actions');actions.replaceChildren();
 if(s.route==='qc')actions.append(button('Inspect sequence file',()=>window.SequenceQC.open(),true));
 if(s.route==='statistics'||s.route==='lab')actions.append(button('Open related analysis',()=>show(s.route),true));
 if(s.route==='studio'&&window.RunsNative)actions.append(button('Open biology tools',()=>mayLeave()?native('skill_open',{id:s.id}):null,true));
 if(!['reference'].includes(s.route)){
  actions.append(button('Build research checklist',()=>{el('Plan').hidden=false;renderPlan();el('Plan').scrollIntoView({block:'start'})},!['statistics','lab','studio'].includes(s.route)));
  if(window.RunsNative)actions.append(button('Prepare AI question',()=>mayLeave()?native('skill_draft',{id:s.id}):null));
 }
 if(s.route==='external')actions.append(button('View Galaxy connections',()=>show('cloud')));
 el('Detail').focus();el('Detail').scrollIntoView({block:'start'});
}
el('Guide').ontoggle=async()=>{
 if(!el('Guide').open||!selected)return;
 const s=selected,ticket=++guideTicket,target=el('DocText');target.replaceChildren(element('p','Loading local reference…'));
 try{
  if(!docs.has(s.family)){
   if(!/^[a-z0-9-]+$/.test(s.family))throw Error('Invalid skill family');
   const pack=await json('skills-guides/'+s.family+'.json');
   docs.set(s.family,pack);if(docs.size>2)docs.delete(docs.keys().next().value)
  }
  if(ticket!==guideTicket||selected?.id!==s.id)return;
  const entry=docs.get(s.family)?.[s.id];if(!entry)throw Error('Skill reference is missing.');
  target.replaceChildren(element('h3','Skill document'),element('pre',entry.skill));
  if(entry.guide)target.append(element('h3','Usage guide'),element('pre',entry.guide));
  if(s.referenceCount&&/^[a-z0-9-]+$/.test(s.referencePack)){el('Extra').hidden=false;el('RefSelect').replaceChildren(element('option','Load '+s.referenceCount+' supporting documents'));el('RefSelect').firstChild.value='';el('RefSelect').disabled=true;el('RefSelect').onchange=null;el('RefText').replaceChildren();el('LoadRefs').disabled=false;el('LoadRefs').onclick=()=>loadRefs(s,ticket);}
 }catch(e){if(ticket===guideTicket)target.replaceChildren(element('p',e.message))}
};
let currentRefs=null,refsTicket=0;
async function loadRefs(s,ticket){
 if(currentRefs?.id===s.id&&currentRefs.ticket===ticket)return;
 const serial=++refsTicket;
 try{const pack=await json('skill-references/'+s.referencePack+'.json');
  if(ticket!==guideTicket||serial!==refsTicket||selected?.id!==s.id)return;
  currentRefs={id:s.id,ticket,pack};
  const sel=el('RefSelect');sel.disabled=false;el('LoadRefs').disabled=true;sel.replaceChildren();const first=element('option','Choose a supporting document');first.value='';sel.append(first);
  for(const k of Object.keys(pack)){const o=element('option',k);o.value=k;sel.append(o)}
  sel.onchange=()=>{el('RefText').replaceChildren();if(sel.value&&Object.prototype.hasOwnProperty.call(pack,sel.value))el('RefText').append(element('pre',pack[sel.value]))};
 }catch(e){fail(e)}
}
function readProgress(){
 try{const o=JSON.parse(localStorage.getItem(STORE)||'{}');return o&&typeof o==='object'&&!Array.isArray(o)?o:{}}catch(_){return {}}
}
function saveProgress(id,progress){
 const all=readProgress();all[id]={updated:new Date().toISOString(),status:progress};
 const recent=Object.entries(all).sort((a,b)=>String(b[1]?.updated).localeCompare(String(a[1]?.updated))).slice(0,30);
 try{localStorage.setItem(STORE,JSON.stringify(Object.fromEntries(recent)))}catch(_){fail(Error('Local storage unavailable. Export your plan before leaving.'))}
}
function components(s){
 const done=new Set(),active=new Set(),result=[];
 function visit(id){
  if(done.has(id))return;if(active.has(id))throw Error('Workflow dependency cycle');
  const item=byId.get(id);if(!item)throw Error('Missing component: '+id);
  active.add(id);for(const dep of item.dependencies)visit(dep);active.delete(id);done.add(id);
  if(id!==s.id||!s.workflow)result.push({key:'skill:'+id,title:item.title,label:pretty(item.family)+' · '+routeLabels[item.route],skill:id});
 }
 visit(s.id);
 if(s.workflow)result.push({key:'skill:'+s.id,title:'Complete and document '+s.title,label:'Workflow outcome · verify inputs, outputs and provenance',skill:s.id});
 s.checkpoints.forEach((checkpoint,i)=>result.push({key:'qc:'+i,title:checkpoint,label:'Reference QC checkpoint · verify thresholds for the actual study'}));
 return result
}
let currentProgress={};
function renderPlan(){
 if(!selected)return;
 const tasks=components(selected),saved=readProgress()[selected.id]?.status||{};
 currentProgress=Object.fromEntries(tasks.map(task=>[task.key,states.includes(saved[task.key])?saved[task.key]:'pending']));
 const list=document.createDocumentFragment();
 for(const task of tasks){
  const row=element('div',undefined,'skill-task'),left=element('div');left.append(element('strong',task.title),element('small',task.label));
  if(task.skill&&task.skill!==selected.id)left.append(button('View skill',()=>{const item=byId.get(task.skill);if(item){parents.push(selected);detail(item)}}))
  const select=element('select');select.setAttribute('aria-label','Status: '+task.title);
  for(const state of states){const opt=element('option',stateLabels[state]);opt.value=state;select.append(opt)}
  select.value=currentProgress[task.key];
  select.onchange=()=>{currentProgress[task.key]=select.value;saveProgress(selected.id,currentProgress);updateProgress(tasks)};
  row.append(left,select);list.append(row)
 }
 el('Tasks').replaceChildren(list);updateProgress(tasks)
}
function updateProgress(tasks){
 const finished=tasks.filter(task=>currentProgress[task.key]==='verified').length;
 el('Progress').textContent=finished+' / '+tasks.length+' verified by you';
 el('ProgressBar').max=Math.max(1,tasks.length);el('ProgressBar').value=finished
}
el('Reset').onclick=()=>{if(selected&&confirm('Reset this checklist’s saved status?')){saveProgress(selected.id,{});renderPlan()}};
el('Export').onclick=async()=>{
 if(!selected)return;
 const s=selected,plan={kind:'research-checklist',completedComputeJobs:false,sourceArchive:data.sources?.[s.sourceKey]?.archive||data.sourceArchive,sourceSha256:data.sources?.[s.sourceKey]?.sha256||data.sourceSha256,sourceLibraries:Object.fromEntries([...new Set(components(s).filter(t=>t.skill).map(t=>byId.get(t.skill).sourceKey))].map(k=>[k,data.sources?.[k]])),
 skillId:s.id,title:s.title,created:new Date().toISOString(),
 steps:components(s).map(task=>({...task,status:currentProgress[task.key]}))};
 try{
  if(window.RunsNative)await native('save',plan);
  else{const href=URL.createObjectURL(new Blob([JSON.stringify(plan,null,2)],{type:'application/json'}));const a=element('a');a.href=href;a.download='BioGen-skill-plan.json';a.click();setTimeout(()=>URL.revokeObjectURL(href),3000)}
 }catch(e){fail(e)}
};
window.SkillLibrary={open:()=>ensure().then(render).catch(fail)};
if(!document.getElementById('skills').hidden)window.SkillLibrary.open()
})();
