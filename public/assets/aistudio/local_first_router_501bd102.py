"""Conservative local-first intent router: no downloads, network, or model calls."""
from dataclasses import dataclass
import re
import unicodedata
from pathlib import PurePath

EXT={".csv":"tabular_qc",".tsv":"tabular_qc",".fa":"fasta_qc",".fasta":"fasta_qc",".fna":"fasta_qc",
     ".fq":"fastq_qc",".fastq":"fastq_qc",".pdb":"pdb_qc"}
TYPES={"tabular_qc":"csv/tsv","fasta_qc":"fasta","fastq_qc":"fastq","pdb_qc":"pdb"}
GROUPS={"tabular_qc":("tabular qc","table qc","csv qc","check missing","missing values","describe columns","inspect values","profile dataset","table statistics","احصاء وصفي","القيم الناقصه","فحص الجدول"),
"fasta_qc":("fasta qc","fasta quality","fasta lengths","gc percent fasta","فحص fasta"),
"fastq_qc":("fastq qc","fastq quality","read quality","q30","phred","فحص fastq"),
"pdb_qc":("pdb qc","inspect structure","count atoms","chain count","فحص pdb")}
FEATURES=("quality check","quality control","inspect","check","profile","qc","overview","describe","احصاء","وصف","فحص","راجع")
EXPLAIN=("interpret","explain","summarize","summarise","discuss","اشرح","فسر","لخص")
UNSUPPORTED=("docking","design","protein engineering","sequence generation","drug design","molecular dynamics","deseq2","alignment","assembly","fastqc","variant calling","trim reads","single cell","scanpy","gromacs","alphafold","primer","mtt","ic50","anova","regression","welch","volcano","survival","kaplan","permanova","manhattan","mofa","deconvolution","impute","t test","انحدار","اختبار دلاله","التحام")
NEGATE=("don't","dont","do not","without running","no analysis","not run","never","بدون تشغيل","لا تحلل","ما تحللش")
ARABIC=str.maketrans("أإآٱىة", "اااايه")

@dataclass(frozen=True)
class Decision:
    mode:str
    reason:str
    tasks:tuple=()
    expression:str|None=None
    wants_cloud:bool=False

def words(x):
    s=unicodedata.normalize("NFKC",x).lower().translate(ARABIC)
    s="".join(c for c in s if not unicodedata.category(c).startswith("M"))
    return " "+" ".join(re.findall(r"[^\W_]+",s))+" "

def matches(norm, phrases):
    return any(words(x) in norm for x in phrases)

def route(prompt, filenames=(), *, allow_model=False):
    text=prompt.strip()
    n=words(text)
    if re.match(r"^/(calc|python)(\s|$)",text,re.I):
        v=re.sub(r"^/\w+\s*","",text)
        return Decision("local","explicit_calculation",("calculate",),v) if v else Decision("needs_input","provide_expression")
    if re.match(r"^\s*[()\d+\-*/%. \t]{1,120}\s*$",text) and re.search(r"\d",text) and re.search(r"[+*/%()-]",text):
        return Decision("local","numeric_expression",("calculate",),text)
    if matches(n,NEGATE):
        return Decision("needs_input","no_automatic_execution")
    if matches(n,UNSUPPORTED):
        return Decision("needs_runtime","requested_method_not_in_routing_allowlist")
    clean=re.sub(r"^(calculate|compute|evaluate)\s+","",text,flags=re.I)
    if clean!=text and re.fullmatch(r"[()\d+\-*/%. \t]{1,120}",clean) and re.search(r"\d",clean):
        return Decision("local","numeric_expression",("calculate",),clean)
    explicit={name for name, aliases in GROUPS.items() if matches(n,aliases)}
    if filenames:
        types=tuple(EXT.get(PurePath(x).suffix.lower()) for x in filenames)
        if any(t is None for t in types):
            return Decision("needs_input","unsupported_attachment_format")
        if explicit and (not all(t in explicit for t in types) or not explicit.issubset(types)):
            return Decision("needs_input","requested_task_input_mismatch")
        if not (explicit or not text or matches(n,FEATURES+EXPLAIN)):
            return Decision("needs_input","ambiguous_attachment_request")
        # A failed local result must never be supplied to a cloud synthesis.
        wants=matches(n,EXPLAIN)
        return Decision("hybrid" if wants and allow_model else "local",
                        "explicit_explanation" if wants else "registered_local_qc",types,wants_cloud=wants)
    if explicit:
        return Decision("needs_input","attach_"+"_or_".join(TYPES[k] for k in sorted(explicit)))
    if matches(n,FEATURES) and matches(n,("dataset","file","data","table","csv","tsv","fasta","fastq","pdb","ملف","جدول","بيانات")):
        return Decision("needs_input","attach_supported_data")
    if matches(n,("previous result","last run","what did we find","prior analysis","نتيجه سابقه","النتيجه السابقه")):
        return Decision("memory","local_result_retrieval")
    return Decision("cloud" if allow_model else "needs_input","external_assistance" if allow_model else "no_local_match")

_NUMERIC_KEYS={"rows","column_count","n_numeric","missing","non_numeric","mean","sample_sd","minimum","maximum",
    "records","n_records","total_bases","total_nucleotides","bases","reads","mean_phred","q30_pct","gc_pct",
    "gc_pct_canonical","ambiguous_bases","min_length","max_length","min_len","max_len","atom_records",
    "heteroatom_records","models","unique_chain_residue_ids"}
def report_excerpt(report):
    import math
    obs=report.get("observations",{})
    def numbers(obj):
        return {k:v for k,v in obj.items() if k in _NUMERIC_KEYS and type(v) in (int,float) and
                (type(v) is int or math.isfinite(v))}
    clean=numbers(obs) if isinstance(obs,dict) else {}
    if isinstance(obs,dict) and isinstance(obs.get("columns"),list):
        clean["columns"]=[{"column_index":i+1,**numbers(col)}
                          for i,col in enumerate(obs["columns"][:12]) if isinstance(col,dict)]
    return {"status":"completed","task":report.get("task","local_qc"),"observations":clean}

def dispatch(decision, *, path=None, worker, retrieve, synthesize, prompt):
    task=decision.tasks[0] if decision.tasks else None
    if decision.mode in {"local","hybrid"}:
        request=({"task":"calculate","expression":decision.expression} if task=="calculate"
                 else {"task":task,"path":str(path),"name":path.name})
        result=worker(request)
        if decision.mode=="hybrid" and result.get("status")=="completed":
            try: result["model_synthesis"]=synthesize(prompt,report_excerpt(result),"")
            except Exception: result["model_error"]="External synthesis unavailable. The local report is preserved."
        elif decision.wants_cloud and decision.mode=="local":
            result["route_note"]="Explanation via model is disabled. Only local QC was run."
        return result
    if decision.mode=="memory":
        previous=retrieve(prompt)
        return {"status":"completed" if previous else "needs_input","runtime":"local SQLite retrieval",
                "observations":previous or "No matching previous report."}
    if decision.mode=="cloud":
        try: return {"status":"completed","runtime":"external model","model_synthesis":synthesize(prompt,{},"")}
        except Exception: return {"status":"failed","runtime":"external model","error":"External model unavailable."}
    return {"status":decision.mode,"runtime":"local router","error":decision.reason,
            "observations":"No calculation or external request was run."}
