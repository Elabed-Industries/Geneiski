"""Optional advisor over redacted local inspection facts. Never returns commands."""
import json, os, urllib.parse, urllib.request

def fingerprint(inspection):
    cols=inspection["columns"]
    return {"structural_candidate":inspection["kind"],"rows":inspection["rows"],"column_count":len(cols),
            "fully_numeric_columns":sum(c["fully_numeric"] for c in cols),
            "candidate_two_group_design":inspection["two_group_hint"] is not None,
            "allowed_actions":inspection["local_actions"],"unknowns":inspection["questions"]}

def validate(value,allowed):
    if not isinstance(value,dict) or set(value)!={"action","rationale"}:
        raise ValueError("Invalid plan structure.")
    action=value["action"]; reason=value["rationale"]
    if not isinstance(action,str) or action not in allowed or not isinstance(reason,str) or not reason.strip() or len(reason)>500:
        raise ValueError("Suggested action is unavailable or not compatible.")
    return {"action":action,"rationale":reason,"source":"Mistral suggestion, not executed"}

def local_plan(inspection):
    kind=inspection["kind"]
    action="matrix_qc" if kind in ("integer_matrix_candidate","continuous_matrix_candidate") else "describe"
    return {"action":action,"rationale":inspection["summary"],"source":"Local rules"}

def propose(inspection,opt_in=False):
    if not opt_in:return local_plan(inspection)
    url=os.getenv("GENEISKI_LLM_ENDPOINT","https://api.mistral.ai/v1/chat/completions")
    key=os.getenv("GENEISKI_LLM_KEY") or os.getenv("MISTRAL_API_KEY")
    net=urllib.parse.urlparse(url)
    if not key or net.scheme!="https" or not net.hostname or net.username or net.password or net.query or net.fragment:
        return {**local_plan(inspection),"advisor_status":"Not contacted: configure a model key and HTTPS endpoint."}
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self,*a,**k):return None
    body={"model":os.getenv("GENEISKI_LLM_MODEL","mistral-5-0-nano"),"max_tokens":250,
      "response_format":{"type":"json_object"},
      "messages":[{"role":"system","content":"Return JSON with exactly action and rationale keys. Choose an allowed action only. Do not infer a specific assay from matrix shape. Never assume pairing, groups, or normalization. confirm_two_group is a question, not permission to perform a test."},
                  {"role":"user","content":json.dumps(fingerprint(inspection))}]}
    req=urllib.request.Request(url,json.dumps(body).encode(),{"Authorization":"Bearer "+key,"Content-Type":"application/json"})
    try:
        with urllib.request.build_opener(NoRedirect).open(req,timeout=18) as res:raw=res.read(32769)
        if len(raw)>32768:raise ValueError()
        content=json.loads(raw)["choices"][0]["message"]["content"]
        if isinstance(content,list):
            content="".join(x["text"] for x in content if isinstance(x,dict) and x.get("type")=="text" and isinstance(x.get("text"),str))
        selected=validate(json.loads(content),inspection["local_actions"])
        return selected
    except (ValueError,TypeError,KeyError,IndexError,OSError):
        return {**local_plan(inspection),"advisor_status":"Provider unavailable or returned an incompatible suggestion; only local advice is shown."}
