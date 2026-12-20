"""Pure-Python guided table inspection and statistical analysis for Android CPython (no SciPy needed).

Never infers assay type (e.g., RNA-seq), normalization, units, or pairing from file shape alone.
"""
from __future__ import annotations
import csv
import io
import json
import math
import pathlib
import statistics

MAX_FILE_BYTES = 2 * 1024 * 1024
MAX_COLS = 128
MAX_ROWS = 20_000
MAX_CELL = 1024
MISSING_TOKENS = {"", "na", "n/a", "nan", "null", "none", "."}
ID_HEAD = {
    "feature", "feature_id", "sample", "sample_id", "gene", "gene_id",
    "protein", "protein_id", "metabolite", "metabolite_id", "id",
}
GROUP_HEAD = {"group", "condition", "treatment", "class", "arm", "timepoint", "time_point"}


def _is_missing(raw: str) -> bool:
    return raw.strip().lower() in MISSING_TOKENS


def _to_number(raw: str):
    if _is_missing(raw):
        return None
    s = raw.strip()
    try:
        x = float(s)
        if math.isfinite(x) and abs(x) <= 1e150:
            return x
    except ValueError:
        return None
    return None


def _read_table(path: pathlib.Path):
    if not path.is_file():
        raise ValueError("Dataset file not found.")
    size = path.stat().st_size
    if size <= 0 or size > MAX_FILE_BYTES:
        raise ValueError("Choose a CSV or TSV file between 1 byte and 2 MiB.")
    suffix = path.suffix.lower()
    if suffix not in (".csv", ".tsv"):
        raise ValueError("Only CSV and TSV files are supported for guided analysis.")
    raw = path.read_bytes()
    try:
        text = raw.decode("utf-8-sig", errors="strict")
    except UnicodeDecodeError:
        raise ValueError("File must be valid UTF-8 text.") from None
    csv.field_size_limit(MAX_CELL * 4)
    delimiter = "\t" if suffix == ".tsv" else ","
    reader = csv.reader(io.StringIO(text, newline=""), delimiter=delimiter, strict=True)
    headers = next(reader, None)
    if not headers or len(headers) > MAX_COLS:
        raise ValueError(f"Header missing or exceeds {MAX_COLS} columns.")
    cleaned_headers = [h.strip() for h in headers]
    if any(not h or len(h) > 200 for h in cleaned_headers):
        raise ValueError("Column headers must be non-empty and under 200 characters.")
    if len(set(cleaned_headers)) != len(cleaned_headers):
        raise ValueError("Duplicate column headers are not allowed.")
    rows = []
    for row_idx, row in enumerate(reader, start=1):
        if row_idx > MAX_ROWS:
            raise ValueError(f"Table exceeds {MAX_ROWS} rows; use desktop or Galaxy.")
        if len(row) != len(cleaned_headers):
            raise ValueError(f"Row {row_idx + 1} has {len(row)} columns, expected {len(cleaned_headers)}.")
        rows.append([c.strip() for c in row])
    if not rows:
        raise ValueError("Table contains no data rows.")
    return cleaned_headers, rows


# --- Pure-Python regularized incomplete beta & Student-t distribution ---

def _betacf(a: float, b: float, x: float) -> float:
    max_iter = 200
    eps = 3.0e-12
    fpmin = 1.0e-300
    qab = a + b
    qap = a + 1.0
    qam = a - 1.0
    c = 1.0
    d = 1.0 - qab * x / qap
    if abs(d) < fpmin:
        d = fpmin
    d = 1.0 / d
    h = d
    for m in range(1, max_iter + 1):
        m2 = 2 * m
        aa = m * (b - m) * x / ((qam + m2) * (a + m2))
        d = 1.0 + aa * d
        if abs(d) < fpmin:
            d = fpmin
        c = 1.0 + aa / c
        if abs(c) < fpmin:
            c = fpmin
        d = 1.0 / d
        h *= d * c
        aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2))
        d = 1.0 + aa * d
        if abs(d) < fpmin:
            d = fpmin
        c = 1.0 + aa / c
        if abs(c) < fpmin:
            c = fpmin
        d = 1.0 / d
        delta = d * c
        h *= delta
        if abs(delta - 1.0) < eps:
            break
    return h


def _betainc(a: float, b: float, x: float) -> float:
    if x <= 0.0:
        return 0.0
    if x >= 1.0:
        return 1.0
    bt = math.exp(
        math.lgamma(a + b) - math.lgamma(a) - math.lgamma(b)
        + a * math.log(x) + b * math.log(1.0 - x)
    )
    if x < (a + 1.0) / (a + b + 2.0):
        return bt * _betacf(a, b, x) / a
    return 1.0 - bt * _betacf(b, a, 1.0 - x) / b


def two_sided_t_pvalue(t_stat: float, df: float) -> float:
    if not (math.isfinite(t_stat) and math.isfinite(df) and df > 0.0):
        return 1.0
    x = df / (df + t_stat * t_stat)
    p = _betainc(df / 2.0, 0.5, x)
    return max(0.0, min(1.0, p))


def t_critical_975(df: float) -> float:
    if not (math.isfinite(df) and df > 0.0):
        return 1.959963984540054
    # Bisection for two-sided p(t, df) == 0.05 (i.e. upper tail == 0.025)
    lo = 1.959963984540054
    hi = max(12.71, lo * 2.0)
    while two_sided_t_pvalue(hi, df) > 0.05 and hi < 1e6:
        hi *= 2.0
    for _ in range(72):
        mid = 0.5 * (lo + hi)
        if two_sided_t_pvalue(mid, df) > 0.05:
            lo = mid
        else:
            hi = mid
    return 0.5 * (lo + hi)


def inspect_table(path: pathlib.Path) -> dict:
    headers, rows = _read_table(path)
    cols = []
    for j, name in enumerate(headers):
        nonempty = [r[j] for r in rows if not _is_missing(r[j])]
        nums = [x for x in (_to_number(v) for v in nonempty) if x is not None]
        cols.append({
            "index": j,
            "name": name,
            "nonempty": len(nonempty),
            "n_numeric": len(nums),
            "n_missing": len(rows) - len(nonempty),
            "n_levels": len(set(nonempty)),
            "all_nonnegative_integers": bool(nums) and all(x >= 0 and x.is_integer() for x in nums),
            "fully_numeric": len(nums) == len(rows),
        })

    label = headers[0].casefold()
    matrix = (
        len(cols) >= 4
        and all(c["fully_numeric"] for c in cols[1:])
        and cols[0]["n_levels"] == len(rows)
        and cols[0]["n_missing"] == 0
        and (label in ID_HEAD or cols[0]["n_numeric"] == 0)
    )
    outcomes = [c["name"] for c in cols if c["fully_numeric"] and c["name"].casefold() not in ID_HEAD]
    group_candidates = []
    for c in cols:
        if c["n_levels"] == 2 and c["n_numeric"] == 0 and c["n_missing"] == 0:
            levels = sorted({r[c["index"]] for r in rows})
            group_candidates.append({"column": c["name"], "values": levels})
    preferred = [g for g in group_candidates if g["column"].casefold() in GROUP_HEAD]
    if preferred:
        group_candidates = preferred

    hint = None
    if matrix:
        kind = (
            "integer_matrix_candidate"
            if all(c["all_nonnegative_integers"] for c in cols[1:])
            else "continuous_matrix_candidate"
        )
        choices = ["matrix_qc", "describe"]
        questions = [
            "What assay produced this matrix, and is it raw or already normalized? "
            "This is needed for assay-specific analysis, not basic QC."
        ]
        summary = (
            "A feature-by-sample style matrix is plausible. Its numeric shape alone "
            "cannot establish an assay, units, or normalization."
        )
    elif outcomes and group_candidates:
        kind = "two_group_table_candidate"
        choices = ["describe", "confirm_two_group"]
        questions = [
            "Are the measurements from independent units or from the same units measured twice?"
        ]
        summary = "The table contains numeric observations and candidate group labels."
        if len(outcomes) == 1 and len(group_candidates) == 1:
            g = group_candidates[0]
            hint = {
                "outcome": outcomes[0],
                "group": g["column"],
                "group_a": g["values"][0],
                "group_b": g["values"][1],
            }
        else:
            questions.append("Which outcome column and group column should be compared?")
    else:
        kind = "unclassified_table"
        choices = ["describe"]
        questions = ["What does a row represent, and what scientific question are you asking?"]
        summary = "The table can be described, but its experimental meaning is not established."

    return {
        "schema_version": "dataset_profile_v1",
        "kind": kind,
        "summary": summary,
        "rows": len(rows),
        "columns": cols,
        "local_actions": choices,
        "questions": questions,
        "two_group_hint": hint,
        "limitations": [
            "No assay, pairing, batch structure, replicates, or normalization can safely be confirmed by file shape alone."
        ],
    }


def _describe_profile(headers, rows):
    col_stats = []
    for j, name in enumerate(headers):
        nonempty = [r[j] for r in rows if not _is_missing(r[j])]
        nums = [x for x in (_to_number(v) for v in nonempty) if x is not None]
        col_stats.append({
            "name": name,
            "n_numeric": len(nums),
            "n_missing": len(rows) - len(nonempty),
            "mean": statistics.mean(nums) if nums else None,
            "sd": statistics.stdev(nums) if len(nums) > 1 else None,
            "matrix_total": None,
            "zero_fraction": None,
        })
    return {"rows": len(rows), "columns": col_stats}


def matrix_qc(path: pathlib.Path) -> dict:
    shape = inspect_table(path)
    if shape["kind"] not in ("integer_matrix_candidate", "continuous_matrix_candidate"):
        raise ValueError("The file did not satisfy this matrix QC template.")
    names, rows = _read_table(path)
    info = []
    for j in range(1, len(names)):
        values = [float(r[j]) for r in rows]
        zer = sum(x == 0 for x in values)
        info.append({
            "name": names[j],
            "n_numeric": len(values),
            "n_missing": 0,
            "mean": statistics.mean(values),
            "sd": statistics.stdev(values) if len(values) > 1 else None,
            "matrix_total": math.fsum(values),
            "zero_fraction": zer / len(values),
        })
    return {
        "schema_version": "analysis_result_v1",
        "design": "matrix_qc",
        "method": "Exploratory feature-by-sample matrix quality inventory; per-column means, sample SD, totals and zero fractions.",
        "facts": {
            "feature_rows": len(rows),
            "measurement_columns": len(info),
            "median_zero_fraction": statistics.median(x["zero_fraction"] for x in info),
            "minimum_column_total": min(x["matrix_total"] for x in info),
            "maximum_column_total": max(x["matrix_total"] for x in info),
        },
        "groups": [],
        "profile": {"rows": len(rows), "columns": info},
        "warnings": [
            "No assay, normalization, sample labels, differential testing, or biological conclusions were inferred.",
            "Column totals are diagnostic only; interpretation depends on units and preprocessing.",
        ],
    }


def analyze_table(path: pathlib.Path, config: dict) -> dict:
    design = str(config.get("design", "describe")).strip()
    if design == "matrix_qc":
        return matrix_qc(path)
    headers, rows = _read_table(path)
    profile = _describe_profile(headers, rows)
    if design == "describe":
        return {
            "schema_version": "analysis_result_v1",
            "design": "describe",
            "method": "Descriptive column summary only (mean and sample SD across numeric entries; missing values excluded).",
            "facts": {
                "rows": len(rows),
                "columns": len(headers),
                "numeric_columns": sum(1 for c in profile["columns"] if c["n_numeric"] > 0),
                "missing_cells": sum(c["n_missing"] for c in profile["columns"]),
            },
            "groups": [],
            "profile": profile,
            "warnings": [
                "No inferential hypothesis test was requested or executed.",
                "Verify experimental design, units, and independence before running group comparisons.",
            ],
        }

    if design not in ("independent", "paired"):
        raise ValueError("Choose describe, matrix_qc, independent, or paired.")

    for key in ("outcome", "group", "group_a", "group_b"):
        if not str(config.get(key, "")).strip():
            raise ValueError(f"Explicit field required: {key}")
    outcome_col = str(config["outcome"]).strip()
    group_col = str(config["group"]).strip()
    group_a = str(config["group_a"]).strip()
    group_b = str(config["group_b"]).strip()
    if group_a == group_b:
        raise ValueError("Group A and Group B must be distinct.")
    if outcome_col not in headers:
        raise ValueError(f"Outcome column not found: {outcome_col}")
    if group_col not in headers:
        raise ValueError(f"Group column not found: {group_col}")
    oi = headers.index(outcome_col)
    gi = headers.index(group_col)

    if design == "independent":
        vals_a, vals_b = [], []
        for r in rows:
            g = r[gi]
            v = _to_number(r[oi])
            if v is None:
                continue
            if g == group_a:
                vals_a.append(v)
            elif g == group_b:
                vals_b.append(v)
        if len(vals_a) < 2 or len(vals_b) < 2:
            raise ValueError("Welch t-test requires at least 2 numeric values in each group.")
        ma, mb = statistics.mean(vals_a), statistics.mean(vals_b)
        va, vb = statistics.variance(vals_a), statistics.variance(vals_b)
        na, nb = len(vals_a), len(vals_b)
        diff = ma - mb
        se2 = (va / na) + (vb / nb)
        if se2 <= 0.0:
            raise ValueError("Zero variance in both groups; Welch t-statistic is undefined.")
        se = math.sqrt(se2)
        t_stat = diff / se
        denom = ((va / na) ** 2) / (na - 1) + ((vb / nb) ** 2) / (nb - 1)
        df = (se2 * se2) / denom if denom > 0.0 else float(na + nb - 2)
        pval = two_sided_t_pvalue(t_stat, df)
        t_crit = t_critical_975(df)
        warnings = [
            "Assumes independent observations between and within groups; verify no repeated measures.",
            "Report effect size and confidence interval alongside the two-sided p-value.",
        ]
        if na < 5 or nb < 5:
            warnings.append("Small sample size (n < 5 in a group); normality cannot be reliably verified.")
        return {
            "schema_version": "analysis_result_v1",
            "design": "independent",
            "method": f"Two-sided Welch's unequal-variances t-test comparing {group_a} minus {group_b} on {outcome_col}.",
            "facts": {
                "n_a": na,
                "n_b": nb,
                "mean_a": ma,
                "mean_b": mb,
                "sd_a": math.sqrt(va),
                "sd_b": math.sqrt(vb),
                "difference_a_minus_b": diff,
                "se": se,
                "t_statistic": t_stat,
                "df": df,
                "p_value": pval,
                "ci95_low": diff - t_crit * se,
                "ci95_high": diff + t_crit * se,
            },
            "groups": [
                {"label": group_a, "n": na, "mean": ma, "sd": math.sqrt(va)},
                {"label": group_b, "n": nb, "mean": mb, "sd": math.sqrt(vb)},
            ],
            "profile": profile,
            "warnings": warnings,
        }

    # Paired design
    pair_col = str(config.get("pair_id", "")).strip()
    if not pair_col or pair_col not in headers:
        raise ValueError("Paired t-test requires a valid pair_id column.")
    pi = headers.index(pair_col)
    map_a, map_b = {}, {}
    for r in rows:
        g = r[gi]
        pid = r[pi]
        if not pid or _is_missing(pid):
            continue
        v = _to_number(r[oi])
        if v is None:
            continue
        if g == group_a:
            if pid in map_a:
                raise ValueError(f"Duplicate pair_id '{pid}' in group '{group_a}'.")
            map_a[pid] = v
        elif g == group_b:
            if pid in map_b:
                raise ValueError(f"Duplicate pair_id '{pid}' in group '{group_b}'.")
            map_b[pid] = v
    shared = sorted(set(map_a.keys()) & set(map_b.keys()))
    if len(shared) < 2:
        raise ValueError("Paired t-test requires at least 2 matched pairs across both groups.")
    vals_a = [map_a[k] for k in shared]
    vals_b = [map_b[k] for k in shared]
    diffs = [a - b for a, b in zip(vals_a, vals_b)]
    n = len(diffs)
    md = statistics.mean(diffs)
    sd_d = statistics.stdev(diffs)
    se = sd_d / math.sqrt(n)
    if se <= 0.0:
        raise ValueError("All paired differences are identical; paired t-statistic is undefined.")
    t_stat = md / se
    df = float(n - 1)
    pval = two_sided_t_pvalue(t_stat, df)
    t_crit = t_critical_975(df)
    unmatched = (len(map_a) - n) + (len(map_b) - n)
    warnings = [
        "Paired differences assume matched rows represent the exact same experimental unit.",
        "Interpret effect size and 95% confidence interval alongside the two-sided p-value.",
    ]
    if unmatched > 0:
        warnings.append(f"{unmatched} unmatched observation(s) were excluded from paired differences.")
    if n < 5:
        warnings.append("Small number of matched pairs (n < 5); normality of differences cannot be checked reliably.")
    return {
        "schema_version": "analysis_result_v1",
        "design": "paired",
        "method": f"Two-sided paired Student t-test on matched {pair_col} ({group_a} minus {group_b}) for {outcome_col}.",
        "facts": {
            "n_a": n,
            "n_b": n,
            "mean_a": statistics.mean(vals_a),
            "mean_b": statistics.mean(vals_b),
            "sd_a": statistics.stdev(vals_a),
            "sd_b": statistics.stdev(vals_b),
            "difference_a_minus_b": md,
            "sd_diff": sd_d,
            "se": se,
            "t_statistic": t_stat,
            "df": df,
            "p_value": pval,
            "ci95_low": md - t_crit * se,
            "ci95_high": md + t_crit * se,
            "unmatched_excluded": unmatched,
        },
        "groups": [
            {"label": group_a, "n": n, "mean": statistics.mean(vals_a), "sd": statistics.stdev(vals_a)},
            {"label": group_b, "n": n, "mean": statistics.mean(vals_b), "sd": statistics.stdev(vals_b)},
        ],
        "profile": profile,
        "warnings": warnings,
    }


def redacted_fingerprint(inspection: dict) -> dict:
    cols = inspection["columns"]
    return {
        "structural_candidate": inspection["kind"],
        "rows": inspection["rows"],
        "column_count": len(cols),
        "fully_numeric_columns": sum(1 for c in cols if c["fully_numeric"]),
        "candidate_two_group_design": inspection["two_group_hint"] is not None,
        "allowed_actions": inspection["local_actions"],
        "unknowns": inspection["questions"],
    }


def scrub_cloud(report: dict) -> dict:
    facts = {
        k: v
        for k, v in report.get("facts", {}).items()
        if isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)
    }
    return {
        "design": report.get("design", "describe"),
        "facts": facts,
        "groups": [
            {k: v for k, v in g.items() if k in ("n", "mean", "sd")}
            for g in report.get("groups", [])
        ],
    }


def execute_guided_json(request_json: str) -> str:
    req = json.loads(request_json)
    task = req.get("task", "")
    path = pathlib.Path(req["path"])
    if task == "guided_inspect":
        insp = inspect_table(path)
        return json.dumps(
            {
                "status": "completed",
                "task": task,
                "inspection": insp,
                "fingerprint": redacted_fingerprint(insp),
            },
            allow_nan=False,
            ensure_ascii=False,
        )
    if task == "guided_analyze":
        cfg = req.get("config") or {}
        rep = analyze_table(path, cfg)
        return json.dumps(
            {
                "status": "completed",
                "task": task,
                "report": rep,
                "scrubbed_report": scrub_cloud(rep),
            },
            allow_nan=False,
            ensure_ascii=False,
        )
    raise ValueError(f"Unknown guided task: {task}")
