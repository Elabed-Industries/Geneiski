package app.eddy.browser.biotech

import android.graphics.Canvas as AndroidCanvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ScientificPlotKind {
    BAR,
    GROUPED_BAR,
    SCATTER,
    LINE,
}

data class PlotDataPoint(
    val label: String,
    val xLabel: String,
    val xNum: Double,
    val yNum: Double,
    val detail: String = "",
)

data class PlotTraceSpec(
    val name: String,
    val kind: ScientificPlotKind,
    val points: List<PlotDataPoint>,
    val colorRole: String = "coral", // coral | blue | green | muted
    val stepLine: Boolean = false,
)

data class PlotThresholdLine(
    val axis: String, // "x" | "y"
    val value: Double,
    val label: String = "",
)

data class ScientificPlotSpec(
    val title: String,
    val xAxisTitle: String,
    val yAxisTitle: String,
    val kind: ScientificPlotKind,
    val traces: List<PlotTraceSpec>,
    val thresholds: List<PlotThresholdLine> = emptyList(),
)

data class SelectedPlotPoint(
    val traceName: String,
    val traceColorRole: String,
    val point: PlotDataPoint,
)

object InteractiveScientificCharts {

    fun parsePlotSpec(chart: ChartArtifact?): ScientificPlotSpec? {
        val raw = chart?.plotlyJson.orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val dataArr = root.optJSONArray("data") ?: return null
            if (dataArr.length() == 0) return null
            val layout = root.optJSONObject("layout")
            val title = layout?.optString("title").orEmpty().ifBlank { chart?.title.orEmpty() }
            val xAxisTitle = layout?.optJSONObject("xaxis")?.optString("title").orEmpty()
            val yAxisTitle = layout?.optJSONObject("yaxis")?.optString("title").orEmpty()
            val layoutKindHint = layout?.optString("chartKind").orEmpty().lowercase(Locale.US)

            val thresholds = mutableListOf<PlotThresholdLine>()
            val threshArr = layout?.optJSONArray("thresholds")
            if (threshArr != null) {
                for (i in 0 until threshArr.length()) {
                    val t = threshArr.optJSONObject(i) ?: continue
                    val axis = t.optString("axis", "y")
                    val valNum = t.optDouble("value", Double.NaN)
                    if (!valNum.isNaN()) {
                        thresholds += PlotThresholdLine(axis = axis, value = valNum, label = t.optString("label"))
                    }
                }
            }

            val parsedTraces = mutableListOf<PlotTraceSpec>()
            val colorRoles = listOf("coral", "blue", "green", "muted")
            for (ti in 0 until dataArr.length()) {
                val tr = dataArr.optJSONObject(ti) ?: continue
                val typeStr = tr.optString("type", "bar").lowercase(Locale.US)
                val modeStr = tr.optString("mode", "").lowercase(Locale.US)
                val traceName = tr.optString("name").ifBlank { "Series ${ti + 1}" }
                val stepLine = tr.optJSONObject("line")?.optString("shape") == "hv"
                val colorRole = tr.optString("colorRole").ifBlank {
                    when {
                        traceName.contains("UP", true) || traceName.contains("Pass", true) || traceName.contains("Low Risk", true) -> "green"
                        traceName.contains("Limit", true) || traceName.contains("Threshold", true) || traceName.contains("NS", true) -> "muted"
                        traceName.contains("DOWN", true) || traceName.contains("High", true) || traceName.contains("Disease", true) -> "coral"
                        else -> colorRoles[ti % colorRoles.size]
                    }
                }

                val traceKind = when {
                    typeStr == "scatter" && ("lines" in modeStr) -> ScientificPlotKind.LINE
                    typeStr == "scatter" || typeStr == "scattergl" -> ScientificPlotKind.SCATTER
                    typeStr == "scatterpolar" -> ScientificPlotKind.BAR
                    else -> ScientificPlotKind.BAR
                }

                val xArr = tr.optJSONArray("x") ?: tr.optJSONArray("theta") ?: continue
                val yArr = tr.optJSONArray("y") ?: tr.optJSONArray("r") ?: continue
                val textArr = tr.optJSONArray("text")
                val n = min(xArr.length(), yArr.length()).coerceAtMost(80)
                val pts = mutableListOf<PlotDataPoint>()
                for (i in 0 until n) {
                    val yVal = yArr.optDouble(i, Double.NaN)
                    if (yVal.isNaN() || !yVal.isFinite()) continue
                    val rawX = xArr.opt(i)
                    val xLabel = rawX?.toString().orEmpty()
                    val xNum = (rawX as? Number)?.toDouble() ?: xLabel.toDoubleOrNull() ?: i.toDouble()
                    val lbl = textArr?.optString(i).orEmpty().ifBlank { xLabel.ifBlank { "#${i + 1}" } }
                    pts += PlotDataPoint(
                        label = lbl,
                        xLabel = xLabel.ifBlank { formatCompact(xNum) },
                        xNum = xNum,
                        yNum = yVal,
                    )
                }
                if (pts.isNotEmpty()) {
                    parsedTraces += PlotTraceSpec(
                        name = traceName,
                        kind = traceKind,
                        points = pts,
                        colorRole = colorRole,
                        stepLine = stepLine,
                    )
                }
            }

            if (parsedTraces.isEmpty()) return null
            val overallKind = when {
                layoutKindHint == "scatter" || parsedTraces.any { it.kind == ScientificPlotKind.SCATTER } -> ScientificPlotKind.SCATTER
                layoutKindHint == "line" || parsedTraces.any { it.kind == ScientificPlotKind.LINE } -> ScientificPlotKind.LINE
                parsedTraces.size > 1 && parsedTraces.all { it.kind == ScientificPlotKind.BAR } -> ScientificPlotKind.GROUPED_BAR
                else -> ScientificPlotKind.BAR
            }
            ScientificPlotSpec(
                title = title,
                xAxisTitle = xAxisTitle,
                yAxisTitle = yAxisTitle,
                kind = overallKind,
                traces = parsedTraces,
                thresholds = thresholds,
            )
        }.getOrNull()
    }

    fun fromOmicsReport(report: OmicsLabReport): ChartArtifact {
        val pts = report.chartPoints
        val layout = JSONObject()
            .put("title", report.chartTitle)
            .put("xaxis", JSONObject().put("title", report.xAxisLabel))
            .put("yaxis", JSONObject().put("title", report.yAxisLabel))

        val dataArr = JSONArray()
        when (report.chartKind) {
            ChartKind.VOLCANO -> {
                layout.put("chartKind", "scatter")
                layout.put(
                    "thresholds",
                    JSONArray()
                        .put(JSONObject().put("axis", "y").put("value", 1.301).put("label", "BH FDR 0.05"))
                        .put(JSONObject().put("axis", "x").put("value", 1.0).put("label", "+1 log2FC"))
                        .put(JSONObject().put("axis", "x").put("value", -1.0).put("label", "-1 log2FC")),
                )
                listOf(
                    Triple("Upregulated", "UP", "green"),
                    Triple("Downregulated", "DOWN", "coral"),
                    Triple("Not Significant", "NS", "muted"),
                ).forEach { (name, grp, color) ->
                    val sub = pts.filter { it.group == grp }
                    if (sub.isNotEmpty()) {
                        dataArr.put(
                            JSONObject()
                                .put("type", "scatter")
                                .put("mode", "markers")
                                .put("name", name)
                                .put("colorRole", color)
                                .put("x", JSONArray(sub.map { it.x }))
                                .put("y", JSONArray(sub.map { it.y }))
                                .put("text", JSONArray(sub.map { it.label })),
                        )
                    }
                }
            }
            ChartKind.PCOA_SCATTER, ChartKind.MANHATTAN -> {
                layout.put("chartKind", "scatter")
                if (report.chartKind == ChartKind.MANHATTAN) {
                    layout.put(
                        "thresholds",
                        JSONArray()
                            .put(JSONObject().put("axis", "y").put("value", 7.301).put("label", "GWAS p=5e-8"))
                            .put(JSONObject().put("axis", "y").put("value", 5.0).put("label", "Suggestive")),
                    )
                }
                val groups = pts.groupBy { it.group.ifBlank { "Cohort" } }
                val paletteCycle = listOf("coral", "blue", "green", "muted")
                groups.entries.forEachIndexed { idx, (grp, sub) ->
                    dataArr.put(
                        JSONObject()
                            .put("type", "scatter")
                            .put("mode", "markers")
                            .put("name", grp)
                            .put("colorRole", paletteCycle[idx % paletteCycle.size])
                            .put("x", JSONArray(sub.map { it.x }))
                            .put("y", JSONArray(sub.map { it.y }))
                            .put("text", JSONArray(sub.map { it.label })),
                    )
                }
            }
            ChartKind.KAPLAN_MEIER, ChartKind.POWER_CURVE -> {
                layout.put("chartKind", "line")
                val groups = pts.groupBy { it.group.ifBlank { "Curve" } }
                val isStep = report.chartKind == ChartKind.KAPLAN_MEIER
                val paletteCycle = listOf("coral", "green", "blue")
                groups.entries.forEachIndexed { idx, (grp, sub) ->
                    val sorted = sub.sortedBy { it.x }
                    val trace = JSONObject()
                        .put("type", "scatter")
                        .put("mode", "lines+markers")
                        .put("name", grp)
                        .put("colorRole", paletteCycle[idx % paletteCycle.size])
                        .put("x", JSONArray(sorted.map { it.x }))
                        .put("y", JSONArray(sorted.map { it.y }))
                        .put("text", JSONArray(sorted.map { it.label }))
                    if (isStep) trace.put("line", JSONObject().put("shape", "hv"))
                    dataArr.put(trace)
                }
            }
            ChartKind.DECONV_STACK -> {
                layout.put("chartKind", "bar")
                val labels = pts.map { it.label }
                dataArr.put(
                    JSONObject().put("type", "bar").put("name", "T-Cell %").put("colorRole", "green")
                        .put("x", JSONArray(labels)).put("y", JSONArray(pts.map { it.x })),
                )
                dataArr.put(
                    JSONObject().put("type", "bar").put("name", "Macrophage %").put("colorRole", "blue")
                        .put("x", JSONArray(labels)).put("y", JSONArray(pts.map { it.y })),
                )
                dataArr.put(
                    JSONObject().put("type", "bar").put("name", "Tumor Epi %").put("colorRole", "coral")
                        .put("x", JSONArray(labels)).put("y", JSONArray(pts.map { it.xHigh })),
                )
            }
            ChartKind.VARIANCE_BARS -> {
                layout.put("chartKind", "bar")
                val labels = pts.map { it.label }
                dataArr.put(
                    JSONObject().put("type", "bar").put("name", "Factor 1 R² %").put("colorRole", "coral")
                        .put("x", JSONArray(labels)).put("y", JSONArray(pts.map { it.x })),
                )
                if (pts.any { it.y > 0.0 }) {
                    dataArr.put(
                        JSONObject().put("type", "bar").put("name", "Factor 2 R² %").put("colorRole", "blue")
                            .put("x", JSONArray(labels)).put("y", JSONArray(pts.map { it.y })),
                    )
                }
            }
            ChartKind.FOREST -> {
                layout.put("chartKind", "bar")
                layout.put("thresholds", JSONArray().put(JSONObject().put("axis", "y").put("value", 0.0).put("label", "Null")))
                dataArr.put(
                    JSONObject().put("type", "bar").put("name", "Pooled Effect β").put("colorRole", "coral")
                        .put("x", JSONArray(pts.map { it.label }))
                        .put("y", JSONArray(pts.map { it.x })),
                )
            }
        }

        val plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString()
        return ChartArtifact(
            title = report.chartTitle,
            subtitle = report.headlineMetric,
            plotlyJson = plotlyJson,
            summaryMetric = report.secondaryMetric.take(44),
        )
    }

    fun fromTabularCsv(fileName: String, cleaning: TabularCleaningResult): List<ChartArtifact> {
        val charts = mutableListOf<ChartArtifact>()
        val baseTitle = fileName.substringBeforeLast('.').ifBlank { "Dataset" }
        val lines = cleaning.cleanedCsv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) {
            if (cleaning.chartData.isNotEmpty()) {
                charts += ChartArtifact(
                    title = "$baseTitle · Feature Means",
                    subtitle = cleaning.summaryLine,
                    plotlyJson = OnDeviceScienceEngine.chartJsonFromBars("Feature Means", cleaning.chartData),
                    summaryMetric = "QC ${cleaning.qualityScore}/100",
                )
            }
            return charts
        }

        val headers = splitSimpleCsv(lines.first())
        val rows = lines.drop(1).map { splitSimpleCsv(it) }
        val numericCols = headers.indices.filter { c ->
            val nonBlank = rows.mapNotNull { it.getOrNull(c)?.takeIf { s -> s.isNotBlank() } }
            nonBlank.isNotEmpty() && nonBlank.count { it.toDoubleOrNull() != null }.toDouble() / nonBlank.size >= 0.85
        }
        val catIdx = headers.indices.firstOrNull { c ->
            c !in numericCols && rows.mapNotNull { it.getOrNull(c) }.distinct().size in 2..4
        }
        val labelIdx = headers.indices.firstOrNull { c -> c !in numericCols && c != catIdx } ?: 0

        // 1. Group comparison or feature means bar chart
        if (catIdx != null && numericCols.isNotEmpty()) {
            val groups = rows.groupBy { it.getOrNull(catIdx).orEmpty().ifBlank { "Group" } }
            val chosenMetrics = numericCols.take(5)
            val dataArr = JSONArray()
            val paletteCycle = listOf("coral", "blue", "green", "muted")
            groups.entries.take(4).forEachIndexed { gi, (grpName, grpRows) ->
                val means = chosenMetrics.map { ci ->
                    val vals = grpRows.mapNotNull { it.getOrNull(ci)?.toDoubleOrNull() }
                    if (vals.isEmpty()) 0.0 else ((vals.average() * 100.0).roundToInt() / 100.0)
                }
                dataArr.put(
                    JSONObject()
                        .put("type", "bar")
                        .put("name", grpName)
                        .put("colorRole", paletteCycle[gi % paletteCycle.size])
                        .put("x", JSONArray(chosenMetrics.map { headers[it].take(14) }))
                        .put("y", JSONArray(means)),
                )
            }
            val layout = JSONObject()
                .put("title", "$baseTitle · Group Comparison (${headers[catIdx]})")
                .put("chartKind", "bar")
                .put("xaxis", JSONObject().put("title", "Numeric Endpoint"))
                .put("yaxis", JSONObject().put("title", "Group Mean"))
            charts += ChartArtifact(
                title = "$baseTitle · ${headers[catIdx]} Comparison",
                subtitle = cleaning.summaryLine,
                plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString(),
                summaryMetric = "QC ${cleaning.qualityScore}/100 · ${groups.size} groups",
            )
        } else if (cleaning.chartData.isNotEmpty()) {
            charts += ChartArtifact(
                title = "$baseTitle · Feature Means",
                subtitle = cleaning.summaryLine,
                plotlyJson = OnDeviceScienceEngine.chartJsonFromBars("Feature Means", cleaning.chartData),
                summaryMetric = "QC ${cleaning.qualityScore}/100",
            )
        }

        // 2. Pairwise Pearson correlation scatter plot across highest-variance numeric features
        if (numericCols.size >= 2 && rows.size >= 4) {
            var bestPair: Triple<Int, Int, Double>? = null
            val candidateCols = numericCols.take(6)
            for (i in candidateCols.indices) {
                for (j in i + 1 until candidateCols.size) {
                    val cA = candidateCols[i]
                    val cB = candidateCols[j]
                    val pairs = rows.mapNotNull { r ->
                        val a = r.getOrNull(cA)?.toDoubleOrNull()
                        val b = r.getOrNull(cB)?.toDoubleOrNull()
                        if (a != null && b != null) a to b else null
                    }
                    if (pairs.size >= 4) {
                        val r = pearsonR(pairs)
                        if (r.isFinite() && (bestPair == null || abs(r) > abs(bestPair!!.third))) {
                            bestPair = Triple(cA, cB, r)
                        }
                    }
                }
            }
            if (bestPair != null) {
                val (colX, colY, rVal) = bestPair!!
                val dataArr = JSONArray()
                val grouped = if (catIdx != null) {
                    rows.groupBy { it.getOrNull(catIdx).orEmpty().ifBlank { "Samples" } }
                } else {
                    mapOf("Samples" to rows)
                }
                val paletteCycle = listOf("coral", "blue", "green", "muted")
                grouped.entries.take(4).forEachIndexed { gi, (grpName, grpRows) ->
                    val xs = mutableListOf<Double>()
                    val ys = mutableListOf<Double>()
                    val labels = mutableListOf<String>()
                    grpRows.forEachIndexed { ri, row ->
                        val xv = row.getOrNull(colX)?.toDoubleOrNull()
                        val yv = row.getOrNull(colY)?.toDoubleOrNull()
                        if (xv != null && yv != null) {
                            xs += xv
                            ys += yv
                            labels += row.getOrNull(labelIdx)?.takeIf { it.isNotBlank() } ?: "Row ${ri + 1}"
                        }
                    }
                    if (xs.isNotEmpty()) {
                        dataArr.put(
                            JSONObject()
                                .put("type", "scatter")
                                .put("mode", "markers")
                                .put("name", grpName)
                                .put("colorRole", paletteCycle[gi % paletteCycle.size])
                                .put("x", JSONArray(xs))
                                .put("y", JSONArray(ys))
                                .put("text", JSONArray(labels)),
                        )
                    }
                }
                val layout = JSONObject()
                    .put("title", "$baseTitle · ${headers[colX]} vs ${headers[colY]}")
                    .put("chartKind", "scatter")
                    .put("xaxis", JSONObject().put("title", headers[colX]))
                    .put("yaxis", JSONObject().put("title", headers[colY]))
                charts += ChartArtifact(
                    title = "$baseTitle · ${headers[colX]} vs ${headers[colY]}",
                    subtitle = "Pairwise scatter · Pearson r = ${String.format(Locale.US, "%.2f", rVal)}",
                    plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString(),
                    summaryMetric = "Pearson r = ${String.format(Locale.US, "%.2f", rVal)}",
                )
            }
        }

        return charts
    }

    fun fromImageQc(imgQc: ImageQcResult): List<ChartArtifact> {
        val charts = mutableListOf<ChartArtifact>()
        if (imgQc.histogramBins.isNotEmpty()) {
            val otsuBinIdx = (imgQc.otsuThreshold / 16.0).coerceIn(0.0, 15.0)
            val dataArr = JSONArray().put(
                JSONObject()
                    .put("type", "bar")
                    .put("name", "Pixel Intensity %")
                    .put("colorRole", "blue")
                    .put("x", JSONArray(imgQc.histogramBins.map { it.first }))
                    .put("y", JSONArray(imgQc.histogramBins.map { it.second })),
            )
            val layout = JSONObject()
                .put("title", "${imgQc.fileName} · Intensity Histogram")
                .put("chartKind", "bar")
                .put("xaxis", JSONObject().put("title", "Luminance Bin (0–255)"))
                .put("yaxis", JSONObject().put("title", "Pixel Share (%)"))
                .put(
                    "thresholds",
                    JSONArray().put(
                        JSONObject().put("axis", "x").put("value", otsuBinIdx).put("label", "Otsu ${imgQc.otsuThreshold}"),
                    ),
                )
            charts += ChartArtifact(
                title = "${imgQc.fileName} · Luminance & Otsu QC",
                subtitle = "Otsu ${imgQc.otsuThreshold} · ${imgQc.objectsDetected} object(s) · Focus ${imgQc.focusQuality}",
                plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString(),
                summaryMetric = "${imgQc.objectsDetected} obj · Otsu ${imgQc.otsuThreshold}",
            )
        }
        charts += ChartArtifact(
            title = "${imgQc.fileName} · RGB & Focus Metrics",
            subtitle = "Laplacian Var ${String.format(Locale.US, "%.1f", imgQc.laplacianVariance)} · Edge ${String.format(Locale.US, "%.1f", imgQc.edgeDensityPct)}%",
            plotlyJson = OnDeviceScienceEngine.chartJsonFromBars("Image QC", imgQc.chartData),
            summaryMetric = "Focus: ${imgQc.focusQuality}",
        )
        return charts
    }

    fun fromDnaSequence(rawSequence: String): ChartArtifact? {
        val r = BioComputation.analyzeDnaSequence(rawSequence)
        if (r.lengthBp == 0) return null
        val profile = r.gcWindowProfile
        val dataArr = JSONArray()
        if (profile.isNotEmpty()) {
            dataArr.put(
                JSONObject()
                    .put("type", "scatter")
                    .put("mode", "lines+markers")
                    .put("name", "Window GC%")
                    .put("colorRole", "green")
                    .put("x", JSONArray(profile.map { it.first }))
                    .put("y", JSONArray(profile.map { it.second }))
                    .put("text", JSONArray(profile.map { "bp ${it.first}: ${it.second}% GC" })),
            )
        }
        val layout = JSONObject()
            .put("title", "${r.header.ifBlank { "DNA Sequence" }} · Sliding GC% Profile")
            .put("chartKind", "line")
            .put("xaxis", JSONObject().put("title", "Sequence Position (bp)"))
            .put("yaxis", JSONObject().put("title", "GC Content (%)"))
            .put(
                "thresholds",
                JSONArray()
                    .put(JSONObject().put("axis", "y").put("value", r.gcPercent).put("label", "Mean GC ${r.gcPercent}%"))
                    .put(JSONObject().put("axis", "y").put("value", 50.0).put("label", "50% Ref")),
            )
        return ChartArtifact(
            title = "${r.header.ifBlank { "DNA Sequence" }} · GC Profile & ORFs",
            subtitle = "${r.lengthBp} bp · GC ${r.gcPercent}% · ${r.orfCount} ORF(s) · ${r.restrictionCuts.size} cut enzyme(s)",
            plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString(),
            summaryMetric = "GC ${r.gcPercent}% · Tm ${r.tmCelsius}°C",
        )
    }

    fun fromAdmetPayload(compound: String, payload: String, summary: String): ChartArtifact {
        val mw = Regex("MW:\\s*([0-9.]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 350.0
        val xlogp = Regex("XLogP3:\\s*([-0-9.]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 2.5
        val tpsa = Regex("TPSA:\\s*([0-9.]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 65.0
        val hbd = Regex("HBD:\\s*([0-9]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val hba = Regex("HBA:\\s*([0-9]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 4.0
        val rot = Regex("Rotatable Bonds:\\s*([0-9]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 4.0

        val axes = listOf("MW/500", "XLogP/5", "TPSA/140", "HBD/5", "HBA/10", "RotB/10")
        val observedPct = listOf(
            ((mw / 500.0) * 100.0).roundToInt() / 1.0,
            ((max(0.0, xlogp) / 5.0) * 100.0).roundToInt() / 1.0,
            ((tpsa / 140.0) * 100.0).roundToInt() / 1.0,
            ((hbd / 5.0) * 100.0).roundToInt() / 1.0,
            ((hba / 10.0) * 100.0).roundToInt() / 1.0,
            ((rot / 10.0) * 100.0).roundToInt() / 1.0,
        )
        val rawLabels = listOf(
            "MW ${mw.roundToInt()} Da (≤500)",
            "XLogP $xlogp (≤5.0)",
            "TPSA $tpsa Å² (≤140)",
            "HBD ${hbd.toInt()} (≤5)",
            "HBA ${hba.toInt()} (≤10)",
            "RotBonds ${rot.toInt()} (≤10)",
        )
        val dataArr = JSONArray()
            .put(
                JSONObject()
                    .put("type", "bar")
                    .put("name", "$compound (% of Lipinski/Veber Ceiling)")
                    .put("colorRole", "coral")
                    .put("x", JSONArray(axes))
                    .put("y", JSONArray(observedPct))
                    .put("text", JSONArray(rawLabels)),
            )
            .put(
                JSONObject()
                    .put("type", "bar")
                    .put("name", "Ro5/Veber Limit (100%)")
                    .put("colorRole", "muted")
                    .put("x", JSONArray(axes))
                    .put("y", JSONArray(List(axes.size) { 100.0 })),
            )
        val layout = JSONObject()
            .put("title", "$compound · ADMET Lipinski & Veber Compliance")
            .put("chartKind", "bar")
            .put("xaxis", JSONObject().put("title", "Physicochemical Axis"))
            .put("yaxis", JSONObject().put("title", "% of Oral Drug-Like Limit"))
            .put("thresholds", JSONArray().put(JSONObject().put("axis", "y").put("value", 100.0).put("label", "100% Limit")))

        return ChartArtifact(
            title = "$compound · ADMET Compliance Profile",
            subtitle = summary,
            plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString(),
            summaryMetric = "PubChem + BOILED-Egg",
        )
    }

    fun fromGenePayload(gene: String, payload: String): ChartArtifact? {
        val ppiLine = payload.lineSequence().firstOrNull { "STRING PPI Partners:" in it }.orEmpty()
        val ppiMatches = Regex("([A-Za-z0-9_-]+)\\s*\\((\\d+)%\\)").findAll(ppiLine).map {
            it.groupValues[1] to it.groupValues[2].toDouble()
        }.toList()

        val disLine = payload.lineSequence().firstOrNull { "Open Targets Top Disease" in it }.orEmpty()
        val disMatches = Regex("([^;:]+?)\\s*\\(score\\s*(\\d+)%\\)").findAll(disLine).map {
            it.groupValues[1].trim().take(18) to it.groupValues[2].toDouble()
        }.toList()

        if (ppiMatches.isEmpty() && disMatches.isEmpty()) return null
        val dataArr = JSONArray()
        if (ppiMatches.isNotEmpty()) {
            dataArr.put(
                JSONObject()
                    .put("type", "bar")
                    .put("name", "STRING PPI Confidence %")
                    .put("colorRole", "blue")
                    .put("x", JSONArray(ppiMatches.map { it.first }))
                    .put("y", JSONArray(ppiMatches.map { it.second })),
            )
        }
        if (disMatches.isNotEmpty()) {
            dataArr.put(
                JSONObject()
                    .put("type", "bar")
                    .put("name", "Open Targets Disease %")
                    .put("colorRole", "coral")
                    .put("x", JSONArray(disMatches.map { it.first }))
                    .put("y", JSONArray(disMatches.map { it.second })),
            )
        }
        val layout = JSONObject()
            .put("title", "$gene · Multi-Omics PPI & Disease Scores")
            .put("chartKind", "bar")
            .put("xaxis", JSONObject().put("title", "Partner / Disease Association"))
            .put("yaxis", JSONObject().put("title", "Confidence / Association Score (%)"))
        return ChartArtifact(
            title = "$gene · PPI & Open Targets Profile",
            subtitle = "${ppiMatches.size} STRING partners · ${disMatches.size} disease links",
            plotlyJson = JSONObject().put("data", dataArr).put("layout", layout).toString(),
            summaryMetric = "STRING + Open Targets",
        )
    }

    private fun pearsonR(pairs: List<Pair<Double, Double>>): Double {
        if (pairs.size < 2) return 0.0
        val mx = pairs.sumOf { it.first } / pairs.size
        val my = pairs.sumOf { it.second } / pairs.size
        var num = 0.0
        var sx = 0.0
        var sy = 0.0
        for ((x, y) in pairs) {
            val dx = x - mx
            val dy = y - my
            num += dx * dy
            sx += dx * dx
            sy += dy * dy
        }
        val den = sqrt(sx * sy)
        return if (den < 1e-12) 0.0 else num / den
    }

    private fun splitSimpleCsv(line: String): List<String> =
        if (line.count { it == '\t' } > line.count { it == ',' }) line.split('\t').map { it.trim() }
        else line.split(',').map { it.trim().trim('"') }

    fun formatCompact(v: Double): String = when {
        abs(v) >= 1000.0 -> String.format(Locale.US, "%.0f", v)
        abs(v) >= 10.0 -> String.format(Locale.US, "%.1f", v)
        abs(v) >= 1.0 -> String.format(Locale.US, "%.2f", v)
        else -> String.format(Locale.US, "%.3f", v)
    }

    /** High-resolution Android Canvas renderer used for 1800x1200 300-DPI PNG exports. */
    fun renderRichChartToAndroidCanvas(
        canvas: AndroidCanvas,
        plotLeft: Float,
        plotTop: Float,
        plotRight: Float,
        plotBottom: Float,
        spec: ScientificPlotSpec,
    ) {
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#72716B")
            strokeWidth = 3f
        }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#2E2E2B")
            strokeWidth = 2f
        }
        val threshPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FBBF24")
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#F3F2EE")
            textSize = 23f
            textAlign = Paint.Align.CENTER
        }
        val leftLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#A7A6A0")
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }

        fun paintForRole(role: String): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (role) {
                "green" -> android.graphics.Color.parseColor("#4ADE80")
                "blue" -> android.graphics.Color.parseColor("#60A5FA")
                "muted" -> android.graphics.Color.parseColor("#94A3B8")
                else -> android.graphics.Color.parseColor("#D97757")
            }
            strokeWidth = 4.5f
        }

        val w = (plotRight - plotLeft).coerceAtLeast(10f)
        val h = (plotBottom - plotTop).coerceAtLeast(10f)

        // Grid + Axes
        for (g in 0..4) {
            val gy = plotTop + h * (g / 4f)
            canvas.drawLine(plotLeft, gy, plotRight, gy, gridPaint)
        }
        canvas.drawLine(plotLeft, plotTop, plotLeft, plotBottom, axisPaint)
        canvas.drawLine(plotLeft, plotBottom, plotRight, plotBottom, axisPaint)

        val allPts = spec.traces.flatMap { it.points }
        if (allPts.isEmpty()) return

        if (spec.kind == ScientificPlotKind.SCATTER || spec.kind == ScientificPlotKind.LINE) {
            val minX = allPts.minOf { it.xNum }
            val maxX = allPts.maxOf { it.xNum }.let { if (it - minX < 1e-6) minX + 1.0 else it }
            val minY = min(0.0, allPts.minOf { it.yNum })
            val maxY = allPts.maxOf { it.yNum }.let { if (it - minY < 1e-6) minY + 1.0 else it }
            val xSpan = maxX - minX
            val ySpan = maxY - minY

            fun mapX(x: Double): Float = plotLeft + ((x - minX) / xSpan).toFloat().coerceIn(0f, 1f) * w
            fun mapY(y: Double): Float = plotBottom - ((y - minY) / ySpan).toFloat().coerceIn(0f, 1f) * h

            canvas.drawText(formatCompact(maxY), plotLeft - 14f, plotTop + 12f, leftLabelPaint)
            canvas.drawText(formatCompact(minY), plotLeft - 14f, plotBottom, leftLabelPaint)
            canvas.drawText(formatCompact(minX), plotLeft, plotBottom + 36f, labelPaint)
            canvas.drawText(formatCompact(maxX), plotRight, plotBottom + 36f, labelPaint)

            spec.thresholds.forEach { t ->
                if (t.axis == "y" && t.value in minY..maxY) {
                    val ty = mapY(t.value)
                    canvas.drawLine(plotLeft, ty, plotRight, ty, threshPaint)
                } else if (t.axis == "x" && t.value in minX..maxX) {
                    val tx = mapX(t.value)
                    canvas.drawLine(tx, plotTop, tx, plotBottom, threshPaint)
                }
            }

            spec.traces.forEach { trace ->
                val p = paintForRole(trace.colorRole)
                if (trace.kind == ScientificPlotKind.LINE && trace.points.size >= 2) {
                    val linePaint = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
                    val path = AndroidPath()
                    trace.points.forEachIndexed { idx, pt ->
                        val px = mapX(pt.xNum)
                        val py = mapY(pt.yNum)
                        if (idx == 0) path.moveTo(px, py)
                        else {
                            if (trace.stepLine) {
                                val prevY = mapY(trace.points[idx - 1].yNum)
                                path.lineTo(px, prevY)
                            }
                            path.lineTo(px, py)
                        }
                    }
                    canvas.drawPath(path, linePaint)
                }
                trace.points.forEachIndexed { idx, pt ->
                    val px = mapX(pt.xNum)
                    val py = mapY(pt.yNum)
                    canvas.drawCircle(px, py, 10f, p)
                    if (trace.colorRole != "muted" && idx < 10) {
                        canvas.drawText(pt.label.take(12), px, py - 16f, labelPaint)
                    }
                }
            }
        } else {
            val categories = spec.traces.flatMap { tr -> tr.points.map { it.xLabel } }.distinct().take(12)
            val maxY = (allPts.maxOfOrNull { abs(it.yNum) } ?: 1.0).coerceAtLeast(1e-6)
            val slotW = w / max(1, categories.size)
            val nSeries = spec.traces.size.coerceAtLeast(1)
            val barW = (slotW * 0.72f / nSeries).coerceAtLeast(12f)

            canvas.drawText(formatCompact(maxY), plotLeft - 14f, plotTop + 12f, leftLabelPaint)
            canvas.drawText("0", plotLeft - 14f, plotBottom, leftLabelPaint)

            categories.forEachIndexed { ci, cat ->
                val slotStart = plotLeft + ci * slotW + slotW * 0.14f
                spec.traces.forEachIndexed { si, trace ->
                    val pt = trace.points.firstOrNull { it.xLabel == cat }
                    if (pt != null) {
                        val ratio = (abs(pt.yNum) / maxY).toFloat().coerceIn(0.04f, 1f)
                        val barH = (h - 24f) * ratio
                        val bx = slotStart + si * barW
                        val rect = RectF(bx, plotBottom - barH, bx + barW * 0.9f, plotBottom)
                        canvas.drawRoundRect(rect, 8f, 8f, paintForRole(trace.colorRole))
                        if (nSeries <= 2) {
                            canvas.drawText(formatCompact(pt.yNum), bx + barW * 0.45f, plotBottom - barH - 12f, labelPaint)
                        }
                    }
                }
                canvas.drawText(cat.take(12), plotLeft + slotW * (ci + 0.5f), plotBottom + 38f, labelPaint)
            }
        }
    }
}

@Composable
fun ScientificMiniPreviewCanvas(
    spec: ScientificPlotSpec,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    Canvas(modifier = modifier) {
        val allPts = spec.traces.flatMap { it.points }
        if (allPts.isEmpty()) return@Canvas
        fun colorFor(role: String): Color = when (role) {
            "green" -> palette.accentGreen
            "blue" -> palette.accentBlue
            "muted" -> palette.textMuted
            else -> palette.accentCoral
        }
        if (spec.kind == ScientificPlotKind.SCATTER || spec.kind == ScientificPlotKind.LINE) {
            val minX = allPts.minOf { it.xNum }
            val maxX = allPts.maxOf { it.xNum }.let { if (it - minX < 1e-6) minX + 1.0 else it }
            val minY = min(0.0, allPts.minOf { it.yNum })
            val maxY = allPts.maxOf { it.yNum }.let { if (it - minY < 1e-6) minY + 1.0 else it }
            fun mx(x: Double) = (((x - minX) / (maxX - minX)).toFloat().coerceIn(0f, 1f)) * size.width
            fun my(y: Double) = size.height - (((y - minY) / (maxY - minY)).toFloat().coerceIn(0f, 1f)) * size.height

            spec.thresholds.forEach { t ->
                if (t.axis == "y" && t.value in minY..maxY) {
                    val ty = my(t.value)
                    drawLine(
                        color = palette.textMuted.copy(alpha = 0.55f),
                        start = Offset(0f, ty),
                        end = Offset(size.width, ty),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }
            }
            spec.traces.forEach { tr ->
                val c = colorFor(tr.colorRole)
                if (tr.kind == ScientificPlotKind.LINE && tr.points.size >= 2) {
                    val path = Path()
                    tr.points.forEachIndexed { idx, pt ->
                        val px = mx(pt.xNum)
                        val py = my(pt.yNum)
                        if (idx == 0) path.moveTo(px, py)
                        else {
                            if (tr.stepLine) path.lineTo(px, my(tr.points[idx - 1].yNum))
                            path.lineTo(px, py)
                        }
                    }
                    drawPath(path, color = c, style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                tr.points.forEach { pt ->
                    drawCircle(color = c.copy(alpha = 0.9f), radius = 4.2f, center = Offset(mx(pt.xNum), my(pt.yNum)))
                }
            }
        } else {
            val categories = spec.traces.flatMap { tr -> tr.points.map { it.xLabel } }.distinct().take(10)
            val maxY = (allPts.maxOfOrNull { abs(it.yNum) } ?: 1.0).coerceAtLeast(1e-6)
            val slotW = size.width / max(1, categories.size)
            val nSeries = spec.traces.size.coerceAtLeast(1)
            val barW = (slotW * 0.7f / nSeries).coerceAtLeast(4f)
            categories.forEachIndexed { ci, cat ->
                val slotStart = ci * slotW + slotW * 0.15f
                spec.traces.forEachIndexed { si, tr ->
                    val pt = tr.points.firstOrNull { it.xLabel == cat }
                    if (pt != null) {
                        val ratio = (abs(pt.yNum) / maxY).toFloat().coerceIn(0.08f, 1f)
                        val barH = size.height * ratio
                        drawRoundRect(
                            color = colorFor(tr.colorRole),
                            topLeft = Offset(slotStart + si * barW, size.height - barH),
                            size = Size((barW * 0.86f).coerceAtLeast(3f), barH),
                            cornerRadius = CornerRadius(4f, 4f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveScientificPlotCanvas(
    spec: ScientificPlotSpec,
    visibleTraceNames: Set<String>,
    selectedPoint: SelectedPlotPoint?,
    onSelectPoint: (SelectedPlotPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    val activeTraces = spec.traces.filter { it.name in visibleTraceNames }
    val allPts = activeTraces.flatMap { it.points }

    fun colorFor(role: String): Color = when (role) {
        "green" -> palette.accentGreen
        "blue" -> palette.accentBlue
        "muted" -> palette.textMuted
        else -> palette.accentCoral
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(activeTraces, spec.kind) {
                detectTapGestures { tap ->
                    if (activeTraces.isEmpty() || size.width <= 0 || size.height <= 0) return@detectTapGestures
                    if (spec.kind == ScientificPlotKind.SCATTER || spec.kind == ScientificPlotKind.LINE) {
                        val minX = allPts.minOf { it.xNum }
                        val maxX = allPts.maxOf { it.xNum }.let { if (it - minX < 1e-6) minX + 1.0 else it }
                        val minY = min(0.0, allPts.minOf { it.yNum })
                        val maxY = allPts.maxOf { it.yNum }.let { if (it - minY < 1e-6) minY + 1.0 else it }
                        var best: SelectedPlotPoint? = null
                        var bestDist = Float.MAX_VALUE
                        activeTraces.forEach { tr ->
                            tr.points.forEach { pt ->
                                val px = (((pt.xNum - minX) / (maxX - minX)).toFloat().coerceIn(0f, 1f)) * size.width
                                val py = size.height - (((pt.yNum - minY) / (maxY - minY)).toFloat().coerceIn(0f, 1f)) * size.height
                                val d = hypot(px - tap.x, py - tap.y)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = SelectedPlotPoint(tr.name, tr.colorRole, pt)
                                }
                            }
                        }
                        best?.let(onSelectPoint)
                    } else {
                        val categories = activeTraces.flatMap { tr -> tr.points.map { it.xLabel } }.distinct().take(16)
                        if (categories.isEmpty()) return@detectTapGestures
                        val slotW = size.width / categories.size.toFloat()
                        val ci = (tap.x / slotW).toInt().coerceIn(0, categories.lastIndex)
                        val cat = categories[ci]
                        val nSeries = activeTraces.size.coerceAtLeast(1)
                        val withinSlot = ((tap.x - ci * slotW) / slotW).coerceIn(0f, 0.99f)
                        val si = (withinSlot * nSeries).toInt().coerceIn(0, nSeries - 1)
                        val tr = activeTraces[si]
                        val pt = tr.points.firstOrNull { it.xLabel == cat }
                            ?: activeTraces.firstNotNullOfOrNull { t -> t.points.firstOrNull { it.xLabel == cat }?.let { t to it } }?.let { (t, p) ->
                                onSelectPoint(SelectedPlotPoint(t.name, t.colorRole, p))
                                return@detectTapGestures
                            }
                        if (pt != null) {
                            onSelectPoint(SelectedPlotPoint(tr.name, tr.colorRole, pt))
                        }
                    }
                }
            },
    ) {
        val gridSteps = 4
        for (g in 0..gridSteps) {
            val y = size.height * (g / gridSteps.toFloat())
            drawLine(
                color = palette.borderSubtle,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5f,
            )
        }
        if (allPts.isEmpty()) return@Canvas

        if (spec.kind == ScientificPlotKind.SCATTER || spec.kind == ScientificPlotKind.LINE) {
            val minX = allPts.minOf { it.xNum }
            val maxX = allPts.maxOf { it.xNum }.let { if (it - minX < 1e-6) minX + 1.0 else it }
            val minY = min(0.0, allPts.minOf { it.yNum })
            val maxY = allPts.maxOf { it.yNum }.let { if (it - minY < 1e-6) minY + 1.0 else it }
            fun mx(x: Double) = (((x - minX) / (maxX - minX)).toFloat().coerceIn(0f, 1f)) * size.width
            fun my(y: Double) = size.height - (((y - minY) / (maxY - minY)).toFloat().coerceIn(0f, 1f)) * size.height * 0.92f - size.height * 0.04f

            spec.thresholds.forEach { t ->
                if (t.axis == "y" && t.value in minY..maxY) {
                    val ty = my(t.value)
                    drawLine(
                        color = palette.accentCoral.copy(alpha = 0.45f),
                        start = Offset(0f, ty),
                        end = Offset(size.width, ty),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    )
                } else if (t.axis == "x" && t.value in minX..maxX) {
                    val tx = mx(t.value)
                    drawLine(
                        color = palette.accentCoral.copy(alpha = 0.45f),
                        start = Offset(tx, 0f),
                        end = Offset(tx, size.height),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    )
                }
            }

            activeTraces.forEach { tr ->
                val c = colorFor(tr.colorRole)
                if (tr.kind == ScientificPlotKind.LINE && tr.points.size >= 2) {
                    val path = Path()
                    tr.points.forEachIndexed { idx, pt ->
                        val px = mx(pt.xNum)
                        val py = my(pt.yNum)
                        if (idx == 0) path.moveTo(px, py)
                        else {
                            if (tr.stepLine) path.lineTo(px, my(tr.points[idx - 1].yNum))
                            path.lineTo(px, py)
                        }
                    }
                    drawPath(path, color = c, style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                tr.points.forEach { pt ->
                    val center = Offset(mx(pt.xNum), my(pt.yNum))
                    val isSel = selectedPoint?.point == pt && selectedPoint.traceName == tr.name
                    if (isSel) {
                        drawLine(
                            color = palette.ctaPillBg.copy(alpha = 0.35f),
                            start = Offset(center.x, 0f),
                            end = Offset(center.x, size.height),
                            strokeWidth = 2f,
                        )
                        drawLine(
                            color = palette.ctaPillBg.copy(alpha = 0.35f),
                            start = Offset(0f, center.y),
                            end = Offset(size.width, center.y),
                            strokeWidth = 2f,
                        )
                        drawCircle(color = palette.ctaPillBg, radius = 14f, center = center, style = Stroke(width = 3.5f))
                    }
                    drawCircle(color = c.copy(alpha = 0.9f), radius = if (isSel) 9f else 7f, center = center)
                }
            }
        } else {
            val categories = activeTraces.flatMap { tr -> tr.points.map { it.xLabel } }.distinct().take(16)
            val maxY = (allPts.maxOfOrNull { abs(it.yNum) } ?: 1.0).coerceAtLeast(1e-6)
            val slotW = size.width / max(1, categories.size)
            val nSeries = activeTraces.size.coerceAtLeast(1)
            val barW = (slotW * 0.72f / nSeries).coerceAtLeast(6f)

            spec.thresholds.forEach { t ->
                if (t.axis == "y" && t.value in 0.0..maxY) {
                    val ty = size.height - ((t.value / maxY).toFloat() * size.height * 0.92f)
                    drawLine(
                        color = palette.accentCoral.copy(alpha = 0.55f),
                        start = Offset(0f, ty),
                        end = Offset(size.width, ty),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    )
                }
            }

            categories.forEachIndexed { ci, cat ->
                val slotStart = ci * slotW + slotW * 0.14f
                activeTraces.forEachIndexed { si, tr ->
                    val pt = tr.points.firstOrNull { it.xLabel == cat }
                    if (pt != null) {
                        val ratio = (abs(pt.yNum) / maxY).toFloat().coerceIn(0.06f, 1f)
                        val barH = size.height * ratio * 0.92f
                        val bx = slotStart + si * barW
                        val isSel = selectedPoint?.point == pt && selectedPoint.traceName == tr.name
                        drawRoundRect(
                            color = if (isSel) palette.ctaPillBg else colorFor(tr.colorRole).copy(alpha = 0.88f),
                            topLeft = Offset(bx, size.height - barH),
                            size = Size((barW * 0.88f).coerceAtLeast(4f), barH),
                            cornerRadius = CornerRadius(10f, 10f),
                        )
                    }
                }
            }
        }
    }
}
