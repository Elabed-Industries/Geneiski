"""
STARK BioGen Unified FastAPI Application.

Hides all 745+ scientific skills and analysis scripts cleanly behind a single
Dockerized REST + SSE API, manages structured Projects & Work sessions, connects
live scientific/ADMET APIs (PubChem, ChEMBL, ADMET), builds academic manuscripts,
exports 300 DPI figures, and packages/emails finalized Project ZIP bundles.
"""
from __future__ import annotations

import json
from pathlib import Path
from typing import Any

import asyncio
import uuid
from fastapi import FastAPI, File, Form, HTTPException, Query, Request, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, JSONResponse, StreamingResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel

from app.config import settings
from app.engines.hidden_skills import get_skill_registry
from app.engines.local_terminal import ai_terminal_assist, execute_local_command
from app.engines.paper_browser import fetch_paper_content, search_papers
from app.engines.project_manager import (
    BUNDLES_DIR,
    create_project,
    finalize_project_bundle,
    generate_manuscript_text,
    list_projects,
    move_work_to_project,
)
from app.engines.scientific_apis import SCIENTIFIC_DOMAINS, predict_admet_profile
from app.engines.visualizer import build_admet_radar_chart
from app.engines.scientific_apis import get_prelaunch_bootstrap, get_unified_connectors, query_unified_connector
from app.engines.workflow_orchestrator import run_workflow_stream
from app.engines.resumable_orchestrator import recover_interrupted_jobs, run_resumable_pipeline
from app.engines.state_manager import STAGE_PROGRESS, get_state_manager
from app.engines.opencv_local_analyzer import analyze_image_bytes_opencv, generate_synthetic_microscopy_sample
from app.engines.manuscript_humanizer import humanize_manuscript_text
from app.engines.project_auditor import audit_code_snippet, audit_directory
from app.engines.intelligent_router import execute_intelligent_route, get_router_capabilities

app = FastAPI(
    title=settings.APP_NAME,
    version=settings.APP_VERSION,
    docs_url="/api/docs",
    redoc_url=None,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


class PaperFetchRequest(BaseModel):
    url: str


class PaperEvaluateRequest(BaseModel):
    title: str = ""
    url: str = ""
    text: str
    prompt: str = "Evaluate this research paper clearly: core idea, methodology, key findings, strengths, limitations, and overall rating."




class TerminalExecRequest(BaseModel):
    command: str
    cwd: str = ""
    timeout_sec: int = 20


class TerminalAiRequest(BaseModel):
    goal: str = ""
    last_command: str = ""
    last_error: str = ""
    cwd: str = ""

class AdmetRequest(BaseModel):
    query: str = "Erlotinib"


class CreateProjectRequest(BaseModel):
    name: str
    domain: str = "General Research"
    color: str = "#1ea7fd"


class MoveWorkRequest(BaseModel):
    id: str = ""
    title: str
    domain: str = ""
    summary: str = ""
    files: list[str] = []
    charts_count: int = 0


class ManuscriptRequest(BaseModel):
    project_name: str
    domain: str = "Biomedical Research"
    style: str = "Nature / Springer"
    findings_markdown: str = ""
    stats_summary: dict[str, Any] = {}
    figure_titles: list[str] = []
    sections: list[str] = ["Abstract", "Methods", "Results", "Discussion", "References"]


class FinalizeProjectRequest(BaseModel):
    user_email: str = ""
    manuscript_text: str = ""
    cleaned_csv: str = ""
    charts: list[dict[str, Any]] = []
    stats_summary: dict[str, Any] = {}


@app.get("/api/health")
async def health() -> dict[str, Any]:
    registry = get_skill_registry()
    return {
        "status": "ok",
        "app": settings.APP_NAME,
        "version": settings.APP_VERSION,
        "api_key_configured": bool(settings.GEMINI_API_KEY),
        "appcheck_debug_configured": bool(settings.FIREBASE_APPCHECK_DEBUG_TOKEN),
        "hidden_engines_ready": True,
        "internal_knowledge_loaded": registry.count > 0,
        "connected_apis": ["PubChem PUG-REST", "ChEMBL REST", "ADMET Predictor", "Europe PMC / PubMed", "Plotly + 300-DPI Matplotlib", "Project ZIP & Email Vault"],
    }



@app.get("/api/connectors")
async def api_list_connectors(q: str = "", include_hidden: bool = False) -> dict[str, Any]:
    return get_unified_connectors(q, include_hidden=include_hidden)


@app.get("/api/connectors/bootstrap")
async def api_connectors_bootstrap(approved: bool = False) -> dict[str, Any]:
    return get_prelaunch_bootstrap(approved=approved)


@app.get("/api/connectors/query")
async def api_query_connector(q: str, connector: str = "auto") -> dict[str, Any]:
    return await query_unified_connector(q, connector)


@app.get("/api/domains")
async def list_domains() -> dict[str, Any]:
    return {"count": len(SCIENTIFIC_DOMAINS), "domains": SCIENTIFIC_DOMAINS}


@app.post("/api/admet/predict")
async def admet_predict(req: AdmetRequest) -> dict[str, Any]:
    result = await predict_admet_profile(req.query)
    chart = build_admet_radar_chart(result)
    return {**result, "charts": [chart]}


# ================= PROJECTS, WORK MOVING, MANUSCRIPT & FINAL ZIP + EMAIL =================
@app.get("/api/projects")
async def api_list_projects() -> dict[str, Any]:
    projs = list_projects()
    return {"count": len(projs), "projects": projs}


@app.post("/api/projects")
async def api_create_project(req: CreateProjectRequest) -> dict[str, Any]:
    return create_project(req.name, req.domain, req.color)


@app.post("/api/projects/{project_id}/move-work")
async def api_move_work(project_id: str, req: MoveWorkRequest) -> dict[str, Any]:
    try:
        return move_work_to_project(project_id, req.model_dump())
    except ValueError as exc:
        raise HTTPException(status_code=404, detail=str(exc))


@app.post("/api/projects/manuscript")
async def api_generate_manuscript(req: ManuscriptRequest) -> dict[str, Any]:
    md = generate_manuscript_text(
        project_name=req.project_name,
        domain=req.domain,
        style=req.style,
        findings_markdown=req.findings_markdown,
        stats_summary=req.stats_summary,
        figure_titles=req.figure_titles,
        sections=req.sections,
    )
    return {"manuscript_markdown": md}


@app.post("/api/projects/{project_id}/finalize")
async def api_finalize_project(project_id: str, req: FinalizeProjectRequest) -> dict[str, Any]:
    return finalize_project_bundle(
        project_id=project_id,
        user_email=req.user_email,
        manuscript_text=req.manuscript_text,
        cleaned_csv=req.cleaned_csv,
        charts=req.charts,
        stats_summary=req.stats_summary,
    )


@app.get("/api/projects/bundles/{filename}")
async def api_download_bundle(filename: str):
    safe_name = filename.replace("/", "").replace("\\", "")
    path = BUNDLES_DIR / safe_name
    if not path.exists():
        raise HTTPException(status_code=404, detail="Bundle not found.")
    return FileResponse(str(path), media_type="application/zip", filename=safe_name)




# ================= LOCAL EXECUTION TERMINAL + AI ASSISTANT =================
@app.post("/api/terminal/exec")
async def api_terminal_exec(req: TerminalExecRequest) -> dict[str, Any]:
    return execute_local_command(req.command, cwd_rel=req.cwd, timeout_sec=req.timeout_sec)


@app.post("/api/terminal/ai")
async def api_terminal_ai(req: TerminalAiRequest) -> dict[str, Any]:
    return ai_terminal_assist(
        goal=req.goal,
        last_command=req.last_command,
        last_error=req.last_error,
        cwd_rel=req.cwd,
    )

# ================= WORK STREAM & CHAT =================
@app.post("/api/chat/stream")
async def chat_stream(
    prompt: str = Form(""),
    history_json: str = Form("[]"),
    paper_text: str = Form(""),
    paper_title: str = Form(""),
    paper_url: str = Form(""),
    files: list[UploadFile] = File(default=[]),
) -> StreamingResponse:
    uploaded: list[tuple[str, bytes]] = []
    max_bytes = settings.MAX_UPLOAD_MB * 1024 * 1024
    for f in files:
        raw = await f.read()
        if len(raw) > max_bytes:
            raise HTTPException(status_code=413, detail=f"File '{f.filename}' exceeds {settings.MAX_UPLOAD_MB} MB limit.")
        uploaded.append((f.filename or "uploaded_file", raw))

    try:
        history = json.loads(history_json) if history_json else []
    except Exception:
        history = []

    effective_prompt = prompt.strip() or (
        "Inspect, clean, analyze, and visualize the uploaded project file(s)." if uploaded
        else "Evaluate the provided research paper in a structured summary."
    )

    async def event_generator():
        async for evt in run_workflow_stream(
            prompt=effective_prompt,
            uploaded_files=uploaded,
            paper_text=paper_text,
            paper_title=paper_title,
            paper_url=paper_url,
            history=history if isinstance(history, list) else [],
        ):
            yield f"data: {json.dumps(evt, ensure_ascii=False)}\n\n"

    return StreamingResponse(event_generator(), media_type="text/event-stream")


@app.post("/api/chat")
async def chat_sync(
    prompt: str = Form(""),
    history_json: str = Form("[]"),
    paper_text: str = Form(""),
    paper_title: str = Form(""),
    paper_url: str = Form(""),
    files: list[UploadFile] = File(default=[]),
) -> JSONResponse:
    uploaded: list[tuple[str, bytes]] = []
    max_bytes = settings.MAX_UPLOAD_MB * 1024 * 1024
    for f in files:
        raw = await f.read()
        if len(raw) > max_bytes:
            raise HTTPException(status_code=413, detail=f"File '{f.filename}' exceeds {settings.MAX_UPLOAD_MB} MB limit.")
        uploaded.append((f.filename or "uploaded_file", raw))

    try:
        history = json.loads(history_json) if history_json else []
    except Exception:
        history = []

    effective_prompt = prompt.strip() or (
        "Inspect, clean, analyze, and visualize the uploaded project file(s)." if uploaded
        else "Evaluate the provided research paper in a structured summary."
    )

    final_payload: dict[str, Any] = {}
    async for evt in run_workflow_stream(
        prompt=effective_prompt,
        uploaded_files=uploaded,
        paper_text=paper_text,
        paper_title=paper_title,
        paper_url=paper_url,
        history=history if isinstance(history, list) else [],
    ):
        if evt.get("event") == "result":
            final_payload = evt.get("data", {})

    return JSONResponse(final_payload)


@app.get("/api/browser/search")
async def browser_search(q: str = Query(..., min_length=2), limit: int = Query(8, ge=1, le=15)) -> dict[str, Any]:
    try:
        papers = await search_papers(q, limit=limit)
        return {"query": q, "count": len(papers), "papers": papers}
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Literature search unavailable: {exc}")


@app.post("/api/browser/fetch")
async def browser_fetch(req: PaperFetchRequest) -> dict[str, Any]:
    try:
        return await fetch_paper_content(req.url)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Could not fetch paper URL: {exc}")


@app.post("/api/browser/evaluate")
async def browser_evaluate(req: PaperEvaluateRequest) -> JSONResponse:
    final_payload: dict[str, Any] = {}
    async for evt in run_workflow_stream(
        prompt=req.prompt,
        uploaded_files=[],
        paper_text=req.text,
        paper_title=req.title,
        paper_url=req.url,
    ):
        if evt.get("event") == "result":
            final_payload = evt.get("data", {})
    return JSONResponse(final_payload)




class ResumableJobRequest(BaseModel):
    job_id: str = ""
    input_file: str = ""
    prompt: str = ""
    provider: str = "gemini"
    run_sync: bool = False






class HumanizeRequest(BaseModel):
    text: str


class ProjectAuditRequest(BaseModel):
    code: str = ""
    file_name: str = "analysis_script.py"
    scan_backend: bool = False




class IntelligentRouteRequest(BaseModel):
    prompt: str
    provider: str = "gemini"
    job_id: str = ""
    execute_live_apis: bool = True


@app.get("/api/route/capabilities")
async def router_capabilities() -> dict[str, Any]:
    """Live summary of all wired hidden skills, local deterministic scripts, and APIs."""
    return get_router_capabilities()


@app.post("/api/route")
async def intelligent_route(req: IntelligentRouteRequest) -> dict[str, Any]:
    """Single intelligent routing endpoint chaining all hidden skills, local scripts, and APIs."""
    prov = req.provider if req.provider in ("gemini", "deepseek", "local") else settings.LLM_PROVIDER
    return await execute_intelligent_route(
        prompt=req.prompt,
        files=[],
        provider=prov,  # type: ignore[arg-type]
        job_id=req.job_id or None,
        execute_live_apis=req.execute_live_apis,
    )


@app.post("/api/route/multipart")
async def intelligent_route_multipart(
    prompt: str = Form(...),
    provider: str = Form(default="gemini"),
    job_id: str = Form(default=""),
    execute_live_apis: bool = Form(default=True),
    files: list[UploadFile] = File(default=[]),
) -> dict[str, Any]:
    """Multipart intelligent router accepting any scientific file (image/CSV/FASTA/PDF/code)."""
    loaded: list[tuple[str, bytes]] = []
    for f in files or []:
        if f.filename:
            loaded.append((f.filename, await f.read()))
    prov = provider if provider in ("gemini", "deepseek", "local") else settings.LLM_PROVIDER
    return await execute_intelligent_route(
        prompt=prompt,
        files=loaded,
        provider=prov,  # type: ignore[arg-type]
        job_id=job_id or None,
        execute_live_apis=execute_live_apis,
    )


@app.post("/api/manuscript/humanize")
async def manuscript_humanize(req: HumanizeRequest) -> dict[str, Any]:
    """Deterministically strip AI-writing tells from academic manuscripts (Humanizer engine)."""
    return humanize_manuscript_text(req.text)


@app.post("/api/project/audit")
async def project_quality_audit(req: ProjectAuditRequest) -> dict[str, Any]:
    """Run local Ponytail Quality/Debt Audit + 100x Judge Gate on a script or backend."""
    if req.scan_backend:
        return audit_directory(Path(__file__).resolve().parent)
    return audit_code_snippet(req.code, file_name=req.file_name)


@app.post("/api/local/opencv-analyze")
async def local_opencv_analyze(
    file: UploadFile | None = File(default=None),
    use_demo: bool = Form(default=False),
) -> dict[str, Any]:
    """Run deterministic local OpenCV analysis BEFORE sending compact JSON to the LLM."""
    if file is not None and file.filename:
        raw = await file.read()
        fname = file.filename
    else:
        raw = generate_synthetic_microscopy_sample()
        fname = "demo_microscopy.png"
    try:
        summary = await asyncio.to_thread(analyze_image_bytes_opencv, raw, fname)
        return {"status": "ok", "local_only": True, "summary": summary}
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"OpenCV analysis failed: {exc}")


@app.post("/api/jobs/run")
async def start_resumable_job(req: ResumableJobRequest) -> dict[str, Any]:
    """Start or resume a checkpointed Local-First + LLM Orchestration job."""
    job_id = (req.job_id or f"job_{uuid.uuid4().hex[:10]}").strip()
    provider = req.provider if req.provider in ("gemini", "deepseek", "local") else settings.LLM_PROVIDER
    db = get_state_manager()
    db.create_or_get_job(job_id=job_id, input_file=req.input_file or "prompt_input", prompt=req.prompt, provider=provider)

    if req.run_sync:
        outcome = await asyncio.to_thread(
            run_resumable_pipeline,
            job_id,
            req.input_file or "prompt_input",
            req.prompt,
            provider,
        )
        return {**outcome, "stream_url": f"/api/jobs/{job_id}/stream"}

    asyncio.create_task(
        asyncio.to_thread(
            run_resumable_pipeline,
            job_id,
            req.input_file or "prompt_input",
            req.prompt,
            provider,
        )
    )
    return {
        "job_id": job_id,
        "status": "Pending",
        "stage": "INIT",
        "progress": STAGE_PROGRESS["INIT"],
        "provider": provider,
        "stream_url": f"/api/jobs/{job_id}/stream",
    }


@app.get("/api/jobs")
async def list_pipeline_jobs(limit: int = Query(30, ge=1, le=100)) -> dict[str, Any]:
    db = get_state_manager()
    jobs = db.list_jobs(limit=limit)
    return {"count": len(jobs), "jobs": jobs}


@app.post("/api/jobs/recover")
async def recover_pipeline_jobs() -> dict[str, Any]:
    outcomes = await asyncio.to_thread(recover_interrupted_jobs)
    return {"recovered_count": len(outcomes), "outcomes": outcomes}


@app.get("/api/jobs/{job_id}")
async def get_pipeline_job(job_id: str) -> dict[str, Any]:
    db = get_state_manager()
    job = db.get_job(job_id)
    if not job:
        raise HTTPException(status_code=404, detail="Job not found.")
    job["progress"] = STAGE_PROGRESS.get(job["current_stage"], 0)
    return job


@app.get("/api/jobs/{job_id}/stream")
@app.get("/jobs/{job_id}/stream")
async def stream_job_status(job_id: str, request: Request):
    """Real-time SSE stream backed by SQLite WAL checkpoints."""
    db = get_state_manager()
    if not db.get_job(job_id):
        raise HTTPException(status_code=404, detail="Job not found.")

    async def event_generator():
        last_signature = None
        while True:
            if await request.is_disconnected():
                break
            job = db.get_job(job_id)
            if not job:
                break
            sig = (job["status"], job["current_stage"], job["updated_at"])
            if sig != last_signature:
                last_signature = sig
                payload = {
                    "job_id": job["job_id"],
                    "status": job["status"],
                    "stage": job["current_stage"],
                    "progress": STAGE_PROGRESS.get(job["current_stage"], 0),
                    "provider": job.get("provider", "gemini"),
                    "retry_count": job.get("retry_count", 0),
                    "error": job["error_message"],
                    "updated_at": job["updated_at"],
                }
                yield f"data: {json.dumps(payload, ensure_ascii=False)}\n\n"
                if job["status"] in ("Succeeded", "Failed"):
                    break
            await asyncio.sleep(0.5)

    return StreamingResponse(
        event_generator(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )



class DocumentGenerateRequest(BaseModel):
    title: str = "STARK BioGen Report"
    markdown: str
    format: str = "docx"
    author: str = "STARK BioGen"
    subtitle: str = ""


@app.post("/api/documents/generate")
async def api_generate_document(req: DocumentGenerateRequest):
    from app.engines.document_generator import generate_document
    try:
        meta = generate_document(
            title=req.title,
            markdown=req.markdown,
            fmt=req.format,
            author=req.author,
            subtitle=req.subtitle,
        )
        return JSONResponse(meta)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.get("/api/documents/list")
async def api_list_documents():
    from app.engines.document_generator import list_generated_documents
    return JSONResponse({"documents": list_generated_documents()})


@app.get("/api/documents/download/{filename}")
async def api_download_document(filename: str):
    from app.engines.document_generator import DOCS_DIR, MIME_MAP
    safe_name = Path(filename).name
    fpath = DOCS_DIR / safe_name
    if not fpath.exists() or not fpath.is_file():
        raise HTTPException(status_code=404, detail="Document not found")
    ext = fpath.suffix.lstrip(".").lower()
    return FileResponse(
        str(fpath),
        media_type=MIME_MAP.get(ext, "application/octet-stream"),
        filename=safe_name,
    )


if settings.STATIC_DIR.exists():
    app.mount("/static", StaticFiles(directory=str(settings.STATIC_DIR)), name="static")


@app.get("/")
async def index():
    index_file = settings.STATIC_DIR / "index.html"
    if index_file.exists():
        return FileResponse(str(index_file))
    return JSONResponse({"message": "STARK BioGen API is running. Visit /api/health."})
