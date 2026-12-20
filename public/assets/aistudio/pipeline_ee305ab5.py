"""Geneiski v3 local tabular workbench."""
import argparse, hashlib, json, pathlib, sys
if __package__:
    from .runner import worker_route,MAX_FILE
    from .artifacts import export
else:
    from runner import worker_route,MAX_FILE
    from artifacts import export

FIELDS={"design","outcome","group","group_a","group_b","pair_id"}
def plan(config):
    if not isinstance(config,dict) or set(config)-FIELDS:
        raise ValueError("Use a design and the documented column/group fields only.")
    design=config.get("design","describe")
    if design not in ("describe","independent","paired","matrix_qc"):raise ValueError("Choose describe, independent, or paired.")
    required={"outcome","group","group_a","group_b"} if design in ("independent","paired") else set()
    if design=="paired":required.add("pair_id")
    if missing:=required-set(config):raise ValueError("Choose explicitly: "+", ".join(sorted(missing)))
    clean={"design":design}
    for k in required:
        v=config[k]
        if not isinstance(v,str) or not v.strip() or len(v)>200 or any(ord(x)<32 for x in v):
            raise ValueError(f"Invalid {k}.")
        clean[k]=v.strip()
    return clean

def run(path,config,out, *, sandbox="process",use_model=False, on_stage=lambda *a:None):
    file=pathlib.Path(path)
    if not file.is_file():raise ValueError("Provide a readable table.")
    suffix=file.suffix.lower()
    opts=plan(config)
    with file.open("rb") as f:raw=f.read(MAX_FILE+1)
    on_stage("validated_input")
    on_stage("local_profile_and_analysis")
    report=worker_route(raw,suffix,opts,sandbox)
    on_stage("build_visualization_and_draft")
    artifacts=export(out,report,hashlib.sha256(raw).hexdigest(),opts,sandbox,use_model)
    on_stage("artifacts_ready")
    return {"report":report,**{k:str(v) for k,v in artifacts.items()}}

def inspect_upload(path, *, sandbox="process", allow_model=False):
    if __package__:
        from .planner import propose
    else:
        from planner import propose
    file=pathlib.Path(path)
    if not file.is_file():raise ValueError("Attach a readable CSV/TSV.")
    with file.open("rb") as f: raw=f.read(MAX_FILE+1)
    result=worker_route(raw,file.suffix.lower(),{"design":"inspect"},sandbox)
    return {"inspection":result,"proposed_plan":propose(result,allow_model),"analysis_run":False}

def parse_prompt(prompt):
    command=prompt.strip()
    if command not in ("/analyze","/analyze describe") and not command.startswith("/analyze "):
        raise ValueError("Start with /analyze.")
    arg=command[len("/analyze"):].strip()
    if not arg or arg=="describe":return {"design":"describe"}
    try:return plan(json.loads(arg))
    except json.JSONDecodeError:raise ValueError('For inference use /analyze followed by a design JSON object.') from None

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("input")
    p.add_argument("--config",help="Design JSON file. Default is descriptive profiling.")
    p.add_argument("--out",required=True,help="New output folder")
    p.add_argument("--sandbox",choices=["process","docker"],default="process")
    p.add_argument("--allow-model",action="store_true",help="Send numeric aggregate facts only for an optional draft.")
    x=p.parse_args()
    try:
        config=json.loads(pathlib.Path(x.config).read_text()) if x.config else {}
        result=run(x.input,config,x.out,sandbox=x.sandbox,use_model=x.allow_model,on_stage=lambda s:print(s,file=sys.stderr))
        print(json.dumps({k:v for k,v in result.items() if k!="report"},ensure_ascii=False))
    except (ValueError,OSError) as e:p.exit(1,f"Error: {e}\n")
if __name__=="__main__":main()
