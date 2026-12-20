package app.eddy.browser.biotech

import java.util.Locale

/**
 * Single internal unified omics workbench engine that merges:
 * - The 47 bioinformatics script specifications ([OmicsScriptCatalog]: ph_lite, mo_common, 01..45)
 * - RNA-Lite differential expression, PCA, clustering, network, pathway & sequence workflows
 * - Hybrid Edge PCA / Pruned GBDT / INT8 Autoencoder pipeline ([EdgeMultiOmicsEngine])
 * - All 8 pure-Kotlin [OmicsSuiteEngine] statistical pipelines
 *
 * Kept hidden from user-facing navigation and invoked silently by [BiotechAgentController].
 */
internal object UnifiedOmicsRouter {

    fun execute(target: String, csvData: String): ToolOutput =
        executeWithChart(target, csvData).first

    fun executeWithChart(target: String, csvData: String): Pair<ToolOutput, ChartArtifact?> {
        val cleanTarget = target.trim()
        val cleanCsv = csvData.trim()
        val matchedScript = OmicsScriptCatalog.findByNumberOrQuery(cleanTarget)
        val wantsEdge = cleanTarget.contains("edge", ignoreCase = true) ||
            cleanTarget.contains("int8", ignoreCase = true) ||
            cleanTarget.contains("gbdt", ignoreCase = true) ||
            cleanTarget.contains("proteom", ignoreCase = true) ||
            cleanTarget.contains("metabolom", ignoreCase = true) ||
            (cleanTarget.contains("transcriptom", ignoreCase = true) && !cleanTarget.contains("bulk", ignoreCase = true))

        val headerLine = cleanCsv.lineSequence().firstOrNull { it.isNotBlank() }?.lowercase().orEmpty()
        val looksLikeEdgeCsv = headerLine.contains("feature") && headerLine.contains("cohort_variance")

        if (cleanCsv.isNotBlank() && (looksLikeEdgeCsv || (wantsEdge && !headerLine.contains("ctrl_mean")))) {
            val modality = when {
                cleanTarget.contains("prot", ignoreCase = true) -> OmicsModality.PROTEOMICS
                cleanTarget.contains("metab", ignoreCase = true) -> OmicsModality.METABOLOMICS
                else -> OmicsModality.TRANSCRIPTOMICS
            }
            val trace = EdgeMultiOmicsEngine.runEdgePipeline(cleanCsv, modality).getOrThrow()
            val edgeBars = trace.pcScores.mapIndexed { idx, v -> "PC${idx + 1}" to v }
            val edgeChart = if (edgeBars.isNotEmpty()) {
                ChartArtifact(
                    title = "${modality.displayName} · Edge PCA Projection",
                    subtitle = "Anomaly ${trace.gbdtAnomalyScore} (${trace.riskTier}) · ${trace.decisionGate.code}",
                    plotlyJson = OnDeviceScienceEngine.chartJsonFromBars("Edge PCA", edgeBars),
                    summaryMetric = "${trace.retainedFeatureCount}/${trace.rawFeatureCount} features",
                )
            } else null
            return ToolOutput(
                summary = "${modality.displayName} analysis complete",
                payload = buildString {
                    appendLine("Unified Omics Result (${modality.displayName}):")
                    appendLine("Features retained: ${trace.retainedFeatureCount}/${trace.rawFeatureCount} (${trace.filteredReductionPct}% variance-filtered)")
                    appendLine("Anomaly score: ${trace.gbdtAnomalyScore} (${trace.riskTier}) · Decision: ${trace.decisionGate.code}")
                    appendLine(trace.compactTraceJson)
                },
            ) to edgeChart
        }

        val labMode = resolveLabMode(cleanTarget, headerLine, matchedScript)
        if (cleanCsv.isNotBlank()) {
            val report = OmicsSuiteEngine.runLab(labMode, cleanCsv).getOrThrow()
            val rowsText = report.tableRows.take(8).joinToString("\n") { "  * ${it.primary}: ${it.secondary} [${it.badge}]" }
            val richChart = InteractiveScientificCharts.fromOmicsReport(report)
            return ToolOutput(
                summary = "${labMode.title}: ${report.headlineMetric}",
                payload = buildString {
                    appendLine("Unified Omics Analysis (${labMode.title}):")
                    appendLine("Headline: ${report.headlineMetric} (${report.secondaryMetric})")
                    appendLine(report.summaryInterpretation)
                    appendLine("Top Results:")
                    appendLine(rowsText)
                    appendLine("JSON:")
                    appendLine(report.compactJson)
                    matchedScript?.let {
                        appendLine("Underlying pipeline reference: ${it.title} — ${it.keyMethods}")
                    }
                },
            ) to richChart
        }

        val expectedSchema = expectedSchemaFor(labMode, wantsEdge)
        val rnaLiteCapability = rnaLiteGuidanceFor(cleanTarget, labMode)
        return ToolOutput(
            summary = "Loaded method reference for ${labMode.title}",
            payload = buildString {
                appendLine("Method & Input Schema Reference (no dataset was executed; do not invent results):")
                appendLine("Workflow: ${labMode.title} — ${labMode.subtitle}")
                if (rnaLiteCapability.isNotBlank()) {
                    appendLine("Transcriptomics / Multi-Omics Capability: $rnaLiteCapability")
                }
                if (matchedScript != null) {
                    appendLine("Matched Pipeline: ${matchedScript.title}")
                    appendLine("Statistical Methods: ${matchedScript.keyMethods}")
                    appendLine("Summary: ${matchedScript.summary}")
                }
                appendLine("Required CSV columns if user provides tabular data: $expectedSchema")
            },
        ) to null
    }

    internal fun resolveLabMode(
        target: String,
        headerLine: String = "",
        matchedScript: OmicsScriptSpec? = null,
    ): OmicsLabMode {
        val q = target.lowercase(Locale.US)
        return when {
            headerLine.contains("ctrl_mean") && headerLine.contains("case_mean") -> OmicsLabMode.BULK_DE_VOLCANO
            headerLine.contains("layer") && headerLine.contains("feature") -> OmicsLabMode.MOFA_SNF_MULTIOMICS
            headerLine.contains("rna_beta") || headerLine.contains("meta") -> OmicsLabMode.STOUFFER_META_FOREST
            headerLine.contains("time") && (headerLine.contains("event") || headerLine.contains("status")) -> OmicsLabMode.SURVIVAL_KM
            q.contains("mofa") || q.contains("snf") || q.contains("diablo") || q.contains("fusion") || q.contains("multi") -> OmicsLabMode.MOFA_SNF_MULTIOMICS
            q.contains("stouffer") || q.contains("meta") || q.contains("forest") || q.contains("fisher") -> OmicsLabMode.STOUFFER_META_FOREST
            q.contains("surv") || q.contains("km") || q.contains("kaplan") || q.contains("cox") || q.contains("log-rank") -> OmicsLabMode.SURVIVAL_KM
            q.contains("microb") || q.contains("pcoa") || q.contains("permanova") || q.contains("16s") || q.contains("shannon") -> OmicsLabMode.MICROBIOME_PERMANOVA
            q.contains("var") || q.contains("vcf") || q.contains("manhattan") || q.contains("gwas") || q.contains("qq") || q.contains("snp") -> OmicsLabMode.VARIANTS_MANHATTAN_QQ
            q.contains("deconv") || q.contains("nnls") || q.contains("peak") || q.contains("chip") || q.contains("atac") -> OmicsLabMode.DECONVOLUTION_PEAKS
            q.contains("qc") || q.contains("power") || q.contains("batch") || q.contains("outlier") || q.contains("mad") -> OmicsLabMode.QC_POWER_DESIGN
            matchedScript != null -> matchedScript.linkedLabMode
            else -> OmicsLabMode.BULK_DE_VOLCANO
        }
    }

    private fun expectedSchemaFor(mode: OmicsLabMode, edge: Boolean): String = if (edge) {
        "feature,value,cohort_variance"
    } else {
        when (mode) {
            OmicsLabMode.BULK_DE_VOLCANO -> WelchTable.HEADER
            OmicsLabMode.MOFA_SNF_MULTIOMICS -> "layer,feature,sample_1,sample_2,..."
            OmicsLabMode.STOUFFER_META_FOREST -> "gene,rna_beta,rna_se,prot_beta,prot_se,meth_beta,meth_se"
            OmicsLabMode.SURVIVAL_KM -> "sample,time,event,group"
            OmicsLabMode.MICROBIOME_PERMANOVA -> "taxon,group_samples..."
            OmicsLabMode.VARIANTS_MANHATTAN_QQ -> "snp,chr,pos,pvalue,type"
            OmicsLabMode.DECONVOLUTION_PEAKS -> "sample_or_peak,cell_or_tss_columns..."
            OmicsLabMode.QC_POWER_DESIGN -> "sample_or_gene,group_or_effect,sd_columns..."
        }
    }

    private fun rnaLiteGuidanceFor(target: String, mode: OmicsLabMode): String {
        val q = target.lowercase(Locale.US)
        return when {
            q.contains("rna") || q.contains("volcano") || q.contains("deseq") || mode == OmicsLabMode.BULK_DE_VOLCANO ->
                "Supports two-group Welch differential comparison with Benjamini-Hochberg FDR, volcano thresholding, PCA QC, co-expression profiling, and pathway over-representation."
            q.contains("pca") || q.contains("cluster") || q.contains("umap") ->
                "Supports variance filtering, 2000-HVG PCA projection, hierarchical/similarity clustering, and MAD outlier diagnostics."
            else -> ""
        }
    }
}
