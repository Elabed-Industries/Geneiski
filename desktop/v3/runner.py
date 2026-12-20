"""Geneiski v3 trusted worker supervisor. Python code is never accepted as input."""
import json, os, pathlib, subprocess, sys, tempfile, uuid, shutil

HERE=pathlib.Path(__file__).resolve().parent
MAX_FILE=2*1024**2
MODEL_CAP=4_096
def worker_route(data,suffix,config,backend="process"):
    if suffix not in {".csv",".tsv"} or not 0<len(data)<=MAX_FILE:
        raise ValueError("Choose a CSV/TSV file between 1 byte and 2 MiB.")
    with tempfile.TemporaryDirectory(prefix="geneiski-v3-") as td:
        root=pathlib.Path(td)
        item=root/("data"+suffix)
        item.write_bytes(data)
        safe_env={"PATH":os.defpath,"SYSTEMROOT":os.getenv("SYSTEMROOT",""),"PYTHONIOENCODING":"utf-8",
                  "OPENBLAS_NUM_THREADS":"1","OMP_NUM_THREADS":"1","MKL_NUM_THREADS":"1",
                  "BLIS_NUM_THREADS":"1","NUMEXPR_NUM_THREADS":"1"}
        engine=None
        if backend=="process":
            command=[sys.executable,"-I",str(HERE/"worker.py"),str(item)]
            env=safe_env
        elif backend=="docker":
            binary=shutil.which("docker")
            if not binary or shutil.which("docker") is None:
                raise ValueError("Docker is not installed. No fallback was run.")
            engine="geneiski-v3-"+uuid.uuid4().hex[:12]
            command=[binary,"run","--rm","--name",engine,"--pull=never","--network=none","--read-only",
                     "--cap-drop=ALL","--security-opt=no-new-privileges","--pids-limit=48","--cpus=1",
                     "--memory=1024m","--user=65534:65534","--tmpfs","/tmp:rw,nosuid,nodev,size=32m",
                     "--mount",f"type=bind,source={item},target=/input/data{suffix},readonly",
                     "-i","geneiski-v3-worker:local",f"/input/data{suffix}"]
            env={**safe_env,"PATH":os.environ.get("PATH",os.defpath)}
            for k in ("DOCKER_HOST","DOCKER_CONTEXT","CONTAINER_HOST"):
                if os.environ.get(k):raise ValueError("Remote or overridden Docker context is disabled in this pilot.")
        else:raise ValueError("Unknown isolation backend.")
        try:
            p=subprocess.run(command,input=json.dumps(config,allow_nan=False),encoding="utf-8",
                             capture_output=True,timeout=32,env=env,cwd=root)
        except subprocess.TimeoutExpired:
            if engine:
                try:subprocess.run([binary,"rm","-f",engine],timeout=6,capture_output=True,env=env)
                except (OSError,subprocess.TimeoutExpired):pass
            raise ValueError("Local analysis exceeded its deadline. No model call was made.") from None
        if p.returncode or len(p.stdout)>512_000:
            raise ValueError("The bounded worker failed or produced too much output.")
        try:out=json.loads(p.stdout)
        except (ValueError,TypeError):raise ValueError("Invalid worker response.") from None
        if not out.get("ok"):raise ValueError(out.get("error","Local analysis failed."))
        return out["result"]
