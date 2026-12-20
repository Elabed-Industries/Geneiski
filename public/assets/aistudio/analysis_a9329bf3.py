"""Bounded two-group analysis of explicitly configured tabular designs."""
import csv, io, math, pathlib, statistics as st
MISSING={"","na","n/a","null","none","nan"}
def missing(s):return s.casefold() in MISSING
def number(s):
    try:x=float(s)
    except ValueError:return None
    return x if math.isfinite(x) and abs(x)<=1e150 else None
def read(path):
    p=pathlib.Path(path)
    if p.suffix.lower() not in (".csv",".tsv"):raise ValueError("Choose CSV or TSV.")
    with p.open("rb") as f:raw=f.read(2*1024*1024+1)
    if len(raw)>2*1024*1024:raise ValueError("Table exceeds 2 MiB.")
    try:text=raw.decode("utf-8-sig",errors="strict")
    except UnicodeError:raise ValueError("Use UTF-8 text.") from None
    if "\x00" in text:raise ValueError("NUL byte in table.")
    r=csv.reader(io.StringIO(text,newline=""),delimiter="\t" if p.suffix.lower()==".tsv" else ",",strict=True)
    try:
        cols=[s.strip() for s in next(r,[])]
        if not cols or len(cols)>128 or not all(cols) or len(set(cols))!=len(cols):
            raise ValueError("Provide up to 128 unique, nonempty headers.")
        rows=[]
        for row in r:
            if not row:continue
            if len(row)!=len(cols):raise ValueError(f"Wrong column count on CSV line {r.line_num}.")
            if len(rows)==20_000:raise ValueError("Table limit: 20,000 data rows.")
            rows.append([x.strip() for x in row])
    except csv.Error:raise ValueError(f"Malformed CSV on line {r.line_num}.") from None
    if not rows:raise ValueError("No observations found.")
    return cols,rows
def analyze(path,config):
    cols,rows=read(path)
    design=config.get("design","describe")
    if design not in ("describe","independent","paired"):raise ValueError("Unsupported design.")
    warnings=[]; facts={"row_count":len(rows),"column_count":len(cols)}; profile=[]
    for name,cells in zip(cols,zip(*rows)):
        valid=[c for c in cells if not missing(c)]
        x=[v for c in valid if (v:=number(c)) is not None]
        n=len(x)
        profile.append(dict(name=name,n_missing=len(rows)-len(valid),n_numeric=n,n_non_numeric=len(valid)-n,
                            kind="empty" if not valid else "numeric" if n==len(valid) else "mixed" if n else "text",
                            mean=st.mean(x) if n else None,sd=st.stdev(x) if n>1 else None))
    out={"design":design,"profile":{"rows":len(rows),"columns":profile},"facts":facts,"groups":[],"warnings":warnings}
    if design=="describe":
        out["method"]="Descriptive profiling only. No hypothesis test was run."
        return out
    def required(k):
        v=config.get(k)
        if not isinstance(v,str) or not v.strip():raise ValueError(f"Choose {k}.")
        return v.strip()
    outcome,group,a,b=(required(k) for k in ("outcome","group","group_a","group_b"))
    pid=required("pair_id") if design=="paired" else None
    names=[outcome,group]+([pid] if pid else [])
    if len(set(names))!=len(names) or any(v not in cols for v in names) or a==b or missing(a) or missing(b):
        raise ValueError("Choose distinct matching column names and two different group labels.")
    oi,gi=cols.index(outcome),cols.index(group)
    pi=cols.index(pid) if pid else None
    result={a:[],b:[]}; pairs={}; skipped=other=0
    for row in rows:
        label=row[gi]
        if label not in result:
            if missing(label):skipped+=1
            else:other+=1
            continue
        raw=row[oi];value=None if missing(raw) else number(raw)
        if value is None and not missing(raw):raise ValueError("Selected outcome has an invalid numeric value.")
        if pi is None:
            if value is None:skipped+=1
            else:result[label].append(value)
        elif not missing(row[pi]):
            match=pairs.setdefault(row[pi],{})
            if label in match:raise ValueError("Duplicate group and pair ID. Correct duplicates before inference.")
            match[label]=value
            if value is None:skipped+=1
        else:skipped+=1
    if pi is not None:
        incomplete=0
        for pair in pairs.values():
            if pair.get(a) is None or pair.get(b) is None:incomplete+=1;continue
            result[a].append(pair[a]);result[b].append(pair[b])
        if incomplete:warnings.append(f"Excluded {incomplete} incomplete pairs.")
    if skipped:warnings.append(f"Excluded or incomplete required fields in {skipped} data rows.")
    if other:warnings.append(f"Ignored {other} rows outside the two named groups.")
    x,y=result[a],result[b]
    ma=st.mean(x) if x else None;mb=st.mean(y) if y else None
    delta=[v-w for v,w in zip(x,y)] if design=="paired" else []
    diff=st.mean(delta) if delta else (ma-mb if ma is not None and mb is not None else None)
    facts.update(outcome=outcome,group_a=a,group_b=b,n_a=len(x),n_b=len(y),mean_a=ma,mean_b=mb,
                 difference_a_minus_b=diff,p_value=None,ci95_low=None,ci95_high=None)
    out["groups"]=[{"label":a,"values":x},{"label":b,"values":y}]
    out["method"]="Two-sided paired t-test" if design=="paired" else "Two-sided Welch independent-samples t-test"
    warnings.append("Verify units, experimental unit, independence, outliers and distribution assumptions. P-values are unadjusted.")
    if min(len(x),len(y))<2:
        warnings.append("Insufficient observations or complete pairs; inference was not reported.")
    else:
        if delta:
            se=st.stdev(delta)/math.sqrt(len(x)); df=len(x)-1
        else:
            sx=st.stdev(x)/math.sqrt(len(x));sy=st.stdev(y)/math.sqrt(len(y))
            se=math.hypot(sx,sy)
            df=1/((sx/se)**4/(len(x)-1)+(sy/se)**4/(len(y)-1)) if se else 0
        if not se:warnings.append("Zero standard error; inference was not reported.")
        else:
            try:from scipy.stats import t
            except ImportError:warnings.append("SciPy unavailable; results are descriptive.")
            else:
                stat=diff/se;crit=float(t.ppf(.975,df))
                low,high=diff-crit*se,diff+crit*se
                p=float(2*t.sf(abs(stat),df))
                if all(math.isfinite(v) for v in (p,stat,low,high)):
                    facts.update(p_value=p,ci95_low=low,ci95_high=high,t_statistic=stat,degrees_of_freedom=df)
                else:warnings.append("Numerically non-finite result; inference was not reported.")
    if facts["p_value"] is None:out["method"]+=" (inference not reported)"
    return out
