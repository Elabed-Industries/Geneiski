'use strict'
// No dependency on network or an LLM. One family of raw tests per table.
const numeric = /^[+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?$/
function analyze(text, alpha) {
 if(!Number.isFinite(alpha)||alpha<1e-6||alpha>.25)throw Error('Choose an FDR level between 0.000001 and 0.25.')
 const data = text.replace(/^\uFEFF/,'').trimEnd().split(/\r?\n/)
 if(data.length<2||data.length>100001)throw Error('Use 1 to 100,000 data rows.')
 const delimiter=data[0].includes('\t')?'\t':','
 const fields=line=>line.split(delimiter).map(s=>s.trim().replace(/^"([^"]*)"$/,'$1'))
 const header=fields(data[0]).map(x=>x.toLowerCase())
 const choose=keys=>{const indices=header.flatMap((x,i)=>keys.includes(x)?[i]:[]);if(indices.length!==1)throw Error('Expected one '+keys[0]+' column.');return indices[0]}
 const id=choose(['feature','gene','gene_id']),fc=choose(['log2fc','log2foldchange']),p=choose(['pvalue','p_value','p.value'])
 const seen=new Set(), rows=[]
 for(let i=1;i<data.length;i++){
  const r=fields(data[i]),k=r[id], f=Number(r[fc]),v=Number(r[p])
  if(r.length!==header.length||r.some(x=>x.includes('"'))||!k||k.length>128||seen.has(k)||!numeric.test(r[p])||!numeric.test(r[fc])||
     !Number.isFinite(f)||!(v>=0&&v<=1)||!Number.isFinite(v))throw Error('Check row '+(i+1)+' for duplicate IDs, mismatched fields, missing values or invalid numbers. Use simple delimited text.')
  seen.add(k);rows.push([k,f,v])
 }
 rows.sort((a,b)=>a[2]-b[2])
 let min=1,selected=0,positive=0,negative=0
 for(let i=rows.length-1;i>=0;i--){
  const row=rows[i]
  min=Math.min(min,row[2]*rows.length/(i+1))
  row.push(min)
  if(min<=alpha){selected++;if(row[1]>0)positive++;if(row[1]<0)negative++}
 }
 return {rows,metrics:{tested:rows.length,selected,positive,negative,alpha}}
}
if(typeof module!=='undefined')module.exports=analyze
else self.onmessage=async({data:{text,alpha}})=>{
 try{
  const hash=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(text))
  const sha=Array.from(new Uint8Array(hash),x=>x.toString(16).padStart(2,'0')).join('')
  postMessage({sha,...analyze(text,alpha)})
 }catch(e){postMessage({error:e.message})}
}
