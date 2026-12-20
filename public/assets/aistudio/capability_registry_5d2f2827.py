"""Typed tool selection, shared specs; model output never selects a path or command."""
import json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT / "app/src/main/assets/biogen"
REGISTRY_FILE=ASSETS/"local-tool-registry.json"

def specs(reg=REGISTRY_FILE):
    return json.loads(reg.read_text(encoding="utf-8"))["tools"]

def file_choices(ext, tools=None):
    return {r["id"]:r["description"] for r in (specs() if tools is None else tools)
            if r["execution"]=="local" and ext.lower() in r.get("extensions",[])}

def schema(choices):
    return {"type":"function","function":{"name":"select_registered_tool",
      "description":"Choose the compatible registered tool only if it directly performs the user's request; otherwise return needs_input.",
      "parameters":{"type":"object","properties":{"tool_id":{"type":"string","enum":[*choices,"needs_input"]}},
        "required":["tool_id"],"additionalProperties":False}}}

def parse_selection(response,choices):
    try:
        calls=response["choices"][0]["message"]["tool_calls"]
        if len(calls)!=1 or calls[0]["function"]["name"]!="select_registered_tool":return None
        value=json.loads(calls[0]["function"]["arguments"])
        if not isinstance(value,dict) or set(value)!={"tool_id"}:return None
        choice=value["tool_id"]
        return choice if isinstance(choice,str) and choice in choices else None
    except (ValueError,KeyError,TypeError,IndexError):return None

def inventory(index=ASSETS/"skills-index.json", tools=None):
    from collections import Counter
    data=json.loads(index.read_text(encoding="utf-8"))
    return {"executable_tools":[t["id"] for t in (specs() if tools is None else tools)],
      "catalog_entries":len(data["skills"]),"catalog_route_counts":dict(Counter(str(t.get("route","unspecified")) for t in data["skills"])),
      "notice":"Catalog metadata is not a new executable tool and is not sent to the planner."}
