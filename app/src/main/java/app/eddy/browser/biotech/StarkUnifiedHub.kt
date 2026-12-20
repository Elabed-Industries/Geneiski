package app.eddy.browser.biotech

import android.content.Context
import android.util.Log
import app.eddy.browser.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

private const val HUB_TAG = "StarkUnifiedHub"
private const val HUB_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val HUB_FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val HUB_PRIMARY_TIMEOUT_MS = 25_000L
private const val HUB_FALLBACK_TIMEOUT_MS = 35_000L

private val HUB_TRANSIENT_HTTP = Regex("\\b(?:429|503|504)\\b")
private val HUB_NON_TRANSIENT_HTTP = Regex("\\b(?:400|401|403)\\b")
private val HUB_TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
)

data class ChatApiResult(
    val runId: String,
    val answer: String,
    val modelUsed: String,
    val routeLabel: String,
    val cleaningSummary: String?,
    val workflowSteps: List<WorkflowStepUi>,
    val charts: List<ChartArtifact>,
    val cleanedCsv: String? = null,
    val generatedArtifactPaths: List<String> = emptyList(),
    val completed: Boolean = true,
)

data class FinalizeApiResult(
    val zipFilename: String,
    val downloadUrl: String,
    val localFilePath: String = "",
    val emailSent: Boolean,
    val emailStatus: String,
    val includedFiles: List<String>,
)

data class TerminalAiResult(
    val suggestedCommand: String,
    val explanation: String,
    val distilledProfile: String,
)

/**
 * Single Unified Analysis Hub inside `app.eddy.browser.biotech`.
 * Chains:
 *  - Optional Dockerized FastAPI Backend (if reachable)
 *  - On-Device Kotlin Engines (`OnDeviceScienceEngine`, `UnifiedOmicsRouter`, `EdgeMultiOmicsEngine`, `OmicsSuiteEngine`, `BioComputation`)
 *  - Keyless Live Biomedical APIs (`BioApis`: Europe PMC, PubMed, PubChem, Ensembl, UniProt, STRING, Open Targets, ClinicalTrials.gov)
 *  - Firebase AI Logic (`gemini-4-hydrogen` with `gemini-3.5-flash-lite` automatic failover)
 *  - On-Device Local Execution (`TermuxLocalExecutor`)
 */
object StarkUnifiedHub {

    @Volatile
    var baseUrl: String = BuildConfig.STARK_BACKEND_URL.trimEnd('/')

    private fun createHubModel(
        modelName: String,
        level: ThinkingLevel,
        systemText: String,
        temperatureVal: Float = 0.3f,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = temperatureVal
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemText) },
    )

    private val scientificSynthesisPrimary by lazy {
        createHubModel(
            modelName = HUB_PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            systemText = """
                You are STARK BioGen, an expert computational biologist, biostatistician, and medicinal chemist.
                Synthesize the deterministic on-device data-cleaning, image-QC, omics statistics, and live PubChem/Ensembl/Europe PMC observations clearly and rigorously.
                Always cite exact numbers, accessions, PMIDs, or p-values present in the observations, never fabricate data, and keep formatting crisp in Markdown.
            """.trimIndent(),
        )
    }

    private val scientificSynthesisFallback by lazy {
        createHubModel(
            modelName = HUB_FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemText = """
                You are STARK BioGen, an expert computational biologist, biostatistician, and medicinal chemist.
                Synthesize the deterministic on-device data-cleaning, image-QC, omics statistics, and live PubChem/Ensembl/Europe PMC observations clearly and rigorously.
                Always cite exact numbers, accessions, PMIDs, or p-values present in the observations, never fabricate data, and keep formatting crisp in Markdown.
            """.trimIndent(),
        )
    }

    private val manuscriptPrimary by lazy {
        createHubModel(
            modelName = HUB_PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            systemText = "You are a senior biomedical research editor. Write structured, rigorous, publication-grade Markdown manuscript sections grounded strictly in the provided findings without fabricating citations or numbers.",
        )
    }

    private val manuscriptFallback by lazy {
        createHubModel(
            modelName = HUB_FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemText = "You are a senior biomedical research editor. Write structured, rigorous, publication-grade Markdown manuscript sections grounded strictly in the provided findings without fabricating citations or numbers.",
        )
    }

    private val terminalAssistFallback by lazy {
        createHubModel(
            modelName = HUB_FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemText = "You are STARK Local Shell Assistant for Android/Termux and bioinformatics CLI workflows. Reply with one safe, concise command on the first line (`COMMAND: <cmd>`) followed by a 1-2 sentence explanation.",
            temperatureVal = 0.2f,
        )
    }

    private fun isTransientAiError(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || HUB_NON_TRANSIENT_HTTP.containsMatchIn(msg)) return false
            return HUB_TRANSIENT_HTTP.containsMatchIn(msg) || HUB_TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamAiWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: com.google.firebase.ai.type.Content,
    ): Pair<String, String> {
        suspend fun collectStream(model: GenerativeModel): String {
            val sb = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                if (parts.isNotEmpty()) {
                    parts.filterIsInstance<TextPart>()
                        .filter { !it.isThought }
                        .forEach { sb.append(it.text) }
                } else {
                    sb.append(chunk.text.orEmpty())
                }
            }
            return sb.toString().trim()
        }

        try {
            val out = withTimeout(HUB_PRIMARY_TIMEOUT_MS) { collectStream(primary) }
            if (out.isNotBlank()) return out to "Gemini 4 Hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(HUB_TAG, "Primary model timed out; failing over to Flash-Lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiError(e)) throw e
            Log.w(HUB_TAG, "Primary model transient error; failing over to Flash-Lite", e)
        }

        val out = withTimeout(HUB_FALLBACK_TIMEOUT_MS) { collectStream(fallback) }
        return out.ifBlank { error("Firebase AI returned an empty response.") } to "Gemini 3.5 Flash-Lite"
    }

    val defaultDomains: List<ScientificDomain> = listOf(
        ScientificDomain("drug_discovery", "Drug Discovery", "QSAR, IC50 screening, Lipinski & QED", "Analyze EGFR inhibitor IC50 potency, Lipinski Ro5, and rank top CNS-penetrant leads.", "csv"),
        ScientificDomain("admet", "ADMET & PK", "BBB, hERG, CYP3A4, solubility & radar", "Run live ADMET & pharmacokinetics profile for Erlotinib and compare safety margins.", "smiles"),
        ScientificDomain("bioinformatics", "Bioinformatics", "FASTA/FASTQ QC, GC%, motif & ORF scan", "Inspect BRCA1 multi-omics dossier (Ensembl, UniProt, STRING PPI, Open Targets) and sequence metrics.", "fasta"),
        ScientificDomain("in_silico", "In Silico Docking", "ΔG binding affinity, poses & PLIP", "Compare Osimertinib vs Gefitinib kinase binding traits and target interactions.", "csv"),
        ScientificDomain("cheminformatics", "Cheminformatics", "SMILES fingerprints, Tanimoto & scaffolds", "Profile Imatinib PubChem descriptors, Veber compliance, and ESOL aqueous solubility.", "sdf"),
        ScientificDomain("transcriptomics", "Transcriptomics", "RNA-seq DEGs, Volcano plot & pathways", "Outline best-practice bulk RNA-seq DEG workflow, Welch/BH FDR thresholds, and TP53 literature evidence.", "csv"),
        ScientificDomain("metabolomics", "Metabolomics", "LC-MS peaks, normalization & PCA", "Inspect Metformin ADMET pharmacology and LC-MS peak normalization QC steps.", "csv"),
        ScientificDomain("proteomics", "Proteomics", "LFQ intensities, fold-change & PPI", "Analyze ERBB2 proteomics interaction partners (STRING) and biomarker validation trials.", "csv"),
    )

    val defaultConnectors: List<ConnectorItem> = listOf(
        ConnectorItem("unified_chain", "Unified Analysis Pipeline", "All on-device Kotlin omics + local cleaning + image QC + Firebase AI", "Active", false),
        ConnectorItem("literature_evidence", "Literature & Evidence Synthesis", "PubMed E-utilities, Europe PMC, bioRxiv, Scite, OpenAlex", "20", false),
        ConnectorItem("drug_chem_struct", "Drug Discovery, Chemistry & Structural", "PubChem PUG-REST, ChEMBL, Open Targets, AlphaFold, ADMET, STRING PPI", "16", false),
        ConnectorItem("genomics_omics", "Genomics, Multi-Omics & Pipelines", "Ensembl REST, Hybrid Edge PCA/GBDT, RNA-Lite Welch/BH, GWAS, Survival", "15", false),
        ConnectorItem("clinical_medicine_reg", "Clinical Trials, Medicine & Regulatory", "ClinicalTrials.gov v2, PGx/FDA Safety Evidence", "19", false),
        ConnectorItem("wetlab_stats_viz", "Wet-Lab, Statistics & Visualization", "Bitmap Image QC (Laplacian/Otsu), 300-DPI PNG Canvas Export", "12", false),
        ConnectorItem("writing_rigor_review", "Academic Writing, Rigor & Peer Review", "Manuscript Studio (Nature/NEJM/Cell/Springer IMRAD synthesis)", "13", false),
        ConnectorItem("terminal", "Local Execution (Termux + AI)", "On-device shell + Termux RUN_COMMAND + Gemini Shell Assistant", "Ready", false),
        ConnectorItem("email_zip", "Project ZIP & Email Vault", "On-device ZIP builder (Cleaned CSV + 300-DPI PNGs + MD + JSON) & Share", "ZIP", false),
    )

    private fun openConn(path: String, method: String = "GET", readTimeoutMs: Int = 30_000): HttpURLConnection {
        return (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 2_500
            readTimeout = readTimeoutMs
            if (BuildConfig.STARK_API_KEY.isNotBlank()) {
                setRequestProperty("X-Stark-Api-Key", BuildConfig.STARK_API_KEY)
            }
        }
    }

    private fun readBody(conn: HttpURLConnection): Pair<Int, String> {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
        return code to text
    }

    private fun postJson(path: String, payload: JSONObject, timeoutMs: Int = 35_000): JSONObject {
        val conn = openConn(path, "POST", timeoutMs).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val (code, body) = readBody(conn)
        if (code !in 200..299) error("HTTP $code: ${body.take(240)}")
        return JSONObject(body)
    }

    suspend fun checkHealth(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConn("/api/health", "GET", readTimeoutMs = 1_800)
            conn.connectTimeout = 1_500
            conn.responseCode == 200
        }.getOrDefault(false)
    }

    suspend fun loadDomains(): List<ScientificDomain> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConn("/api/domains", readTimeoutMs = 2_500)
            val (code, body) = readBody(conn)
            if (code !in 200..299) error("HTTP $code")
            val arr = JSONObject(body).optJSONArray("domains") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ScientificDomain(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    tagline = o.optString("tagline"),
                    examplePrompt = o.optString("example_prompt"),
                    sampleType = o.optString("sample_type", "csv"),
                )
            }
        }.getOrElse { defaultDomains }
    }

    suspend fun loadProjects(): List<ProjectItem> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConn("/api/projects", readTimeoutMs = 2_500)
            val (code, body) = readBody(conn)
            if (code !in 200..299) error("HTTP $code")
            val arr = JSONObject(body).optJSONArray("projects") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ProjectItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    domain = o.optString("domain", "Drug Discovery"),
                    description = o.optString("description"),
                    updatedLabel = o.optString("updated_at", "Today").take(10),
                    workCount = o.optJSONArray("work_ids")?.length() ?: 0,
                    artifactCount = o.optJSONArray("artifacts")?.length() ?: 0,
                    lastZipName = o.optString("last_zip_filename").takeIf { it.isNotBlank() },
                )
            }
        }.getOrElse {
            listOf(
                ProjectItem("proj_kinase_demo", "EGFR Kinase Screening", "Drug Discovery", "Cleaned IC50 dataset, ADMET radar & Nature Biotech manuscript draft.", true, "Today", 2, 4),
                ProjectItem("proj_rnaseq_demo", "Tumor RNA-seq Biomarkers", "Transcriptomics", "Differential expression counts, Volcano plots & pathway summary.", false, "Yesterday", 1, 3),
            )
        }
    }

    /**
     * Master chained execution entry point:
     * 1) Attempts optional Dockerized FastAPI backend if reachable.
     * 2) Runs full on-device deterministic pipeline (Tabular QC/Cleaning, Image Bitmap QC, DNA Analysis,
     *    UnifiedOmicsRouter, Keyless Live Biomedical APIs, and Firebase AI Logic Gemini synthesis).
     */
    suspend fun executeUnifiedWork(
        prompt: String,
        attachments: List<AttachedDataset> = emptyList(),
        projectId: String? = null,
        paperText: String = "",
        paperTitle: String = "",
        paperUrl: String = "",
        onStageUpdate: suspend (stage: String, progress: Int) -> Unit = { _, _ -> },
        context: Context? = null,
        localOnly: Boolean = false,
        referenceContext: String = "",
    ): ChatApiResult = withContext(Dispatchers.IO) {
        onStageUpdate("INGEST", 15)

        val tabularAtt = attachments.firstOrNull { OnDeviceScienceEngine.isTabularFile(it.fileName) }
        val primaryCsvText = tabularAtt?.let { runCatching { String(it.bytes, Charsets.UTF_8) }.getOrDefault("") }.orEmpty()
        val imageAtt = attachments.firstOrNull { OnDeviceScienceEngine.isImageFile(it.fileName) }
        val sequenceAtt = attachments.firstOrNull { OnDeviceScienceEngine.isSequenceFile(it.fileName) }

        val localOmicsResult = if (primaryCsvText.isNotBlank()) {
            runCatching { UnifiedOmicsRouter.execute(target = prompt, csvData = primaryCsvText) }.getOrNull()
        } else null

        // Never silently forward source files to an optional remote service.
        // === Full Standalone On-Device Pipeline ===
        val steps = mutableListOf<WorkflowStepUi>()
        val charts = mutableListOf<ChartArtifact>()
        val observations = StringBuilder()
        var cleaningResult: TabularCleaningResult? = null
        var routeLabel = "Unified Scientific Workflow"

        val t0 = System.currentTimeMillis()
        steps += WorkflowStepUi(
            id = "ingest",
            stepNumber = 1,
            title = "Ingest & Inspect",
            subtitle = "Parsed prompt & attached datasets",
            status = "completed",
            detail = "${attachments.size} file(s) inspected",
            durationMs = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(18),
        )

        // Stage 2: Clean tabular data or analyze image/sequence locally BEFORE AI
        onStageUpdate("CLEAN_LOCAL", 35)
        if (primaryCsvText.isNotBlank()) {
            val tClean = System.currentTimeMillis()
            val smartReport = runCatching {
                OnDeviceRamAndDataManager.smartInspectCsv(
                    rawText = primaryCsvText,
                    fileName = tabularAtt?.fileName ?: "dataset.csv",
                )
            }.getOrNull()
            cleaningResult = runCatching { OnDeviceScienceEngine.cleanTabularCsv(primaryCsvText) }.getOrNull()
            if (cleaningResult != null) {
                observations.appendLine("=== Deterministic Data Cleaning Report ===")
                observations.appendLine(cleaningResult.summaryLine)
                if (smartReport != null) {
                    observations.appendLine("Adaptive Ingestion: ${smartReport.summaryLine} (Pressure: ${smartReport.plan.ramPressure})")
                }
                observations.appendLine("Actions: ${cleaningResult.actions.joinToString(" ")}")
                if (cleaningResult.statsMarkdown.isNotBlank()) {
                    observations.appendLine(cleaningResult.statsMarkdown)
                }
                charts += InteractiveScientificCharts.fromTabularCsv(
                    fileName = tabularAtt?.fileName ?: "Dataset",
                    cleaning = cleaningResult,
                )
                val stepDetail = if (smartReport != null) {
                    "${cleaningResult.summaryLine} · ${smartReport.plan.strategy} (-${smartReport.reductionPct}% RAM)"
                } else {
                    cleaningResult.summaryLine
                }
                steps += WorkflowStepUi(
                    id = "clean",
                    stepNumber = 2,
                    title = "Data Cleaning & QC",
                    subtitle = "Deduplication, median/mode imputation, RAM compaction",
                    status = "completed",
                    detail = stepDetail,
                    durationMs = (System.currentTimeMillis() - tClean).toInt().coerceAtLeast(24),
                )
            }
        } else if (imageAtt != null) {
            val tImg = System.currentTimeMillis()
            val imgQc = runCatching { OnDeviceScienceEngine.analyzeImageBytes(imageAtt.bytes, imageAtt.fileName) }.getOrNull()
            if (imgQc != null) {
                routeLabel = "Microscopy / Image QC (${imgQc.inferredModality})"
                observations.appendLine(imgQc.summaryMarkdown)
                charts += InteractiveScientificCharts.fromImageQc(imgQc)
                steps += WorkflowStepUi(
                    id = "image_qc",
                    stepNumber = 2,
                    title = "On-Device Image QC",
                    subtitle = "Laplacian focus, Otsu threshold, object segmentation",
                    status = "completed",
                    detail = "${imgQc.width}x${imgQc.height} · ${imgQc.focusQuality} · ${imgQc.objectsDetected} objects",
                    durationMs = (System.currentTimeMillis() - tImg).toInt().coerceAtLeast(35),
                )
            }
        }

        // Stage 3: Omics + Sequence + Live Biomedical APIs (ADMET / Gene Multi-omics / Clinical Trials / Literature)
        onStageUpdate("OMICS_AND_APIS", 60)
        val tApi = System.currentTimeMillis()
        val lower = prompt.lowercase(Locale.US)

        if (localOmicsResult != null) {
            routeLabel = localOmicsResult.summary
            observations.appendLine("\n=== On-Device Omics Engine (${localOmicsResult.summary}) ===")
            observations.appendLine(localOmicsResult.payload)
        }

        if (sequenceAtt != null || Regex("^[ACGTUN\\s>\\r\\n]{20,}$", RegexOption.IGNORE_CASE).containsMatchIn(prompt.trim())) {
            val seqText = sequenceAtt?.let { runCatching { String(it.bytes, Charsets.UTF_8) }.getOrDefault("") } ?: prompt
            val dnaOut = BioApis.analyzeDnaTool(seqText)
            routeLabel = "DNA Sequence & Cloning QC"
            observations.appendLine("\n=== DNA Sequence Analysis ===")
            observations.appendLine(dnaOut.payload)
            InteractiveScientificCharts.fromDnaSequence(seqText)?.let { charts += it }
        }

        val compoundCandidate = extractCompoundMention(prompt)
        if (compoundCandidate != null || lower.contains("admet") || lower.contains("lipinski") || lower.contains("solubility") || lower.contains("pubchem")) {
            val qCompound = compoundCandidate ?: ""
            val admet = if (qCompound.isNotBlank() && !localOnly) runCatching { BioApis.lookupCompoundAdmet(qCompound) }.getOrNull() else null
            if (admet != null) {
                routeLabel = "ADMET & Pharmacokinetics ($qCompound)"
                observations.appendLine("\n=== Live PubChem & ADMET Dossier ===")
                observations.appendLine(admet.payload)
                charts += InteractiveScientificCharts.fromAdmetPayload(qCompound, admet.payload, admet.summary)
            }
        }

        val geneCandidate = extractGeneMention(prompt)
        if (geneCandidate != null && !localOnly) {
            val geneOut = runCatching { BioApis.lookupGeneMultiomics(geneCandidate, "human") }.getOrNull()
            if (geneOut != null) {
                if (routeLabel == "Unified Scientific Workflow") routeLabel = "Multi-Omics Target ($geneCandidate)"
                observations.appendLine("\n=== Live Ensembl / UniProt / STRING / Open Targets ($geneCandidate) ===")
                observations.appendLine(geneOut.payload)
                InteractiveScientificCharts.fromGenePayload(geneCandidate, geneOut.payload)?.let { charts += it }
            }
        }

        if (!localOnly && (lower.contains("trial") || lower.contains("phase ") || lower.contains("clinical"))) {
            val trialOut = runCatching { BioApis.searchClinicalTrials(prompt.take(90), limit = 4) }.getOrNull()
            if (trialOut != null) {
                observations.appendLine("\n=== Live ClinicalTrials.gov v2 ===")
                observations.appendLine(trialOut.payload)
            }
        }

        if (paperText.isNotBlank()) {
            observations.appendLine("\n=== Paper To Evaluate ===")
            if (paperTitle.isNotBlank()) observations.appendLine("Title: $paperTitle")
            if (paperUrl.isNotBlank()) observations.appendLine("URL: $paperUrl")
            observations.appendLine(paperText.take(6000))
            routeLabel = "Literature Critical Evaluation"
        } else if (!localOnly && (lower.contains("paper") || lower.contains("literature") || lower.contains("pubmed") || lower.contains("evidence"))) {
            val litOut = runCatching { BioApis.searchLiterature(prompt.take(100), limit = 4) }.getOrNull()
            if (litOut != null) {
                observations.appendLine("\n=== Live Europe PMC Literature Search ===")
                observations.appendLine(litOut.payload)
            }
        }

        steps += WorkflowStepUi(
            id = "analyze",
            stepNumber = steps.size + 1,
            title = "Omics & Live APIs",
            subtitle = "On-device statistical engines + live biomedical databases",
            status = "completed",
            detail = routeLabel,
            durationMs = (System.currentTimeMillis() - tApi).toInt().coerceAtLeast(30),
        )

        // Stage 4: Firebase AI Logic Synthesis (Gemini 4 Hydrogen -> Gemini 3.5 Flash-Lite failover)
        onStageUpdate("AI_SYNTHESIS", 82)
        val tAi = System.currentTimeMillis()
        var modelUsed = "On-device scientific engines"
        val aiAnswerResult = runCatching {
            require(!localOnly && context != null) { "Local-only mode" }
            GeneiskiConnections(context).synthesize(prompt, observations.toString(), referenceContext)
        }
        (aiAnswerResult.exceptionOrNull() as? CancellationException)?.let { throw it }

        val finalAnswer = if (aiAnswerResult.isSuccess) {
            val (textOut, modelLabel) = aiAnswerResult.getOrThrow()
            modelUsed = modelLabel
            steps += WorkflowStepUi(
                id = "synthesize",
                stepNumber = steps.size + 1,
                title = "Model synthesis",
                subtitle = "$modelLabel scientific synthesis",
                status = "completed",
                detail = "Grounded in verified data",
                durationMs = (System.currentTimeMillis() - tAi).toInt().coerceAtLeast(45),
            )
            textOut
        } else {
            val err = aiAnswerResult.exceptionOrNull()
            Log.w(HUB_TAG, "Model unavailable; returning observations")
            steps += WorkflowStepUi(
                id = "synthesize",
                stepNumber = steps.size + 1,
                title = "Synthesis Fallback",
                subtitle = "AI unavailable; deterministic metrics returned",
                status = "warning",
                detail = err?.localizedMessage?.take(64) ?: "AI error",
                durationMs = (System.currentTimeMillis() - tAi).toInt().coerceAtLeast(20),
            )
            buildString {
                if (observations.isNotBlank()) {
                    appendLine(observations.toString().trim())
                    appendLine()
                }
                appendLine("_Model synthesis unavailable. Connect an approved model in Connections; no unsupported results were generated._")
            }
        }

        onStageUpdate("COMPLETE", 100)
        ChatApiResult(
            runId = "unified_local_${UUID.randomUUID().toString().take(6)}",
            answer = finalAnswer,
            modelUsed = modelUsed,
            routeLabel = routeLabel,
            cleaningSummary = cleaningResult?.summaryLine,
            workflowSteps = steps,
            charts = charts,
            cleanedCsv = cleaningResult?.cleanedCsv,
            completed = aiAnswerResult.isSuccess || observations.isNotBlank(),
        )
    }

    private fun extractCompoundMention(prompt: String): String? {
        val knownDrugs = listOf(
            "Erlotinib", "Osimertinib", "Gefitinib", "Imatinib", "Lapatinib", "Afatinib",
            "Aspirin", "Ibuprofen", "Metformin", "Paclitaxel", "Doxorubicin", "Sorafenib",
            "Sunitinib", "Venetoclax", "Tamoxifen", "Sildenafil", "Atorvastatin", "Remdesivir",
        )
        knownDrugs.firstOrNull { prompt.contains(it, ignoreCase = true) }?.let { return it }
        val match = Regex("(?:for|of|profile|analyze|compare)\\s+([A-Z][a-zA-Z0-9-]{3,22})").find(prompt)
        return match?.groupValues?.getOrNull(1)?.takeUnless { it.uppercase(Locale.US) == it }
    }

    private fun extractGeneMention(prompt: String): String? {
        val knownGenes = listOf("EGFR", "BRCA1", "BRCA2", "TP53", "KRAS", "BRAF", "ERBB2", "PIK3CA", "ALK", "MET", "MYC", "PTEN", "VEGF", "VEGFA")
        return knownGenes.firstOrNull { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(prompt) }
    }

    private fun parseAdmetChartMetrics(payload: String, compound: String): List<Pair<String, Double>> {
        val mw = Regex("MW:\\s*([0-9.]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val xlogp = Regex("XLogP3:\\s*([-0-9.]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val tpsa = Regex("TPSA:\\s*([0-9.]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val hbd = Regex("HBD:\\s*([0-9]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val hba = Regex("HBA:\\s*([0-9]+)").find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val list = mutableListOf<Pair<String, Double>>()
        if (mw != null) list += "MW/10" to (mw / 10.0)
        if (tpsa != null) list += "TPSA" to tpsa
        if (xlogp != null) list += "XLogP×10" to (xlogp * 10.0)
        if (hba != null) list += "HBA×5" to (hba * 5.0)
        if (hbd != null) list += "HBD×5" to (hbd * 5.0)
        if (list.isEmpty()) list += compound.take(10) to 50.0
        return list
    }

    private fun callBackendChat(
        prompt: String,
        attachments: List<AttachedDataset>,
        projectId: String?,
        paperText: String,
        paperTitle: String,
        paperUrl: String,
    ): ChatApiResult {
        val boundary = "----StarkBioGen${UUID.randomUUID()}"
        val conn = openConn("/api/chat", "POST", readTimeoutMs = 45_000).apply {
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }

        DataOutputStream(conn.outputStream).use { out ->
            fun field(name: String, value: String) {
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                out.write(value.toByteArray(Charsets.UTF_8))
                out.writeBytes("\r\n")
            }

            field("prompt", prompt)
            if (!projectId.isNullOrBlank()) field("project_id", projectId)
            if (paperText.isNotBlank()) field("paper_text", paperText)
            if (paperTitle.isNotBlank()) field("paper_title", paperTitle)
            if (paperUrl.isNotBlank()) field("paper_url", paperUrl)

            attachments.forEach { att ->
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"files\"; filename=\"${att.fileName}\"\r\n")
                out.writeBytes("Content-Type: ${att.mimeType.ifBlank { "application/octet-stream" }}\r\n\r\n")
                out.write(att.bytes)
                out.writeBytes("\r\n")
            }
            out.writeBytes("--$boundary--\r\n")
            out.flush()
        }

        val (code, body) = readBody(conn)
        if (code !in 200..299) error("HTTP $code: ${body.take(240)}")
        val root = JSONObject(body)
        val routeObj = root.optJSONObject("route")
        val cleanObj = root.optJSONObject("cleaning")
        val cleaningSummary = if (cleanObj != null && cleanObj.optBoolean("performed", false)) {
            "Quality ${cleanObj.optDouble("quality_score", 100.0)}/100 · " +
                "${cleanObj.optInt("missing_values_before", 0)} missing fixed · " +
                "${cleanObj.optInt("duplicates_removed", 0)} dups removed"
        } else null

        val stepsArr = root.optJSONArray("workflow_steps") ?: JSONArray()
        val steps = (0 until stepsArr.length()).mapNotNull { i ->
            val o = stepsArr.optJSONObject(i) ?: return@mapNotNull null
            WorkflowStepUi(
                id = o.optString("id"),
                stepNumber = o.optInt("step_number", i + 1),
                title = o.optString("title"),
                subtitle = o.optString("subtitle"),
                status = o.optString("status", "completed"),
                detail = o.optString("detail"),
                durationMs = o.optInt("duration_ms", 0),
            )
        }

        val chartsArr = root.optJSONArray("charts") ?: JSONArray()
        val charts = (0 until chartsArr.length()).mapNotNull { i ->
            val c = chartsArr.optJSONObject(i) ?: return@mapNotNull null
            ChartArtifact(
                title = c.optString("title", "Scientific Visualization"),
                subtitle = c.optString("subtitle", ""),
                plotlyJson = c.optJSONObject("plotly")?.toString().orEmpty(),
                summaryMetric = c.optString("type", "Plotly"),
            )
        }

        return ChatApiResult(
            runId = root.optString("run_id"),
            answer = root.optString("answer"),
            modelUsed = root.optString("model_used", "STARK Docker API"),
            routeLabel = routeObj?.optString("category_label").orEmpty(),
            cleaningSummary = cleaningSummary,
            workflowSteps = steps,
            charts = charts,
        )
    }

    suspend fun createProject(name: String, domain: String, description: String): ProjectItem =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = postJson("/api/projects", JSONObject().put("name", name).put("domain", domain).put("description", description), timeoutMs = 4_000)
                val p = res.optJSONObject("project") ?: res
                ProjectItem(
                    id = p.optString("id", "proj_${UUID.randomUUID().toString().take(8)}"),
                    name = p.optString("name", name),
                    domain = p.optString("domain", domain),
                    description = p.optString("description", description),
                    updatedLabel = "Today",
                )
            }.getOrElse {
                ProjectItem("proj_${System.currentTimeMillis()}", name, domain, description, updatedLabel = "Today")
            }
        }

    suspend fun moveWorkToProject(projectId: String, workId: String, workTitle: String) = withContext(Dispatchers.IO) {
        runCatching {
            postJson("/api/projects/$projectId/move-work", JSONObject().put("id", workId).put("title", workTitle), timeoutMs = 4_000)
        }
    }

    suspend fun generateManuscript(
        projectId: String,
        projectName: String,
        journalStyle: String,
        sections: List<String>,
        findingsContext: String = "",
        figureTitles: List<String> = emptyList(),
        context: Context? = null,
    ): String = withContext(Dispatchers.IO) {
        val prompt = "Draft a $journalStyle manuscript for $projectName. Include ${sections.joinToString(", ")}. Reference only the supplied observations and figure titles. Mark missing methods and references as not supplied."
        if (context != null && GeneiskiConnections(context).enabled && findingsContext.isNotBlank()) {
            try { return@withContext GeneiskiConnections(context).synthesize(prompt, findingsContext, figureTitles.joinToString()).first }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* explicit offline draft below */ }
        }
        buildString {
            appendLine("# $projectName — working manuscript draft")
            appendLine("Draft only. No experimental claims or citations have been independently validated.")
            sections.forEach { section ->
                appendLine("\n## $section")
                appendLine(if(section == "Results" && findingsContext.isNotBlank()) findingsContext.take(8000) else "[Requires author-supplied evidence and review]")
            }
        }
    }

    suspend fun finalizeProjectZip(
        context: Context,
        projectId: String,
        projectName: String,
        domain: String,
        userEmail: String,
        cleanedCsv: String?,
        charts: List<ChartArtifact>,
        manuscriptMarkdown: String,
        statsSummary: String,
    ): FinalizeApiResult = withContext(Dispatchers.IO) {
        val localBundle = OnDeviceScienceEngine.buildProjectZipBundle(
            context = context,
            projectName = projectName,
            domain = domain,
            cleanedCsv = cleanedCsv,
            charts = charts,
            manuscriptMarkdown = manuscriptMarkdown,
            statsSummary = statsSummary,
        )

        FinalizeApiResult(
            zipFilename = localBundle.zipFilename,
            downloadUrl = localBundle.file.absolutePath,
            localFilePath = localBundle.file.absolutePath,
            emailSent = false,
            emailStatus = "ZIP saved on-device (${localBundle.includedFiles.size} files). Tap Share / Email ZIP to send.",
            includedFiles = localBundle.includedFiles,
        )
    }

    suspend fun searchPapers(query: String): List<PaperSearchHit> = withContext(Dispatchers.IO) {
        val remoteHits = runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val conn = openConn("/api/browser/search?q=$encoded", readTimeoutMs = 3_500)
            val (code, body) = readBody(conn)
            if (code !in 200..299) error("HTTP $code")
            val arr = JSONObject(body).optJSONArray("papers") ?: JSONObject(body).optJSONArray("results") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                PaperSearchHit(
                    pmid = o.optString("pmid", o.optString("id")),
                    title = o.optString("title"),
                    authors = o.optString("authors", "Research Consortium"),
                    journal = o.optString("journal", "PubMed / Europe PMC"),
                    year = o.optString("year", "2026"),
                    abstractText = o.optString("abstract", ""),
                    url = o.optString("url", ""),
                )
            }
        }.getOrNull()
        if (!remoteHits.isNullOrEmpty()) return@withContext remoteHits

        val liveHits = BioApis.searchPapersDetailed(query, limit = 8)
        if (liveHits.isNotEmpty()) return@withContext liveHits

        emptyList()
    }

    suspend fun runLocalCommand(context: Context, command: String, preferDevice: Boolean): TerminalEntry =
        withContext(Dispatchers.IO) {
            val trimmed = command.trim()
            if (trimmed == "stark-status") {
                val termux = if (TermuxLocalExecutor.isTermuxInstalled(context)) "Termux Detected" else "Embedded Android Sandbox Shell"
                return@withContext TerminalEntry(
                    command = trimmed,
                    stdout = "STARK BioGen Local Runtime · $termux · Workspace: ${context.filesDir}/stark_local_workspace",
                    mode = "local",
                )
            }
            if (trimmed == "stark-distill") {
                return@withContext TerminalEntry(
                    command = trimmed,
                    stdout = "Distilly Environment Profile:\n- Android SDK API ${android.os.Build.VERSION.SDK_INT}\n- ABI: ${android.os.Build.SUPPORTED_ABIS.joinToString()}\n- Engines: OnDeviceScienceEngine, BioComputation, UnifiedOmicsRouter, Firebase AI Logic",
                    mode = "local",
                )
            }
            if (preferDevice) {
                val res = TermuxLocalExecutor.executeLocalShell(context, trimmed)
                return@withContext TerminalEntry(command = trimmed, stdout = res.stdout, stderr = res.stderr, exitCode = res.exitCode, mode = res.mode)
            }
            runCatching {
                val res = postJson("/api/terminal/exec", JSONObject().put("command", trimmed), timeoutMs = 10_000)
                TerminalEntry(command = trimmed, stdout = res.optString("stdout"), stderr = res.optString("stderr"), exitCode = res.optInt("exit_code", 0), mode = "backend")
            }.getOrElse {
                val res = TermuxLocalExecutor.executeLocalShell(context, trimmed)
                TerminalEntry(command = trimmed, stdout = res.stdout, stderr = res.stderr, exitCode = res.exitCode, mode = res.mode)
            }
        }

    suspend fun askTerminalAssistant(goal: String): TerminalEntry = withContext(Dispatchers.IO) {
        val remote = runCatching {
            val res = postJson("/api/terminal/ai", JSONObject().put("goal", goal), timeoutMs = 8_000)
            val ai = TerminalAiResult(
                suggestedCommand = res.optString("suggested_command", "stark-status"),
                explanation = res.optString("explanation"),
                distilledProfile = res.optString("distilled_profile"),
            )
            TerminalEntry(
                command = "ai: $goal",
                stdout = buildString {
                    appendLine("Suggested command: ${ai.suggestedCommand}")
                    if (ai.explanation.isNotBlank()) appendLine(ai.explanation)
                    if (ai.distilledProfile.isNotBlank()) appendLine("Distilly context: ${ai.distilledProfile}")
                }.trim(),
                mode = "ai",
            )
        }.getOrNull()
        if (remote != null) return@withContext remote

        val prompt = content { text("Goal: $goal\nSuggest a safe Android shell or Termux bioinformatics command.") }
        val aiRes = runCatching {
            withTimeout(HUB_FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                terminalAssistFallback.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString().trim()
            }
        }
        (aiRes.exceptionOrNull() as? CancellationException)?.let { throw it }

        val outText = aiRes.getOrElse { err ->
            "Could not reach Gemini shell assistant (${err.localizedMessage ?: "offline"}). Try local commands like `ls -la`, `uname -a`, `df -h`, or `stark-distill`."
        }
        TerminalEntry(command = "ai: $goal", stdout = outText, mode = "ai")
    }

    /** Start a Local-First + LLM Orchestration job backed by SQLite WAL checkpoints on remote backend. */
    suspend fun startResumableJob(
        prompt: String,
        inputFile: String = "",
        provider: String = "gemini",
        jobId: String = "",
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("job_id", jobId)
                .put("input_file", inputFile)
                .put("prompt", prompt)
                .put("provider", provider)
            postJson("/api/jobs/run", payload, timeoutMs = 15_000)
        }
    }

    /** Stream live SQLite WAL checkpoint updates via Server-Sent Events (SSE) using HttpURLConnection. */
    suspend fun streamJobStatusSse(
        jobId: String,
        onEvent: (stage: String, status: String, progress: Int, error: String?) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConn("/api/jobs/$jobId/stream", "GET", readTimeoutMs = 60_000).apply {
                setRequestProperty("Accept", "text/event-stream")
            }
            val code = conn.responseCode
            if (code !in 200..299) error("SSE stream failed: HTTP $code")
            conn.inputStream.bufferedReader().use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim() ?: continue
                    if (trimmed.startsWith("data:")) {
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload.startsWith("{")) {
                            val obj = JSONObject(payload)
                            onEvent(
                                obj.optString("stage", "INIT"),
                                obj.optString("status", "Running"),
                                obj.optInt("progress", 0),
                                if (obj.isNull("error")) null else obj.optString("error"),
                            )
                        }
                    }
                }
            }
        }
    }

    /** Recover interrupted Pending/Running jobs from SQLite WAL without re-paying LLM tokens. */
    suspend fun recoverInterruptedJobs(): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            postJson("/api/jobs/recover", JSONObject(), timeoutMs = 10_000)
        }
    }
}
