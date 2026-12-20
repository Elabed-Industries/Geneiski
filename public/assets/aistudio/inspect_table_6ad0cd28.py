"""Local table-shape inspection and exploratory matrix checks, never assay identification."""
import math, re, statistics
from analysis import read, missing, number

ID_HEAD={"feature","feature_id","sample","sample_id","gene","gene_id","protein","protein_id","metabolite","metabolite_id","id"}
GROUP_HEAD={"group","condition","treatment","class","arm","timepoint","time_point"}
def inspect(path):
    headers,rows=read(path)
    cols=[]
    for j,name in enumerate(headers):
        nonempty=[row[j] for row in rows if not missing(row[j])]
        vals=[number(x) for x in nonempty]
        counts=[x for x in vals if x is not None]
        cols.append({"index":j,"name":name,"nonempty":len(nonempty),"n_numeric":len(counts),
          "n_missing":len(rows)-len(nonempty),"n_levels":len(set(nonempty)),
          "all_nonnegative_integers":bool(counts) and all(x>=0 and x.is_integer() for x in counts),
          "fully_numeric":len(counts)==len(rows)})
    label=headers[0].casefold()
    matrix=(len(cols)>=4 and all(c["fully_numeric"] for c in cols[1:]) and
            cols[0]["n_levels"]==len(rows) and cols[0]["n_missing"]==0 and
            (label in ID_HEAD or cols[0]["n_numeric"]==0))
    outcome=[c["name"] for c in cols if c["fully_numeric"] and c["name"].casefold() not in ID_HEAD]
    group_candidates=[]
    for c in cols:
        if c["n_levels"]==2 and c["n_numeric"]==0 and c["n_missing"]==0:
            levels=sorted({row[c["index"]] for row in rows})
            group_candidates.append({"column":c["name"],"values":levels})
    preferred=[g for g in group_candidates if g["column"].casefold() in GROUP_HEAD]
    if preferred: group_candidates=preferred
    hint=None
    if matrix:
        kind="integer_matrix_candidate" if all(c["all_nonnegative_integers"] for c in cols[1:]) else "continuous_matrix_candidate"
        choices=["matrix_qc","describe"]
        questions=["What assay produced this matrix, and is it raw or already normalized? This is needed for assay-specific analysis, not basic QC."]
        summary="A feature-by-sample style matrix is plausible. Its numeric shape alone cannot establish an assay, units, or normalization."
    elif outcome and group_candidates:
        kind="two_group_table_candidate";choices=["describe","confirm_two_group"]
        questions=["Are the measurements from independent units or from the same units measured twice?"]
        summary="The table contains numeric observations and candidate group labels."
        if len(outcome)==len(group_candidates)==1:
            g=group_candidates[0]
            hint={"outcome":outcome[0],"group":g["column"],"group_a":g["values"][0],"group_b":g["values"][1]}
        else:questions.append("Which outcome column and group column should be compared?")
    else:
        kind="unclassified_table";choices=["describe"]
        questions=["What does a row represent, and what scientific question are you asking?"]
        summary="The table can be described, but its experimental meaning is not established."
    return {"kind":kind,"summary":summary,"rows":len(rows),"columns":cols,"local_actions":choices,
            "questions":questions,"two_group_hint":hint,
            "limitations":["No assay, pairing, batch structure, replicates, or normalization can safely be confirmed by file shape alone."]}

def matrix_qc(path):
    shape=inspect(path)
    if shape["kind"] not in ("integer_matrix_candidate","continuous_matrix_candidate"):
        raise ValueError("The file did not satisfy this matrix QC template.")
    names,rows=read(path)
    info=[]
    for j in range(1,len(names)):
        values=[float(r[j]) for r in rows]
        zer=sum(x==0 for x in values)
        info.append({"name":names[j],"n_numeric":len(values),"n_missing":0,
          "mean":statistics.mean(values),"sd":statistics.stdev(values) if len(values)>1 else None,
          "matrix_total":math.fsum(values),"zero_fraction":zer/len(values)})
    return {"design":"matrix_qc","method":"Exploratory feature-by-sample matrix quality inventory; per-column means, sample SD, totals and zero fractions.",
      "facts":{"feature_rows":len(rows),"measurement_columns":len(info),
               "median_zero_fraction":statistics.median(x["zero_fraction"] for x in info),
               "minimum_column_total":min(x["matrix_total"] for x in info),"maximum_column_total":max(x["matrix_total"] for x in info)},
      "groups":[],"profile":{"rows":len(rows),"columns":info},"warnings":[
         "No assay, normalization, sample labels, differential testing, or biological conclusions were inferred.",
         "Column totals are diagnostic only; interpretation depends on units and preprocessing."]}
