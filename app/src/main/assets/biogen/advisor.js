'use strict'
// Local statistical worker. All rows remain in this context. Numeric tests use double precision.
const must=(v,message)=>{if(!v)throw Error(message)}
const sum=a=>a.reduce((s,x)=>s+x,0), mean=a=>sum(a)/a.length, sq=x=>x*x
const varS=a=>{const m=mean(a);return sum(a.map(x=>sq(x-m)))/(a.length-1)}
const sorted=a=>a.slice().sort((a,b)=>a-b)
function quant(a,p){const u=(a.length-1)*p,i=Math.floor(u);return a[i]+(u-i)*((a[i+1]??a[i])-a[i])}
function summary(values){
 const a=sorted(values),n=a.length,m=mean(a),q1=quant(a,.25),median=quant(a,.5),q3=quant(a,.75),f=1.5*(q3-q1),sd=n>1?Math.sqrt(varS(a)):null
 return {n,mean:m,sd,min:a[0],q1,median,q3,max:a[n-1],outliers:a.filter(x=>x<q1-f||x>q3+f).length,
 skew:n>2&&sd>0?n*sum(a.map(x=>((x-m)/sd)**3))/((n-1)*(n-2)):null}
}
// Lanczos log gamma and continued fraction for the regularized incomplete beta.
function lg(z){
 const c=[676.5203681218851,-1259.1392167224028,771.3234287776531,-176.6150291621406,12.507343278686905,-.13857109526572012,9.984369578019572e-6,1.5056327351493116e-7]
 let x=.99999999999980993
 for(let i=0;i<c.length;i++)x+=c[i]/(z+i)
 return .9189385332046727+(z-.5)*Math.log(z+6.5)-(z+6.5)+Math.log(x)
}
const nz=x=>Math.abs(x)<1e-290?1e-290:x
function cf(a,b,x){
 let c=1,d=1/nz(1-(a+b)*x/(a+1)),h=d
 for(let i=1;i<2000;i++){
  const t=a+2*i
  let u=i*(b-i)*x/((t-1)*t)
  d=1/nz(1+u*d);c=nz(1+u/c);h*=d*c
  u=-(a+i)*(a+b+i)*x/(t*(t+1))
  d=1/nz(1+u*d);c=nz(1+u/c);h*=d*c
  if(Math.abs(d*c-1)<3e-14)return h
 }
 throw Error('Beta calculation did not converge.')
}
const clamp=x=>Math.min(1,Math.max(0,x))
function ib(a,b,x){
 if(x<=0||x>=1)return clamp(x)
 let t=Math.exp(lg(a+b)-lg(a)-lg(b)+a*Math.log(x)+b*Math.log1p(-x))
 return clamp(x<(a+1)/(a+b+2)?t*cf(a,b,x)/a:1-t*cf(b,a,1-x)/b)
}
function chi(x,df){
 if(x<=0)return 1
 const a=df/2,z=x/2,f=Math.exp(a*Math.log(z)-z-lg(a))
 if(z<a+1){
  let t=1/a,s=t
  for(let k=1;k<=10000;k++){t*=z/(a+k);s+=t;if(t<=1e-15*s)return clamp(1-f*s)}
 }else{
  let b=z+1-a,c=1e290,d=1/b,h=d
  for(let i=1;i<=10000;i++){
   let t=i*(a-i);b+=2;d=1/nz(t*d+b);c=nz(b+t/c);h*=d*c
   if(Math.abs(d*c-1)<1e-14)return clamp(h*f)
  }
 }
 throw Error('Tail probability did not converge.')
}
const tp=(t,d)=>ib(d/2,.5,d/(d+t*t)), fp=(f,u,v)=>ib(v/2,u/2,v/(v+u*f))
function conf(e,se,df){
 let lo=0,hi=14
 for(let i=0;i<55;i++){const t=(lo+hi)/2;if(tp(t,df)>.05)lo=t;else hi=t}
 return [e-hi*se,e+hi*se]
}
function ttest(a,b=null,mu=0){
 const e=mean(a)-(b?mean(b):mu), A=varS(a)/a.length,B=b?varS(b)/b.length:0
 const se=Math.sqrt(A+B),df=b?sq(A+B)/(sq(A)/(a.length-1)+sq(B)/(b.length-1)):a.length-1
 must(se>0&&Number.isFinite(df),'Zero or invalid standard error. Review the raw data.')
 const t=e/se
 return {estimate:e,ci95:conf(e,se,df),t,df,p:tp(t,df)}
}
function ranks(a){
 const order=a.map((_,i)=>i).sort((i,j)=>a[i]-a[j]),r=[];let ties=0
 for(let i=0,j;i<a.length;i=j){
  j=i+1;while(j<a.length&&a[order[i]]===a[order[j]])j++
  for(let k=i;k<j;k++)r[order[k]]=(i+1+j)/2
  ties+=(j-i)**3-(j-i)
 }
 return {r,ties}
}
function mwu(a,b){
 const n=a.length,m=b.length,N=n+m,{r,ties}=ranks(a.concat(b))
 const U=sum(r.slice(0,n))-n*(n+1)/2,d=Math.abs(U-n*m/2),effect=2*U/(n*m)-1
 let p,method
 if(N<=19){
  let all=0,tail=0
  function visit(i,k,s){
   if(!k){all++;if(Math.abs(s-n*(N+1)/2)>=d)tail++;return}
   for(let j=i;j<=N-k;j++)visit(j+1,k-1,s+r[j])
  }
  visit(0,n,0);p=tail/all;method='Exact label permutation'
 }else{
  const v=m*n/12*(N+1-ties/(N*(N-1)))
  must(v>0,'Ranks are constant.')
  p=chi(sq(Math.max(d-.5,0))/v,1);method='Normal approximation, tie and continuity corrections'
 }
 return {U,rankBiserial:effect,method,p}
}
function pairedRank(delta){
 const a=delta.filter(x=>x!==0),n=a.length
 must(n>0,'All paired differences are zero.')
 const r=ranks(a.map(Math.abs)).r,w=sum(r.filter((_,i)=>a[i]>0)),tot=sum(r),W=Math.min(w,tot-w)
 if(n<=50){
  let probs=new Float64Array(2*tot+1);probs[0]=1
  for(let v of r)for(let i=2*tot;i>=v*2;i--)probs[i]+=probs[i-2*v]
  return {W,nonzero:n,rankBiserial:2*w/tot-1,method:'Exact sign flips, zero differences omitted',p:clamp(2*sum(probs.slice(0,2*W+1))/2**n)}
 }
 return {W,nonzero:n,rankBiserial:2*w/tot-1,method:'Normal approximation, zero differences omitted',p:chi(sq(w-tot/2)/(sum(r.map(sq))/4),1)}
}
function holm(rows){
 let prev=0
 return rows.sort((a,b)=>a.p-b.p).map((o,i)=>({...o,holm:prev=clamp(Math.max(prev,(rows.length-i)*o.p))}))
}
function compare(groups,rank){
 const k=groups.length,N=sum(groups.map(a=>a.length))
 if(k===2)return rank?mwu(...groups):ttest(...groups)
 if(rank){
  must(groups.every(x=>x.length>=5),'Kruskal–Wallis approximation requires at least 5 per group here.')
  const {r,ties}=ranks(groups.flat()),C=1-ties/(N**3-N);let offset=0
  must(C>0,'Ranks are constant.')
  const H=Math.max(0,(12/(N*(N+1))*sum(groups.map(g=>sq(sum(r.slice(offset,offset+=g.length)))/g.length))-3*(N+1))/C)
  return {H,df:k-1,epsilonSquared:Math.max(0,(H-k+1)/(N-k)),p:chi(H,k-1)}
 }
 const weights=groups.map(g=>g.length/varS(g)),sw=sum(weights)
 must(Number.isFinite(sw),'Welch ANOVA needs positive variance in each group.')
 const M=sum(groups.map((g,i)=>weights[i]*mean(g)))/sw
 const b=sum(groups.map((g,i)=>sq(1-weights[i]/sw)/(g.length-1)))/(k*k-1)
 const F=sum(groups.map((g,i)=>weights[i]*sq(mean(g)-M)))/(k-1)/(1+2*(k-2)*b)
 const df2=1/(3*b)
 return {F,df1:k-1,df2,p:fp(F,k-1,df2)}
}
function repeated(groups,rank){
 const k=groups.length,n=groups[0].length
 const subject=groups[0].map((_,i)=>groups.map(a=>a[i]))
 if(rank){
  must(n>=10,'Friedman approximation requires at least 10 complete subjects here.')
  const rows=subject.map(ranks),c=1-sum(rows.map(x=>x.ties))/(n*k*(k*k-1))
  must(c>0,'Identical within-subject ranks.')
  const Q=Math.max(0,(12/(n*k*(k+1))*sum(groups.map((_,j)=>sq(sum(rows.map(x=>x.r[j])))))-3*n*(k+1))/c)
  return {Q,df:k-1,kendallW:Q/(n*(k-1)),p:chi(Q,k-1)}
 }
 const sm=subject.map(mean),gm=groups.map(mean),m=mean(gm),ss=n*sum(gm.map(x=>sq(x-m)))
 const err=sum(subject.map((a,i)=>sum(a.map((v,j)=>sq(v-sm[i]-gm[j]+m)))))
 must(err>0,'No residual variation.')
 const F=ss*(n-1)/err,df1=k-1,df2=(k-1)*(n-1)
 return {F,df1,df2,partialEtaSquared:ss/(ss+err),p:fp(F,df1,df2)}
}
function association(x,y,rank){
 const a=rank?ranks(x).r:x,b=rank?ranks(y).r:y,m=mean(a),v=mean(b)
 const xx=sum(a.map(t=>sq(t-m))),yy=sum(b.map(t=>sq(t-v))),xy=sum(a.map((t,i)=>(t-m)*(b[i]-v)))
 must(xx>0&&yy>0,'A constant column cannot be used for correlation.')
 const r=Math.max(-1,Math.min(1,xy/Math.sqrt(xx*yy))),df=x.length-2
 let p=ib(df/2,.5,1-r*r)
 if(rank){
  if(x.length<=9){
   let count=0,tail=0
   function visit(k,s){
    if(k===a.length){count++;if(Math.abs(s)>=Math.abs(xy)-1e-9)tail++;return}
    for(let i=k;i<a.length;i++){[b[k],b[i]]=[b[i],b[k]];visit(k+1,s+(a[k]-m)*(b[k]-v));[b[k],b[i]]=[b[i],b[k]]}
   }
   visit(0,0);return {rho:r,p:tail/count,method:'Exact permutation'}
  }
  return {rho:r,p,method:'Approximate t reference'}
 }
 const slope=xy/xx,intercept=v-m*slope,se=Math.sqrt(sum(a.map((z,i)=>sq(b[i]-intercept-slope*z)))/(df*xx))
 return {r,rSquared:r*r,slope,intercept,slopeCI95:conf(slope,se,df),df,p}
}
function contingency(x,y,paired){
 const X=[...new Set(paired?x.concat(y):x)],Y=paired?X:[...new Set(y)]
 must(X.length>=2&&Y.length>=2&&X.length<=12&&Y.length<=12,'Select categorical variables with 2–12 levels.')
 must(!paired||X.length===2&&y.every(t=>X.includes(t)),'Paired binary outcomes must use the same two levels.')
 must(X.concat(Y).every(t=>t.length<=100),'Use category labels up to 100 characters.')
 let cells=X.map(()=>Y.map(()=>0))
 x.forEach((v,i)=>cells[X.indexOf(v)][Y.indexOf(y[i])]++)
 const rows=cells.map(sum),cols=Y.map((_,i)=>sum(cells.map(r=>r[i]))),n=x.length
 const expected=rows.map(r=>cols.map(c=>r*c/n)),min=Math.min(...expected.flat())
 let out,name
 if(paired){
  const b=cells[0][1],c=cells[1][0],k=Math.min(b,c)
  out={discordant:b+c,changeInSecondLevel:(b-c)/n,p:b+c?clamp(2*ib(b+c-k,k+1,.5)):1};name='Exact McNemar'
 }else if(min<5){
  must(X.length===2&&Y.length===2,'Sparse table larger than 2 × 2. Use a dedicated exact or permutation analysis.')
  const [a,b,c,d]=cells.flat(),choose=(n,k)=>lg(n+1)-lg(k+1)-lg(n-k+1)
  const prob=t=>choose(cols[0],t)+choose(cols[1],rows[0]-t)-choose(n,rows[0])
  const ref=prob(a);let p=0
  for(let i=Math.max(0,rows[0]-cols[1]);i<=Math.min(rows[0],cols[0]);i++){const z=prob(i);if(z<=ref+1e-9)p+=Math.exp(z)}
  name='Fisher exact';out={oddsRatio:b*c?a*d/(b*c):'Infinite',p:clamp(p)}
 }else{
  const e=expected.flat(),stat=sum(cells.flat().map((v,i)=>sq(v-e[i])/e[i])),df=(X.length-1)*(Y.length-1)
  name='Pearson χ²';out={chiSquare:stat,df,cramersV:Math.sqrt(stat/(n*Math.min(X.length-1,Y.length-1))),p:chi(stat,df)}
 }
 return {name,stats:out,table:{X,Y,cells,minExpected:min}}
}

// Fit a four-parameter logistic curve by profiling both linear asymptotes.
function fit4(x,y){
 must(x.length>=8&&x.length<=5000&&new Set(x).size>=6&&x.every(t=>t>0),'4PL needs 8–5,000 observations at six or more distinct positive X values.')
 const u=x.map(Math.log),lo=Math.min(...u),hi=Math.max(...u),span=hi-lo,m=mean(y),total=sum(y.map(z=>sq(z-m)))
 must(total>0,'No response variation.')
 function candidate(mid,h){
  if(mid<lo||mid>hi||Math.abs(h)>4)return {sse:Infinity}
  const k=Math.exp(h),v=u.map(z=>1/(1+Math.exp(k*(mid-z)))),avg=mean(v)
  const slope=sum(v.map((z,i)=>(z-avg)*(y[i]-m)))/sum(v.map(z=>sq(z-avg)))
  const left=m-slope*avg,sse=sum(v.map((z,i)=>sq(y[i]-left-slope*z)))
  return {sse,mid,h,left,right:left+slope}
 }
 let best={sse:Infinity}
 for(let i=0;i<=12;i++)for(let j=-7;j<=7;j++){
  const z=candidate(lo+span*i/12,j/2);if(z.sse<best.sse)best=z
 }
 let step=.1
 for(let i=0;i<220&&step>1e-10;i++){
  const b=best
  for(let dx=-1;dx<=1;dx++)for(let dh=-1;dh<=1;dh++){
   const z=candidate(b.mid+dx*span*step,b.h+dh*step*4)
   if(z.sse<best.sse)best=z
  }
  if(b===best)step*=.5
 }
 must(step<=1e-7&&best.mid>lo+span*1e-5&&best.mid<hi-span*1e-5&&Math.abs(best.h)<3.999,'Unstable fit or midpoint outside the sampled range. No reliable 4PL estimate.')
 return {left:best.left,right:best.right,midpoint:Math.exp(best.mid),hill:Math.exp(best.h),rSquared:1-best.sse/total,rmse:Math.sqrt(best.sse/x.length)}
}
const missing=v=>/^(|NA|N\/A|NULL|NaN)$/i.test(v)
const valid=v=>/^[+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?$/.test(v)&&Number.isFinite(+v)&&Math.abs(+v)<=1e100
// Deterministic pre-plot checks. Record positions start at 1 after the header.
const positions=indices=>({count:indices.length,first:indices.slice(0,12)})
const prettyNum=v=>Number(v.toPrecision(5))
function shape(a){
 if(a.length<2)return {mad:0,excess:null}
 const m=mean(a),med=quant(sorted(a),.5),sd=Math.sqrt(varS(a)*(a.length-1)/a.length)
 const mad=quant(sorted(a.map(v=>Math.abs(v-med))),.5)
 if(!sd)return {mad,excess:null}
 const skew=mean(a.map(v=>((v-m)/sd)**3)),excess=mean(a.map(v=>((v-m)/sd)**4))-3
 const jb=a.length*(skew**2+excess**2/4)/6
 return {mad,excess,jarqueBera:a.length>2000?{statistic:jb,p:chi(jb,2)}:null}
}
function auditTable(rows,fields){
 const seen=new Map(),dups=[],incomplete=[],patterns=new Map(),checks=[]
 let blanks=0
 for(let i=0;i<rows.length;i++){
  const row=rows[i],key=JSON.stringify(row)
  if(seen.has(key))dups.push([seen.get(key),i+1]);else seen.set(key,i+1)
  const gaps=row.flatMap((v,j)=>missing(v)?[j+1]:[])
  if(gaps.length){
   blanks+=gaps.length;incomplete.push(i+1)
   const g=gaps.join(', ');patterns.set(g,1+(patterns.get(g)||0))
  }
 }
 const emptyCols=[],constants=[],idCols=[]
 fields.forEach((f,j)=>{
  const col=rows.map(r=>r[j]),s=f.summary
  const flag=(label,pred)=>{
   const a=[];col.forEach((v,i)=>{if(pred(v))a.push(i+1)})
   if(a.length)checks.push({field:f.name,issue:label,...positions(a)})
  }
  f.missingPct=100*f.missing/rows.length
  if(!f.distinct)emptyCols.push(f.name)
  if(f.distinct===1)constants.push(f.name)
  if(/(^id$|[_ ]id$|^subject$|^participant$|^patient$|^sample$)/i.test(f.name))idCols.push(f.name)
  flag('Missing',missing)
  const v=col.filter(z=>!missing(z))
  const freq=new Map()
  let peak=0
  for(const t of v){const u=1+(freq.get(t)||0);peak=Math.max(peak,u);freq.set(t,u)}
  f.topShare=v.length?peak/v.length:null
  if(v.length>=20&&peak/v.length>=.95&&freq.size>1)checks.push({field:f.name,issue:'One value ≥95%',count:peak,first:[]})
  if(!s){
   if(f.type==='mixed')flag('Non-numeric in mixed column',t=>!missing(t)&&!valid(t))
   flag('Limit / censored value',t=>/^(?:[<>≤≥]|b?lo[dq]$|n\.?d\.?$)/i.test(t))
   flag('Infinity or formula-like',t=>/^(?:[-+]?(?:inf|infinity)$|=|#(?:ref|value|div|num))/i.test(t))
   flag('Comma decimal or thousands separator',t=>/^[+-]?\d+,\d+$/.test(t))
   flag('Number with unit or %',t=>/^-?\d+(?:\.\d+)?\s*(?:[a-zA-Zµμ]+(?:\/[a-zA-Z]+)?|%)$/.test(t))
   flag('Date-like values',t=>/^\d{1,4}[-/]\d{1,2}[-/]\d{1,4}/.test(t))
   const normalized=new Set(v.map(t=>t.normalize('NFKC').toLowerCase().replace(/\s+/g,' ')))
   if(normalized.size<freq.size)checks.push({field:f.name,issue:'Possible duplicate labels after normalization',count:freq.size-normalized.size,first:[]})
   return
  }
  const a=v.map(Number),d=shape(a),fence=1.5*(s.q3-s.q1)
  Object.assign(s,d,{p05:quant(sorted(a),.05),p95:quant(sorted(a),.95),zero:a.filter(t=>!t).length,negative:a.filter(t=>t<0).length})
  flag('IQR fence',t=>!missing(t)&&(+t<s.q1-fence||+t>s.q3+fence))
  if(d.mad>0)flag('Robust |z| > 3.5',t=>!missing(t)&&.67448975*Math.abs(+t-s.median)/d.mad>3.5)
  flag('Leading zero · verify ID',t=>/^0\d/.test(t))
  flag('Precision risk',t=>/^\d{16,}$/.test(t)||valid(t)&&+t===0&&/[1-9]/.test(t.split(/[eE]/)[0]))
  flag('Possible sentinel code',t=>['-999','-9999','-99999'].includes(t))
  if(/^(p|q|p[._ ]?value|padj|fdr|probability|proportion)$/i.test(f.name))flag('Outside [0,1] · verify scale',t=>!missing(t)&&(+t<0||+t>1))
  if(/%|percent/i.test(f.name))flag('Outside [0,100] · verify units',t=>!missing(t)&&(+t<0||+t>100))
  if(/^(age|weight|height|concentration|dose|duration|count|n)$/i.test(f.name))flag('Unexpected negative',t=>!missing(t)&&+t<0)
 })
 const candidates=fields.map((f,i)=>f.summary?.sd>0&&!idCols.includes(f.name)?i:-1).filter(i=>i>=0)
 const redundant=[]
 for(const [idx,i] of candidates.entries()){
  for(const j of candidates.slice(idx+1)){
   let n=0,mx=0,my=0,xx=0,yy=0,xy=0
   for(const r of rows){
    if(missing(r[i])||missing(r[j]))continue
    const x=+r[i],y=+r[j],a=x-mx,b=y-my
    n++;mx+=a/n;my+=b/n;xx+=a*(x-mx);yy+=b*(y-my);xy+=a*(y-my)
   }
   const rho=xy/(Math.sqrt(xx)*Math.sqrt(yy))
   if(n>=8&&xx>0&&yy>0&&Number.isFinite(rho)&&Math.abs(rho)>=.98)redundant.push({a:fields[i].name,b:fields[j].name,n,r:Math.sign(rho)*Math.min(1,Math.abs(rho))})
  }
 }
 return {missingCells:blanks,missingRows:positions(incomplete),duplicatePairs:dups.slice(0,12),emptyCols,constants,idCols,
  missingPatterns:[...patterns].sort((a,b)=>b[1]-a[1]).slice(0,10),checks,
  correlations:redundant.sort((a,b)=>Math.abs(b.r)-Math.abs(a.r)).slice(0,25),correlationCount:redundant.length}
}
function brownForsythe(groups){
 const abs=groups.map(g=>{const m=quant(sorted(g),.5);return g.map(t=>Math.abs(t-m))})
 const N=sum(abs.map(v=>v.length)),k=abs.length,m=mean(abs.flat())
 const den=sum(abs.map(v=>varS(v)*(v.length-1)))
 if(!den)return null
 const F=sum(abs.map(v=>v.length*sq(mean(v)-m)))*(N-k)/((k-1)*den)
 return {F,df1:k-1,df2:N-k,p:fp(F,k-1,N-k)}
}
function modelReview(x,y,fit,record){
 const n=y.length,ols=fit.slope!==undefined
 const predicted=x.map(t=>ols?fit.intercept+fit.slope*t:fit.left+(fit.right-fit.left)/(1+Math.exp(fit.hill*(Math.log(fit.midpoint)-Math.log(t)))))
 const residual=y.map((v,i)=>v-predicted[i]),sse=sum(residual.map(sq)),mse=sse/(n-(ols?2:4))
 const result={rmse:Math.sqrt(sse/n),maxAbsResidual:Math.max(...residual.map(Math.abs)),residualSD:Math.sqrt(mse),distinctX:new Set(x).size}
 if(!ols){
  result.belowMidpoint=x.filter(t=>t<fit.midpoint).length
  result.aboveMidpoint=x.filter(t=>t>fit.midpoint).length
  const frac=x.map(t=>1/(1+Math.exp(fit.hill*(Math.log(fit.midpoint)-Math.log(t)))))
  result.plateauCoverage=Math.min(...frac)<=.1&&Math.max(...frac)>=.9
  result.worstResiduals=residual.map((v,i)=>({row:record[i],residual:v})).sort((a,b)=>Math.abs(b.residual)-Math.abs(a.residual)).slice(0,5)
  return result
 }
 const mx=mean(x),ssx=sum(x.map(t=>sq(t-mx))),h=x.map(t=>1/n+sq(t-mx)/ssx)
 const flags=[]
 const degenerate=sse<=1e-25*varS(y)*(n-1)
 h.forEach((v,i)=>{
  const t=degenerate||v>=1-1e-12?null:residual[i]/Math.sqrt(mse*(1-v))
  const cook=t===null?null:sq(t)*v/(2*(1-v))
  if(v>4/n||v>=1-1e-12||Math.abs(t)>2||cook>4/n)flags.push({row:record[i],leverage:v,studentized:t,cooksD:cook})
 })
 result.flagged=flags.length
 result.influence=flags.sort((a,b)=>(b.cooksD??0)-(a.cooksD??0)).slice(0,12)
 result.maxLeverage=Math.max(...h)
 result.perfect=degenerate
 if(!degenerate&&n>=8&&varS(residual.map(sq))>0){
  const lm=n*association(x,residual.map(sq),false).rSquared
  result.koenker={lm,p:chi(lm,1)}
 }
 return result
}
function preflight(data,c,out,ids,x,y){
 const {rows,heads,info}=data,{kind,rank}=c
 const record=[],removed=[]
 rows.forEach((r,i)=>(ids.every(j=>!missing(r[j]))?record:removed).push(i+1))
 const d={excludedRows:positions(removed),review:[],stop:[],metrics:[],guidance:[]}
 const note=(k,v)=>d.metrics.push([k,v])
 const warn=m=>d.review.push(m),block=m=>d.stop.push(m)
 const audit=info.audit
 const issues=audit.checks.filter(v=>ids.some(i=>heads[i]===v.field)&&!['Missing','IQR fence'].includes(v.issue))
 if(issues.length)warn('Inspect '+issues.length+' additional field flags in Data check. Flagged values have been retained.')
 if(info.duplicates)warn('Verify duplicate records before inferring independent replication.')
 if(c.id<0&&audit.idCols.length)warn('Potential ID column found. Select it to validate unit uniqueness.')
 if(out.excluded)note('Incomplete records (%)',100*out.excluded/rows.length)
 const numericIds=kind==='groups'?[c.y]:['cat','binary'].includes(kind)?[]:ids
 const min=String(c.min??'').trim(),max=String(c.max??'').trim()
 if(min||max){
  must((!min||valid(min))&&(!max||valid(max))&&(!min||!max||+min<=+max),'Correct the allowed range.')
  const check=['repeat','pair'].includes(kind)?ids:numericIds.slice(-1)
  const violations=rows.flatMap((r,i)=>check.some(j=>!missing(r[j])&&valid(r[j])&&((min&&+r[j]<+min)||(max&&+r[j]>+max)))?[i+1]:[])
  d.rangeViolations=positions(violations)
  if(violations.length)block('Outside your permitted range in record(s) '+violations.slice(0,12).join(', ')+'. Verify values, units or bounds.')
 }
 for(const j of numericIds){
  const values=record.map(k=>+rows[k-1][j])
  if(values.length>1&&new Set(values).size===1&&kind!=='describe'&&kind!=='pair'&&kind!=='repeat')block('No usable variation in '+heads[j]+'.')
  if(record.some(k=>{const v=rows[k-1][j];return +v===0&&/[1-9]/.test(v.split(/[eE]/)[0])}))block('Numeric underflow in '+heads[j]+'. Rescale values first.')
 }
 if(kind==='groups'){
  const labels=[...new Set(x)],gs=labels.map(t=>y.filter((_,i)=>x[i]===t))
  d.balance=gs.map((g,i)=>{
   const size=rows.filter(r=>r[c.x]===labels[i]).length
   return {group:labels[i],total:size,complete:g.length,loss:100*(size-g.length)/size}
  })
  const observed=new Set(rows.map(r=>r[c.x]).filter(t=>!missing(t)))
  if(observed.size>labels.length)block('Missing measurements remove an entire group.')
  const sizes=gs.map(g=>g.length),ratio=Math.max(...sizes)/Math.min(...sizes)
  note('Largest / smallest group',ratio)
  if(ratio>2)warn('Unbalanced group sizes (>2×). Check design and precision.')
  const loss=d.balance.map(b=>b.loss)
  if(Math.max(...loss)-Math.min(...loss)>=10)warn('Missingness differs by at least 10 percentage points between groups.')
  if(!rank){
   const vars=gs.map(varS)
   if(Math.min(...vars)>0)note('Largest / smallest variance',Math.max(...vars)/Math.min(...vars))
   else if(gs.length>=3||Math.max(...vars)===0)block('Insufficient within-group variance for the requested mean test.')
   else warn('Zero variance in one group. Check rounding and measurement resolution.')
   d.brownForsythe=brownForsythe(gs)
   if(d.brownForsythe){
    note('Brown–Forsythe variance check · p',d.brownForsythe.p)
    if(d.brownForsythe.p<.05)warn('Dispersion differs across groups. Welch weighting remains enabled.')
   }
  }
  if(c.batch>=0){
   must(!ids.includes(c.batch)&&c.batch!==c.id,'Choose a distinct batch column.')
   const batches=new Map()
   record.forEach((k,i)=>{
    const b=rows[k-1][c.batch]
    must(!missing(b),'Missing batch labels. Resolve them or disable the optional batch check.')
    if(!batches.has(b))batches.set(b,new Set())
    batches.get(b).add(x[i])
   })
   const sets=[...batches.values()],shared=sets.filter(g=>g.size>1).length
   note('Batches',sets.length);note('Batches with ≥2 groups',shared)
   const linked=new Set([labels[0]])
   for(let i=0;i<labels.length;i++)for(const s of sets)if([...s].some(t=>linked.has(t)))s.forEach(t=>linked.add(t))
   if(linked.size<labels.length)block('Group and batch effects cannot be separated across all groups. Review the design.')
   else if(sets.length>1)warn('Multiple batches. This comparison does not adjust for batch. Use a suitable adjusted model for inference.')
  }
  d.guidance.push('Box plot with group sizes. Review individual observations before summarizing.')
 }
 if(kind==='pair'||kind==='repeat'){
  const groups=ids.map(j=>record.map(k=>+rows[k-1][j]))
  const equal=groups[0].filter((v,i)=>groups.every(g=>g[i]===v)).length
  note('Unchanged subjects',equal)
  if(equal===out.n)block('There are no within-subject changes.')
  if(kind==='pair'){
   const delta=y.map((v,i)=>v-x[i])
   if(!rank&&varS(delta)===0)block('Paired differences have zero variance.')
   const shapeD=summary(delta)
   note('Change · median',shapeD.median);note('Change · IQR flags',shapeD.outliers)
   if(rank&&Math.abs(shapeD.skew)>1)warn('Check symmetry of changes before using signed ranks.')
  }
  d.guidance.push('Connected points show within-subject changes for up to 60 subjects.')
 }
 if(kind==='repeat'&&!rank){
  const gs=ids.map(j=>record.map(i=>+rows[i-1][j]))
  const variances=[]
  gs.forEach((a,i)=>gs.slice(i+1).forEach(b=>variances.push(varS(a.map((v,j)=>v-b[j])))))
  const mn=Math.min(...variances),mx=Math.max(...variances)
  if(mx===0)block('No variation in within-subject contrasts.')
  else if(mn===0)warn('A within-subject contrast is constant. Review sphericity.')
  else{
   note('Pair-difference variance ratio',mx/mn)
   if(mx/mn>2)warn('Uneven pair-difference variances. Review sphericity with an appropriate corrected model.')
  }
 }
 if(kind==='curve'||kind==='correlation'){
  note('Distinct X',new Set(x).size);note('Repeated X records',x.length-new Set(x).size)
  if(new Set(x).size<x.length)warn('Repeated X values. Distinguish independent replicates from repeated readings of one sample.')
  if(!rank&&d.stop.length===0){
   const fit=kind==='curve'?fit4(x,y):association(x,y,false)
   const diag=d.model=modelReview(x,y,fit,record)
   note('Residual SD',diag.residualSD);note('Max |residual|',diag.maxAbsResidual)
   if(kind==='correlation'){
    note('Maximum leverage',diag.maxLeverage);note('Influence flags',diag.flagged)
    if(diag.perfect)warn('Near-perfect linear relationship. Verify derived columns, unit conversions and duplicated information.')
    if(diag.flagged)warn('Influential records are highlighted. Check source measurements and compare sensitivity without automatically deleting any.')
    if(diag.koenker){
     note('Koenker variance check · p',diag.koenker.p)
     if(diag.koenker.p<.05)warn('Unequal residual variance suspected. The slope interval uses ordinary standard errors.')
    }
   }else{
    note('Observations below / above midpoint',diag.belowMidpoint+' / '+diag.aboveMidpoint)
    if(!diag.plateauCoverage)warn('Sampled X values do not span both fitted 10% and 90% response levels. Plateau and midpoint estimates may be unstable.')
   }
  }
  d.guidance.push(kind==='curve'?'Positive concentration on a logarithmic X axis.':'Inspect scatter, leverage and unusual pairs before interpreting correlation.')
 }
 if(out.table){
  if(kind==='cat')note('Smallest expected cell',out.table.minExpected)
  note('Empty cells',out.table.cells.flat().filter(v=>!v).length)
  if(out.table.cells.flat().some(v=>!v))warn('Observed empty cells. Check category encoding and odds ratio interpretation.')
 }
 if(kind==='describe'||kind==='one')d.guidance.push('Histogram of all available values. Check units, rounding and unusual tails.')
 if(out.warnings.length||d.review.length)d.guidance.push('Flags are screening heuristics. Investigate them in context. No automatic removal or switching tests based on a p-value.')
 return d
}

function profile(raw){
 must(raw.length>1&&raw.length<=50001,'Include a header and 1–50,000 data rows.')
 const heads=raw[0].map(x=>String(x??'').trim())
 must(heads.length<=80&&raw.length*heads.length<=600000,'Maximum 80 columns and 600,000 cells.')
 must(heads.every(t=>t&&t.length<=100)&&new Set(heads.map(x=>x.toLowerCase())).size===heads.length,'Use short, unique, nonempty column headers.')
 const rows=raw.slice(1).map((r,i)=>{
  must(r.length===heads.length,'Wrong field count in row '+(i+2))
  return Array.from(r,z=>String(z??'').trim())
 })
 const fields=heads.map((name,i)=>{
  const v=rows.map(r=>r[i]).filter(x=>!missing(x)),numeric=v.filter(valid)
  const type=!v.length?'empty':numeric.length===v.length?'numeric':numeric.length?'mixed':'text'
  const distinct=new Set(v).size
  return {name,type,missing:rows.length-v.length,distinct,summary:type==='numeric'?summary(v.map(Number)):null}
 })
 return {heads,rows,info:{audit:auditTable(rows,fields),fields,n:rows.length,duplicates:rows.length-new Set(rows.map(r=>JSON.stringify(r))).size}}
}
function parseBook(bytes,sheet){
 const d=new DataView(bytes)
 let tail=d.byteLength-22
 while(tail>0&&d.getUint32(tail,true)!==0x06054b50)tail--
 must(tail>0,'Invalid Excel archive.')
 const total=d.getUint16(tail+10,true)
 let pos=d.getUint32(tail+16,true),size=0
 must(total>0&&total<800,'Too many workbook entries.')
 for(let i=0;i<total;i++){
  must(d.getUint32(pos,true)===0x02014b50,'Invalid workbook directory.')
  size+=d.getUint32(pos+24,true)
  pos+=46+d.getUint16(pos+28,true)+d.getUint16(pos+30,true)+d.getUint16(pos+32,true)
 }
 must(size<24000000,'Workbook too large when expanded. Export a smaller sheet as CSV.')
 const book=XLSX.read(bytes,{type:'array',cellFormula:true,sheetStubs:true,cellDates:true,cellHTML:false,cellText:false})
 const names=book.SheetNames
 if(typeof self!=='undefined')self.sheetNames=names
 must(names.length&&names[sheet],'Choose an available worksheet.')
 const ws=book.Sheets[names[sheet]]
 must(ws&&ws['!ref'],'Empty sheet.')
 const range=XLSX.utils.decode_range(ws['!ref']),height=range.e.r-range.s.r+1,width=range.e.c-range.s.c+1
 must(height<=50001&&width<=80&&height*width<=600000,'Choose a smaller rectangular worksheet.')
 for(let key of Object.keys(ws)){
  const c=ws[key]
  must(!c.f&&!c.F&&c.t!=='e','Excel formula or error at '+key+'. Export calculated values only.')
 }
 return {names,raw:XLSX.utils.sheet_to_json(ws,{header:1,raw:true,defval:'',blankrows:false})}
}
function load(bytes,book=false,sheet=0){
 must(bytes.byteLength<=4000000,'4 MB maximum.')
 let names=[],raw
 if(book)({names,raw}=parseBook(bytes,sheet))
 else{
  const text=new TextDecoder('utf-8',{fatal:true}).decode(bytes)
  must(!text.includes('\0'),'Use UTF-8 CSV, TSV or XLSX.')
  const delim=text.split(/\r?\n/,1)[0].match(/[,;\t]/)
  const parsed=Papa.parse(text,{skipEmptyLines:true,delimiter:delim?'':',',delimitersToGuess:[',','\t',';']})
  must(parsed.errors.length===0,'Malformed delimited text. Check quotes and separators.')
  raw=parsed.data
 }
 const obj=profile(raw)
 obj.info.sheets=names;obj.info.sheet=names[sheet]||null
 return obj
}
// Offline methods. Every test requires confirmed design; no external service.
function normalCDF(z){return z<0?chi(z*z,1)/2:1-chi(z*z,1)/2}
function powerPlan(c){
 const d=Number(c.effect),a=Number(c.alpha),power=Number(c.power),loss=Number(c.loss),design=c.design
 must(d>0&&d<=5&&a>=.001&&a<=.2&&power>=.5&&power<=.99&&loss>=0&&loss<.5,'Check effect, alpha, power and attrition.')
 must(['independent','paired'].includes(design),'Select a design.')
 const z=normalQuantile(1-a/2),factor=design==='independent'?2:1
 const achieved=n=>normalCDF(d*Math.sqrt(n/factor)-z)+normalCDF(-d*Math.sqrt(n/factor)-z)
 let lo=2,hi=Math.ceil(factor*sq((z+normalQuantile(power))/d))+2
 must(hi<=1000000,'Target exceeds one million observations. Reassess input effect size.')
 while(lo<hi){const mid=Math.floor((lo+hi)/2);if(achieved(mid)>=power)hi=mid;else lo=mid+1}
 return {analyzablePerGroupOrPairs:lo,enrollPerGroupOrPairs:Math.ceil(lo/(1-loss)),approxPower:achieved(lo),totalEnroll:(design==='independent'?2:1)*Math.ceil(lo/(1-loss))}
}
function normalQuantile(p){
 let l=-10,h=10
 for(let i=0;i<55;i++){const m=(l+h)/2;if(normalCDF(m)<p)l=m;else h=m}
 return (l+h)/2
}
function qq(a){
 const b=sorted(a),n=b.length,step=Math.max(1,Math.ceil(n/1500)),x=[],y=[]
 for(let i=0;i<n;i+=step){x.push(normalQuantile((i+.5)/n));y.push(b[i])}
 return {type:'scatter',x,y,axis:['Normal quantiles','Observed quantiles'],caption:'Normal Q–Q · evenly sampled order statistics'}
}
function multiOLS(xs,y,names){
 const n=y.length,k=xs.length,p=k+1
 must(n>=p+3&&k>=1&&k<=12,'Select 1–12 predictors and sufficient independent observations.')
 const m=xs.map(mean),sd=xs.map(a=>Math.sqrt(varS(a)));must(sd.every(v=>v>0),'Constant predictor.')
 const X=[Array(n).fill(1),...xs.map((a,j)=>a.map(v=>(v-m[j])/sd[j]))]
 const Q=[],R=Array.from({length:p},()=>Array(p).fill(0))
 const dot=(a,b)=>sum(a.map((v,i)=>v*b[i]))
 for(let j=0;j<p;j++){
  let v=X[j].slice()
  // Twice modified Gram-Schmidt, stable for adequately conditioned columns.
  for(let pass=0;pass<2;pass++)for(let i=0;i<j;i++){const z=dot(Q[i],v);R[i][j]+=z;v=v.map((t,r)=>t-z*Q[i][r])}
  R[j][j]=Math.sqrt(dot(v,v));must(R[j][j]>Math.sqrt(n)*1e-8,'Collinear predictors. Remove redundant variables.')
  Q.push(v.map(t=>t/R[j][j]))
 }
 function back(b){const a=Array(p).fill(0);for(let i=p-1;i>=0;i--)a[i]=(b[i]-sum(a.slice(i+1).map((v,j)=>v*R[i][i+1+j])))/R[i][i];return a}
 const coeff=back(Q.map(q=>dot(q,y)))
 const inv=Array.from({length:p},(_,j)=>back(Array.from({length:p},(_,i)=>+(i===j))))
 const pred=y.map((_,i)=>sum(X.map((a,j)=>a[i]*coeff[j]))),res=y.map((v,i)=>v-pred[i])
 const sse=dot(res,res),sst=varS(y)*(n-1),df=n-p;must(sse>sst*1e-24&&sst>0,'Constant or near-perfect response. Check derived values.')
 const mse=sse/df,r2=Math.max(0,1-sse/sst),F=(sst-sse)/k/mse
 const rows=names.map((name,j)=>{
  const b=coeff[j+1]/sd[j],se=Math.sqrt(mse*sum(inv.map(a=>sq(a[j+1]))))/sd[j],t=b/se
  return {name,estimate:b,se,t,p:tp(t,df),ci95:conf(b,se,df),VIF:sum(inv.map(a=>sq(a[j+1])))*(n-1)}
 })
 const intercept=coeff[0]-sum(rows.map((a,j)=>a.estimate*m[j]))
 const leverage=y.map((_,i)=>sum(Q.map(q=>sq(q[i]))))
 const influence=y.map((v,i)=>({record:i+1,leverage:leverage[i],cook:leverage[i]<1-1e-10?sq(res[i])*leverage[i]/(p*mse*sq(1-leverage[i])):null}))
 return {stats:{intercept,rSquared:r2,adjustedR2:1-(1-r2)*(n-1)/df,F:Math.max(0,F),p:fp(Math.max(0,F),k,df),df1:k,df2:df,residualSD:Math.sqrt(mse)},rows,pred,res,influence}
}
function twoWay(a,b,y){
 const A=[...new Set(a)],B=[...new Set(b)]
 must(A.length>=2&&B.length>=2&&A.length<=8&&B.length<=8,'Use 2–8 levels per factor.')
 const cells=A.flatMap(u=>B.map(v=>y.filter((_,i)=>a[i]===u&&b[i]===v)))
 const n=cells[0].length;must(n>=2&&cells.every(g=>g.length===n),'Balanced fully crossed design requires equal cell counts and ≥2 observations per cell.')
 const gm=mean(y),m=cells.map(mean),ma=A.map((_,i)=>mean(m.slice(i*B.length,(i+1)*B.length))),mb=B.map((_,j)=>mean(A.map((_,i)=>m[i*B.length+j])))
 const ssa=n*B.length*sum(ma.map(v=>sq(v-gm))),ssb=n*A.length*sum(mb.map(v=>sq(v-gm))),ssi=n*sum(m.map((v,i)=>sq(v-ma[Math.floor(i/B.length)]-mb[i%B.length]+gm)))
 const sse=sum(cells.map(g=>varS(g)*(g.length-1))),df=A.length*B.length*(n-1),mse=sse/df;must(mse>0,'No residual variation.')
 const terms=[[A.length-1,ssa,'Factor A'],[B.length-1,ssb,'Factor B'],[(A.length-1)*(B.length-1),ssi,'Interaction']].map(([d,ss,name])=>({name,df:d,SS:ss,F:ss/d/mse,p:fp(ss/d/mse,d,df),partialEtaSquared:ss/(ss+sse)}))
 return {stats:{residualDF:df,residualSS:sse,residualSD:Math.sqrt(mse),cellN:n},rows:terms,labels:A.flatMap(u=>B.map(v=>u+' / '+v)),groups:cells}
}
function roc(scores,truth,threshold){
 must(truth.every(t=>t===0||t===1),'Outcome must be coded 0 or 1. Higher score predicts 1.')
 const P=sum(truth),N=truth.length-P;must(P>=2&&N>=2,'Need at least two positives and two negatives.')
 const order=scores.map((_,i)=>i).sort((i,j)=>scores[j]-scores[i]),points=[[0,0]];let t=0,f=0,area=0
 for(let i=0,j;i<order.length;i=j){j=i;while(j<order.length&&scores[order[j]]===scores[order[i]]){truth[order[j]]?t++:f++;j++}const last=points.at(-1);area+=(f/N-last[0])*(t/P+last[1])/2;points.push([f/N,t/P])}
 const out={AUC:area,positives:P,negatives:N}
 if(threshold!==''){must(valid(String(threshold)),'Enter a numeric threshold.');let tp=0,fp=0;scores.forEach((v,i)=>{if(v>=+threshold)truth[i]?tp++:fp++});Object.assign(out,{threshold:+threshold,sensitivity:tp/P,specificity:1-fp/N,TP:tp,FP:fp,FN:P-tp,TN:N-fp})}
 // DeLong variance based on placements, including score ties; normal confidence interval.
 const pos=sorted(scores.filter((_,i)=>truth[i])),neg=sorted(scores.filter((_,i)=>!truth[i]))
 function bound(a,v,upper){let l=0,h=a.length;while(l<h){const m=(l+h)>>1;if(a[m]<v||upper&&a[m]===v)l=m+1;else h=m}return l}
 const vp=pos.map(v=>(bound(neg,v,false)+bound(neg,v,true))/(2*N)),vn=neg.map(v=>1-(bound(pos,v,false)+bound(pos,v,true))/(2*P))
 const se=Math.sqrt(varS(vp)/P+varS(vn)/N)
 out.aucCI95=se>0?[clamp(area-1.959964*se),clamp(area+1.959964*se)]:null
 return {stats:out,points}
}
function km(time,event,g){
 must(time.every(t=>t>=0)&&event.every(t=>t===0||t===1),'Nonnegative time and 0=censored, 1=event required.')
 const labels=[...new Set(g)];must(labels.length>=1&&labels.length<=2,'Select one or two independent groups.')
 const series=[],table=[]
 for(const label of labels){
  const ids=g.flatMap((v,i)=>v===label?[i]:[]).sort((a,b)=>time[a]-time[b]);must(ids.length>=2,'At least two observations per group.')
  let risk=ids.length,s=1,green=0,median=null;const pts=[[0,1]],censors=[]
  for(let i=0,j;i<ids.length;i=j){
   const t=time[ids[i]];j=i;let d=0;while(j<ids.length&&time[ids[j]]===t)d+=event[ids[j++]]
   if(d){pts.push([t,s]);if(risk>d)green+=d/(risk*(risk-d));s*=1-d/risk;pts.push([t,s]);if(median===null&&s<=.5)median=t}
   if(j-i-d)censors.push([t,s]);risk-=j-i
  }
  pts.push([time[ids.at(-1)],s]);series.push({label,points:pts,censors})
  table.push({name:label,n:ids.length,events:sum(ids.map(i=>event[i])),median,finalSurvival:s})
 }
 let stats={events:sum(event)}
 if(labels.length===2){
  const all=time.map((_,i)=>i).sort((a,b)=>time[a]-time[b]),r=[g.filter(v=>v===labels[0]).length,g.filter(v=>v===labels[1]).length];let oe=0,v=0
  for(let i=0,j;i<all.length;i=j){j=i;const d=[0,0],removed=[0,0];while(j<all.length&&time[all[j]]===time[all[i]]){const z=all[j++],k=+(g[z]===labels[1]);d[k]+=event[z];removed[k]++}const R=sum(r),D=sum(d);if(R>1){oe+=d[0]-D*r[0]/R;v+=r[0]*r[1]*D*(R-D)/(R*R*(R-1))}r[0]-=removed[0];r[1]-=removed[1]}
  must(v>0,'Log-rank not estimable. No informative overlapping events.')
  stats={...stats,logRank:oe*oe/v,df:1,p:chi(oe*oe/v,1)}
 }
 return {stats,rows:table,series}
}
function meta(e,se,names){
 must(e.length>=2&&e.length<=200&&se.every(t=>t>0),'2–200 independent estimates with positive standard errors required.')
 const w=se.map(t=>1/sq(t)),W=sum(w),fixed=sum(e.map((v,i)=>v*w[i]))/W,Q=sum(e.map((v,i)=>w[i]*sq(v-fixed))),df=e.length-1,C=W-sum(w.map(sq))/W,tau=Math.max(0,(Q-df)/C)
 const z=se.map(v=>1/(sq(v)+tau)),Z=sum(z),random=sum(e.map((v,i)=>v*z[i]))/Z
 const ci=(v,s)=>[v-1.959964*s,v+1.959964*s]
 return {stats:{fixed,fixedCI95:ci(fixed,1/Math.sqrt(W)),random,randomCI95:ci(random,1/Math.sqrt(Z)),Q,df,pHeterogeneity:chi(Q,df),I2:Q>0?Math.max(0,(Q-df)/Q)*100:0,tauSquared:tau},rows:e.map((v,i)=>({name:names[i],estimate:v,ci95:ci(v,se[i])})).concat([{name:'Random effects',estimate:random,ci95:ci(random,1/Math.sqrt(Z))}])}
}
function pcaLocal(xs,names){
 const n=xs[0]?.length||0,k=xs.length
 must(k>=2&&k<=12&&n>=k+2,'Choose 2–12 nonconstant variables and more rows than variables.')
 const means=xs.map(mean),sd=xs.map(a=>Math.sqrt(varS(a)));must(sd.every(v=>v>0),'Constant variable cannot be standardized.')
 const z=xs.map((a,j)=>a.map(v=>(v-means[j])/sd[j]))
 const C=z.map(a=>z.map(b=>sum(a.map((v,i)=>v*b[i]))/(n-1))),V=Array.from({length:k},(_,i)=>Array.from({length:k},(_,j)=>+(i===j)))
 let converged=false
 for(let it=0;it<100*k*k;it++){
  let p=0,q=1
  for(let i=0;i<k;i++)for(let j=i+1;j<k;j++)if(Math.abs(C[i][j])>Math.abs(C[p][q])){p=i;q=j}
  if(Math.abs(C[p][q])<1e-12){converged=true;break}
  const a=C[p][p],b=C[q][q],v=C[p][q],theta=.5*Math.atan2(2*v,b-a),co=Math.cos(theta),si=Math.sin(theta)
  for(let i=0;i<k;i++)if(i!==p&&i!==q){const x=C[i][p],y=C[i][q];C[i][p]=C[p][i]=co*x-si*y;C[i][q]=C[q][i]=si*x+co*y}
  C[p][p]=co*co*a-2*co*si*v+si*si*b;C[q][q]=si*si*a+2*co*si*v+co*co*b;C[p][q]=C[q][p]=0
  for(let i=0;i<k;i++){const x=V[i][p],y=V[i][q];V[i][p]=co*x-si*y;V[i][q]=si*x+co*y}
 }
 must(converged,'Eigen decomposition did not converge.')
 const order=Array.from({length:k},(_,i)=>i).sort((a,b)=>C[b][b]-C[a][a]),e=order.map(i=>Math.max(0,C[i][i])),ev=sum(e)
 const vectors=order.map(i=>V.map(a=>a[i])),scores=vectors.slice(0,2).map(a=>Array.from({length:n},(_,r)=>sum(a.map((v,j)=>v*z[j][r]))))
 return {stats:{PC1Explained:e[0]/ev*100,PC2Explained:e[1]/ev*100,totalExplained2:(e[0]+e[1])/ev*100},rows:e.map((v,i)=>({name:'PC'+(i+1),eigenvalue:v,explained:v/ev*100})),loadings:names.map((name,i)=>({name,PC1:vectors[0][i],PC2:vectors[1][i]})),scores}
}

function advancedPlan(data,c,run){
 const {rows,heads,info}=data,k=c.kind,ids=k==='pca'?c.cols:k==='ols'?[...c.cols,c.y]:k==='twoway'||k==='km'?[c.x,c.z,c.y]:[c.x,c.y]
 must(ids.every(i=>heads[i]!==undefined)&&new Set(ids).size===ids.length,'Choose distinct existing columns.')
 if(c.id>=0){must(!ids.includes(c.id)&&heads[c.id]!==undefined,'Select a separate ID column.');const v=rows.map(r=>r[c.id]);must(v.every(t=>!missing(t))&&new Set(v).size===v.length,'Missing or repeated subject IDs. Check replication.')}
 const clean=rows.filter(r=>ids.every(i=>!missing(r[i]))),n=clean.length,excluded=rows.length-n
 must(n>=2,'Too few complete observations.')
 if(run){must(c.confirm,'Confirm the design and assumptions first.');must(!excluded||c.omit,'Approve complete-case exclusion or correct the missing cells.')}
 const text=j=>clean.map(r=>r[j]),num=j=>{const v=text(j);must(v.every(valid),'Invalid numeric values in '+heads[j]);return v.map(Number)}
 const out={n,excluded,columns:ids.map(j=>heads[j]),summary:[],warnings:[],assumptions:['Independent rows and appropriate measurement units. Confirm the experimental design.'],stats:{},posthoc:[],inspection:{stop:[],review:[],metrics:[],guidance:[],excludedRows:positions(rows.flatMap((r,i)=>ids.some(j=>missing(r[j]))?[i+1]:[]))}}
 if(excluded)out.warnings.push(excluded+' incomplete rows. Check missingness before exclusion.')
 if(info.duplicates)out.warnings.push('Duplicate records detected. Verify independent observations.')
 if(c.id<0)out.warnings.push('No ID verification. Independence must be confirmed.')
 const warn=m=>out.warnings.push(m),note=(a,b)=>out.inspection.metrics.push([a,b]),add=(label,a)=>out.summary.push({label,...summary(a)})
 let v
 if(k==='pca'){
  v=pcaLocal(c.cols.map(num),c.cols.map(j=>heads[j]));out.test='Standardized PCA';out.reason='Principal components of the sample correlation matrix, complete cases.';out.assumptions.push('Comparable meaningful numeric features. PCA is exploratory, not evidence of group separation or causality.')
  note('Variance explained by PC1 and PC2 (%)',v.stats.totalExplained2);if(v.rows.at(-1).eigenvalue<1e-8)warn('Near-redundant features. Review input variables.')
  if(run){out.loadings=v.loadings;out.plot={type:'scatter',x:v.scores[0],y:v.scores[1],axis:['PC1 ('+v.stats.PC1Explained.toFixed(1)+'%)','PC2 ('+v.stats.PC2Explained.toFixed(1)+'%)'],caption:'PCA scores',alternates:[{type:'series',series:[{label:'Explained variance',points:v.rows.map((r,i)=>[i+1,r.explained/100])}],axis:['Component','Variance fraction'],prob:true}]}}
 }else if(k==='ols'){
  const y=num(c.y);v=multiOLS(c.cols.map(num),y,c.cols.map(j=>heads[j]));out.test='Multiple linear regression';out.reason='Ordinary least squares with all selected numeric predictors.';out.assumptions.push('Linear additive effects, independent homoscedastic errors, no major collinearity.')
  add(heads[c.y],y);note('Maximum VIF',Math.max(...v.rows.map(t=>t.VIF)));if(v.rows.some(t=>t.VIF>=5))warn('Collinearity warning: VIF ≥5.')
  const flagged=v.influence.filter(t=>t.leverage>2*(c.cols.length+1)/n||t.cook>4/n);note('Influence flags',flagged.length);if(flagged.length)warn('Inspect influential records. No removal.')
  out.inspection.guidance.push('View observed versus fitted, residual and Q–Q plots.');out.diagnostics={influence:flagged.slice(0,25)}
  if(run)out.plot={type:'scatter',x:v.pred,y,axis:['Fitted','Observed'],caption:'Observed vs fitted',alternates:[{type:'scatter',x:v.pred,y:v.res,axis:['Fitted','Residual'],caption:'Residuals vs fitted'},qq(v.res)]}
 }else if(k==='twoway'){
  v=twoWay(text(c.x),text(c.z),num(c.y));out.test='Balanced two-way ANOVA';out.reason='Full factorial model including interaction.';out.assumptions.push('Fully crossed balanced cells, independent normal errors with equal variance. Interpret interactions first.')
  v.groups.forEach((a,i)=>add(v.labels[i],a));const bf=brownForsythe(v.groups);if(bf){note('Brown–Forsythe p',bf.p);if(bf.p<.05)warn('Unequal variance suspected. Review model.')}
  if(run)out.plot={type:'box',labels:v.labels,groups:v.groups}
 }else if(k==='roc'){
  v=roc(num(c.x),num(c.y),c.threshold??'');out.test='ROC & AUC';out.reason='Empirical ROC with tied scores, DeLong normal CI when estimable.';out.assumptions.push('Higher score predicts class 1. Scores must be evaluated on independent held-out data. Threshold must be prespecified for confirmatory evaluation.')
  if(v.stats.positives<20||v.stats.negatives<20)warn('Small class size. AUC interval is approximate.')
  if(run)out.plot={type:'series',series:[{label:'ROC',points:v.points},{label:'Chance',points:[[0,0],[1,1]]}],axis:['False positive rate','Sensitivity'],unit:true}
 }else if(k==='km'){
  v=km(num(c.x),num(c.y),text(c.z));out.test='Kaplan–Meier & log-rank';out.reason='Right-censored survival with one or two groups.';out.assumptions.push('Noninformative censoring, independent subjects, time from common origin. Log-rank interpretation assumes appropriate event processes.')
  if(run)out.plot={type:'series',series:v.series,axis:[heads[c.x],'Survival probability'],prob:true}
 }else{
  v=meta(num(c.x),num(c.y),clean.map((_,i)=>'Study '+(i+1)));out.test='Fixed & random effects meta-analysis';out.reason='Inverse variance fixed effect and DerSimonian–Laird random effects with normal intervals.';out.assumptions.push('Independent studies on the same effect scale. For ratios use log effects and log standard errors. Normal intervals may be unreliable for few studies.')
  if(n<10)warn('Few studies. Heterogeneity and random effect uncertainty require caution.')
  if(run)out.plot={type:'forest',rows:v.rows,axis:[heads[c.x],'Study']}
 }
 if(run){out.stats=v.stats;out.detailRows=v.rows||[]}
 JSON.stringify(out,(_,a)=>{must(typeof a!=='number'||Number.isFinite(a),'Numerical overflow. Check data scale.');return a})
 return out
}

function plan(data,c,run=false){
 if(["ols","twoway","roc","km","meta","pca"].includes(c.kind))return advancedPlan(data,c,run)
 const {heads,rows,info}=data,{kind,rank}=c
 const solo=['one','describe'].includes(kind),cat=['cat','binary'].includes(kind),multi=kind==='repeat',group=kind==='groups',pair=kind==='pair'
 must(['one','describe','cat','binary','repeat','groups','pair','correlation','curve'].includes(kind),'Choose your research question.')
 const ids=multi?c.cols:solo?[c.y]:[c.x,c.y]
 must(ids.length>0&&ids.every(j=>heads[j]!==undefined)&&ids.length===new Set(ids).size,'Select different, available columns.')
 if(multi)must(ids.length>=3&&ids.length<=10,'Select 3–10 measurements in order.')
 if(c.id>=0){
  must(!ids.includes(c.id)&&heads[c.id]!==undefined,'Use a separate subject ID column.')
  const found=new Set(),issues=[]
  rows.forEach((r,i)=>{const key=r[c.id];if(found.has(key)||missing(key))issues.push(i+1);found.add(key)})
  must(!issues.length,'Missing or repeated subject IDs at record(s) '+issues.slice(0,12).join(', ')+'. Reshape to one row per independent unit or use a clustered model.')
 }
 for(const j of ids){
  if(info.fields[j].type==='mixed'&&!['cat','binary'].includes(kind)&&!(group&&j===c.x))
   must(false,'Mixed numeric and text values in '+heads[j]+'. See flagged record numbers under Data check.')
 }
 const clean=rows.filter(r=>ids.every(j=>!missing(r[j])))
 const n=clean.length,excluded=rows.length-n
 must(n>0,'No complete rows.')
 const warning=[],out={n,excluded,columns:ids.map(j=>heads[j]),warnings:warning,summary:[],assumptions:[],stats:{},posthoc:[]}
 if(excluded)warning.push(excluded+' incomplete rows. Review the missingness mechanism before excluding them.')
 if(info.duplicates)warning.push(info.duplicates+' duplicate rows in the original data. Verify that they represent distinct observations.')
 if(c.id<0&&kind!=='describe')warning.push('No subject ID selected. Independence cannot be checked from row order.')
 if(run){
  must(!excluded||c.omit,'Approve complete-case exclusion or correct the missing cells.')
  must(c.confirm,'Confirm the design and assumptions first.')
 }
 function values(j,numeric){
  const a=clean.map(r=>r[j])
  if(!numeric)return a
  if(!a.every(valid))throw Error('Check nonnumeric values in '+heads[j]+' at record(s) '+rows.flatMap((r,i)=>valid(r[j])||missing(r[j])?[]:[i+1]).slice(0,8).join(', ')+'.')
  return a.map(Number)
 }
 function add(label,v){
  const s=summary(v)
  out.summary.push({label,...s})
  if(s.outliers)warning.push(label+' · '+s.outliers+' values beyond 1.5 × IQR. Retained.')
  if(Math.abs(s.skew)>1)warning.push(label+' · marked skew. Check whether the chosen estimand is appropriate.')
  if(s.n<10&&kind!=='describe')warning.push(label+' · small sample. Check assumptions and precision.')
 }
 function choose(test,reason,assumptions){
  out.test=test;out.reason=reason;out.assumptions=assumptions
 }
 const x=solo||multi?null:values(c.x,!(group||cat)),y=multi?null:values(c.y,!cat)
 const independent='Rows represent independent sampling units. No unmodelled clustering or repeated subjects.'
 const normal='Inspect small samples for approximate normality and influential observations.'
 const paired='One row per subject, aligned across conditions. Different subjects are independent.'
 if(kind==='describe'||kind==='one'){
  add(heads[c.y],y)
  if(kind==='one'){
   must(n>=2&&valid(String(c.mu)),'Provide a numeric reference and at least two measurements.')
   choose('One-sample t','Mean minus the specified reference '+c.mu+'.',[independent,normal])
   if(run)out.stats=ttest(y,null,+c.mu)
  }else choose('Descriptive statistics','Summarize distribution without a hypothesis test.',[])
  if(run)out.plot={type:'hist',a:y,alternates:[qq(y)]}
 }else if(group||pair||multi){
  let labels,groups
  if(group){
   labels=[...new Set(x)]
   must(labels.length>=2&&labels.length<=12,'Select an independent grouping factor with 2–12 levels.')
   groups=labels.map(label=>y.filter((_,i)=>x[i]===label))
  }else{labels=ids.map(i=>heads[i]);groups=ids.map(i=>values(i,true))}
  const k=groups.length
  must(labels.every(v=>v.length<=100),'Use group labels up to 100 characters.');must(groups.every(a=>a.length>=2),'At least two independent units per group are needed.')
  labels.forEach((label,i)=>add(label,groups[i]))
  if(group){
   if(rank&&k>2)must(groups.every(v=>v.length>=5),'Need at least five per group for this rank approximation.')
   if(rank&&groups.some(v=>v.length<10)&&n>19)warning.push('Small groups may reduce the accuracy of asymptotic rank tests.')
   choose(rank?(k===2?'Mann–Whitney U':'Kruskal–Wallis'):(k===2?'Welch t':'Welch one-way ANOVA'),
    k+' independent groups. '+(rank?'Rank distributions compared. Median interpretation requires similarly shaped distributions.':'Compare means allowing unequal variances.')+(k===2?' Direction is first minus second.':' Pairwise tests use Holm correction.'),
    [independent,rank?'Outcomes have a meaningful order.':normal])
   if(run)out.stats=compare(groups,rank)
  }else if(pair){
   const delta=y.map((t,i)=>t-x[i]);add('Change (second − first)',delta)
   choose(rank?'Wilcoxon signed-rank':'Paired t','Two matched measurements. Direction is second minus first.',
    [paired,rank?'Nonzero differences should be symmetric.':'Assess normality of differences, especially with few pairs.'])
   if(run)out.stats=rank?pairedRank(delta):ttest(delta)
  }else{
   if(rank)must(n>=10,'Friedman approximation requires ten or more complete subjects here.')
   if(rank&&k<=6)warning.push('Friedman uses an asymptotic reference. With few conditions verify using permutation inference.')
   choose(rank?'Friedman':'Repeated measures ANOVA',k+' measurements per unit with Holm-adjusted paired follow-ups.',
    [paired,rank?'Ranked outcomes within each subject.':'Requires normal differences and sphericity. No Greenhouse–Geisser correction.'])
   if(run)out.stats=repeated(groups,rank)
  }
  if(run&&k>2){
   const results=[]
   for(let i=0;i<k;i++)for(let j=i+1;j<k;j++){
    const a=groups[i],b=groups[j],d=multi?a.map((v,r)=>v-b[r]):null
    let v
    try{v=multi?(rank?pairedRank(d):ttest(d)):compare([a,b],rank)}
    catch(e){v={p:1,unavailable:e.message};warning.push('A pair was not estimable. It remains in the Holm family.')}
    results.push({contrast:labels[i]+' − '+labels[j],...v})
   }
   out.posthoc=holm(results).map(v=>v.unavailable?{...v,p:null,holm:null}:v)
  }
  if(run)out.plot={type:'box',labels,groups}
 }else if(cat){
  const ans=contingency(x,y,kind==='binary')
  choose(ans.name,kind==='binary'?'Matched binary responses. Compare discordant pairs.':
    'Independent categorical outcomes. Minimum expected count '+ans.table.minExpected.toPrecision(4)+'. Sparse 2 × 2 tables use exact inference.',[kind==='binary'?paired:independent,'Each row is one observation. Do not enter aggregate counts.'])
  out.table=ans.table
  if(run){out.stats=ans.stats;out.plot={type:'bars',...ans.table}}
 }else{
  must(n>=3,'At least three observations are required.')
  add(heads[c.x],x);add(heads[c.y],y)
  if(kind==='curve'){
   choose('Four-parameter logistic fit','Unweighted least squares on Y with positive X. The fitted midpoint is halfway between fitted asymptotes.',
    [independent,'Require monotonic response with coverage of both plateaus. Check residuals. Estimates are exploratory.'])
   must(x.length>=8&&x.length<=5000&&new Set(x).size>=6&&x.every(t=>t>0),'Use 8–5,000 observations and ≥6 distinct positive X values.')
   if(run)out.stats=fit4(x,y)
  }else{
   choose(rank?'Spearman correlation':'Pearson correlation and linear regression',rank?'Monotonic relationship using average ranks.':'Linear relationship. Slope tests a zero linear effect.',
    [independent,rank?'Confirm monotonicity.':'Check linearity, constant residual variance, normal errors and influence.'])
   if(rank&&n>9&&n<500)warning.push('Spearman p is approximate. Consider a permutation test for confirmation.')
   if(run)out.stats=association(x,y,rank)
  }
  if(run)out.plot={type:'scatter',x,y}
 }
 out.inspection=preflight(data,c,out,ids,x,y)
 if(run)must(!out.inspection.stop.length,out.inspection.stop.join(' '))
 if(run)JSON.stringify(out,(_,v)=>{must(typeof v!=='number'||Number.isFinite(v),'Numerical overflow. Check scale and variation.');return v})
 return out
}
if(typeof module!=='undefined'&&module.exports) module.exports={plan,profile,fit4,load,chi,tp,fp,powerPlan}
else {
 if(typeof Papa==='undefined')importScripts('papa.js','sheet.js')
 let current
 self.onmessage=async e=>{
  const {id,type,bytes,book,sheet,config}=e.data
  try{
   let result
   if(type==='load'){
    current=null;self.sheetNames=[]
    const obj=load(bytes,book,sheet)
    obj.info.sha256=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes)),x=>x.toString(16).padStart(2,'0')).join('')
    current=obj;result=obj.info
   }else if(type==='power')result=powerPlan(config)
   else result=plan(current,config,type==='run')
   postMessage({id,result})
  }catch(err){postMessage({id,error:err.message||'Invalid input.',names:self.sheetNames})}
 }
}
