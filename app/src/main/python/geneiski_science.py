"""Geneiski's bounded, deterministic scientific execution kernel (CPython).

Only registered functions receive user data; neither model text nor skill
documentation is evaluated as code. Results are observations, not diagnoses.
"""
from __future__ import annotations
import ast
import csv
import hashlib
import json
import math
import operator
import os
import platform
import statistics
import time
from pathlib import Path

MAX_BYTES = 256 * 1024 * 1024
MAX_ROWS = 2_000_000
MAX_COLUMNS = 512
MAX_LINE = 1024 * 1024
MAX_EXPRESSION = 300
MAX_SECONDS = 25
VERSION = "1.0.0"

def _deadline(start):
    if time.monotonic() - start > MAX_SECONDS:
        raise TimeoutError("Local computation deadline reached; use a larger runner.")

def _check(path):
    p = Path(path)
    if not p.is_file() or p.stat().st_size > MAX_BYTES:
        raise ValueError("File missing or exceeds the 256 MiB local input limit")
    return p

def _digest(p, start):
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
            _deadline(start)
    return h.hexdigest()

def _lines(p):
    with p.open("r", encoding="utf-8-sig", errors="strict", newline="") as f:
        while True:
            line = f.readline(MAX_LINE + 1)
            if not line:
                break
            if len(line) > MAX_LINE:
                raise ValueError("Input line exceeds 1 MiB limit")
            yield line

class Moments:
    def __init__(self):
        self.n = self.missing = self.invalid = 0
        self.mean = self.m2 = 0.0
        self.lo = self.hi = None
    def add(self, raw):
        raw = raw.strip()
        if raw.lower() in ("", "na", "nan", "null", "none", "."):
            self.missing += 1
            return
        try:
            x = float(raw)
            if not math.isfinite(x) or abs(x) > 1e150:
                raise ValueError()
        except ValueError:
            self.invalid += 1
            return
        self.n += 1
        delta = x - self.mean
        self.mean += delta / self.n
        self.m2 += delta * (x - self.mean)
        self.lo = x if self.lo is None else min(self.lo, x)
        self.hi = x if self.hi is None else max(self.hi, x)
    def result(self):
        return dict(n_numeric=self.n, missing=self.missing, non_numeric=self.invalid,
                    mean=self.mean if self.n else None,
                    sample_sd=math.sqrt(max(0.0, self.m2 / (self.n - 1))) if self.n > 1 else None,
                    minimum=self.lo, maximum=self.hi)

def tabular_qc(p, start):
    csv.field_size_limit(MAX_LINE)
    reader = csv.reader(_lines(p), delimiter="\t" if p.suffix.lower() == ".tsv" else ",", strict=True)
    names = next(reader, None)
    if not names or len(names) > MAX_COLUMNS or len(set(names)) != len(names):
        raise ValueError("Header absent, duplicated, or exceeds 512 columns")
    if any(not n.strip() or len(n) > 256 for n in names):
        raise ValueError("Invalid column name")
    moments = [Moments() for _ in names]
    rows = 0
    for row in reader:
        rows += 1
        if rows > MAX_ROWS:
            raise ValueError("Row limit exceeded; use a laptop or Galaxy")
        if len(row) != len(names):
            raise ValueError(f"Row {rows + 1} has {len(row)} fields, expected {len(names)}")
        for m, v in zip(moments, row):
            m.add(v)
        if rows % 512 == 0:
            _deadline(start)
    return {"rows": rows, "column_count": len(names),
            "columns": [{"name": n, **m.result()} for n, m in zip(names, moments)],
            "method": "Streaming CSV/TSV; Welford sample SD; missing and non-numeric values excluded per column; no imputation, no hypothesis testing"}

def sequence_qc(p, start):
    records = total = gc = ambiguous = min_len = max_len = 0
    count = None
    allowed = set("ACGTRYSWKMBDHVNU")
    for i, line in enumerate(_lines(p)):
        line = line.strip()
        if not line:
            continue
        if line.startswith(">"):
            if count is not None:
                if not count: raise ValueError("Empty FASTA record")
                min_len = count if not records else min(min_len, count)
                max_len = max(max_len, count); records += 1
            count = 0
        else:
            if count is None: raise ValueError("FASTA header required")
            seq = line.upper()
            if not set(seq) <= allowed:
                raise ValueError("Only IUPAC nucleotide FASTA supported")
            count += len(seq); total += len(seq)
            gc += seq.count("G") + seq.count("C")
            ambiguous += sum(ch not in "ACGTU" for ch in seq)
        if i % 512 == 0: _deadline(start)
    if not count: raise ValueError("No nonempty FASTA record")
    min_len = count if not records else min(min_len, count)
    max_len = max(max_len, count); records += 1
    canonical = total - ambiguous
    return dict(records=records, nucleotide_count=total, ambiguous=ambiguous,
                gc_pct_canonical=100 * gc/canonical if canonical else None,
                min_length=min_len, max_length=max_len,
                method="GC percentage excludes ambiguous IUPAC nucleotides; no alignment")

def fastq_qc(p, start):
    it = iter(_lines(p)); reads = bases = q30 = qsum = gc = canonical = 0
    for head in it:
        seq = next(it, "").rstrip("\r\n").upper()
        plus = next(it, ""); qual = next(it, "").rstrip("\r\n")
        if not head.startswith("@") or not plus.startswith("+") or not seq or len(seq) != len(qual):
            raise ValueError("Invalid 4-line FASTQ record")
        if not set(seq) <= set("ACGTN"): raise ValueError("FASTQ bases must be A/C/G/T/N")
        qs = [ord(x) - 33 for x in qual]
        if min(qs) < 0 or max(qs) > 93: raise ValueError("Invalid Phred+33 quality")
        reads += 1; bases += len(seq); qsum += sum(qs); q30 += sum(q >= 30 for q in qs)
        gc += seq.count("G") + seq.count("C"); canonical += len(seq)-seq.count("N")
        if reads % 512 == 0: _deadline(start)
    if not reads: raise ValueError("Empty FASTQ")
    return dict(reads=reads, bases=bases, mean_phred=qsum/bases,
                q30_pct=100*q30/bases, gc_pct_canonical=100*gc/canonical if canonical else None,
                method="Strict four-line FASTQ, Phred+33; GC excludes N; no trimming")

def pdb_qc(p, start):
    atoms = 0; residues = set(); chains = set(); models = 0; hetero = 0
    for i, line in enumerate(_lines(p)):
        if line.startswith("MODEL "): models += 1
        if line.startswith(("ATOM  ", "HETATM")):
            if len(line) < 54: raise ValueError("Malformed PDB atom record")
            for x in (line[30:38], line[38:46], line[46:54]):
                if not math.isfinite(float(x)): raise ValueError("Non-finite coordinate")
            if line.startswith("ATOM  "):
                atoms += 1; chains.add(line[21]); residues.add((line[21], line[22:27]))
                if len(residues) > 200000: raise ValueError("Residue limit exceeded")
            else: hetero += 1
        if i % 1024 == 0: _deadline(start)
    if not atoms and not hetero: raise ValueError("No coordinates found")
    return dict(atom_records=atoms, heteroatom_records=hetero, models=max(models, 1),
                unique_chain_residue_ids=len(residues), chain_ids=sorted(chains),
                method="PDB coordinate inventory; atom counts aggregate models; not docking, dynamics or structure validation")

_FUNCS = {"sqrt": math.sqrt, "log": math.log, "log10": math.log10, "exp": math.exp,
          "sin": math.sin, "cos": math.cos, "abs": abs}
_OPS = {ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul,
        ast.Div: operator.truediv, ast.Pow: operator.pow, ast.Mod: operator.mod}
def calculate(expr):
    if not isinstance(expr, str) or len(expr) > MAX_EXPRESSION:
        raise ValueError("Expression exceeds limit")
    if expr.startswith("print(") and expr.endswith(")"):
        expr = expr[6:-1]
    tree = ast.parse(expr, mode="eval")
    if sum(1 for _ in ast.walk(tree)) > 100:
        raise ValueError("Expression too complex")
    def checked(x):
        if type(x) not in (int, float) or not math.isfinite(x) or abs(x) > 1e100:
            raise ValueError("Non-finite or excessive result")
        return x
    def visit(n):
        if isinstance(n, ast.Constant): return checked(n.value)
        if isinstance(n, ast.Name) and n.id in ("pi", "e"): return getattr(math, n.id)
        if isinstance(n, ast.UnaryOp) and type(n.op) in (ast.UAdd, ast.USub):
            return checked(visit(n.operand) * (-1 if isinstance(n.op, ast.USub) else 1))
        if isinstance(n, ast.BinOp) and type(n.op) in _OPS:
            x, y = visit(n.left), visit(n.right)
            if isinstance(n.op, ast.Pow) and abs(y) > 100: raise ValueError("Exponent too large")
            return checked(_OPS[type(n.op)](x, y))
        if isinstance(n, ast.Call) and isinstance(n.func, ast.Name) and n.func.id in _FUNCS and len(n.args)==1 and not n.keywords:
            return checked(_FUNCS[n.func.id](visit(n.args[0])))
        raise ValueError("Only numeric Python expressions and allowlisted math functions are supported")
    return {"expression": expr, "value": visit(tree.body), "method": "Validated Python AST arithmetic; arbitrary code disabled"}

REGISTRY = {"tabular_qc": tabular_qc, "fasta_qc": sequence_qc, "fastq_qc": fastq_qc, "pdb_qc": pdb_qc}
EXT_TASK = {".csv":"tabular_qc", ".tsv":"tabular_qc", ".fa":"fasta_qc", ".fasta":"fasta_qc",
            ".fna":"fasta_qc", ".fastq":"fastq_qc", ".fq":"fastq_qc", ".pdb":"pdb_qc"}

def execute(request):
    start = time.monotonic()
    task = request["task"]
    meta = {"runtime":"CPython", "python":platform.python_version(), "kernel_version": VERSION, "task":task}
    try:
        if task == "guided_inspect" or task == "guided_analyze":
            import geneiski_guided
            p = _check(request["path"])
            meta.update(input_name=request.get("name", p.name), input_bytes=p.stat().st_size, sha256=_digest(p, start))
            guided = json.loads(geneiski_guided.execute_guided_json(json.dumps({**request, "path": str(p)})))
            return {**meta, **guided, "duration_ms": round((time.monotonic()-start)*1000)}
        if task == "calculate":
            result = calculate(request["expression"])
        elif task in REGISTRY:
            p = _check(request["path"])
            if EXT_TASK.get(p.suffix.lower()) != task: raise ValueError("File extension does not match task")
            meta.update(input_name=request.get("name", p.name), input_bytes=p.stat().st_size, sha256=_digest(p, start))
            result = REGISTRY[task](p, start)
        else: raise ValueError("Unregistered skill")
        return {**meta, "status":"completed", "duration_ms":round((time.monotonic()-start)*1000), "observations":result}
    except (ValueError, OSError, TimeoutError, OverflowError, SyntaxError, ZeroDivisionError, csv.Error, TypeError) as e:
        return {**meta, "status":"failed", "error":str(e)[:500], "duration_ms":round((time.monotonic()-start)*1000)}

def execute_json(request_json):
    return json.dumps(execute(json.loads(request_json)), allow_nan=False, ensure_ascii=False, separators=(",",":"))

if __name__ == "__main__":
    import sys
    print(execute_json(sys.stdin.read(65536)))
