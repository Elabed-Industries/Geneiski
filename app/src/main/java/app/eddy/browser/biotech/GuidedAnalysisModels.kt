package app.eddy.browser.biotech

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ColumnProfileV1(
    val index: Int,
    val name: String,
    val nonempty: Int,
    val nNumeric: Int,
    val nMissing: Int,
    val nLevels: Int,
    val allNonnegativeIntegers: Boolean,
    val fullyNumeric: Boolean,
)

data class TwoGroupHint(
    val outcome: String,
    val group: String,
    val groupA: String,
    val groupB: String,
)

data class DatasetProfileV1(
    val schemaVersion: String = "dataset_profile_v1",
    val kind: String,
    val summary: String,
    val rows: Int,
    val columns: List<ColumnProfileV1>,
    val localActions: List<String>,
    val questions: List<String>,
    val twoGroupHint: TwoGroupHint?,
    val limitations: List<String>,
    val fingerprintJson: String,
    val inputSha256: String,
)

data class AnalysisPlanV1(
    val action: String,
    val rationale: String,
    val source: String,
    val advisorStatus: String? = null,
)

data class GuidedAnalysisState(
    val isOpen: Boolean = false,
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val error: String? = null,
    val attachment: AttachedDataset? = null,
    val profile: DatasetProfileV1? = null,
    val plan: AnalysisPlanV1? = null,
    val design: String = "describe",
    val outcome: String = "",
    val group: String = "",
    val groupA: String = "",
    val groupB: String = "",
    val pairId: String = "",
    val allowMistralDraft: Boolean = false,
    val lastZipPath: String? = null,
    val lastEmlPath: String? = null,
    val lastRunSummary: String? = null,
    val showProfileDetails: Boolean = false,
)

data class GuidedArtifactBundle(
    val zipFile: File,
    val emlFile: File,
    val svgContent: String,
    val manuscriptMd: String,
    val chart: ChartArtifact,
    val modelStatus: String,
    val artifactFiles: List<Pair<String, File>>,
)

internal object GuidedAnalysisEngine {
    fun parseProfile(response: JSONObject): DatasetProfileV1 {
        val insp = response.getJSONObject("inspection")
        val colsArr = insp.getJSONArray("columns")
        val cols = (0 until colsArr.length()).map { i ->
            val c = colsArr.getJSONObject(i)
            ColumnProfileV1(
                index = c.optInt("index", i),
                name = c.getString("name"),
                nonempty = c.optInt("nonempty", 0),
                nNumeric = c.optInt("n_numeric", 0),
                nMissing = c.optInt("n_missing", 0),
                nLevels = c.optInt("n_levels", 0),
                allNonnegativeIntegers = c.optBoolean("all_nonnegative_integers", false),
                fullyNumeric = c.optBoolean("fully_numeric", false),
            )
        }
        val actionsArr = insp.optJSONArray("local_actions") ?: JSONArray()
        val actions = (0 until actionsArr.length()).map { actionsArr.getString(it) }
        val qArr = insp.optJSONArray("questions") ?: JSONArray()
        val questions = (0 until qArr.length()).map { qArr.getString(it) }
        val lArr = insp.optJSONArray("limitations") ?: JSONArray()
        val limitations = (0 until lArr.length()).map { lArr.getString(it) }
        val hintObj = insp.optJSONObject("two_group_hint")
        val hint = hintObj?.let {
            TwoGroupHint(
                outcome = it.optString("outcome"),
                group = it.optString("group"),
                groupA = it.optString("group_a"),
                groupB = it.optString("group_b"),
            )
        }
        val fp = response.optJSONObject("fingerprint")?.toString() ?: "{}"
        return DatasetProfileV1(
            schemaVersion = insp.optString("schema_version", "dataset_profile_v1"),
            kind = insp.optString("kind", "unclassified_table"),
            summary = insp.optString("summary"),
            rows = insp.optInt("rows", 0),
            columns = cols,
            localActions = actions,
            questions = questions,
            twoGroupHint = hint,
            limitations = limitations,
            fingerprintJson = fp,
            inputSha256 = response.optString("sha256"),
        )
    }

    fun localPlan(profile: DatasetProfileV1, status: String? = null): AnalysisPlanV1 {
        val action = if (profile.kind == "integer_matrix_candidate" || profile.kind == "continuous_matrix_candidate") {
            "matrix_qc"
        } else {
            "describe"
        }
        return AnalysisPlanV1(
            action = action,
            rationale = profile.summary,
            source = "Local rules",
            advisorStatus = status,
        )
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    private fun formulaSafeCsvCell(value: String): String {
        val trimmedStart = value.trimStart()
        val neutralized = if (
            trimmedStart.startsWith("=") || trimmedStart.startsWith("+") ||
            trimmedStart.startsWith("-") || trimmedStart.startsWith("@") ||
            value.startsWith("\t") || value.startsWith("\r")
        ) "'$value" else value
        return if (neutralized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else neutralized
    }

    fun buildFigureSvg(report: JSONObject): String {
        val bars = mutableListOf<Triple<String, Double, Double?>>()
        val groups = report.optJSONArray("groups")
        if (groups != null && groups.length() > 0) {
            for (i in 0 until groups.length()) {
                val g = groups.optJSONObject(i) ?: continue
                val m = g.optDouble("mean", Double.NaN)
                if (m.isFinite()) {
                    val sd = if (g.has("sd") && !g.isNull("sd")) g.optDouble("sd", Double.NaN).takeIf { it.isFinite() } else null
                    bars += Triple(g.optString("label", "G${i + 1}"), m, sd)
                }
            }
        } else {
            val cols = report.optJSONObject("profile")?.optJSONArray("columns")
            if (cols != null) {
                for (i in 0 until cols.length()) {
                    if (bars.size >= 6) break
                    val c = cols.optJSONObject(i) ?: continue
                    if (!c.has("mean") || c.isNull("mean")) continue
                    val m = c.optDouble("mean", Double.NaN)
                    if (m.isFinite()) {
                        val sd = if (c.has("sd") && !c.isNull("sd")) c.optDouble("sd", Double.NaN).takeIf { it.isFinite() } else null
                        bars += Triple(c.optString("name", "C${i + 1}"), m, sd)
                    }
                }
            }
        }
        if (bars.isEmpty()) {
            return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 680 160"><text x="24" y="88" font-family="sans-serif" fill="#293542">No numeric summary data to plot.</text></svg>"""
        }
        val loRaw = minOf(0.0, bars.minOf { it.second - (it.third ?: 0.0) })
        val hiRaw = maxOf(0.0, bars.maxOf { it.second + (it.third ?: 0.0) })
        val hi = if (hiRaw == loRaw) loRaw + 1.0 else hiRaw
        val lo = loRaw
        fun yPos(v: Double): Double = 278.0 - 218.0 * (v - lo) / (hi - lo)
        val zeroY = yPos(0.0)
        val dx = 540.0 / bars.size
        val title = if (groups != null && groups.length() > 0) "Group mean and sample SD" else "Column means and sample SD (units may differ)"
        val ticks = (0..4).joinToString("") { idx ->
            val v = lo + (hi - lo) * idx / 4.0
            val yy = yPos(v)
            val label = String.format(Locale.US, "%.4g", v)
            """<path d="M104 ${"%.1f".format(Locale.US, yy)}H650" stroke="#d5dfde"/><text x="98" y="${"%.1f".format(Locale.US, yy + 4)}" text-anchor="end">$label</text>"""
        }
        val shapes = bars.mapIndexed { idx, (name, m, sd) ->
            val cx = 112.0 + dx * idx + dx / 2.0
            val top = minOf(zeroY, yPos(m))
            val h = kotlin.math.abs(zeroY - yPos(m))
            val errPath = if (sd != null) {
                val yLo = yPos(m - sd)
                val yHi = yPos(m + sd)
                """<path d="M${"%.1f".format(Locale.US, cx)} ${"%.1f".format(Locale.US, yLo)}V${"%.1f".format(Locale.US, yHi)}m-6 0h12M${"%.1f".format(Locale.US, cx - 6)} ${"%.1f".format(Locale.US, yLo)}h12" stroke="#273944" fill="none"/>"""
            } else ""
            val safeLabel = escapeXml(name.take(20))
            """<rect x="${"%.1f".format(Locale.US, cx - 20)}" y="${"%.1f".format(Locale.US, top)}" width="40" height="${"%.1f".format(Locale.US, h)}" fill="#218077"/>$errPath<text x="${"%.1f".format(Locale.US, cx)}" y="304" text-anchor="middle">$safeLabel</text>"""
        }.joinToString("")
        return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 680 335" role="img" aria-label="${escapeXml(title)}"><rect width="680" height="335" fill="white"/><g font-family="sans-serif" font-size="14" fill="#233447"><text x="25" y="30" font-weight="700">${escapeXml(title)}</text>$ticks<path d="M104 ${"%.1f".format(Locale.US, zeroY)}H650" stroke="#536c74"/>$shapes</g></svg>"""
    }

    fun buildChartArtifact(report: JSONObject, fileName: String): ChartArtifact {
        val design = report.optString("design", "describe")
        val xs = JSONArray()
        val ys = JSONArray()
        val groups = report.optJSONArray("groups")
        val metric = buildString {
            val facts = report.optJSONObject("facts")
            if (facts != null && facts.has("p_value")) {
                append("p = ${String.format(Locale.US, "%.4g", facts.optDouble("p_value"))}")
                append(" · Δ = ${String.format(Locale.US, "%.4g", facts.optDouble("difference_a_minus_b"))}")
            } else if (facts != null && facts.has("feature_rows")) {
                append("${facts.optInt("feature_rows")} rows × ${facts.optInt("measurement_columns")} cols")
            } else if (facts != null && facts.has("rows")) {
                append("${facts.optInt("rows")} rows · ${facts.optInt("missing_cells", 0)} missing")
            }
        }
        if (groups != null && groups.length() > 0) {
            for (i in 0 until groups.length()) {
                val g = groups.optJSONObject(i) ?: continue
                xs.put(g.optString("label"))
                ys.put(g.optDouble("mean", 0.0))
            }
        } else {
            val cols = report.optJSONObject("profile")?.optJSONArray("columns")
            if (cols != null) {
                for (i in 0 until cols.length()) {
                    if (xs.length() >= 8) break
                    val c = cols.optJSONObject(i) ?: continue
                    if (c.has("mean") && !c.isNull("mean")) {
                        val m = c.optDouble("mean", Double.NaN)
                        if (m.isFinite()) {
                            xs.put(c.optString("name"))
                            ys.put(m)
                        }
                    }
                }
            }
        }
        val title = when (design) {
            "independent" -> "Welch t-test: $fileName"
            "paired" -> "Paired t-test: $fileName"
            "matrix_qc" -> "Matrix QC: $fileName"
            else -> "Table Profile: $fileName"
        }
        val trace = JSONObject().put("type", "bar").put("x", xs).put("y", ys).put("name", "Mean")
        val layout = JSONObject().put("title", title)
        val plotlyJson = JSONObject().put("data", JSONArray().put(trace)).put("layout", layout).toString()
        return ChartArtifact(
            title = title,
            subtitle = if (groups != null && groups.length() > 0) "Group means (local CPython)" else "Column means (units may differ)",
            plotlyJson = plotlyJson,
            summaryMetric = metric,
        )
    }

    fun formatReportMarkdown(
        fileName: String,
        report: JSONObject,
        modelNotes: Pair<String, String>?,
        modelStatus: String,
    ): String = buildString {
        val design = report.optString("design", "describe")
        appendLine("### Guided Analysis — `${design}`")
        appendLine("Input: **$fileName** · Runtime: Local CPython (offline math)")
        appendLine()
        appendLine(report.optString("method"))
        val facts = report.optJSONObject("facts")
        if (facts != null && facts.length() > 0) {
            appendLine()
            appendLine("| Metric | Value |")
            appendLine("| --- | --- |")
            val keys = facts.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = facts.opt(k)
                val formatted = if (v is Double || v is Float) {
                    String.format(Locale.US, "%.6g", (v as Number).toDouble())
                } else v.toString()
                appendLine("| ${k.replace('_', ' ')} | $formatted |")
            }
        }
        val warnings = report.optJSONArray("warnings")
        if (warnings != null && warnings.length() > 0) {
            appendLine()
            appendLine("**Limitations & checks**")
            for (i in 0 until warnings.length()) {
                appendLine("- ${warnings.optString(i)}")
            }
        }
        if (modelNotes != null) {
            appendLine()
            appendLine("**Discussion draft** *($modelStatus)*")
            appendLine(modelNotes.first)
            appendLine()
            appendLine("**Additional limitations**")
            appendLine("- ${modelNotes.second}")
        } else if (modelStatus != "not requested") {
            appendLine()
            appendLine("_Discussion draft: ${modelStatus}_")
        }
        appendLine()
        appendLine("_Artifacts exported locally (SVG figure, profile CSV, JSON provenance, Markdown/HTML manuscript, ZIP & unsent `.eml` draft)._")
    }

    fun exportBundle(
        context: Context,
        fileName: String,
        report: JSONObject,
        configJson: JSONObject,
        inputSha256: String,
        modelNotes: Pair<String, String>?,
        modelStatus: String,
    ): GuidedArtifactBundle {
        val runId = UUID.randomUUID().toString().take(8)
        val outDir = File(File(context.filesDir, "stark_artifacts"), "guided_$runId").apply { mkdirs() }
        val design = report.optString("design", "describe")

        val svg = buildFigureSvg(report)
        val svgFile = File(outDir, "figure.svg").apply { writeText(svg, Charsets.UTF_8) }

        val profileCols = listOf("name", "n_numeric", "n_missing", "mean", "sd", "matrix_total", "zero_fraction")
        val csvBuilder = StringBuilder().appendLine(profileCols.joinToString(","))
        val colsArr = report.optJSONObject("profile")?.optJSONArray("columns")
        if (colsArr != null) {
            for (i in 0 until colsArr.length()) {
                val c = colsArr.optJSONObject(i) ?: continue
                val line = profileCols.joinToString(",") { key ->
                    val raw = if (!c.has(key) || c.isNull(key)) "" else c.opt(key).toString()
                    if (key == "name") formulaSafeCsvCell(raw) else raw
                }
                csvBuilder.appendLine(line)
            }
        }
        val profileCsvFile = File(outDir, "profile.csv").apply { writeText(csvBuilder.toString(), Charsets.UTF_8) }

        val resultsJsonFile = File(outDir, "results.json").apply { writeText(report.toString(2), Charsets.UTF_8) }
        val designJsonFile = File(outDir, "design.json").apply { writeText(configJson.toString(2), Charsets.UTF_8) }
        val provenanceObj = JSONObject()
            .put("schema_version", "artifact_manifest_v1")
            .put("input_sha256", inputSha256)
            .put("design", design)
            .put("config", configJson)
            .put("isolation", "android_chaquopy_process")
            .put("model_draft", modelStatus)
            .put("raw_file_included", false)
        val provenanceFile = File(outDir, "provenance.json").apply { writeText(provenanceObj.toString(2), Charsets.UTF_8) }

        val factsMd = buildString {
            val facts = report.optJSONObject("facts")
            if (facts != null) {
                val keys = facts.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = facts.opt(k)
                    val s = if (v is Number && (v is Double || v is Float)) String.format(Locale.US, "%.6g", v.toDouble()) else v.toString()
                    appendLine("- ${k.replace('_', ' ')}: $s")
                }
            }
        }.trim()
        val eq = if (design == "independent" || design == "paired") {
            "\\Delta=\\bar{x}_A-\\bar{x}_B"
        } else {
            "\\bar{x}=\\frac{1}{n}\\sum_{i=1}^{n}x_i"
        }
        val mathMl = if (design == "independent" || design == "paired") {
            """<math xmlns="http://www.w3.org/1998/Math/MathML" display="block"><mi>Δ</mi><mo>=</mo><msub><mover><mi>x</mi><mo>¯</mo></mover><mi>A</mi></msub><mo>−</mo><msub><mover><mi>x</mi><mo>¯</mo></mover><mi>B</mi></msub></math>"""
        } else {
            """<math xmlns="http://www.w3.org/1998/Math/MathML" display="block"><mover><mi>x</mi><mo>¯</mo></mover><mo>=</mo><mfrac><mn>1</mn><mi>n</mi></mfrac><mo>∑</mo><msub><mi>x</mi><mi>i</mi></msub></math>"""
        }
        val discussion = modelNotes?.first ?: "Author to interpret the findings in the experimental context."
        val limits = buildString {
            val ws = report.optJSONArray("warnings")
            if (ws != null) for (i in 0 until ws.length()) appendLine("- ${ws.optString(i)}")
            if (modelNotes != null) appendLine("- ${modelNotes.second}")
        }.trim().ifBlank { "Check assumptions, independence, measurement design, and reproducibility." }

        val parts = linkedMapOf(
            "Abstract" to "Draft for author review. Add objective, experimental context, and verified conclusions.",
            "Introduction" to "Author to supply rationale and verified references.",
            "Methods" to "${report.optString("method")}\n\n$$\n$eq\n$$",
            "Results" to factsMd,
            "Discussion" to discussion,
            "Limitations" to limits,
            "Declarations" to "Author to supply funding, conflicts, ethics, and data availability.",
            "References" to "Not generated. Add verified references before submission.",
        )
        val manuscriptMd = "# Geneiski analysis draft\n\n" +
            parts.entries.joinToString("\n\n") { (k, v) -> "## $k\n$v" } +
            "\n\n![Analysis figure](figure.svg)\n"
        val mdFile = File(outDir, "manuscript.md").apply { writeText(manuscriptMd, Charsets.UTF_8) }

        val sectionsHtml = parts.entries.joinToString("") { (k, v) ->
            val body = if (k == "Methods") {
                "<p>${escapeXml(report.optString("method"))}</p>$mathMl<code>${escapeXml(eq)}</code>"
            } else {
                "<pre>${escapeXml(v)}</pre>"
            }
            "<section><h2>${escapeXml(k)}</h2>$body</section>"
        }
        val manuscriptHtml = """<!doctype html><meta charset="utf-8"><title>Geneiski research draft</title><style>body{font:17px system-ui;max-width:760px;margin:38px auto;padding:0 18px;color:#253b44}pre{white-space:pre-wrap;font:inherit}img{width:100%}section{margin:25px 0}</style><h1>Geneiski research draft</h1><p>Human review required.</p>$sectionsHtml<img src="figure.svg" alt="Analysis figure">"""
        val htmlFile = File(outDir, "manuscript.html").apply { writeText(manuscriptHtml, Charsets.UTF_8) }

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                listOf(svgFile, profileCsvFile, resultsJsonFile, designJsonFile, provenanceFile, mdFile, htmlFile).forEach { f ->
                    zos.putNextEntry(ZipEntry(f.name))
                    zos.write(f.readBytes())
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }
        val zipFile = File(outDir, "research_artifacts.zip").apply { writeBytes(zipBytes) }

        // Draft .eml with NO To: recipient and manual share only.
        val boundary = "geneiski_${runId}_mime"
        val b64Zip = Base64.getMimeEncoder(76, "\r\n".toByteArray(Charsets.US_ASCII)).encodeToString(zipBytes)
        val emlText = buildString {
            append("Subject: Geneiski analysis package for review\r\n")
            append("MIME-Version: 1.0\r\n")
            append("Content-Type: multipart/mixed; boundary=\"$boundary\"\r\n\r\n")
            append("--$boundary\r\n")
            append("Content-Type: text/plain; charset=\"utf-8\"\r\n\r\n")
            append("Please review the attached analysis and manuscript draft before sharing. No recipient selected.\r\n\r\n")
            append("--$boundary\r\n")
            append("Content-Type: application/zip; name=\"research_artifacts.zip\"\r\n")
            append("Content-Disposition: attachment; filename=\"research_artifacts.zip\"\r\n")
            append("Content-Transfer-Encoding: base64\r\n\r\n")
            append(b64Zip).append("\r\n\r\n")
            append("--$boundary--\r\n")
        }
        val emlFile = File(outDir, "email_draft.eml").apply { writeText(emlText, Charsets.US_ASCII) }

        val chart = buildChartArtifact(report, fileName)
        return GuidedArtifactBundle(
            zipFile = zipFile,
            emlFile = emlFile,
            svgContent = svg,
            manuscriptMd = manuscriptMd,
            chart = chart,
            modelStatus = modelStatus,
            artifactFiles = listOf(
                "ZIP Package" to zipFile,
                "Email Draft" to emlFile,
                "Manuscript" to mdFile,
                "Figure SVG" to svgFile,
                "Provenance" to provenanceFile,
            ),
        )
    }
}
