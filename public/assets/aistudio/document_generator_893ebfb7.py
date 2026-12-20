"""
STARK BioGen Multi-Format Document Generator Engine.

Converts Markdown research reports, AI responses, and tabular results into
formatted, downloadable deliverables:
  - Microsoft Word (.docx) via python-docx
  - Publication PDF (.pdf) via reportlab
  - Excel Workbook (.xlsx) via openpyxl
  - PowerPoint Deck (.pptx) via python-pptx
  - Standalone Styled HTML (.html) & Markdown (.md)
"""
from __future__ import annotations

import html
import io
import re
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

DOCS_DIR = Path(__file__).resolve().parent.parent.parent / "data" / "generated_docs"
DOCS_DIR.mkdir(parents=True, exist_ok=True)


def _slug(text: str) -> str:
    clean = re.sub(r"[^a-zA-Z0-9_-]+", "_", (text or "STARK_Document").strip())
    return clean.strip("_")[:60] or "STARK_Document"


def _parse_markdown_blocks(md: str) -> list[dict[str, Any]]:
    """Parse Markdown into structured blocks: heading, code, table, list, quote, paragraph."""
    lines = (md or "").replace("\r\n", "\n").split("\n")
    blocks: list[dict[str, Any]] = []
    i = 0
    n = len(lines)

    while i < n:
        line = lines[i]
        stripped = line.strip()
        if not stripped:
            i += 1
            continue

        # Fenced code block
        if stripped.startswith("```"):
            lang = stripped[3:].strip() or "text"
            code_lines: list[str] = []
            i += 1
            while i < n and not lines[i].strip().startswith("```"):
                code_lines.append(lines[i])
                i += 1
            i += 1  # skip closing ```
            blocks.append({"type": "code", "lang": lang, "content": "\n".join(code_lines)})
            continue

        # Headings
        hm = re.match(r"^(#{1,4})\s+(.+)$", stripped)
        if hm:
            blocks.append({"type": "heading", "level": len(hm.group(1)), "text": hm.group(2).strip()})
            i += 1
            continue

        # Horizontal rule
        if re.match(r"^(-{3,}|\*{3,}|_{3,})$", stripped):
            blocks.append({"type": "hr"})
            i += 1
            continue

        # Markdown table (header + separator row)
        if "|" in stripped and i + 1 < n and re.match(r"^\s*\|?[\s:-]+\|[\s|:-]*$", lines[i + 1].strip()):
            def _split_row(r: str) -> list[str]:
                r = r.strip()
                if r.startswith("|"):
                    r = r[1:]
                if r.endswith("|"):
                    r = r[:-1]
                return [c.strip() for c in r.split("|")]

            headers = _split_row(stripped)
            i += 2  # skip header + separator
            rows: list[list[str]] = []
            while i < n and "|" in lines[i] and lines[i].strip():
                row = _split_row(lines[i])
                while len(row) < len(headers):
                    row.append("")
                rows.append(row[: len(headers)])
                i += 1
            blocks.append({"type": "table", "headers": headers, "rows": rows})
            continue

        # Blockquote
        if stripped.startswith(">"):
            q_lines: list[str] = []
            while i < n and lines[i].strip().startswith(">"):
                q_lines.append(lines[i].strip().lstrip(">").strip())
                i += 1
            blocks.append({"type": "quote", "text": " ".join(q_lines)})
            continue

        # Unordered or ordered list
        if re.match(r"^([-*+])\s+.+$", stripped) or re.match(r"^\d+\.\s+.+$", stripped):
            ordered = bool(re.match(r"^\d+\.\s+", stripped))
            items: list[str] = []
            while i < n:
                s = lines[i].strip()
                m_ul = re.match(r"^[-*+]\s+(.+)$", s)
                m_ol = re.match(r"^\d+\.\s+(.+)$", s)
                if ordered and m_ol:
                    items.append(m_ol.group(1).strip())
                    i += 1
                elif not ordered and m_ul:
                    items.append(m_ul.group(1).strip())
                    i += 1
                else:
                    break
            blocks.append({"type": "list", "ordered": ordered, "items": items})
            continue

        # Paragraph
        p_lines = [stripped]
        i += 1
        while i < n:
            nxt = lines[i].strip()
            if (
                not nxt
                or nxt.startswith("#")
                or nxt.startswith("```")
                or nxt.startswith(">")
                or re.match(r"^([-*+]|\d+\.)\s+", nxt)
                or ("|" in nxt and i + 1 < n and re.match(r"^\s*\|?[\s:-]+\|[\s|:-]*$", lines[i + 1].strip()))
            ):
                break
            p_lines.append(nxt)
            i += 1
        blocks.append({"type": "paragraph", "text": " ".join(p_lines)})

    return blocks


def _strip_inline_md(text: str) -> str:
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r"\1 (\2)", text)
    text = re.sub(r"\*\*(.+?)\*\*", r"\1", text)
    text = re.sub(r"\*(.+?)\*", r"\1", text)
    text = re.sub(r"`([^`]+)`", r"\1", text)
    return text


def _add_docx_inline_runs(paragraph: Any, text: str) -> None:
    """Render **bold**, *italic*, and `code` inline runs into a python-docx paragraph."""
    from docx.shared import Pt, RGBColor

    pattern = re.compile(r"(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*)")
    pos = 0
    for m in pattern.finditer(text):
        if m.start() > pos:
            paragraph.add_run(text[pos : m.start()])
        tok = m.group(0)
        if tok.startswith("**") and tok.endswith("**"):
            r = paragraph.add_run(tok[2:-2])
            r.bold = True
        elif tok.startswith("`") and tok.endswith("`"):
            r = paragraph.add_run(tok[1:-1])
            r.font.name = "Consolas"
            r.font.size = Pt(9.5)
            r.font.color.rgb = RGBColor(0x9A, 0x34, 0x12)
        elif tok.startswith("*") and tok.endswith("*"):
            r = paragraph.add_run(tok[1:-1])
            r.italic = True
        pos = m.end()
    if pos < len(text):
        paragraph.add_run(text[pos:])


def _build_docx_bytes(title: str, markdown: str, author: str = "STARK BioGen", subtitle: str = "") -> bytes:
    from docx import Document
    from docx.oxml import OxmlElement, parse_xml
    from docx.oxml.ns import nsdecls, qn
    from docx.shared import Inches, Pt, RGBColor

    doc = Document()
    for sec in doc.sections:
        sec.top_margin = Inches(0.85)
        sec.bottom_margin = Inches(0.85)
        sec.left_margin = Inches(0.9)
        sec.right_margin = Inches(0.9)

    normal = doc.styles["Normal"]
    normal.font.name = "Calibri"
    normal.font.size = Pt(11)
    normal.font.color.rgb = RGBColor(0x1F, 0x29, 0x37)

    # Title header
    h_title = doc.add_heading(title, level=0)
    for run in h_title.runs:
        run.font.color.rgb = RGBColor(0x11, 0x18, 0x27)
    meta_text = subtitle or f"Generated by {author} · {datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M UTC')}"
    mp = doc.add_paragraph(meta_text)
    if mp.runs:
        mp.runs[0].font.size = Pt(9.5)
        mp.runs[0].font.color.rgb = RGBColor(0x6B, 0x72, 0x80)

    blocks = _parse_markdown_blocks(markdown)
    for b in blocks:
        btype = b["type"]
        if btype == "heading":
            lvl = min(max(int(b["level"]), 1), 3)
            h = doc.add_heading(_strip_inline_md(b["text"]), level=lvl)
            for r in h.runs:
                r.font.color.rgb = RGBColor(0x1E, 0x3A, 0x5F)
        elif btype == "paragraph":
            p = doc.add_paragraph()
            p.paragraph_format.space_after = Pt(6)
            _add_docx_inline_runs(p, b["text"])
        elif btype == "list":
            style = "List Number" if b.get("ordered") else "List Bullet"
            for item in b["items"]:
                p = doc.add_paragraph(style=style)
                _add_docx_inline_runs(p, item)
        elif btype == "quote":
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Inches(0.35)
            r = p.add_run(_strip_inline_md(b["text"]))
            r.italic = True
            r.font.color.rgb = RGBColor(0x4B, 0x55, 0x63)
        elif btype == "code":
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Inches(0.2)
            p.paragraph_format.space_before = Pt(4)
            p.paragraph_format.space_after = Pt(6)
            shd = parse_xml(f'<w:shd {nsdecls("w")} w:fill="F3F4F6"/>')
            p._p.get_or_add_pPr().append(shd)
            r = p.add_run(b["content"])
            r.font.name = "Consolas"
            r.font.size = Pt(9)
            r.font.color.rgb = RGBColor(0x11, 0x18, 0x27)
        elif btype == "table":
            headers = b["headers"]
            rows = b["rows"]
            tbl = doc.add_table(rows=1 + len(rows), cols=len(headers))
            tbl.style = "Table Grid"
            hdr_cells = tbl.rows[0].cells
            for idx, h_text in enumerate(headers):
                hdr_cells[idx].text = _strip_inline_md(h_text)
                shading = parse_xml(f'<w:shd {nsdecls("w")} w:fill="1E3A5F"/>')
                hdr_cells[idx]._tc.get_or_add_tcPr().append(shading)
                for p in hdr_cells[idx].paragraphs:
                    for r in p.runs:
                        r.bold = True
                        r.font.size = Pt(10)
                        r.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
            for r_i, row in enumerate(rows):
                cells = tbl.rows[r_i + 1].cells
                bg = "F9FAFB" if r_i % 2 == 1 else "FFFFFF"
                for c_i, val in enumerate(row):
                    cells[c_i].text = _strip_inline_md(val)
                    shading = parse_xml(f'<w:shd {nsdecls("w")} w:fill="{bg}"/>')
                    cells[c_i]._tc.get_or_add_tcPr().append(shading)
                    for p in cells[c_i].paragraphs:
                        for r in p.runs:
                            r.font.size = Pt(10)
            doc.add_paragraph("")

    buf = io.BytesIO()
    doc.save(buf)
    return buf.getvalue()


def _md_inline_to_rl_xml(text: str) -> str:
    safe = html.escape(text)
    safe = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", safe)
    safe = re.sub(r"\*(.+?)\*", r"<i>\1</i>", safe)
    safe = re.sub(r"`([^`]+)`", r'<font name="Courier" color="#9A3412">\1</font>', safe)
    return safe


def _build_pdf_bytes(title: str, markdown: str, author: str = "STARK BioGen", subtitle: str = "") -> bytes:
    from reportlab.lib import colors
    from reportlab.lib.pagesizes import letter
    from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
    from reportlab.lib.units import inch
    from reportlab.platypus import Paragraph, Preformatted, SimpleDocTemplate, Spacer, Table, TableStyle

    buf = io.BytesIO()
    doc = SimpleDocTemplate(
        buf,
        pagesize=letter,
        leftMargin=0.8 * inch,
        rightMargin=0.8 * inch,
        topMargin=0.8 * inch,
        bottomMargin=0.8 * inch,
        title=title,
        author=author,
    )
    styles = getSampleStyleSheet()
    s_title = ParagraphStyle("STTitle", parent=styles["Title"], fontSize=18, leading=22, textColor=colors.HexColor("#111827"), spaceAfter=4)
    s_meta = ParagraphStyle("STMeta", parent=styles["Normal"], fontSize=9, textColor=colors.HexColor("#6B7280"), spaceAfter=14)
    s_h1 = ParagraphStyle("STH1", parent=styles["Heading1"], fontSize=14, leading=18, textColor=colors.HexColor("#1E3A5F"), spaceBefore=12, spaceAfter=6)
    s_h2 = ParagraphStyle("STH2", parent=styles["Heading2"], fontSize=12, leading=16, textColor=colors.HexColor("#1E3A5F"), spaceBefore=10, spaceAfter=4)
    s_body = ParagraphStyle("STBody", parent=styles["Normal"], fontSize=10.5, leading=15, textColor=colors.HexColor("#1F2937"), spaceAfter=6)
    s_quote = ParagraphStyle("STQuote", parent=s_body, leftIndent=18, textColor=colors.HexColor("#4B5563"))
    s_code = ParagraphStyle("STCode", parent=styles["Code"], fontName="Courier", fontSize=8.5, leading=11.5, backColor=colors.HexColor("#F3F4F6"), leftIndent=8, rightIndent=8, spaceBefore=4, spaceAfter=8)

    story: list[Any] = [
        Paragraph(html.escape(title), s_title),
        Paragraph(
            html.escape(subtitle or f"Generated by {author} · {datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M UTC')}"),
            s_meta,
        ),
    ]

    for b in _parse_markdown_blocks(markdown):
        btype = b["type"]
        if btype == "heading":
            st = s_h1 if b["level"] <= 2 else s_h2
            story.append(Paragraph(_md_inline_to_rl_xml(b["text"]), st))
        elif btype == "paragraph":
            story.append(Paragraph(_md_inline_to_rl_xml(b["text"]), s_body))
        elif btype == "list":
            for idx, item in enumerate(b["items"], 1):
                prefix = f"{idx}. " if b.get("ordered") else "• "
                story.append(Paragraph(prefix + _md_inline_to_rl_xml(item), ParagraphStyle("STList", parent=s_body, leftIndent=14, spaceAfter=3)))
            story.append(Spacer(1, 4))
        elif btype == "quote":
            story.append(Paragraph(f"<i>{_md_inline_to_rl_xml(b['text'])}</i>", s_quote))
        elif btype == "code":
            story.append(Preformatted(b["content"], s_code))
        elif btype == "table":
            data = [[Paragraph(f"<b>{html.escape(_strip_inline_md(c))}</b>", ParagraphStyle("TH", parent=s_body, fontSize=9, textColor=colors.white)) for c in b["headers"]]]
            for row in b["rows"]:
                data.append([Paragraph(html.escape(_strip_inline_md(c)), ParagraphStyle("TD", parent=s_body, fontSize=9)) for c in row])
            t = Table(data, repeatRows=1)
            t.setStyle(
                TableStyle(
                    [
                        ("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#1E3A5F")),
                        ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, colors.HexColor("#F9FAFB")]),
                        ("GRID", (0, 0), (-1, -1), 0.5, colors.HexColor("#D1D5DB")),
                        ("TOPPADDING", (0, 0), (-1, -1), 5),
                        ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
                        ("LEFTPADDING", (0, 0), (-1, -1), 6),
                        ("RIGHTPADDING", (0, 0), (-1, -1), 6),
                    ]
                )
            )
            story.append(t)
            story.append(Spacer(1, 8))

    doc.build(story)
    return buf.getvalue()


def _build_xlsx_bytes(title: str, markdown: str, author: str = "STARK BioGen") -> bytes:
    from openpyxl import Workbook
    from openpyxl.styles import Alignment, Font, PatternFill

    wb = Workbook()
    ws = wb.active
    ws.title = "Summary"
    ws.append([title])
    ws["A1"].font = Font(size=14, bold=True, color="1E3A5F")
    ws.append([f"Generated by {author}", datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")])
    ws.append([])

    blocks = _parse_markdown_blocks(markdown)
    tables = [b for b in blocks if b["type"] == "table"]

    # Populate Summary sheet with structured outline
    ws.append(["Section / Block", "Content"])
    for cell in ws[4]:
        cell.font = Font(bold=True, color="FFFFFF")
        cell.fill = PatternFill("solid", fgColor="1E3A5F")
    for b in blocks:
        if b["type"] == "heading":
            ws.append([f"H{b['level']}", _strip_inline_md(b["text"])])
        elif b["type"] == "paragraph":
            ws.append(["Paragraph", _strip_inline_md(b["text"])])
        elif b["type"] == "list":
            for it in b["items"]:
                ws.append(["Item", _strip_inline_md(it)])
    ws.column_dimensions["A"].width = 22
    ws.column_dimensions["B"].width = 88

    # Create a dedicated formatted sheet for each Markdown table
    for t_idx, tbl in enumerate(tables, 1):
        tws = wb.create_sheet(title=f"Table_{t_idx}")
        tws.append([_strip_inline_md(h) for h in tbl["headers"]])
        for cell in tws[1]:
            cell.font = Font(bold=True, color="FFFFFF")
            cell.fill = PatternFill("solid", fgColor="1E3A5F")
            cell.alignment = Alignment(horizontal="center", vertical="center")
        for row in tbl["rows"]:
            parsed_row: list[Any] = []
            for v in row:
                sv = _strip_inline_md(v)
                try:
                    parsed_row.append(float(sv))
                except ValueError:
                    parsed_row.append(sv)
            tws.append(parsed_row)
        for col in tws.columns:
            max_len = max((len(str(c.value or "")) for c in col), default=10)
            tws.column_dimensions[col[0].column_letter].width = min(max(max_len + 4, 12), 45)

    buf = io.BytesIO()
    wb.save(buf)
    return buf.getvalue()


def _build_pptx_bytes(title: str, markdown: str, author: str = "STARK BioGen", subtitle: str = "") -> bytes:
    from pptx import Presentation
    from pptx.dml.color import RGBColor
    from pptx.util import Inches, Pt

    prs = Presentation()
    prs.slide_width = Inches(13.333)
    prs.slide_height = Inches(7.5)

    # Cover slide
    cover = prs.slides.add_slide(prs.slide_layouts[6])
    bg = cover.background.fill
    bg.solid()
    bg.fore_color.rgb = RGBColor(0x1B, 0x1A, 0x19)
    tb = cover.shapes.add_textbox(Inches(0.9), Inches(2.2), Inches(11.5), Inches(2.2))
    tf = tb.text_frame
    tf.word_wrap = True
    p = tf.paragraphs[0]
    p.text = title
    p.font.size = Pt(38)
    p.font.bold = True
    p.font.color.rgb = RGBColor(0xEC, 0xEA, 0xE5)
    p2 = tf.add_paragraph()
    p2.text = subtitle or f"Generated by {author} · {datetime.now(timezone.utc).strftime('%Y-%m-%d')}"
    p2.font.size = Pt(16)
    p2.font.color.rgb = RGBColor(0xDA, 0x77, 0x56)

    # Group blocks into slides by heading
    blocks = _parse_markdown_blocks(markdown)
    sections: list[dict[str, Any]] = []
    cur: dict[str, Any] = {"heading": "Overview", "bullets": [], "table": None}
    for b in blocks:
        if b["type"] == "heading":
            if cur["bullets"] or cur["table"]:
                sections.append(cur)
            cur = {"heading": _strip_inline_md(b["text"]), "bullets": [], "table": None}
        elif b["type"] == "paragraph":
            cur["bullets"].append(_strip_inline_md(b["text"]))
        elif b["type"] == "list":
            cur["bullets"].extend(_strip_inline_md(it) for it in b["items"])
        elif b["type"] == "quote":
            cur["bullets"].append(_strip_inline_md(b["text"]))
        elif b["type"] == "table" and cur["table"] is None:
            cur["table"] = b
    if cur["bullets"] or cur["table"]:
        sections.append(cur)

    for sec in sections[:12]:
        slide = prs.slides.add_slide(prs.slide_layouts[6])
        sbg = slide.background.fill
        sbg.solid()
        sbg.fore_color.rgb = RGBColor(0xFA, 0xFA, 0xF8)

        htb = slide.shapes.add_textbox(Inches(0.75), Inches(0.55), Inches(11.8), Inches(0.8))
        hp = htb.text_frame.paragraphs[0]
        hp.text = sec["heading"]
        hp.font.size = Pt(26)
        hp.font.bold = True
        hp.font.color.rgb = RGBColor(0x1E, 0x3A, 0x5F)

        if sec["table"]:
            tbl_b = sec["table"]
            rows_cnt = min(len(tbl_b["rows"]) + 1, 9)
            cols_cnt = min(len(tbl_b["headers"]), 6)
            shape = slide.shapes.add_table(rows_cnt, cols_cnt, Inches(0.75), Inches(1.6), Inches(11.8), Inches(4.8))
            t = shape.table
            for c_i in range(cols_cnt):
                cell = t.cell(0, c_i)
                cell.text = _strip_inline_md(tbl_b["headers"][c_i])
                cell.fill.solid()
                cell.fill.fore_color.rgb = RGBColor(0x1E, 0x3A, 0x5F)
                for p in cell.text_frame.paragraphs:
                    p.font.size = Pt(12)
                    p.font.bold = True
                    p.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
            for r_i in range(rows_cnt - 1):
                for c_i in range(cols_cnt):
                    cell = t.cell(r_i + 1, c_i)
                    cell.text = _strip_inline_md(tbl_b["rows"][r_i][c_i])
                    for p in cell.text_frame.paragraphs:
                        p.font.size = Pt(11)
        else:
            btb = slide.shapes.add_textbox(Inches(0.8), Inches(1.55), Inches(11.7), Inches(5.2))
            btf = btb.text_frame
            btf.word_wrap = True
            for idx, line in enumerate(sec["bullets"][:8]):
                bp = btf.paragraphs[0] if idx == 0 else btf.add_paragraph()
                bp.text = f"• {line[:220]}"
                bp.font.size = Pt(16)
                bp.space_after = Pt(10)
                bp.font.color.rgb = RGBColor(0x1F, 0x29, 0x37)

    buf = io.BytesIO()
    prs.save(buf)
    return buf.getvalue()


def _build_html_bytes(title: str, markdown: str, author: str = "STARK BioGen") -> bytes:
    blocks = _parse_markdown_blocks(markdown)
    parts: list[str] = []
    for b in blocks:
        if b["type"] == "heading":
            parts.append(f"<h{b['level']}>{html.escape(_strip_inline_md(b['text']))}</h{b['level']}>")
        elif b["type"] == "paragraph":
            parts.append(f"<p>{html.escape(_strip_inline_md(b['text']))}</p>")
        elif b["type"] == "list":
            tag = "ol" if b.get("ordered") else "ul"
            lis = "".join(f"<li>{html.escape(_strip_inline_md(it))}</li>" for it in b["items"])
            parts.append(f"<{tag}>{lis}</{tag}>")
        elif b["type"] == "quote":
            parts.append(f"<blockquote>{html.escape(_strip_inline_md(b['text']))}</blockquote>")
        elif b["type"] == "code":
            parts.append(f"<pre><code>{html.escape(b['content'])}</code></pre>")
        elif b["type"] == "table":
            ths = "".join(f"<th>{html.escape(_strip_inline_md(h))}</th>" for h in b["headers"])
            trs = "".join("<tr>" + "".join(f"<td>{html.escape(_strip_inline_md(c))}</td>" for c in r) + "</tr>" for r in b["rows"])
            parts.append(f"<table><thead><tr>{ths}</tr></thead><tbody>{trs}</tbody></table>")
    doc_html = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>{html.escape(title)}</title>
<style>body{{font-family:Georgia,serif;max-width:820px;margin:40px auto;padding:0 24px;color:#1f2937;line-height:1.7;background:#faf9f6}}
h1,h2,h3{{color:#1e3a5f}}pre{{background:#1b1a19;color:#eceae5;padding:14px;border-radius:8px;overflow:auto}}
table{{border-collapse:collapse;width:100%;margin:16px 0}}th,td{{border:1px solid #d1d5db;padding:8px 10px;text-align:left}}
th{{background:#1e3a5f;color:#fff}}blockquote{{border-left:3px solid #da7756;margin:12px 0;padding-left:14px;color:#4b5563}}</style>
</head><body><h1>{html.escape(title)}</h1><p style="color:#6b7280;font-size:13px">Generated by {html.escape(author)}</p>{''.join(parts)}</body></html>"""
    return doc_html.encode("utf-8")


MIME_MAP = {
    "docx": "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "pdf": "application/pdf",
    "xlsx": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "pptx": "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "html": "text/html; charset=utf-8",
    "md": "text/markdown; charset=utf-8",
}


def generate_document(
    title: str,
    markdown: str,
    fmt: str = "docx",
    author: str = "STARK BioGen",
    subtitle: str = "",
) -> dict[str, Any]:
    """Generate a real downloadable document in the requested format and return metadata."""
    ext = (fmt or "docx").strip().lower().lstrip(".")
    if ext not in MIME_MAP:
        raise ValueError(f"Unsupported format '{ext}'. Supported: {', '.join(MIME_MAP)}")

    ts = datetime.now(timezone.utc).strftime("%Y%m%d_%H%M%S")
    filename = f"{_slug(title)}_{ts}.{ext}"
    out_path = DOCS_DIR / filename

    if ext == "docx":
        raw = _build_docx_bytes(title, markdown, author=author, subtitle=subtitle)
    elif ext == "pdf":
        raw = _build_pdf_bytes(title, markdown, author=author, subtitle=subtitle)
    elif ext == "xlsx":
        raw = _build_xlsx_bytes(title, markdown, author=author)
    elif ext == "pptx":
        raw = _build_pptx_bytes(title, markdown, author=author, subtitle=subtitle)
    elif ext == "html":
        raw = _build_html_bytes(title, markdown, author=author)
    else:
        raw = f"# {title}\n\n{markdown}".encode("utf-8")

    out_path.write_bytes(raw)
    return {
        "filename": filename,
        "title": title,
        "format": ext,
        "mime_type": MIME_MAP[ext],
        "size_bytes": len(raw),
        "download_url": f"/api/documents/download/{filename}",
        "created_at": datetime.now(timezone.utc).isoformat(),
    }


def list_generated_documents() -> list[dict[str, Any]]:
    items: list[dict[str, Any]] = []
    for p in sorted(DOCS_DIR.glob("*"), key=lambda x: x.stat().st_mtime, reverse=True):
        if p.is_file():
            ext = p.suffix.lstrip(".").lower()
            items.append(
                {
                    "filename": p.name,
                    "format": ext,
                    "size_bytes": p.stat().st_size,
                    "download_url": f"/api/documents/download/{p.name}",
                }
            )
    return items[:50]
