"""Trusted, bounded lab statistics entry point."""
import json, os, pathlib, statistics, sys
from math import isfinite
if __name__=="__main__":
    if os.name=="posix":
        import resource
        for key,limits in ((resource.RLIMIT_CPU,(20,21)),(resource.RLIMIT_AS,(2100*1024**2,2100*1024**2)),
                           (resource.RLIMIT_FSIZE,(4*1024**2,4*1024**2)),(resource.RLIMIT_NOFILE,(40,40))):
            resource.setrlimit(key,limits)
    sys.path.insert(0,str(pathlib.Path(__file__).resolve().parent))
    from analysis import analyze
    from inspect_table import inspect as inspect_table, matrix_qc
    try:
        file=pathlib.Path(sys.argv[1])
        payload=sys.stdin.read(65537)
        if len(payload)>65536:raise ValueError("Design configuration is too large.")
        config=json.loads(payload)
        if config.get("design")=="inspect":
            print(json.dumps({"ok":True,"result":inspect_table(file)},allow_nan=False))
            sys.exit(0)
        report=matrix_qc(file) if config.get("design")=="matrix_qc" else analyze(file,config)
        groups=report.get("groups",[])
        out=[]
        for g in groups[:2]:
            values=g.get("values",[])
            if values:
                out.append({"label":g["label"],"n":len(values),"mean":statistics.mean(values),
                            "sd":statistics.stdev(values) if len(values)>1 else None})
        report["groups"]=out
        print(json.dumps({"ok":True,"result":report},allow_nan=False))
    except (ValueError,ArithmeticError,KeyError,TypeError) as ex:
        print(json.dumps({"ok":False,"error":str(ex)[:400]},allow_nan=False))
    except Exception:
        print('{"ok":false,"error":"Local worker or its dependency failed."}')
