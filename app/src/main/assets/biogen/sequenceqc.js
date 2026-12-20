/* STARK local sequence QC. No package, AI, network, or arbitrary command execution. */
'use strict';
(function(root){
const MAX_BYTES=5000000,MAX_RECORDS=20000,VERSION='1.0';
const alphabets={dna:{canonical:'ACGT',ambiguous:'RYSWKMBDHVN'},rna:{canonical:'ACGU',ambiguous:'RYSWKMBDHVN'},protein:{canonical:'ACDEFGHIKLMNPQRSTVWY',ambiguous:'BJOUXZ*'}};
function analyzeSequence(text,{format='auto',alphabet='dna',source='Pasted text',simulated=false}={}){
 if(typeof text!=='string'||new TextEncoder().encode(text).length>MAX_BYTES)throw Error('Choose a plain UTF-8 file up to 5 MB.');
 if(!Object.prototype.hasOwnProperty.call(alphabets,alphabet))throw Error('Select a sequence alphabet.');
 const lines=text.replace(/^\uFEFF/,'').replace(/\r\n/g,'\n').split('\n');
 while(lines.length&&lines[lines.length-1]==='')lines.pop();
 if(!lines.length)throw Error('Provide a nonempty FASTA or FASTQ file.');
 const guessed=lines[0].startsWith('>')?'fasta':lines[0].startsWith('@')?'fastq':'';
 if(format==='auto')format=guessed;
 if(!['fasta','fastq'].includes(format)||format!==guessed)throw Error('Header does not match the selected FASTA or FASTQ format.');
 if(format==='fastq'&&alphabet==='protein')throw Error('FASTQ inspection supports DNA or RNA reads only.');
 const def=alphabets[alphabet],rows=[],seen=new Set(),dups=new Set();
 let length=0,canonical=0,ambiguous=0,invalid=0,gc=0,min=Infinity,max=0,qsum=0,q20=0,q30=0,qcount=0,white=0;
 function record(id,seq,qual=null){
  id=id.trim().split(/\s+/)[0];if(!id)throw Error('Record header is missing an identifier.');
  if(/[^\x21-\x7e]/.test(seq))throw Error('Non-ASCII or whitespace sequence symbol for '+id.slice(0,100)+'.');
  if(!seq.length)throw Error('Empty sequence for '+id.slice(0,100)+'.');
  if(rows.length>=MAX_RECORDS)throw Error('Maximum is 20,000 records per inspection. Use a smaller subset or external FastQC for large data.');
  if(seen.has(id))dups.add(id);seen.add(id);
  let canon=0,amb=0,bad=0,g=0,qs=0,a20=0,a30=0;
  for(const c of seq.toUpperCase()){
   if(def.canonical.includes(c)){canon++;if(c==='G'||c==='C')g++}
   else if(def.ambiguous.includes(c))amb++;
   else bad++;
  }
  if(qual!==null){
   if(qual.length!==seq.length)throw Error('Sequence/quality length mismatch for '+id.slice(0,100)+'.');
   for(let i=0;i<qual.length;i++){const q=qual.charCodeAt(i)-33;if(q<0||q>93)throw Error('Invalid Phred+33 character in '+id.slice(0,100)+'.');qs+=q;if(q>=20)a20++;if(q>=30)a30++}
   qsum+=qs;qcount+=qual.length;q20+=a20;q30+=a30;
  }
  length+=seq.length;canonical+=canon;ambiguous+=amb;invalid+=bad;gc+=g;min=Math.min(min,seq.length);max=Math.max(max,seq.length);
  rows.push({id:id.slice(0,300),length:seq.length,canonical:canon,ambiguous:amb,invalid:bad,gcPercent:alphabet==='protein'||!canon?null:100*g/canon,meanQ:qual===null?null:qs/qual.length,q20Percent:qual===null?null:100*a20/qual.length,q30Percent:qual===null?null:100*a30/qual.length});
 }
 if(format==='fasta'){
  let id=null,parts=[];
  for(const line of lines){
   if(line.startsWith('>')){if(id!==null)record(id,parts.join(''));id=line.slice(1);parts=[]}
   else{if(id===null)throw Error('FASTA must start with a > header.');const clean=line.replace(/[ \t]/g,'');white+=line.length-clean.length;parts.push(clean)}
  }
  if(id!==null)record(id,parts.join(''));
 }else{
  if(lines.length%4)throw Error('FASTQ must use four lines per record, with no blank inter-record lines.');
  for(let i=0;i<lines.length;i+=4){
   const [head,seq,plus,qual]=lines.slice(i,i+4);
   if(!head.startsWith('@')||!plus.startsWith('+'))throw Error('Invalid FASTQ header or + separator at record '+(i/4+1)+'.');
   const plusId=plus.slice(1).trim().split(/\s+/)[0];if(plusId&&plusId!==head.slice(1).trim().split(/\s+/)[0])throw Error('FASTQ + identifier does not match header at record '+(i/4+1)+'.');
   if(/\s/.test(seq))throw Error('Whitespace within FASTQ sequence at record '+(i/4+1)+'.');
   record(head.slice(1),seq,qual);
  }
 }
 const warnings=[];
 if(invalid)warnings.push(invalid+' invalid sequence characters; inspect alphabet and file integrity before analysis.');
 if(ambiguous)warnings.push(ambiguous+' ambiguity/special symbols; evaluate whether expected for your assay.');
 if(dups.size)warnings.push(dups.size+' duplicate identifier(s); verify sample naming.');
 if(white)warnings.push(white+' spaces/tabs ignored within FASTA sequence lines.');
 if(format==='fastq')warnings.push('Phred+33 assumed; verify encoding and perform full library-level QC externally.');
 return {kind:'sequence-qc',version:VERSION,source:String(source).slice(0,300),simulated:Boolean(simulated),format,alphabet,records:rows.length,totalSymbols:length,canonical,ambiguous,invalid,duplicateIds:dups.size,minLength:min,maxLength:max,meanLength:length/rows.length,gcPercent:alphabet==='protein'||!canonical?null:100*gc/canonical,meanQ:qcount?qsum/qcount:null,q20Percent:qcount?100*q20/qcount:null,q30Percent:qcount?100*q30/qcount:null,warnings,rows};
}
if(typeof module!=='undefined'&&module.exports){module.exports={analyzeSequence};return}
const el=id=>document.getElementById('seq'+id);
const node=(tag,text)=>{const n=document.createElement(tag);n.textContent=text;return n};
let report=null,source='Pasted text',simulated=false,fileSerial=0;
function resetResult(){report=null;el('Results').hidden=true;el('Error').textContent='';el('Rows').replaceChildren()}
function open(){el('Panel').hidden=false;el('QC').scrollIntoView({block:'start'});el('Format').focus()}
root.SequenceQC={open};
el('Open').onclick=open;
el('Text').oninput=()=>{fileSerial++;el('File').value='';source='Pasted text';simulated=false;resetResult()};
for(const k of ['Format','Alphabet'])el(k).onchange=resetResult;
el('Clear').onclick=()=>{fileSerial++;el('Text').value='';el('File').value='';source='Pasted text';simulated=false;resetResult()};
el('Demo').onclick=()=>{fileSerial++;el('File').value='';el('Format').value='fastq';el('Alphabet').value='dna';el('Text').value='@synthetic_1\nACGTNN\n+\nIIII!!\n@synthetic_2\nGGCCAT\n+\nIIIIII';source='Fixed synthetic teaching data';simulated=true;resetResult()};
el('File').onchange=async()=>{
 const f=el('File').files[0],serial=++fileSerial;resetResult();el('Text').value='';source='Pasted text';simulated=false;if(!f)return;
 try{if(f.size>MAX_BYTES)throw Error('Maximum plain text file size is 5 MB.');const text=new TextDecoder('utf8',{fatal:true}).decode(await f.arrayBuffer());if(serial!==fileSerial)return;el('Text').value=text;source=f.name}
 catch(e){if(serial===fileSerial)el('Error').textContent=e.message}
};
const fmt=v=>v===null?'—':Number.isInteger(v)?String(v):v.toFixed(2);
function metric(val,label){const d=document.createElement('div');d.className='metric';d.append(node('b',fmt(val)),node('small',label));return d}
el('Run').onclick=()=>{
 resetResult();
 try{
  report=analyzeSequence(el('Text').value,{format:el('Format').value,alphabet:el('Alphabet').value,source,simulated});
  const r=report;
  el('Summary').replaceChildren(metric(r.records,'Records'),metric(r.totalSymbols,'Symbols'),metric(r.gcPercent,'GC % · canonical'),metric(r.ambiguous,'Ambiguous'),metric(r.invalid,'Invalid'),metric(r.duplicateIds,'Duplicate IDs'),metric(r.meanLength,'Mean length'),metric(r.meanQ,'Mean Phred Q'),metric(r.q20Percent,'Q20 %'),metric(r.q30Percent,'Q30 %'));
  el('Warnings').textContent=(r.simulated?'SIMULATED EXAMPLE · ':'')+(r.warnings.length?r.warnings.join(' '):'No structural flags detected. This does not certify biological quality.');
  el('TableNote').textContent='Showing '+Math.min(100,r.records)+' of '+r.records+' records; all records are included in JSON export.';
  const frag=document.createDocumentFragment();
  for(const x of r.rows.slice(0,100)){const tr=document.createElement('tr');for(const val of [x.id,x.length,x.gcPercent,x.ambiguous,x.meanQ])tr.append(node('td',typeof val==='string'?val:fmt(val)));frag.append(tr)}
  el('Rows').replaceChildren(frag);el('Results').hidden=false;
 }catch(e){el('Error').textContent=e.message}
};
el('Export').onclick=async()=>{
 if(!report)return;
 try{if(root.RunsNative){await native('save',report)}
  else{const blob=new Blob([JSON.stringify(report,null,2)],{type:'application/json'});const href=URL.createObjectURL(blob),a=document.createElement('a');a.href=href;a.download='STARK-sequence-QC.json';a.click();setTimeout(()=>URL.revokeObjectURL(href),2000)}
 }catch(e){el('Error').textContent=e.message}
};
})(typeof window==='undefined'?globalThis:window);
