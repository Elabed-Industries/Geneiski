"""Local artifacts, reproducible facts, optional opt-in Mistral discussion."""
import csv, hashlib, html, io, json, math, os, pathlib, re
import urllib.request, urllib.parse, zipfile
from email.message import EmailMessage

def figure(report):
    groups=report.get("groups",[])
    if groups: rows=[(g["label"],g["mean"],g["sd"]) for g in groups]
    else: rows=[(x["name"],x["mean"],x.get("sd")) for x in report.get("profile",{}).get("columns",[]) if x.get("mean") is not None][:6]
    if not rows:return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 680 200"><text x="25" y="100" fill="#293542">No numeric data to plot.</text></svg>'
    lo=min(0,min(m-(s or 0) for _,m,s in rows)); hi=max(0,max(m+(s or 0) for _,m,s in rows))
    if hi==lo:hi+=1
    def y(v):return 278-218*(v-lo)/(hi-lo)
    z=y(0); dx=540/len(rows); bars=[]
    for i,(name,m,s) in enumerate(rows):
        x=112+dx*i+dx/2
        h=abs(z-y(m))
        e=f'<path d="M{x:.1f} {y(m-s):.1f}V{y(m+s):.1f}m-6 0h12M{x-6:.1f} {y(m-s):.1f}h12" stroke="#273944" fill="none"/>' if s is not None else ""
        label=html.escape(str(name)[:21])
        bars.append(f'<rect x="{x-20:.1f}" y="{min(z,y(m)):.1f}" width="40" height="{h:.1f}" fill="#218077"/>{e}<text x="{x:.1f}" y="304" text-anchor="middle">{label}</text>')
    title="Group mean and sample SD" if groups else "Column means and sample SD (units may differ)"
    ticks="".join(f'<path d="M104 {y(v):.1f}H650" stroke="#d5dfde"/><text x="98" y="{y(v)+4:.1f}" text-anchor="end">{v:.4g}</text>' for v in [lo+(hi-lo)*i/4 for i in range(5)])
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 680 335" role="img" aria-label="{html.escape(title)}"><rect width="680" height="335" fill="white"/><g font-family="sans-serif" font-size="14" fill="#233447"><text x="25" y="30" font-weight="700">{title}</text>{ticks}<path d="M104 {z:.1f}H650" stroke="#536c74"/>{"".join(bars)}</g></svg>'

def facts_table(report):
    return "\n".join(f"- {k.replace('_',' ')}: {v:.6g}" if isinstance(v,float) else f"- {k.replace('_',' ')}: {v}"
                     for k,v in report.get("facts",{}).items() if v is not None)

def scrub_cloud(report):
    facts={k:v for k,v in report.get("facts",{}).items() if type(v) in (float,int) and math.isfinite(v)}
    return {"design":report["design"],"facts":facts,"groups":[{k:v for k,v in g.items() if k in {"n","mean","sd"}} for g in report.get("groups",[])]}

def checked_notes(response):
    msg=response["choices"][0]["message"].get("content","")
    if isinstance(msg,list):
        msg="".join(x["text"] for x in msg if isinstance(x,dict) and x.get("type")=="text" and isinstance(x.get("text"),str))
    obj=json.loads(msg)
    if not isinstance(obj,dict) or set(obj)!={"discussion","limitations"}:raise ValueError("Unexpected model response.")
    for x in obj.values():
        if not isinstance(x,str) or not 1<=len(x)<=1200 or "\n" in x or re.search(r"[\d<>{}]|https?://|doi:|et al\.",x,re.I):
            raise ValueError("Model response contains unsupported numbers, links, or formatting.")
    return obj

def mistral_notes(report):
    endpoint=os.getenv("GENEISKI_LLM_ENDPOINT","https://api.mistral.ai/v1/chat/completions")
    key=os.getenv("GENEISKI_LLM_KEY") or os.getenv("MISTRAL_API_KEY")
    model=os.getenv("GENEISKI_LLM_MODEL","mistral-5-0-nano")
    url=urllib.parse.urlparse(endpoint)
    if not key or url.scheme!="https" or not url.hostname or url.username or url.password or url.query or url.fragment:
        raise ValueError("Mistral key or HTTPS endpoint is missing.")
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self,*args,**kwargs):return None
    body={"model":model,"max_tokens":500,"temperature":0.1,"response_format":{"type":"json_object"},
          "messages":[{"role":"system","content":"Return only a JSON object with discussion and limitations string keys. Use only the supplied aggregate facts. Do not include numbers, citations, references, URLs, or any claims of causality. No Markdown, no new results."},
                      {"role":"user","content":json.dumps(scrub_cloud(report),allow_nan=False)}]}
    req=urllib.request.Request(endpoint,json.dumps(body).encode(),{"Authorization":"Bearer "+key,"Content-Type":"application/json"})
    with urllib.request.build_opener(NoRedirect).open(req,timeout=25) as r:raw=r.read(65_537)
    if len(raw)>65_536:raise ValueError("Provider reply exceeded the limit.")
    return checked_notes(json.loads(raw))

def export(out, report, input_hash, settings, backend, use_model=False, notes_provider=mistral_notes):
    out=pathlib.Path(out); out.mkdir(parents=True,exist_ok=False)
    model_status="not requested"
    notes=None
    if use_model:
        try:
            notes=notes_provider(report)
            model_status="included; requires author review"
        except Exception:
            model_status="unavailable or rejected; local draft kept"
    chart=figure(report)
    (out/"figure.svg").write_text(chart,encoding="utf-8")
    arr=report.get("profile",{}).get("columns",[])
    profile_cols=("name","n_numeric","n_missing","mean","sd","matrix_total","zero_fraction")
    with (out/"profile.csv").open("w",encoding="utf-8",newline="") as f:
        w=csv.writer(f);w.writerow(profile_cols)
        for row in arr:
            values=[row.get(k,"") for k in profile_cols]
            if isinstance(values[0],str) and values[0].lstrip().startswith(("=","+","-","@","\t","\r")):values[0]="'"+values[0]
            w.writerow(values)
    (out/"results.json").write_text(json.dumps(report,ensure_ascii=False,indent=2,allow_nan=False),encoding="utf-8")
    provenance={"input_sha256":input_hash,"design":report["design"],"config":settings,"isolation":backend,
                "model_draft":model_status,"raw_file_included":False}
    (out/"design.json").write_text(json.dumps(settings,indent=2,ensure_ascii=False),encoding="utf-8")
    (out/"provenance.json").write_text(json.dumps(provenance,indent=2,ensure_ascii=False,allow_nan=False),encoding="utf-8")
    eq=r"\Delta=\bar{x}_A-\bar{x}_B" if report["design"] in ("independent","paired") else r"\bar{x}=\frac{1}{n}\sum_{i=1}^{n}x_i"
    mathml='<math xmlns="http://www.w3.org/1998/Math/MathML" display="block"><mi>Δ</mi><mo>=</mo><msub><mover><mi>x</mi><mo>¯</mo></mover><mi>A</mi></msub><mo>−</mo><msub><mover><mi>x</mi><mo>¯</mo></mover><mi>B</mi></msub></math>' if report["design"] in ("independent","paired") else '<math xmlns="http://www.w3.org/1998/Math/MathML" display="block"><mover><mi>x</mi><mo>¯</mo></mover><mo>=</mo><mfrac><mn>1</mn><mi>n</mi></mfrac><mo>∑</mo><msub><mi>x</mi><mi>i</mi></msub></math>'
    discussion=notes["discussion"] if notes else "Author to interpret the findings in the experimental context."
    limits="\n".join("- "+v for v in report.get("warnings",[]))
    if notes:limits+="\n- "+notes["limitations"]
    parts={"Abstract":"Draft for author review. Add objective, experimental context, and verified conclusions.",
      "Introduction":"Author to supply rationale and verified references.",
      "Methods":report["method"]+"\n\n$$\n"+eq+"\n$$","Results":facts_table(report),
      "Discussion":discussion,"Limitations":limits or "Check assumptions, independence, measurement design and reproducibility.",
      "Declarations":"Author to supply funding, conflicts, ethics and data availability.",
      "References":"Not generated. Add verified references before submission."}
    manuscript="# Geneiski analysis draft\n\n"+ "\n\n".join(f"## {k}\n{v}" for k,v in parts.items())+"\n\n![Analysis figure](figure.svg)\n"
    (out/"manuscript.md").write_text(manuscript,encoding="utf-8")
    sections=[]
    for k,v in parts.items():
        if k=="Methods":body="<p>"+html.escape(report["method"])+"</p>"+mathml+"<code>"+html.escape(eq)+"</code>"
        else:body="<pre>"+html.escape(v)+"</pre>"
        sections.append("<section><h2>"+k+"</h2>"+body+"</section>")
    (out/"manuscript.html").write_text('<!doctype html><meta charset="utf-8"><title>Geneiski research draft</title><style>body{font:17px system-ui;max-width:760px;margin:38px auto;padding:0 18px;color:#253b44}pre{white-space:pre-wrap;font:inherit}img{width:100%}section{margin:25px 0}</style><h1>Geneiski research draft</h1><p>Human review required.</p>'+"".join(sections)+'<img src="figure.svg" alt="Analysis figure">',encoding="utf-8")
    with zipfile.ZipFile(out/"research_artifacts.zip","w",zipfile.ZIP_DEFLATED) as z:
        for n in ("figure.svg","profile.csv","results.json","provenance.json","design.json","manuscript.md","manuscript.html"):z.write(out/n,n)
    msg=EmailMessage()
    msg["Subject"]="Geneiski analysis package for review"
    msg.set_content("Please review the attached analysis and manuscript draft before sharing. No recipient selected.")
    msg.add_attachment((out/"research_artifacts.zip").read_bytes(),maintype="application",subtype="zip",filename="research_artifacts.zip")
    (out/"email_draft.eml").write_bytes(msg.as_bytes())
    return {"artifacts":out/"research_artifacts.zip","email_draft":out/"email_draft.eml","model_status":model_status}
