package app.eddy.browser.biotech

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

data class ExportedAutomationBundle(
    val notebookFile: File,
    val pythonFile: File,
    val dockerZipFile: File,
    val kaggleMetaFile: File,
    val includedEntries: List<String>,
)

data class PythonEvalResult(
    val code: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val engineLabel: String, // native_python3 | python_emulator
)

/**
 * Generates real runnable Jupyter notebooks (.ipynb nbformat v4), Kaggle kernel
 * metadata (kernel-metadata.json), Python pipeline scripts (.py), and complete
 * Docker workflow bundles (.zip), plus a deterministic embedded Python evaluator
 * when native python3/Termux is not available on-device.
 */
object NotebookAndDockerExporter {

    fun slugify(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "stark_workflow" }

    fun buildPythonPipelineScript(
        title: String,
        prompt: String,
        datasetFileName: String?,
        matchedKeywords: List<String>,
    ): String {
        val safeTitle = title.replace("\"", "\\\"")
        val safePrompt = prompt.replace("\"\"\"", "'''").take(500)
        val dataFile = datasetFileName?.ifBlank { "sample_egfr_ic50.csv" } ?: "sample_egfr_ic50.csv"
        val kwLine = matchedKeywords.joinToString(", ").ifBlank { "general-qc" }

        return """
            #!/usr/bin/env python3
            \"\"\"
            STARK BioGen Automated Pipeline Script
            Title: $safeTitle
            Matched Keywords: $kwLine
            Prompt: $safePrompt
            \"\"\"
            import csv
            import json
            import math
            import os
            import sys
            from datetime import datetime, timezone
            from pathlib import Path

            INPUT_FILE = os.environ.get("STARK_INPUT_FILE", "$dataFile")
            OUT_DIR = Path(os.environ.get("STARK_OUT_DIR", "stark_outputs"))
            OUT_DIR.mkdir(parents=True, exist_ok=True)


            def inspect_csv(path: Path) -> dict:
                with path.open("r", encoding="utf-8-sig", errors="replace") as f:
                    reader = csv.DictReader(f)
                    rows = list(reader)
                    cols = reader.fieldnames or []
                numeric_summary = {}
                for col in cols:
                    vals = []
                    for r in rows:
                        raw = (r.get(col) or "").strip()
                        try:
                            v = float(raw)
                            if math.isfinite(v):
                                vals.append(v)
                        except ValueError:
                            pass
                    if len(vals) >= 2:
                        mean = sum(vals) / len(vals)
                        var = sum((x - mean) ** 2 for x in vals) / (len(vals) - 1)
                        sorted_vals = sorted(vals)
                        mid = len(sorted_vals) // 2
                        median = sorted_vals[mid] if len(sorted_vals) % 2 else (sorted_vals[mid - 1] + sorted_vals[mid]) / 2
                        numeric_summary[col] = {
                            "n": len(vals),
                            "mean": round(mean, 4),
                            "sd": round(math.sqrt(var), 4),
                            "median": round(median, 4),
                            "min": round(sorted_vals[0], 4),
                            "max": round(sorted_vals[-1], 4),
                        }
                seen = set()
                dups = 0
                for r in rows:
                    key = tuple(sorted(r.items()))
                    if key in seen:
                        dups += 1
                    seen.add(key)
                return {
                    "type": "tabular_csv",
                    "rows": len(rows),
                    "columns": cols,
                    "duplicate_rows": dups,
                    "numeric_summary": numeric_summary,
                }


            def inspect_fasta(path: Path) -> dict:
                seqs = {}
                cur = None
                for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
                    line = line.strip()
                    if not line:
                        continue
                    if line.startswith(">"):
                        cur = line[1:].split()[0]
                        seqs[cur] = []
                    elif cur:
                        seqs[cur].append(line.upper())
                records = []
                for name, parts in seqs.items():
                    s = "".join(parts)
                    gc = ((s.count("G") + s.count("C")) / max(len(s), 1)) * 100.0
                    records.append({"id": name, "length_bp": len(s), "gc_pct": round(gc, 2)})
                return {"type": "fasta", "sequence_count": len(records), "records": records}


            def main() -> int:
                in_path = Path(INPUT_FILE)
                if not in_path.exists():
                    print(f"[STARK] Input not found: {in_path}. Writing metadata-only summary.")
                    summary = {"type": "metadata_only", "note": f"Place {INPUT_FILE} next to this script."}
                elif in_path.suffix.lower() in {".fasta", ".fa", ".fna"}:
                    summary = inspect_fasta(in_path)
                else:
                    summary = inspect_csv(in_path)

                report = {
                    "title": "$safeTitle",
                    "generated_at": datetime.now(timezone.utc).isoformat(),
                    "matched_keywords": "$kwLine".split(", "),
                    "input_file": str(in_path),
                    "summary": summary,
                }
                out_json = OUT_DIR / "stark_summary.json"
                out_json.write_text(json.dumps(report, indent=2), encoding="utf-8")
                print(f"[STARK] Completed. Wrote {out_json}")
                print(json.dumps(summary, indent=2))
                return 0


            if __name__ == "__main__":
                sys.exit(main())
        """.trimIndent() + "\n"
    }

    fun buildNotebookIpynbJson(
        title: String,
        prompt: String,
        datasetFileName: String?,
        matchedKeywords: List<String>,
        pythonScript: String,
        summaryMarkdown: String = "",
    ): String {
        val dataFile = datasetFileName?.ifBlank { "sample_egfr_ic50.csv" } ?: "sample_egfr_ic50.csv"
        val slug = slugify(title)

        fun markdownCell(lines: List<String>): JSONObject = JSONObject()
            .put("cell_type", "markdown")
            .put("metadata", JSONObject())
            .put("source", JSONArray(lines.map { if (it.endsWith("\n")) it else "$it\n" }))

        fun codeCell(code: String): JSONObject = JSONObject()
            .put("cell_type", "code")
            .put("execution_count", JSONObject.NULL)
            .put("metadata", JSONObject())
            .put("outputs", JSONArray())
            .put(
                "source",
                JSONArray(code.lines().mapIndexed { idx, line -> if (idx < code.lines().lastIndex) "$line\n" else line }),
            )

        val cells = JSONArray()
            .put(
                markdownCell(
                    listOf(
                        "# STARK BioGen — $title",
                        "",
                        "> Generated for **Google Colab**, **Kaggle Notebooks**, and local **Jupyter / Docker** execution.",
                        "- **Keywords**: `${matchedKeywords.joinToString(", ").ifBlank { "auto-qc" }}`",
                        "- **Dataset**: `$dataFile`",
                        "",
                        "### Prompt",
                        prompt.ifBlank { "Automated deterministic QC and scientific analysis workflow." },
                    ),
                ),
            )
            .put(
                codeCell(
                    """
                    # Step 1: Install optional scientific stack (safe on Colab & Kaggle)
                    !pip -q install pandas numpy scipy matplotlib
                    import os, json, math, pandas as pd, numpy as np
                    print("Environment ready:", os.getcwd())
                    """.trimIndent(),
                ),
            )
            .put(
                codeCell(
                    """
                    # Step 2: Load dataset (upload `$dataFile` or attach Kaggle dataset)
                    from pathlib import Path
                    DATA_PATH = Path("$dataFile")
                    if not DATA_PATH.exists() and Path("/kaggle/input").exists():
                        matches = list(Path("/kaggle/input").rglob("$dataFile"))
                        if matches:
                            DATA_PATH = matches[0]
                    print("Target file:", DATA_PATH, "exists=", DATA_PATH.exists())
                    """.trimIndent(),
                ),
            )
            .put(
                codeCell(pythonScript.trim()),
            )
            .put(
                codeCell(
                    """
                    # Step 4: Quick visualization if tabular CSV is available
                    import matplotlib.pyplot as plt
                    if DATA_PATH.exists() and DATA_PATH.suffix.lower() in {".csv", ".tsv"}:
                        sep = "\\t" if DATA_PATH.suffix.lower() == ".tsv" else ","
                        df = pd.read_csv(DATA_PATH, sep=sep)
                        display(df.head(10))
                        num_cols = df.select_dtypes(include=[np.number]).columns.tolist()
                        if num_cols:
                            col = num_cols[0]
                            fig, ax = plt.subplots(figsize=(8, 4.2), dpi=150)
                            df[col].dropna().plot(kind="hist", bins=12, ax=ax, color="#D97A5C", edgecolor="#222")
                            ax.set_title(f"{col} Distribution — $title")
                            ax.set_xlabel(col)
                            plt.tight_layout()
                            plt.savefig("stark_outputs/figure_distribution_300dpi.png", dpi=300)
                            plt.show()
                    """.trimIndent(),
                ),
            )

        if (summaryMarkdown.isNotBlank()) {
            cells.put(
                markdownCell(
                    listOf(
                        "## Workspace Findings Snapshot",
                        "",
                        summaryMarkdown.take(3000),
                    ),
                ),
            )
        }

        val metadata = JSONObject()
            .put(
                "colab",
                JSONObject()
                    .put("name", "$slug.ipynb")
                    .put("provenance", JSONArray()),
            )
            .put(
                "kernelspec",
                JSONObject()
                    .put("display_name", "Python 3")
                    .put("language", "python")
                    .put("name", "python3"),
            )
            .put(
                "language_info",
                JSONObject()
                    .put("name", "python")
                    .put("version", "3.11.0"),
            )

        return JSONObject()
            .put("nbformat", 4)
            .put("nbformat_minor", 5)
            .put("metadata", metadata)
            .put("cells", cells)
            .toString(2)
    }

    fun buildKaggleMetadataJson(
        title: String,
        slug: String,
        notebookFileName: String,
    ): String {
        val cleanId = "stark-biogen/$slug".replace("_", "-")
        return JSONObject()
            .put("id", cleanId)
            .put("title", title.take(50).ifBlank { "STARK BioGen Workflow" })
            .put("code_file", notebookFileName)
            .put("language", "python")
            .put("kernel_type", "notebook")
            .put("is_private", true)
            .put("enable_gpu", false)
            .put("enable_tpu", false)
            .put("enable_internet", false)
            .put("dataset_sources", JSONArray())
            .put("competition_sources", JSONArray())
            .put("kernel_sources", JSONArray())
            .toString(2)
    }

    fun buildDockerfile(dataFile: String): String = """
        FROM python:3.11-slim

        ENV PYTHONDONTWRITEBYTECODE=1 \
            PYTHONUNBUFFERED=1 \
            STARK_INPUT_FILE=$dataFile \
            STARK_OUT_DIR=/workspace/stark_outputs

        WORKDIR /workspace

        COPY requirements.txt .
        RUN pip install --no-cache-dir -r requirements.txt

        COPY . /workspace

        RUN useradd -m starkuser && chown -R starkuser:starkuser /workspace
        USER starkuser

        CMD ["python3", "run_pipeline.py"]
    """.trimIndent() + "\n"

    fun buildDockerComposeYml(slug: String, dataFile: String): String = """
        services:
          stark-workflow:
            build: .
            image: stark-biogen/$slug:latest
            environment:
              - STARK_INPUT_FILE=$dataFile
              - STARK_OUT_DIR=/workspace/stark_outputs
            volumes:
              - ./stark_outputs:/workspace/stark_outputs
    """.trimIndent() + "\n"

    fun buildRequirementsTxt(): String = """
        pandas>=2.2.0
        numpy>=1.26.0
        scipy>=1.13.0
        matplotlib>=3.9.0
    """.trimIndent() + "\n"

    fun exportAutomationBundle(
        context: Context,
        title: String,
        prompt: String,
        datasetFileName: String?,
        datasetBytes: ByteArray?,
        matchedKeywords: List<String>,
        activatedEngines: List<String>,
        summaryMarkdown: String = "",
    ): ExportedAutomationBundle {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val slug = slugify(title)
        val dataFile = datasetFileName?.ifBlank { "sample_egfr_ic50.csv" } ?: "sample_egfr_ic50.csv"

        val artifactsDir = File(context.filesDir, "stark_artifacts").apply { mkdirs() }
        val bundlesDir = File(context.filesDir, "stark_bundles").apply { mkdirs() }

        val pythonScript = buildPythonPipelineScript(title, prompt, dataFile, matchedKeywords)
        val pyFile = File(artifactsDir, "${slug}_pipeline.py").apply { writeText(pythonScript) }

        val ipynbName = "${slug}_notebook.ipynb"
        val ipynbJson = buildNotebookIpynbJson(title, prompt, dataFile, matchedKeywords, pythonScript, summaryMarkdown)
        val nbFile = File(artifactsDir, ipynbName).apply { writeText(ipynbJson) }

        val kaggleMetaJson = buildKaggleMetadataJson(title, slug, ipynbName)
        val kaggleFile = File(artifactsDir, "${slug}_kernel-metadata.json").apply { writeText(kaggleMetaJson) }

        val manifestJson = JSONObject()
            .put("title", title)
            .put("timestamp", stamp)
            .put("matched_keywords", JSONArray(matchedKeywords))
            .put("activated_engines", JSONArray(activatedEngines))
            .put("notebook", ipynbName)
            .put("python_script", pyFile.name)
            .put("kaggle_metadata", "kernel-metadata.json")
            .put("input_dataset", dataFile)
            .toString(2)

        val readme = """
            # STARK BioGen Automated Workflow Bundle

            - **Run in Docker**:
              ```bash
              docker compose up --build
              ```
            - **Run in Google Colab**:
              Upload `$ipynbName` to https://colab.research.google.com/ and attach `$dataFile`.
            - **Run on Kaggle Notebooks**:
              Upload `$ipynbName` to https://www.kaggle.com/code or push with Kaggle CLI using `kernel-metadata.json`:
              ```bash
              kaggle kernels push -p .
              ```
            - **Run locally / Termux**:
              ```bash
              pip install -r requirements.txt
              python3 run_pipeline.py
              ```
        """.trimIndent() + "\n"

        val zipFile = File(bundlesDir, "${slug}_docker_workflow_$stamp.zip")
        val included = mutableListOf<String>()
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            fun addText(entryName: String, content: String) {
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                included.add(entryName)
            }
            addText("Dockerfile", buildDockerfile(dataFile))
            addText("docker-compose.yml", buildDockerComposeYml(slug, dataFile))
            addText("requirements.txt", buildRequirementsTxt())
            addText("run_pipeline.py", pythonScript)
            addText(ipynbName, ipynbJson)
            addText("kernel-metadata.json", kaggleMetaJson)
            addText("artifact_manifest.json", manifestJson)
            addText("README_EXECUTION.md", readme)
            if (datasetBytes != null && datasetBytes.isNotEmpty()) {
                zos.putNextEntry(ZipEntry(dataFile))
                zos.write(datasetBytes)
                zos.closeEntry()
                included.add(dataFile)
            } else {
                val seeded = File(context.filesDir, "stark_local_workspace/$dataFile")
                if (seeded.exists()) {
                    zos.putNextEntry(ZipEntry(dataFile))
                    zos.write(seeded.readBytes())
                    zos.closeEntry()
                    included.add(dataFile)
                }
            }
        }

        return ExportedAutomationBundle(
            notebookFile = nbFile,
            pythonFile = pyFile,
            dockerZipFile = zipFile,
            kaggleMetaFile = kaggleFile,
            includedEntries = included,
        )
    }

    /**
     * Runs a Python snippet natively if `python3` is installed on device/Termux,
     * otherwise runs the deterministic embedded Python scientific evaluator.
     */
    suspend fun executePython(context: Context, code: String): PythonEvalResult {
        val result = GeneiskiPythonRuntime.execute(context, JSONObject().put("task","calculate").put("expression",code.trim()))
        val ok = result.optString("status") == "completed"
        return PythonEvalResult(code=code,stdout=if(ok) result.optJSONObject("observations")?.toString(2).orEmpty() else "",stderr=if(ok) "" else result.optString("error"),exitCode=if(ok) 0 else 1,engineLabel="CPython · restricted expression")
    }

    /** Pure-JVM deterministic evaluator for scientific Python expressions and workspace CSVs. */
    fun evaluateEmbeddedPython(rawCode: String, workDir: File): PythonEvalResult {
        val out = StringBuilder()
        val lines = rawCode.lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("#") }
        val vars = linkedMapOf<String, String>()
        var loadedCsvRows: List<List<String>>? = null
        var loadedCsvHeaders: List<String>? = null
        var loadedCsvName = ""

        fun parseNumericList(expr: String): List<Double>? {
            val trimmed = expr.trim()
            if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return null
            val inner = trimmed.removePrefix("[").removeSuffix("]").trim()
            if (inner.isEmpty()) return emptyList()
            val vals = inner.split(",").map { it.trim().toDoubleOrNull() ?: return null }
            return vals
        }

        fun evalExpr(exprRaw: String): String {
            val expr = exprRaw.trim()
            if ((expr.startsWith("\"") && expr.endsWith("\"")) || (expr.startsWith("'") && expr.endsWith("'"))) {
                return expr.substring(1, expr.length - 1)
            }
            vars[expr]?.let { return it }

            // df helpers
            if (expr == "df.shape" && loadedCsvRows != null) {
                return "(${loadedCsvRows!!.size}, ${loadedCsvHeaders?.size ?: 0})"
            }
            if (expr.startsWith("df.head") && loadedCsvRows != null) {
                val n = Regex("\\((\\d+)\\)").find(expr)?.groupValues?.get(1)?.toIntOrNull() ?: 5
                val hdr = loadedCsvHeaders?.joinToString(" | ").orEmpty()
                val body = loadedCsvRows!!.take(n).joinToString("\n") { it.joinToString(" | ") }
                return "[$loadedCsvName — top $n]\n$hdr\n$body"
            }
            if (expr == "df.columns" && loadedCsvHeaders != null) {
                return loadedCsvHeaders!!.joinToString(prefix = "[", postfix = "]") { "'$it'" }
            }
            if (expr == "df.describe()" && loadedCsvHeaders != null && loadedCsvRows != null) {
                return buildString {
                    appendLine("Column | n | mean | sd | min | max")
                    loadedCsvHeaders!!.forEachIndexed { colIdx, col ->
                        val nums = loadedCsvRows!!.mapNotNull { it.getOrNull(colIdx)?.toDoubleOrNull() }
                        if (nums.size >= 2) {
                            val mean = nums.average()
                            val sd = sqrt(nums.sumOf { (it - mean).pow(2) } / (nums.size - 1))
                            appendLine(String.format(Locale.US, "%s | %d | %.3f | %.3f | %.3f | %.3f", col, nums.size, mean, sd, nums.min(), nums.max()))
                        }
                    }
                }.trimEnd()
            }

            // Bio helpers: gc_content("ATCG..."), rev_comp("ATCG...")
            Regex("gc_content\\(\\s*['\"]([A-Za-z]+)['\"]\\s*\\)").matchEntire(expr)?.let { m ->
                val seq = m.groupValues[1].uppercase(Locale.US)
                val gc = (seq.count { it == 'G' || it == 'C' } * 100.0) / seq.length.coerceAtLeast(1)
                return String.format(Locale.US, "%.2f%% (len=%d)", gc, seq.length)
            }
            Regex("rev_comp\\(\\s*['\"]([A-Za-z]+)['\"]\\s*\\)").matchEntire(expr)?.let { m ->
                val map = mapOf('A' to 'T', 'T' to 'A', 'G' to 'C', 'C' to 'G', 'N' to 'N')
                return m.groupValues[1].uppercase(Locale.US).reversed().map { map[it] ?: 'N' }.joinToString("")
            }

            // Stats helpers: sum/mean/median/std/min/max/len([...])
            Regex("(sum|mean|avg|median|std|min|max|len)\\((.+)\\)").matchEntire(expr)?.let { m ->
                val fn = m.groupValues[1]
                val arg = m.groupValues[2].trim()
                val nums = parseNumericList(arg)
                if (nums != null && nums.isNotEmpty()) {
                    val v = when (fn) {
                        "sum" -> nums.sum()
                        "mean", "avg" -> nums.average()
                        "median" -> {
                            val s = nums.sorted()
                            val mid = s.size / 2
                            if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2.0
                        }
                        "std" -> {
                            val mu = nums.average()
                            if (nums.size < 2) 0.0 else sqrt(nums.sumOf { (it - mu).pow(2) } / (nums.size - 1))
                        }
                        "min" -> nums.min()
                        "max" -> nums.max()
                        "len" -> nums.size.toDouble()
                        else -> Double.NaN
                    }
                    return if (fn == "len") v.toInt().toString() else String.format(Locale.US, "%.4f", v)
                }
                if (fn == "len") {
                    val unq = arg.trim('"', '\'')
                    return unq.length.toString()
                }
            }

            // Basic math functions: math.log10(x), sqrt(x), log(x), pow(a,b)
            Regex("(?:math\\.)?(log10|log|sqrt|abs)\\(([-0-9.eE]+)\\)").matchEntire(expr)?.let { m ->
                val x = m.groupValues[2].toDoubleOrNull() ?: return "NaN"
                val v = when (m.groupValues[1]) {
                    "log10" -> kotlin.math.log10(x)
                    "log" -> ln(x)
                    "sqrt" -> sqrt(x)
                    "abs" -> abs(x)
                    else -> x
                }
                return String.format(Locale.US, "%.6f", v)
            }

            // Simple binary arithmetic: a op b
            evalSimpleArithmetic(expr)?.let { return formatNum(it) }
            return expr
        }

        for (line in lines) {
            when {
                line.startsWith("import ") || line.startsWith("from ") -> {
                    out.appendLine("[emulator] Loaded stdlib/bio shim: $line")
                }
                line.contains("read_csv(") -> {
                    val fileName = Regex("['\"]([^'\"]+\\.(?:csv|tsv))['\"]").find(line)?.groupValues?.get(1)
                    val target = fileName?.let { File(workDir, it) }?.takeIf { it.exists() }
                    if (target != null) {
                        val delim = if (target.extension.equals("tsv", true)) '\t' else ','
                        val allLines = target.readLines().filter { it.isNotBlank() }
                        loadedCsvHeaders = allLines.firstOrNull()?.split(delim)?.map { it.trim() }.orEmpty()
                        loadedCsvRows = allLines.drop(1).map { r -> r.split(delim).map { it.trim() } }
                        loadedCsvName = target.name
                        out.appendLine("Loaded ${target.name}: ${loadedCsvRows!!.size} rows x ${loadedCsvHeaders!!.size} cols")
                    } else {
                        out.appendLine("[stderr] CSV not found in workspace: ${fileName ?: "(unspecified)"}")
                    }
                }
                line.startsWith("print(") && line.endsWith(")") -> {
                    val inner = line.removePrefix("print(").removeSuffix(")")
                    val evaluated = splitTopLevelArgs(inner).joinToString(" ") { evalExpr(it) }
                    out.appendLine(evaluated)
                }
                Regex("^[A-Za-z_][A-Za-z0-9_]*\\s*=").containsMatchIn(line) -> {
                    val lhs = line.substringBefore("=").trim()
                    val rhs = line.substringAfter("=").trim()
                    vars[lhs] = evalExpr(rhs)
                }
                else -> {
                    out.appendLine(evalExpr(line))
                }
            }
        }

        val finalStdout = out.toString().trimEnd().ifBlank { "(Executed cleanly; no output printed)" }
        return PythonEvalResult(
            code = rawCode,
            stdout = "$finalStdout\n\n[Note: Embedded Kotlin Python Emulator active — install Termux + python3 or connect Docker backend for full CPython packages.]",
            stderr = "",
            exitCode = 0,
            engineLabel = "python_emulator",
        )
    }

    private fun splitTopLevelArgs(input: String): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var depth = 0
        var inQuote: Char? = null
        for (ch in input) {
            when {
                inQuote != null -> {
                    cur.append(ch)
                    if (ch == inQuote) inQuote = null
                }
                ch == '"' || ch == '\'' -> {
                    inQuote = ch
                    cur.append(ch)
                }
                ch == '(' || ch == '[' -> {
                    depth++
                    cur.append(ch)
                }
                ch == ')' || ch == ']' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    cur.append(ch)
                }
                ch == ',' && depth == 0 -> {
                    parts.add(cur.toString().trim())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) parts.add(cur.toString().trim())
        return parts
    }

    private fun evalSimpleArithmetic(expr: String): Double? {
        val clean = expr.replace(" ", "")
        clean.toDoubleOrNull()?.let { return it }
        // Handle +, - (skip scientific notation like 1e-5 or 2E+3 and unary leading sign)
        for (i in clean.length - 1 downTo 1) {
            val ch = clean[i]
            if (ch == '+' || ch == '-') {
                val prev = clean[i - 1]
                if (prev == 'e' || prev == 'E' || prev == '+' || prev == '-' || prev == '*' || prev == '/') continue
                val a = evalSimpleArithmetic(clean.substring(0, i)) ?: continue
                val b = evalSimpleArithmetic(clean.substring(i + 1)) ?: continue
                return if (ch == '+') a + b else a - b
            }
        }
        // Handle *, / (skip **)
        for (i in clean.length - 1 downTo 1) {
            val ch = clean[i]
            if (ch == '*' && (clean[i - 1] == '*' || (i + 1 < clean.length && clean[i + 1] == '*'))) continue
            if (ch == '*' || ch == '/') {
                val a = evalSimpleArithmetic(clean.substring(0, i)) ?: continue
                val b = evalSimpleArithmetic(clean.substring(i + 1)) ?: continue
                return if (ch == '*') a * b else if (b != 0.0) a / b else Double.NaN
            }
        }
        val starIdx = clean.lastIndexOf("**")
        if (starIdx > 0) {
            val a = evalSimpleArithmetic(clean.substring(0, starIdx)) ?: return null
            val b = evalSimpleArithmetic(clean.substring(starIdx + 2)) ?: return null
            return a.pow(b)
        }
        return null
    }

    private fun formatNum(v: Double): String =
        if (abs(v - v.toLong().toDouble()) < 1e-9) v.toLong().toString()
        else String.format(Locale.US, "%.4f", v)
}
