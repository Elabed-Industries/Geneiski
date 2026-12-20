'use strict'
;(()=>{
const el=id=>document.getElementById('st'+id)
const esc=s=>String(s).replace(/[\u0000-\u001f]/g,' ').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&apos;'}[c]))
const fmt=x=>x==null?'—':Array.isArray(x)?x.map(fmt).join(' to '):typeof x==='number'?String(+x.toPrecision(6)):String(x)
const showP=x=>x===0?'< 1e-300':fmt(x)
const table=(titles,rows)=>'<div class="wide"><table><thead><tr>'+titles.map(t=>'<th>'+esc(t)+'</th>').join('')+'</tr></thead><tbody>'+rows.map(r=>'<tr>'+r.map(t=>'<td>'+esc(fmt(t))+'</td>').join('')+'</tr>').join('')+'</tbody></table></div>'
const list=a=>'<ul>'+a.map(v=>'<li>'+esc(v)+'</li>').join('')+'</ul>'
const label=(id,text)=>document.querySelector('label[for=st'+id+']').textContent=text
const sample={
 groups:'id,group,response\n'+[3,4,5,3.5,4.8,5.2,4,5,6,7,7.5,6.1,6,7,9,7.5,8,9.1].map((x,i)=>[i+1,['Control','A','B'][Math.floor(i/6)],x].join(',')).join('\n'),
 pair:'subject,before,after\n'+[3,6,2,7,4,6,5,6,8,4,5,7].map((v,i)=>[i+1,v,v+[.4,-.3,.2,1.8,1.1][i%5]].join(',')).join('\n'),
 cat:'arm,event\n'+Array.from({length:20},(_,i)=>[i<10?'A':'B',i===0||i>=13?'Yes':'No'].join(',')).join('\n'),
 correlation:'time,measurement\n'+[1,1.7,1.5,3,2.7,3.6,4.8,4,4.6,5.3,5.6,5].map((v,i)=>[i+1,v].join(',')).join('\n'),
 curve:'concentration,response\n'+[.01,.02,.05,.1,.2,.5,1,2,5,10,20,50,100].map((x,i)=>[x,+(4+90/(1+x**1.3)+Math.sin(i)).toFixed(4)].join(',')).join('\n')
}
let powerWorker
el('PowerRun').onclick=()=>{
 powerWorker?.terminate();powerWorker=createWorker()
 const config={design:el('PowerDesign').value,effect:el('Effect').value,alpha:el('Alpha').value,power:el('Target').value,loss:el('Loss').value}
 el('PowerOutput').textContent='Calculating…'
 powerWorker.onmessage=({data})=>{
  const r=data.result
  el('PowerOutput').innerHTML=data.error?esc(data.error):table(['Planning estimate','Value'],[['Analyzable per group or pairs',r.analyzablePerGroupOrPairs],['Enroll per group or pairs',r.enrollPerGroupOrPairs],['Approximate achieved power',r.approxPower],['Total enrollment',r.totalEnroll]])
  powerWorker.terminate();powerWorker=null
 }
 powerWorker.onerror=()=>{el('PowerOutput').textContent='Worker failed. Reload the page.'}
 powerWorker.postMessage({type:'power',id:1,config})
}
for(const field of ['PowerDesign','Effect','Alpha','Target','Loss'])el(field).oninput=()=>{powerWorker?.terminate();powerWorker=null;el('PowerOutput').textContent=''}
let worker,serial=0,buffer,filename,example,info,report,svg,book,review,blocker,previewTimer
const guidedSteps={Data:'DataCard',Design:'Design',Review:'Plan',Results:'Output'}
function guidedProgress(active){
 for(const [step,card] of Object.entries(guidedSteps)){
  const button=el('Step'+step)
  button.disabled=el(card).hidden
  if(step===active)button.setAttribute('aria-current','step')
  else button.removeAttribute('aria-current')
 }
}
function goToStep(step){
 const card=el(guidedSteps[step])
 if(card.hidden)return
 guidedProgress(step);card.scrollIntoView({block:'start',behavior:'auto'})
}
for(const step of Object.keys(guidedSteps))el('Step'+step).onclick=()=>goToStep(step)
el('ContinueDesign').onclick=()=>goToStep('Design')
el('ContinueReview').onclick=()=>goToStep('Review')
const questions={
 describe:'One numeric column, one value per independent record.',
 one:'Compare a numeric measurement with a scientifically justified reference.',
 groups:'Each row belongs to one group. One independent measurement per subject.',
 pair:'Each row represents the same subject before and after, in separate columns.',
 repeat:'Each row contains measurements of the same subject under 3 or more conditions.',
 correlation:'Each independent row contains two numeric measurements. Association is not causation.',
 cat:'Each row contains a group and a category, such as treatment and event.',
 binary:'Each row contains two matching yes/no measurements from one subject.',
 curve:'Use concentration and response columns. Confirm the dose-response range.',
 pca:'Choose numeric variables representing comparable independent observations.',
 ols:'Choose a continuous outcome and predictors. Check independence and confounding.',
 twoway:'Two crossed factors with equal numbers of independent observations per cell.',
 roc:'Score and independently measured reference outcome (0/1).',
 km:'Time to event, event indicator (0/1), and group.',
 meta:'Independent effects and positive standard errors on a common scale.'
}
function createWorker(){return new Worker('advisor.js')}
function clearResults(){
 report=null;svg='';el('Output').hidden=true;el('StepResults').disabled=true;el('StepResults').removeAttribute('aria-current');el('Results').textContent='';el('Overview').textContent='';el('Plot').textContent='';for(const id of ['Title','XL','YL','Color'])el(id).oninput=null;el('Error').textContent='';el('Note').textContent=''
}
function reset(){
 clearTimeout(previewTimer);serial++;worker?.terminate();worker=null;buffer=null;info=null;example=null;clearResults()
 el('Design').hidden=true;el('Plan').hidden=true;el('ContinueDesign').hidden=true;el('Approval').hidden=true;el('Profile').textContent='';el('Audit').textContent='';el('AuditTools').hidden=true;review=null;blocker=null;el('Min').value='';el('Max').value=''
 el('Status').textContent='';el('Status').className='';el('Source').value='';el('Sheet').textContent='';document.getElementById('sheetWrap').hidden=true
 el('Advice').textContent='Load a table to get a recommendation.';for(const id of ['Title','XL','YL'])el(id).value=''
 for(const id of ['X','Y','ID','Batch','Cols'])el(id).textContent=''
 el('Mu').value='0';el('Rank').value='0';el('Run').disabled=false;guidedProgress('Data')
}
function fail(msg){
 clearResults();el('Run').disabled=false
 if(!info){el('Status').textContent=msg;el('Status').className='st-error'}
 else{el('Error').textContent=msg;el('Error').scrollIntoView({block:'nearest'})}
}
function config(){
 return {kind:el('Kind').value,z:+el('Z').value,threshold:el('Threshold').value,x:+el('X').value,y:+el('Y').value,id:+el('ID').value,mu:el('Mu').value,
 rank:el('Rank').value==='1',cols:Array.from(el('Cols').querySelectorAll('input:checked'),x=>+x.value),
 min:el('Min').value,max:el('Max').value,batch:el('Kind').value==='groups'?+el('Batch').value:-1,omit:el('Omit').checked,confirm:el('OK').checked}
}
function request(type,sheet=0){
 const id=++serial
 const c=config()
 if(type==='load'){
  worker?.terminate();worker=createWorker()
  worker.onerror=()=>{fail('Analysis worker failed. Try a smaller table in an updated browser.');worker?.terminate()}
  el('Status').className='';el('Status').textContent='Checking table…'
 }
 worker.onmessage=e=>{
  if(e.data.id!==serial||id!==serial)return
  el('Run').disabled=false
  if(e.data.error){
   if(type==='plan'){blocker=e.data.error;el('Advice').innerHTML='<div class="st-flag red">Blocked · correct the selection or table</div>'}
   if(type==='load'&&e.data.names?.length>1){document.getElementById('sheetWrap').hidden=false;el('Sheet').innerHTML=options(e.data.names);el('Sheet').value=String(sheet)}
   fail(e.data.error);return
  }
  try{
   if(type==='load')loaded(e.data.result,sheet)
   else if(type==='plan')advise(e.data.result)
   else output(e.data.result,c)
  }catch(err){fail(err.message)}
 }
 worker.postMessage({id,type,config:c,...(type==='load'?{sheet,bytes:buffer,book}:{})})
}
el('Clear').onclick=()=>{reset();el('File').value='';el('Sample').value=''}
el('Sample').onchange=()=>{
 const key=el('Sample').value;reset();el('File').value=''
 if(!key)return
 example=key;filename='SIMULATED · '+key;book=false;buffer=new TextEncoder().encode(sample[key]).buffer
 request('load')
}
el('File').onchange=async()=>{
 const file=el('File').files[0]
 if(!file)return
 reset();el('Sample').value='';el('File').value='';filename=file.name
 if(file.size>4000000)return fail('4 MB maximum.')
 book=/\.xlsx$/i.test(filename)
 const epoch=serial
 try{
  const raw=await file.arrayBuffer()
  if(epoch!==serial)return
  buffer=raw;request('load')
 }catch(err){fail(err.message)}
}
el('Sheet').onchange=()=>{
 clearTimeout(previewTimer);info=null;clearResults();el('Design').hidden=el('Plan').hidden=el('ContinueDesign').hidden=el('Approval').hidden=true;guidedProgress('Data');el('Profile').textContent='';el('Audit').textContent='';el('AuditTools').hidden=true;review=null;blocker=null;el('Min').value='';el('Max').value='';el('Advice').textContent='';el('Source').value=''
 request('load',+el('Sheet').value)
}
const options=a=>a.map((x,i)=>'<option value="'+i+'">'+esc(x)+'</option>').join('')
function fullAudit(data){
 const a=data.audit,f=data.fields
 const count=(n,t)=>'<div><b>'+n+'</b><small>'+t+'</small></div>'
 const section=(label,content)=>'<details><summary>'+esc(label)+'</summary>'+content+'</details>'
 const numeric=f.filter(v=>v.summary)
 let html='<div class="st-metrics">'+count(a.missingCells,'Missing cells')+count(a.missingRows.count,'Incomplete rows')+count(data.duplicates,'Duplicate rows')+count(a.constants.length,'Constant columns')+'</div>'
 html+='<small>Record 1 is the first data record after the header. Empty lines are skipped. Up to 12 flagged positions per check are listed.</small>'
 if(a.constants.length)html+='<div class="warn">Constant · '+esc(a.constants.join(', '))+'</div>'
 if(a.emptyCols.length)html+='<div class="warn">Empty · '+esc(a.emptyCols.join(', '))+'</div>'
 if(a.duplicatePairs.length)html+=section('Duplicated records',table(['Original','Repeat'],a.duplicatePairs))
 if(a.checks.length)html+='<h3>Review flagged values</h3>'+table(['Column','Check','Count','Records'],a.checks.map(c=>[c.field,c.issue,c.count,c.first.join(', ')]))
 if(a.missingPatterns.length)html+=section('Co-missing columns · top 10 patterns',table(['Column numbers · from 1','Rows'],a.missingPatterns))
 html+=section('Completeness and dominant values',table(['Column','Missing %','Most frequent %'],f.map(v=>[v.name,v.missingPct,v.topShare===null?null:100*v.topShare])))
 if(numeric.length){
  html+=section('Distribution and tails',table(['Column','Min','P05','Q1','Median','Q3','P95','Max','MAD','Skew','Excess','Zeros','Negative','JB p'],numeric.map(v=>{
   const s=v.summary;return [v.name,s.min,s.p05,s.q1,s.median,s.q3,s.p95,s.max,s.mad,s.skew,s.excess,s.zero,s.negative,s.jarqueBera?.p]
  }))+'<small>MAD = unscaled median absolute deviation. Jarque–Bera (JB) only for nonconstant samples above 2,000. A nonsignificant result cannot establish normality.</small>')
 }
 if(a.correlationCount)html+=section('Possible redundant pairs · '+a.correlationCount,table(['Column A','Column B','Pairs','Pearson r'],a.correlations.map(v=>[v.a,v.b,v.n,v.r]))+'<small>Top 25 pairs with |r| ≥ 0.98 and at least eight complete pairs. ID-like names excluded. Check derivations and unit conversions.</small>')
 return html
}
function inspection(d,r){
 const all=r.warnings.concat(d.review)
 const status=d.stop.length?'Blocked · check input':all.length?'Review before plotting':'Ready for confirmation'
 let h='<div class="st-flag '+(d.stop.length?'red':all.length?'gold':'green')+'">'+status+'</div>'
 if(d.stop.length)h+='<div class="st-error">'+list(d.stop)+'</div>'
 if(d.metrics.length)h+=table(['Diagnostic','Observed'],d.metrics)
 if(d.balance)h+=table(['Group','Total','Kept','Missing %'],d.balance.map(v=>[v.group,v.total,v.complete,v.loss]))
 if(d.excludedRows.count)h+='<small>Incomplete records · '+d.excludedRows.first.join(', ')+'</small>'
 if(d.model?.influence?.length){
  h+='<h3>Influence review</h3>'+table(['Record','Leverage','Internal t','Cook D'],d.model.influence.map(v=>[v.row,v.leverage,v.studentized,v.cooksD]))
  h+='<small>Screening flags for leverage or Cook’s D above 4/n, or |internally studentized residual| above 2. Up to 12 shown.</small>'
 }
 if(d.model?.worstResiduals)h+=table(['Record','Largest residuals · signed'],d.model.worstResiduals.map(v=>[v.row,v.residual]))
 if(all.length)h+='<div class="warn">'+list(all)+'</div>'
 if(d.guidance.length)h+='<small>'+esc(d.guidance.join(' '))+'</small>'
 return h
}

function loaded(data,sheet){
 info=data
 const f=info.fields,names=f.map(x=>x.name)
 el('Status').className='notice';el('Status').textContent=filename+' · '+info.n+' rows · '+f.length+' columns · '+info.duplicates+' duplicate rows'
 document.getElementById('sheetWrap').hidden=info.sheets.length<2;el('Sheet').innerHTML=options(info.sheets);el('Sheet').value=String(sheet)
 el('Profile').innerHTML='<details><summary>Column types, missing values and unique counts</summary>'+table(['Column','Type','Missing','Unique'],f.map(x=>[x.name,x.type,x.missing,x.distinct]))+'</details>'+'<details><summary>Numeric summaries · available values</summary>'+table(['Column','n','Mean','SD','Median','IQR flags'],f.filter(x=>x.summary).map(x=>[x.name,x.summary.n,x.summary.mean,x.summary.sd,x.summary.median,x.summary.outliers]))+'</details><small>Blank, NA, N/A, NULL and NaN count as missing. Check codes and units before running.</small>'
 el('Audit').innerHTML=fullAudit(info);el('AuditTools').hidden=false
 el('AuditNote').textContent='Available even when plotting is blocked. No raw table attached.'
 el('X').innerHTML=el('Y').innerHTML=el('Z').innerHTML=options(names)
 el('ID').innerHTML='<option value="-1">None selected</option>'+options(names)
 el('Cols').innerHTML='<small>Check conditions in worksheet order</small>'+names.map((x,i)=>'<label class="line"><input type="checkbox" value="'+i+'">'+esc(x)+'</label>').join('')
 const idx=names.findIndex(t=>/^(id|subject|participant|subject_id|sample_id|patient_id)$/i.test(t))
 el('Batch').innerHTML=el('ID').innerHTML
 el('Batch').value=String(names.findIndex(t=>/^(batch|site|plate|batch_id|lot)$/i.test(t)))
 el('ID').value=String(idx)
 const numerics=f.map((v,i)=>i).filter(i=>i!==idx&&f[i].type==='numeric')
 const factor=f.findIndex((v,i)=>i!==idx&&v.distinct>1&&v.distinct<=12&&(v.type==='text'||/^(group|arm|category|condition|sex)$/i.test(v.name)))
 const paired=names.some(t=>/^before$|^pre$/i.test(t))&&names.some(t=>/^after$|^post$/i.test(t))
 const infer=paired?'pair':factor>=0&&numerics.some(i=>i!==factor)?'groups':numerics.length>1?'correlation':numerics.length?'describe':'cat'
 el('Kind').value=example||infer
 suggest();el('Design').hidden=false;el('Plan').hidden=false;el('ContinueDesign').hidden=false;preview();guidedProgress('Data')
}
function suggest(){
 const f=info.fields,id=+el('ID').value,kind=el('Kind').value,available=f.map((v,i)=>i).filter(i=>i!==id)
 const nums=available.filter(i=>f[i].type==='numeric')
 const cat=['cat','binary'].includes(kind),grp=kind==='groups'
 let x=cat?available[0]:grp?available.find(i=>/^(arm|group|condition|category|sex)$/i.test(f[i].name))??available.find(i=>f[i].type==='text')??available[0]:nums[0]
 if(kind==='pair')x=nums.find(i=>/^(pre|before)$/i.test(f[i].name))??x
 const y=['describe','one'].includes(kind)?nums[0]:kind==='pair'?(nums.find(i=>/^(post|after)$/i.test(f[i].name))??nums.find(i=>i!==x)):(cat?available:nums).find(i=>i!==x&&(!grp||i!==+el('Batch').value))
 el('X').value=String(x??0);el('Y').value=String(y??0)
 el('Cols').querySelectorAll('input').forEach(b=>b.checked=nums.includes(+b.value)&&nums.length<=10)
 if(kind==='ols'){el('Y').value=String(nums.at(-1)??0);el('Cols').querySelectorAll('input').forEach(b=>b.checked=nums.includes(+b.value)&&+b.value!==+el('Y').value&&nums.length<=13)}
 if(kind==='twoway'||kind==='km'){el('X').value=String(available[0]??0);el('Z').value=String(available[1]??0);el('Y').value=String(available[2]??0)}
 el('Threshold').value='';el('Rank').value='0'
}
function preview(){
 if(!info)return
 clearTimeout(previewTimer);serial++;
 clearResults();review=null;blocker=null;el('OK').checked=false;el('Omit').checked=false
 el('Approval').hidden=true;el('Advice').textContent='';el('Run').disabled=false
 const k=el('Kind').value
 el('DesignHint').textContent=questions[k]||''
 const selectedName=control=>info.fields[+el(control).value]?.name||'None'
 el('Detected').textContent='Subject ID: '+selectedName('ID')+(k==='groups'?' · Batch: '+selectedName('Batch'):'')+'. Confirm or change these in optional checks.'
 el('BatchBox').hidden=k!=='groups'
 el('Bounds').hidden=['cat','binary','ols','twoway','roc','km','meta','pca'].includes(k)
 if(el('Bounds').hidden){el('Min').value='';el('Max').value=''}
 el('XBox').hidden=['one','describe','repeat','ols','pca'].includes(k)
 el('ZBox').hidden=!['twoway','km'].includes(k);el('ThresholdBox').hidden=k!=='roc';label('Z',k==='km'?'Group column (one or two)':'Factor B')
 el('YBox').hidden=['repeat','pca'].includes(k);el('Cols').hidden=!['repeat','ols','pca'].includes(k);el('Cols').querySelector('small').textContent=k==='pca'?'Select numeric variables':k==='ols'?'Select predictors (exclude the outcome)':'Check conditions in worksheet order'
 el('MuBox').hidden=k!=='one';el('RankBox').hidden=!['groups','pair','repeat','correlation'].includes(k)
 label('X',({twoway:'Factor A',km:'Time',roc:'Score',meta:'Effect estimate',groups:'Group column',pair:'Before · first',binary:'First response',cat:'Row category'})[k]||'X · predictor')
 label('Y',({km:'Event · 0/1',roc:'Outcome · 0/1',meta:'Standard error',pair:'After · second',binary:'Second response',cat:'Column category'})[k]||'Y · outcome')
 el('Rank').options[0].textContent=k==='correlation'?'Linear relationship':'Means · quantitative scale'
 el('Rank').options[1].textContent=k==='correlation'?'Monotonic relationship':'Ranks · ordered numeric scores'
 guidedProgress('Design');el('Advice').textContent='Checking the selected design…';
 previewTimer=setTimeout(()=>{if(info)request('plan')},160)
}
el('Design').onchange=e=>{if(e.target===el('Kind'))suggest();if(!['Source','Min','Max','Mu'].map(el).includes(e.target))preview()}
el('Source').oninput=()=>{clearResults();if(el('Run').disabled&&info)preview()}
for(const field of ['Min','Max','Mu'])el(field).oninput=preview
for(const field of ['OK','Omit'])el(field).onchange=()=>{if(info) {serial++;clearResults();el('Run').disabled=false}}
function advise(r){
 review=r
 el('Advice').innerHTML='<h2>'+esc(r.test)+'</h2><p>'+esc(r.reason)+'</p><b>'+r.n+' complete · '+r.excluded+' excluded if approved</b>'+
 (r.summary.length?table(['Set','n','Mean','SD','Median'],r.summary.map(v=>[v.label,v.n,v.mean,v.sd,v.median])):'')+
 (r.table?table(['Counts',...r.table.Y],r.table.cells.map((v,i)=>[r.table.X[i],...v])):'')+
 (r.assumptions.length?'<h3>Check before running</h3>'+list(r.assumptions):'')+
 inspection(r.inspection,r)
 el('Approval').hidden=!!r.inspection.stop.length;el('Exclude').hidden=!r.excluded;el('Accept').hidden=false
}
el('Run').onclick=()=>{clearResults();if(!el('OK').checked)return fail('Review and confirm the pre-plot checks first.');el('Run').disabled=true;request('run')}
function output(r,c){
 const {plot,...analysis}=r
 report={version:'STARK Stats 2',timestamp:new Date().toISOString(),simulated:!!example,filename,source:el('Source').value,input:info,config:c,analysis}
 el('N').textContent='n = '+r.n
 const s=Object.entries(r.stats)
 const keyP=typeof r.stats.p==='number'?'<div class="result-stat"><small>p-value</small><b>'+esc(showP(r.stats.p))+'</b><small>Interpret alongside the effect size, uncertainty and study design.</small></div>':''
 el('Overview').innerHTML='<h3>'+esc(r.test)+'</h3><p>'+esc(filename)+' · '+r.n+' complete observations · '+r.excluded+' excluded</p><p>'+esc(r.reason)+'</p>'+keyP
 el('Results').innerHTML='<h3>Statistical details</h3><div class="st-metrics">'+s.filter(([k])=>k!=='method').map(([k,v])=>'<div><small>'+esc(k)+'</small><b>'+esc(k==='p'?showP(v):fmt(v))+'</b></div>').join('')+'</div>'+
 (r.diagnostics?.influence?.length?'<h3>Influence flags · complete cases</h3>'+table(['Record','Leverage','Cook D'],r.diagnostics.influence.map(v=>[v.record,v.leverage,v.cook])):'')+
 (r.loadings?.length?'<h3>Eigenvector coefficients</h3>'+table(['Variable','PC1','PC2'],r.loadings.map(v=>[v.name,v.PC1,v.PC2])):'')+
 (r.detailRows?.length?table(Object.keys(r.detailRows[0]),r.detailRows.map(v=>Object.values(v))):'')+
 (r.stats.method?'<small>'+esc(r.stats.method)+'</small>':'')+
 (r.summary.length?table(['Set','Mean','SD','Median','Q1','Q3','Min','Max'],r.summary.map(v=>[v.label,v.mean,v.sd,v.median,v.q1,v.q3,v.min,v.max])):'')+
 (r.posthoc.length?'<h3>Pairwise · Holm family</h3>'+table(['Contrast','Effect','Raw p','Holm p'],r.posthoc.map(v=>[v.contrast,v.estimate??v.rankBiserial,showP(v.p),showP(v.holm)]))+'<small>Effects are mean differences or rank-biserial correlations. Pairwise intervals in JSON are unadjusted.</small>':'')+
 '<small>'+esc(r.reason)+'</small>'
 const figs=[plot,...(plot.alternates||[])]
 el('Figure').innerHTML=figs.map((p,i)=>'<option value="'+i+'">'+esc(p.caption||p.type)+'</option>').join('')
 el('Output').hidden=false
 const selected=()=>figs[+el('Figure').value]
 const setLabels=()=>{
  const p=selected()
  el('Title').value=p.caption||r.test
  el('XL').value=p.axis?.[0]||(p.type==='hist'?r.columns[0]:['pair','repeat','twoway'].includes(c.kind)?'Condition':r.columns[0])
  el('YL').value=p.axis?.[1]||(p.type==='hist'||p.type==='bars'?'Count':['pair','repeat','twoway'].includes(c.kind)?'Measurement':r.columns.at(-1))
 }
 const redraw=()=>{
  const p=selected(),fig={title:el('Title').value,x:el('XL').value,y:el('YL').value,ink:el('Color').value}
  report.figure={...fig,type:p.type,selection:el('Figure').value};svg=chart(p,r,fig);el('Plot').innerHTML=svg
 }
 for(const id of ['Title','XL','YL','Color'])el(id).oninput=redraw
 el('Figure').onchange=()=>{setLabels();redraw()}
 setLabels();redraw();goToStep('Results')
}
function asText(){
 const r=report.analysis
 return [report.filename,report.timestamp,report.source,'SHA-256 '+info.sha256,info.sheet||'',r.test,r.columns.join(' / '),
 'Complete n = '+r.n+' | Excluded = '+r.excluded,r.reason,...r.assumptions,...r.warnings,...r.inspection.review,...r.inspection.guidance,
 'Data checks',...info.audit.checks.map(v=>v.field+' · '+v.issue+' · '+v.count+' · '+v.first.join(', ')),
 'Model checks',...r.inspection.metrics.map(v=>v[0]+' = '+fmt(v[1])),JSON.stringify(r.inspection.model||{}),
 ...Object.entries(r.stats).map(([k,v])=>k+' = '+(k==='p'?showP(v):fmt(v))),
 ...r.summary.map(q=>Object.entries(q).map(([k,v])=>k+' = '+fmt(v)).join(' | ')),
 ...(r.table?[JSON.stringify(r.table)]:[]),...r.posthoc.map(v=>JSON.stringify(v)),...(r.detailRows||[]).map(v=>JSON.stringify(v)),...(r.loadings||[]).map(v=>JSON.stringify(v)),
 'Two-sided directional comparisons. Omnibus tests use the upper tail. Confidence intervals are 95% and unadjusted. Pairwise p-values use Holm within this analysis.',
 'Exploratory output. Verify design, replication and missingness before interpretation. STARK Stats 1.'].join('\n')
}
async function exportInspection(text){
 if(!info)return
 const gate=blocker||review?.inspection.stop.length?'Blocked':review?'Review':'Pending'
 const record={report:'STARK pre-plot inspection 1',created:new Date().toISOString(),filename,simulated:!!example,
  source:el('Source').value,table:info,design:config(),status:gate,reason:blocker||null,review}
 const d=review?.inspection
 const lines=['STARK BioGen · Pre-plot inspection',filename,record.created,'SHA-256 '+info.sha256,info.sheet||'',record.source,
  info.n+' data records · '+info.fields.length+' columns · '+info.audit.missingCells+' missing cells · '+info.duplicates+' duplicates',
  gate,blocker||'',review?.test||'',review?.reason||'',...(d?.stop||[]),...(d?.review||[]),...(review?.warnings||[]),
  ...(review?.assumptions||[]),...(d?.metrics||[]).map(v=>v[0]+' = '+fmt(v[1])),
  ...info.fields.map(v=>v.name+' · '+v.type+' · '+v.missing+' missing · '+v.distinct+' unique'+(v.summary?' · '+JSON.stringify(v.summary):'')),
  'Flagged record numbers start at 1 after the header. Up to 12 positions per issue.',
  ...info.audit.checks.map(v=>v.field+' · '+v.issue+' · '+v.count+' · '+v.first.join(', ')),
  'Duplicate record pairs '+JSON.stringify(info.audit.duplicatePairs),'Near-redundant columns '+JSON.stringify(info.audit.correlations),
  'Selected design checks '+JSON.stringify(d||{}),'No automatic outlier exclusion. Screening flags require source review.']
 try{
  if(window.RunsNative)await native(text?'report':'save',text?{content:lines.join('\n')}:record)
  else{
   const a=document.createElement('a')
   a.href=URL.createObjectURL(new Blob([text?lines.join('\n'):JSON.stringify(record,null,2)],{type:text?'text/plain':'application/json'}))
   a.download='STARK-Inspection.'+(text?'txt':'json');a.click();setTimeout(()=>URL.revokeObjectURL(a.href),3000)
  }
  el('AuditNote').textContent='Inspection export requested.'
 }catch(err){el('AuditNote').textContent=err.message}
}
el('SaveAudit').onclick=()=>exportInspection(false)
el('SaveAuditText').onclick=()=>exportInspection(true)
async function save(type){
 try{
  const payload=type==='chart'?svg:type==='report'?asText():type==='paper'?paper():JSON.stringify(report,null,2)
  if(window.RunsNative)await native(type==='paper'?'report':type,type==='save'?report:{content:payload})
  else{
   const a=document.createElement('a'),mime={chart:'image/svg+xml',report:'text/plain',paper:'text/plain',save:'application/json'}
   a.href=URL.createObjectURL(new Blob([payload],{type:mime[type]}));a.download='STARK-Stats.'+({chart:'svg',report:'txt',paper:'txt',save:'json'})[type];a.click();setTimeout(()=>URL.revokeObjectURL(a.href),3000)
  }
  el('Note').textContent='Export requested.'
 }catch(e){el('Note').textContent=e.message}
}
el('Paper').onclick=()=>save('paper');el('SVG').onclick=()=>save('chart');el('Json').onclick=()=>save('save');el('Text').onclick=()=>save('report')
function paper(){
 const a=report.analysis
 return ['# Statistical analysis (draft)',report.simulated?'SIMULATED TEACHING DATA':'Source: '+report.filename,report.source,
 '## Methods',a.test+'. '+a.reason,'Two-sided inference where applicable. Complete cases: '+a.n+'; excluded: '+a.excluded+'.','Design assumptions: '+a.assumptions.join(' '),
 '## Results',...Object.entries(a.stats).map(([k,v])=>k+': '+fmt(v)),...(a.detailRows||[]).map(v=>JSON.stringify(v)),...a.posthoc.map(v=>JSON.stringify(v)),...(a.loadings||[]).map(v=>JSON.stringify(v)),
 '## Limitations',...a.warnings,...a.inspection.review,'Confirm scientific interpretation, units and independence. No external AI generated these results.',
 '## Reproducibility',report.version,report.timestamp,'SHA-256: '+report.input.sha256,JSON.stringify(report.config)].join('\n')
}
function advancedChart(p,r,f){
 const W=810,H=p.type==='forest'?Math.max(540,130+p.rows.length*27):540,L=p.type==='forest'?195:90,R=765,T=70,B=H-90
 const colors=[f.ink,'#a35a27','#5876aa'],parts=['<rect width="100%" height="100%" fill="white"/>']
 function t(x,y,v,a='middle',size=15){parts.push('<text x="'+x+'" y="'+y+'" text-anchor="'+a+'" font-size="'+size+'">'+esc(v)+'</text>')}
 function line(x,y,a,b,c='#c6d4d2',sw=1){parts.push('<line x1="'+x+'" y1="'+y+'" x2="'+a+'" y2="'+b+'" stroke="'+c+'" stroke-width="'+sw+'"/>')}
 const fmt=v=>String(+v.toPrecision(4))
 t(W/2,30,f.title,'middle',21)
 if(p.type==='forest'){
  const all=p.rows.flatMap(v=>v.ci95),lo=Math.min(0,...all),hi=Math.max(0,...all),span=hi-lo||1,X=v=>L+(v-lo)/span*(R-L)
  line(X(0),T,X(0),B,'#778989')
  p.rows.forEach((v,i)=>{let y=T+(i+.5)*(B-T)/p.rows.length;t(L-12,y+5,v.name.slice(0,23),'end',14);line(X(v.ci95[0]),y,X(v.ci95[1]),y,f.ink,2);parts.push('<circle cx="'+X(v.estimate)+'" cy="'+y+'" r="4" fill="'+f.ink+'"/>')})
  for(let i=0;i<=4;i++){const v=lo+i*span/4;t(X(v),B+25,fmt(v))}
 }else{
  const hi=p.unit?1:Math.max(...p.series.map(s=>s.points.at(-1)[0]))||1,X=v=>L+v/hi*(R-L),Y=v=>B-v*(B-T)
  for(let i=0;i<=4;i++){const v=i/4;line(L,Y(v),R,Y(v));t(L-8,Y(v)+5,fmt(v),'end');t(X(v*hi),B+25,fmt(v*hi))}
  p.series.forEach((s,i)=>{
   const c=colors[i%colors.length],pts=s.points.map(a=>X(a[0])+','+Y(a[1])).join(' ')
   parts.push('<polyline points="'+pts+'" fill="none" stroke="'+c+'" stroke-width="2"/>')
   for(const [x,y] of s.censors||[])line(X(x)-3,Y(y),X(x)+3,Y(y),c,2)
   t(L+90+i*250,B+48,s.label.slice(0,24),'middle',14)
  })
 }
 line(L,T,L,B,'#536565');line(L,B,R,B,'#536565');t((L+R)/2,H-14,f.x);parts.push('<text transform="translate(19 '+(T+B)/2+') rotate(-90)" text-anchor="middle">'+esc(f.y)+'</text>')
 if(example)t(W/2,52,'SIMULATED','middle',12)
 return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 '+W+' '+H+'" width="'+W+'" height="'+H+'" role="img" font-family="Arial,sans-serif" fill="#183939">'+parts.join('')+'</svg>'
}

function chart(p,r,f){
 if(['series','forest'].includes(p.type))return advancedChart(p,r,f)
 const width=810,h=540,L=115,R=769,T=76,B=412,pw=R-L,ph=B-T
 const ink=f.ink
 let body='<rect width="810" height="540" fill="#fff"/>',foot=''
 const text=(x,y,s,size=17,anchor='middle',angle=0)=>{body+='<text x="'+x+'" y="'+y+'" font-size="'+size+'" text-anchor="'+anchor+'" transform="rotate('+angle+' '+x+' '+y+')">'+esc(s)+'</text>'}
 const line=(x,y,a,b,color=ink,w=2)=>body+='<line x1="'+x+'" y1="'+y+'" x2="'+a+'" y2="'+b+'" stroke="'+color+'" stroke-width="'+w+'"/>'
 const rect=(x,y,w,h,col,opacity=1)=>body+='<rect x="'+x+'" y="'+y+'" width="'+w+'" height="'+h+'" fill="'+col+'" fill-opacity="'+opacity+'"/>'
 const dot=(x,y)=>body+='<circle cx="'+x+'" cy="'+y+'" r="3.5" fill="'+ink+'" opacity="0.58"/>'
 const extent=v=>{const a=Math.min(...v),b=Math.max(...v),pad=(b-a||Math.abs(a)||1)*.09;return [a-pad,b+pad]}
 const pretty=x=>String(+x.toPrecision(3))
 let labels=[],yr,xr,counts,curve=[]
 if(p.type==='hist'){
  xr=extent(p.a);const m=Math.max(4,Math.min(50,Math.ceil(Math.sqrt(r.n))))
  counts=Array(m).fill(0);p.a.forEach(v=>counts[Math.min(m-1,Math.floor((v-xr[0])/(xr[1]-xr[0])*m))]++)
  yr=[0,Math.max(...counts)*1.05];foot='Equal-width histogram · '+m+' bins'
 }else if(p.type==='box'){
  labels=p.labels;yr=extent(p.groups.flat());foot='Box = IQR · center = median · whiskers = min to max'
 }else if(p.type==='bars'){
  labels=p.X;yr=[0,Math.max(...p.cells.flat())*1.05];foot='Left to right · '+p.Y.join(' / ')
 }else{
  const s=r.stats,log=!p.axis&&s.midpoint!=null
  const xx=log?p.x.map(Math.log10):p.x
  xr=extent(xx)
  if(!p.axis&&(s.slope!=null||log))for(let j=0;j<=150;j++){
   const v=xr[0]+(xr[1]-xr[0])*(.08+.84*j/150)
   curve.push([v,log?s.left+(s.right-s.left)/(1+Math.exp(s.hill*(Math.log(s.midpoint)-v*Math.LN10))):s.intercept+s.slope*v])
  }
  yr=extent(p.y.concat(curve.map(t=>t[1])))
  foot=p.caption|| (log?'4PL · log₁₀ X axis':s.slope!=null?'OLS fit':'Observed pairs')
  if(r.n>1500)foot+=' · every '+Math.ceil(r.n/1500)+'th point shown'
 }
 const Y=v=>B-(v-yr[0])/(yr[1]-yr[0])*ph,X=v=>L+(v-xr[0])/(xr[1]-xr[0])*pw
 text(405,35,f.title,Math.min(24,1220/(f.title.length||1)))
 for(let i=0;i<=4;i++){
  const v=yr[0]+(yr[1]-yr[0])*i/4
  line(L,Y(v),R,Y(v),'#dee7e6',1);text(L-9,Y(v)+6,pretty(v),15,'end')
 }
 line(L,T,L,B,'#536565');line(L,B,R,B,'#536565')
 if(xr)for(let i=0;i<=4;i++){
  const v=xr[0]+(xr[1]-xr[0])*i/4
  text(X(v),B+24,pretty(!p.axis&&r.stats.midpoint?10**v:v),16)
 }
 if(p.type==='box'&&['pair','repeat'].includes(report.config.kind)&&r.n<=60){
  const step=pw/labels.length
  p.groups.slice(1).forEach((a,j)=>a.forEach((v,i)=>line(L+step*(j+.5),Y(p.groups[j][i]),L+step*(j+1.5),Y(v),'#a4b8b3',1.1)))
  foot='Lines = matched units · '+foot
 }
 if(labels.length)labels.forEach((label,i)=>{
  const w=pw/labels.length,c=L+w*(i+.5),len=Math.min(24,Math.max(5,Math.floor(w/9)))
  text(c,B+23,label.length>len?label.slice(0,len-1)+'…':label,15)
  if(p.type==='box'){
   const a=r.summary[i],b=Math.min(49,w*.3)
   line(c,Y(a.min),c,Y(a.max));for(let u of [a.min,a.max])line(c-b*.5,Y(u),c+b*.5,Y(u))
   rect(c-b,Y(a.q3),b*2,Y(a.q1)-Y(a.q3),'#fff');rect(c-b,Y(a.q3),b*2,Y(a.q1)-Y(a.q3),ink,.27)
   for(let v of [a.q1,a.median,a.q3])line(c-b,Y(v),c+b,Y(v),ink,v===a.median?4:1.5)
   if(a.n<=120)p.groups[i].forEach((v,j)=>dot(c+(['pair','repeat'].includes(report.config.kind)?0:b*((j*.618%1)-.5)*1.6),Y(v)))
   text(c,B+43,'n='+a.n,14)
  }else p.cells[i].forEach((n,j)=>{const u=w*.76/p.Y.length;rect(c-w*.38+j*u,Y(n),Math.max(1,u-1),B-Y(n),ink,.42+.58*j/Math.max(1,p.Y.length-1))})
 })
 if(p.type==='hist')counts.forEach((v,i)=>rect(L+i*pw/counts.length,Y(v),pw/counts.length-1,B-Y(v),ink,.8))
 if(p.type==='scatter'){
  for(let i=0;i<p.x.length;i+=Math.ceil(p.x.length/1500))dot(X(!p.axis&&r.stats.midpoint?Math.log10(p.x[i]):p.x[i]),Y(p.y[i]))
  curve.slice(1).forEach(([a,b],i)=>line(X(curve[i][0]),Y(curve[i][1]),X(a),Y(b),'#bc592c',3))
 }
 text((L+R)/2,484,f.x,18)
 text(22,(T+B)/2,f.y,Math.min(18,570/(f.y.length||1)),'middle',-90)
 text(405,522,(example?'SIMULATED · ':'')+'n='+r.n+' · '+foot.slice(0,78),14)
 return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 810 540" width="810" height="540" role="img" font-family="Arial, sans-serif" fill="#183939"><title>'+esc(f.title)+'</title>'+body+'</svg>'
}
})()
