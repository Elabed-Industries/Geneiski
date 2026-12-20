package app.eddy.browser.biotech

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

data class IndexedRagDocument(
    val docId: String,
    val docTitle: String,
    val sourceType: String, // manual | transcript | sample_dataset | artifact | custom_doc | work_memory
    val content: String,
)

data class VectorIndexStats(
    val totalChunks: Int,
    val vocabSize: Int,
    val vectorDims: Int,
    val manualChunks: Int,
    val transcriptChunks: Int,
    val datasetAndArtifactChunks: Int,
    val buildTimeMs: Long,
)

data class HybridSearchHit(
    val chunk: RagChunkItem,
    val hybridScore: Double,
    val tfidfScore: Double,
    val vectorScore: Double,
    val bm25Score: Double,
)

/**
 * Pure-Kotlin Local TF-IDF + 128-dim Dense Vector Indexing Module.
 *
 * Runs 100% offline at zero token spend:
 *  1. Sublinear L2-normalized TF-IDF sparse cosine similarity for exact rare-term precision.
 *  2. Deterministic 128-dim signed feature-hashed dense vectors over unigrams, bigrams,
 *     character 3/4-gram subword shingles, and biomedical concept clusters for semantic recall.
 *  3. Compact Base64 IEEE-754 float32 serialization for Room persistence.
 */
object LocalTfIdfVectorIndex {

    const val VECTOR_DIMS = 128

    /** Biomedical & workflow concept clusters projected onto shared vector coordinates. */
    private val conceptClusters: List<Pair<String, Set<String>>> = listOf(
        "concept_potency" to setOf("ic50", "pic50", "ec50", "ki", "kd", "potency", "inhibitor", "affinity", "binding", "active", "lead"),
        "concept_admet" to setOf("admet", "lipinski", "veber", "ro5", "oral", "bioavailability", "tpsa", "clogp", "logp", "hbd", "hba", "mw", "solubility", "bbb", "herg", "cyp3a4", "toxicity", "pk", "pharmacokinetics"),
        "concept_rnaseq" to setOf("rnaseq", "rna-seq", "rna", "deg", "degs", "differential", "expression", "log2fc", "fold", "volcano", "deseq", "deseq2", "edger", "fdr", "bh", "pathway", "gsea", "upregulated", "downregulated", "transcriptomics"),
        "concept_sequence" to setOf("fasta", "fastq", "nucleotide", "codon", "orf", "gc", "gc%", "primer", "motif", "alignment", "variant", "vcf", "mutation", "brca1", "tp53", "exon", "genomics", "sequence"),
        "concept_stats" to setOf("welch", "t-test", "ttest", "anova", "mann-whitney", "pvalue", "p-value", "fdr", "benjamini", "hochberg", "median", "mean", "iqr", "outlier", "duplicate", "missing", "imputation", "normalization", "qc", "quality"),
        "concept_docking" to setOf("docking", "pose", "vina", "plip", "receptor", "ligand", "pocket", "kinase", "covalent", "reversible", "osimertinib", "gefitinib", "erlotinib", "afatinib", "dacomitinib", "lapatinib"),
        "concept_clinical" to setOf("clinical", "trial", "patient", "cohort", "survival", "kaplan", "meier", "hazard", "cox", "biomarker", "phase", "fda", "pgx", "efficacy", "safety"),
        "concept_automation" to setOf("docker", "dockerfile", "compose", "container", "colab", "kaggle", "kernel", "jupyter", "ipynb", "notebook", "python", "script", "termux", "terminal", "autotask", "background", "pipeline", "workflow"),
    )

    private val termToConcepts: Map<String, List<String>> = buildMap {
        val temp = mutableMapOf<String, MutableList<String>>()
        conceptClusters.forEach { (cid, terms) ->
            terms.forEach { term ->
                temp.getOrPut(term) { mutableListOf() }.add(cid)
            }
        }
        putAll(temp)
    }

    /** Generates a deterministic L2-normalized 128-dim dense embedding vector locally (0 tokens). */
    fun embedText(text: String): FloatArray {
        val vec = FloatArray(VECTOR_DIMS)
        val tokens = LocalRagEngine.tokenize(text)
        if (tokens.isEmpty()) return vec

        fun project(feature: String, weight: Float) {
            val h = fnv1a32(feature)
            val idx = abs(h) % VECTOR_DIMS
            val sign = if ((h and 1) == 0) 1f else -1f
            vec[idx] += sign * weight
        }

        // Unigrams + concept projections
        tokens.forEach { tok ->
            project("u:$tok", 1.0f)
            termToConcepts[tok]?.forEach { cid -> project("c:$cid", 1.5f) }

            // Subword char 3-gram & 4-gram shingles (morphology & typo tolerance)
            if (tok.length >= 4) {
                for (i in 0..tok.length - 3) {
                    project("g3:${tok.substring(i, i + 3)}", 0.35f)
                }
            }
            if (tok.length >= 5) {
                for (i in 0..tok.length - 4) {
                    project("g4:${tok.substring(i, i + 4)}", 0.45f)
                }
            }
        }

        // Adjacent bigrams for phrase fidelity
        for (i in 0 until tokens.size - 1) {
            project("b:${tokens[i]}_${tokens[i + 1]}", 1.25f)
        }

        // L2 normalize to unit hypersphere
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq).toFloat()
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    fun cosine(a: FloatArray, b: FloatArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            na += av * av
            nb += bv * bv
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom > 1e-9) (dot / denom).coerceIn(0.0, 1.0) else 0.0
    }

    fun encodeVectorBase64(vec: FloatArray): String {
        val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in vec) buf.putFloat(v)
        return Base64.getEncoder().encodeToString(buf.array())
    }

    fun decodeVectorBase64(encoded: String, expectedDims: Int = VECTOR_DIMS): FloatArray? {
        if (encoded.isBlank()) return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(encoded)
            if (bytes.size != expectedDims * 4) return null
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            FloatArray(expectedDims) { buf.getFloat() }
        }.getOrNull()
    }

    /** Computes sparse corpus IDF weights: ln((N + 1) / (df + 1)) + 1.0 */
    fun computeIdf(chunks: List<RagChunkItem>): Map<String, Double> {
        val n = chunks.size.toDouble()
        val df = mutableMapOf<String, Int>()
        chunks.forEach { ch ->
            ch.termFreq.keys.forEach { term ->
                df[term] = (df[term] ?: 0) + 1
            }
        }
        return df.mapValues { (_, docFreq) ->
            ln((n + 1.0) / (docFreq.toDouble() + 1.0)) + 1.0
        }
    }

    /** Sublinear TF-IDF cosine similarity between query term counts and a document chunk. */
    fun tfidfCosine(
        queryFreq: Map<String, Int>,
        docFreq: Map<String, Int>,
        idf: Map<String, Double>,
    ): Double {
        if (queryFreq.isEmpty() || docFreq.isEmpty()) return 0.0
        var dot = 0.0
        var qNormSq = 0.0
        var dNormSq = 0.0

        queryFreq.forEach { (term, qCount) ->
            val w = idf[term] ?: 1.0
            val qw = (1.0 + ln(qCount.toDouble())) * w
            qNormSq += qw * qw
            val dCount = docFreq[term]
            if (dCount != null && dCount > 0) {
                val dw = (1.0 + ln(dCount.toDouble())) * w
                dot += qw * dw
            }
        }
        docFreq.forEach { (term, dCount) ->
            if (dCount > 0) {
                val w = idf[term] ?: 1.0
                val dw = (1.0 + ln(dCount.toDouble())) * w
                dNormSq += dw * dw
            }
        }
        val denom = sqrt(qNormSq) * sqrt(dNormSq)
        return if (denom > 1e-9) (dot / denom).coerceIn(0.0, 1.0) else 0.0
    }

    fun computeStats(chunks: List<RagChunkItem>, elapsedMs: Long = 0L): VectorIndexStats {
        val vocab = mutableSetOf<String>()
        var manuals = 0
        var transcripts = 0
        var others = 0
        chunks.forEach { ch ->
            vocab.addAll(ch.termFreq.keys)
            when (ch.sourceType) {
                "manual" -> manuals++
                "transcript", "work_memory" -> transcripts++
                else -> others++
            }
        }
        return VectorIndexStats(
            totalChunks = chunks.size,
            vocabSize = vocab.size,
            vectorDims = VECTOR_DIMS,
            manualChunks = manuals,
            transcriptChunks = transcripts,
            datasetAndArtifactChunks = others,
            buildTimeMs = elapsedMs,
        )
    }

    /** Hybrid TF-IDF + 128-d Vector Cosine + BM25 search with optional source filter. */
    fun hybridSearch(
        query: String,
        chunks: List<RagChunkItem>,
        sourceFilter: String? = null,
        topK: Int = 5,
    ): List<HybridSearchHit> {
        if (query.isBlank() || chunks.isEmpty()) return emptyList()
        val scoped = if (sourceFilter.isNullOrBlank() || sourceFilter == "all") {
            chunks
        } else if (sourceFilter == "transcript") {
            chunks.filter { it.sourceType == "transcript" || it.sourceType == "work_memory" }
        } else {
            chunks.filter { it.sourceType == sourceFilter }
        }
        if (scoped.isEmpty()) return emptyList()

        val qTokens = LocalRagEngine.tokenize(query)
        if (qTokens.isEmpty()) return emptyList()
        val qFreq = mutableMapOf<String, Int>()
        qTokens.forEach { qFreq[it] = (qFreq[it] ?: 0) + 1 }

        val idf = computeIdf(scoped)
        val qVec = embedText(query)

        val avgLen = scoped.map { it.tokenCount.coerceAtLeast(1) }.average().coerceAtLeast(1.0)
        val k1 = 1.5
        val b = 0.75
        val rawTerms = qTokens.distinct()

        return scoped.mapNotNull { chunk ->
            val tfidf = tfidfCosine(qFreq, chunk.termFreq, idf)

            val docVec = chunk.vector.takeIf { it.size == VECTOR_DIMS }
                ?: decodeVectorBase64(chunk.vectorBase64)
                ?: embedText("${chunk.docTitle} ${chunk.content}")
            val vecSim = cosine(qVec, docVec)

            val docLen = chunk.tokenCount.coerceAtLeast(1).toDouble()
            var rawBm25 = 0.0
            rawTerms.forEach { term ->
                val tf = (chunk.termFreq[term] ?: 0).toDouble()
                if (tf > 0.0) {
                    val w = idf[term] ?: 1.0
                    rawBm25 += w * ((tf * (k1 + 1.0)) / (tf + k1 * (1.0 - b + b * (docLen / avgLen))))
                }
            }
            val bm25Norm = (rawBm25 / (rawBm25 + 3.0)).coerceIn(0.0, 1.0)

            val titleBonus = if (rawTerms.any { chunk.docTitle.lowercase(Locale.US).contains(it) }) 0.10 else 0.0
            val hybrid = (0.40 * tfidf) + (0.35 * vecSim) + (0.25 * bm25Norm) + titleBonus

            if (hybrid < 0.08) null
            else HybridSearchHit(
                chunk = chunk,
                hybridScore = hybrid,
                tfidfScore = tfidf,
                vectorScore = vecSim,
                bm25Score = bm25Norm,
            )
        }
            .sortedByDescending { it.hybridScore }
            .take(topK)
    }

    /** Formats a human-readable FNV-1a 32-bit hash for stable deterministic vector projection across runs. */
    private fun fnv1a32(value: String): Int {
        var hash = -0x7ee3623b // 0x811c9dc5
        for (ch in value) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return hash
    }
}

/**
 * Bundled offline scientific & execution reference manuals automatically indexed into
 * the local TF-IDF + Vector RAG vault at zero token spend.
 */
object ScientificManualsCatalog {
    val manuals: List<IndexedRagDocument> = listOf(
        IndexedRagDocument(
            docId = "manual_biostats_qc",
            docTitle = "Manual: Biostatistics & Data QC Protocol",
            sourceType = "manual",
            content = """
                # Biostatistics & Mandatory Data QC Manual

                ## Data Cleaning Rules
                Always inspect missingness, exact duplicates, and numeric outliers (1.5 × IQR fence) before hypothesis testing.
                Columns with >40% missing values require explicit justification or flagging; numeric imputation uses median for skewed biological assays.

                ## Hypothesis Testing & Multiple Testing
                Use Welch's two-sample t-test (unequal variance) or Mann-Whitney U test when sample sizes are small or non-normal.
                Apply Benjamini-Hochberg (BH) False Discovery Rate correction across multi-gene or multi-compound screens; report both raw p-value and adjusted FDR (threshold q < 0.05).

                ## Adaptive RAM Strategy
                Tables under 250 MB with LOW/MODERATE RAM pressure use in_memory_optimized downcasting; larger datasets stream in chunks or spill into SQLite WAL disk tables to avoid OOM crashes.
            """.trimIndent(),
        ),
        IndexedRagDocument(
            docId = "manual_medchem_admet",
            docTitle = "Manual: Medicinal Chemistry & ADMET Screening",
            sourceType = "manual",
            content = """
                # Medicinal Chemistry & ADMET Screening Manual

                ## Potency Metrics
                Convert IC50 values in nanomolar (nM) to logarithmic potency using pIC50 = 9 - log10(IC50_nM).
                Values above pIC50 8.0 indicate sub-10 nM potent hits; always compare covalent vs reversible binding classes separately during SAR ranking.

                ## Oral Bioavailability & Drug-Likeness
                Lipinski Rule of Five (Ro5): MW <= 500 Da, cLogP <= 5, HBD <= 5, HBA <= 10.
                Veber rules for oral bioavailability: rotatable bonds <= 10 and topological polar surface area (TPSA) <= 140 Å².
                CNS-penetrant candidates typically favor TPSA < 90 Å² and low efflux risk.

                ## Safety Flags
                Flag potential hERG cardiotoxicity (basic amines with high cLogP > 4.0), CYP3A4 inhibition liabilities, and PAINS reactive substructures before lead nomination.
            """.trimIndent(),
        ),
        IndexedRagDocument(
            docId = "manual_multiomics_seq",
            docTitle = "Manual: Multi-Omics & Sequence QC Guide",
            sourceType = "manual",
            content = """
                # Multi-Omics & Sequence QC Manual

                ## Bulk RNA-seq Differential Expression
                Filter low-count genes prior to differential expression testing.
                Standard Volcano plot thresholds: |Log2FC| >= 1.0 (two-fold change) and adjusted FDR <= 0.05.
                Check housekeeping genes such as GAPDH and ACTB for near-zero Log2FC to verify normalization integrity.

                ## FASTA / FASTQ Sequence QC
                Compute sequence length (bp), GC content percentage (normal coding human targets ~40–60% GC), ambiguous N-base fraction (<1%), and open reading frame (ORF) continuity.
                Verify BRCA1, TP53, EGFR, and ERBB2 accessions against Ensembl/UniProt canonical transcripts.
            """.trimIndent(),
        ),
        IndexedRagDocument(
            docId = "manual_exec_docker_notebooks",
            docTitle = "Manual: Docker, Colab, Kaggle & Termux Execution",
            sourceType = "manual",
            content = """
                # Automated Workflow Execution Manual

                ## Local Python Emulator & Termux
                The Executive Terminal executes native python3 automatically when Termux or a Linux runtime is detected, and otherwise switches cleanly to the deterministic embedded Kotlin Python Emulator for CSV summaries, gc_content(), rev_comp(), and descriptive stats.

                ## Docker Workflow Bundle
                Generated Docker workflow ZIPs contain Dockerfile (python:3.11-slim, non-root starkuser), docker-compose.yml, requirements.txt, run_pipeline.py, workflow_notebook.ipynb, kernel-metadata.json, and artifact_manifest.json.
                Run locally with: docker compose up --build

                ## Google Colab & Kaggle Notebooks
                All exported .ipynb files follow nbformat v4 with Colab provenance metadata. Upload directly to https://colab.research.google.com/ or push to Kaggle via `kaggle kernels push -p .` using the bundled kernel-metadata.json.
            """.trimIndent(),
        ),
    )
}
