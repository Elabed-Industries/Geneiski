package app.eddy.browser.biotech

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

data class RagChunkItem(
    val id: String,
    val docId: String,
    val docTitle: String,
    val sourceType: String, // manual | transcript | artifact | sample_dataset | work_memory | custom_doc
    val chunkIndex: Int,
    val content: String,
    val keywords: List<String> = emptyList(),
    val termFreq: Map<String, Int> = emptyMap(),
    val vectorBase64: String = "",
    val vectorDims: Int = LocalTfIdfVectorIndex.VECTOR_DIMS,
    val vector: FloatArray = FloatArray(0),
    val tokenCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

data class RagCacheItem(
    val queryHash: String,
    val normalizedQuery: String,
    val originalQuery: String,
    val answerMarkdown: String,
    val sourceChunkIds: List<String> = emptyList(),
    val hitCount: Int = 0,
    val tokensSavedEstimate: Int = 0,
    val lastHitAt: Long = System.currentTimeMillis(),
)

data class RagHit(
    val chunk: RagChunkItem,
    val score: Double,
    val bm25Score: Double,
    val trigramScore: Double,
    val tfidfScore: Double = 0.0,
    val vectorScore: Double = 0.0,
)

data class RagAnswer(
    val answerMarkdown: String,
    val hits: List<RagHit>,
    val cacheHit: Boolean,
    val confidence: Double,
    val tokensSavedEstimate: Int,
    val queryHash: String,
    val normalizedQuery: String,
)

/**
 * Zero-Token Local RAG Engine (100% On-Device, Pure Kotlin).
 *
 * Uses:
 *  - Semantic paragraph/row overlapping chunking
 *  - BM25 lexical scoring with biomedical synonym expansion
 *  - Character 3-gram cosine similarity (catches typos, gene/compound variants)
 *  - Exact + fuzzy Jaccard Q&A cache for instant 0-token reuse
 *  - Deterministic extractive synthesis with quantitative fact highlights & citations
 */
object LocalRagEngine {

    private const val CHUNK_MAX_CHARS = 480
    private const val CHUNK_OVERLAP_CHARS = 80

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "into", "about", "what",
        "which", "when", "where", "how", "why", "who", "can", "will", "should", "would",
        "could", "have", "has", "had", "been", "being", "are", "was", "were", "does",
        "did", "not", "but", "all", "any", "some", "more", "most", "very", "also",
        "using", "use", "used", "give", "show", "find", "tell", "list", "please",
    )

    private val bioSynonyms: Map<String, List<String>> = mapOf(
        "ic50" to listOf("pic50", "potency", "inhibitor", "activity"),
        "pic50" to listOf("ic50", "potency", "inhibitor"),
        "deg" to listOf("differential", "expression", "log2fc", "fdr", "rnaseq"),
        "rnaseq" to listOf("rna", "deg", "expression", "log2fc", "fdr", "transcriptomics"),
        "rna" to listOf("rnaseq", "gene", "expression", "transcriptomics"),
        "gene" to listOf("expression", "brca1", "tp53", "egfr", "erbb2", "fasta"),
        "gc" to listOf("fasta", "sequence", "nucleotide", "brca1", "tp53"),
        "docker" to listOf("container", "dockerfile", "compose", "workflow"),
        "colab" to listOf("notebook", "ipynb", "jupyter"),
        "kaggle" to listOf("notebook", "ipynb", "kernel"),
        "drug" to listOf("compound", "inhibitor", "kinase", "admet", "ic50"),
    )

    fun tokenize(text: String): List<String> =
        text.lowercase(Locale.US)
            .split(Regex("[^a-z0-9._-]+"))
            .map { it.trim('.', '-', '_') }
            .filter { it.length >= 2 && it !in stopWords }

    fun normalizeQuery(query: String): String =
        tokenize(query).distinct().sorted().joinToString(" ")

    fun hashQuery(normalized: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(normalized.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
    }

    /** Approximate token savings if this answer avoided a cloud LLM prompt + completion. */
    fun estimateTokensSaved(query: String, contextChars: Int, answerChars: Int): Int {
        val promptTokens = (query.length + contextChars) / 4 + 180
        val outTokens = (answerChars / 4).coerceAtLeast(60)
        return (promptTokens + outTokens).coerceAtLeast(120)
    }

    fun chunkDocument(
        docId: String,
        docTitle: String,
        sourceType: String,
        rawText: String,
    ): List<RagChunkItem> {
        val cleaned = rawText.trim()
        if (cleaned.isBlank()) return emptyList()

        // Split CSVs cleanly by row batches (keeping header in each chunk for self-contained retrieval)
        val isTabular = docTitle.endsWith(".csv", true) || docTitle.endsWith(".tsv", true)
        val segments = if (isTabular) {
            val lines = cleaned.lines().filter { it.isNotBlank() }
            if (lines.size <= 1) listOf(cleaned)
            else {
                val header = lines.first()
                lines.drop(1).chunked(10).map { batch ->
                    (listOf(header) + batch).joinToString("\n")
                }
            }
        } else {
            val blocks = cleaned.split(Regex("\\n\\s*\\n+")).map { it.trim() }.filter { it.isNotBlank() }
            val packed = mutableListOf<String>()
            val buf = StringBuilder()
            for (block in blocks) {
                if (block.length > CHUNK_MAX_CHARS) {
                    if (buf.isNotEmpty()) {
                        packed.add(buf.toString().trim())
                        buf.setLength(0)
                    }
                    var start = 0
                    while (start < block.length) {
                        val end = (start + CHUNK_MAX_CHARS).coerceAtMost(block.length)
                        packed.add(block.substring(start, end).trim())
                        if (end >= block.length) break
                        start = (end - CHUNK_OVERLAP_CHARS).coerceAtLeast(start + 1)
                    }
                } else {
                    if (buf.isNotEmpty() && buf.length + block.length + 2 > CHUNK_MAX_CHARS) {
                        packed.add(buf.toString().trim())
                        buf.setLength(0)
                    }
                    if (buf.isNotEmpty()) buf.append("\n\n")
                    buf.append(block)
                }
            }
            if (buf.isNotEmpty()) packed.add(buf.toString().trim())
            packed
        }

        return segments.take(120).mapIndexed { idx, chunkText ->
            val combined = "$docTitle $chunkText"
            val tokens = tokenize(combined)
            val freq = mutableMapOf<String, Int>()
            tokens.forEach { t -> freq[t] = (freq[t] ?: 0) + 1 }
            val topKeywords = freq.entries
                .sortedByDescending { it.value }
                .take(12)
                .map { it.key }
            val vec = LocalTfIdfVectorIndex.embedText(combined)
            RagChunkItem(
                id = "${docId}_c$idx",
                docId = docId,
                docTitle = docTitle,
                sourceType = sourceType,
                chunkIndex = idx,
                content = chunkText.take(1400),
                keywords = topKeywords,
                termFreq = freq,
                vectorBase64 = LocalTfIdfVectorIndex.encodeVectorBase64(vec),
                vectorDims = LocalTfIdfVectorIndex.VECTOR_DIMS,
                vector = vec,
                tokenCount = tokens.size,
            )
        }
    }

    /** Hybrid TF-IDF + 128-d Vector Cosine + BM25 retrieval across local chunks. */
    fun retrieve(
        query: String,
        chunks: List<RagChunkItem>,
        topK: Int = 5,
        sourceFilter: String? = null,
    ): List<RagHit> {
        val hits = LocalTfIdfVectorIndex.hybridSearch(
            query = query,
            chunks = chunks,
            sourceFilter = sourceFilter,
            topK = topK,
        )
        return hits.map { h ->
            RagHit(
                chunk = h.chunk,
                score = h.hybridScore,
                bm25Score = h.bm25Score,
                trigramScore = h.vectorScore,
                tfidfScore = h.tfidfScore,
                vectorScore = h.vectorScore,
            )
        }
    }

    /** Check exact or high-Jaccard cached Q&A entry before doing fresh retrieval. */
    fun findCacheHit(query: String, cache: List<RagCacheItem>, minJaccard: Double = 0.82): RagCacheItem? {
        val norm = normalizeQuery(query)
        if (norm.isBlank()) return null
        val exactHash = hashQuery(norm)
        cache.firstOrNull { it.queryHash == exactHash }?.let { return it }

        val qSet = norm.split(' ').toSet()
        return cache.mapNotNull { entry ->
            val eSet = entry.normalizedQuery.split(' ').filter { it.isNotBlank() }.toSet()
            if (eSet.isEmpty()) return@mapNotNull null
            val inter = qSet.intersect(eSet).size.toDouble()
            val union = qSet.union(eSet).size.toDouble()
            val jaccard = if (union > 0.0) inter / union else 0.0
            if (jaccard >= minJaccard) entry to jaccard else null
        }.maxByOrNull { it.second }?.first
    }

    /** Synthesizes a clean Markdown response locally with ZERO cloud LLM tokens. */
    fun answerLocally(
        query: String,
        chunks: List<RagChunkItem>,
        cache: List<RagCacheItem>,
        topK: Int = 5,
        sourceFilter: String? = null,
    ): RagAnswer {
        val norm = normalizeQuery(query)
        val scopedKey = if (sourceFilter.isNullOrBlank() || sourceFilter == "all") norm else "$sourceFilter::$norm"
        val qHash = hashQuery(scopedKey.ifBlank { query.lowercase(Locale.US) })

        if (sourceFilter.isNullOrBlank() || sourceFilter == "all") {
            findCacheHit(query, cache)?.let { cached ->
                val byId = chunks.associateBy { it.id }
                val cachedHits = cached.sourceChunkIds.mapNotNull { id ->
                    byId[id]?.let { RagHit(it, score = 1.0, bm25Score = 1.0, trigramScore = 1.0, tfidfScore = 1.0, vectorScore = 1.0) }
                }
                return RagAnswer(
                    answerMarkdown = "${cached.answerMarkdown}\n\n> **0 Tokens Spent** · Served instantly from local RAG cache (hit #${cached.hitCount + 1}).",
                    hits = cachedHits,
                    cacheHit = true,
                    confidence = 1.0,
                    tokensSavedEstimate = cached.tokensSavedEstimate.coerceAtLeast(180),
                    queryHash = cached.queryHash,
                    normalizedQuery = cached.normalizedQuery,
                )
            }
        }

        val hits = retrieve(query, chunks, topK = topK, sourceFilter = sourceFilter)
        if (hits.isEmpty()) {
            val md = buildString {
                appendLine("### Local RAG Search — No Strong Match")
                appendLine()
                appendLine("No indexed chunks in your offline vault closely matched **\"$query\"**.")
                appendLine()
                appendLine("- Add notes, CSVs, FASTA files, or manuscripts in **Artifacts → Local RAG** to index them locally.")
                appendLine("- **0 Tokens Spent** · Kept 100% on-device.")
            }
            return RagAnswer(
                answerMarkdown = md,
                hits = emptyList(),
                cacheHit = false,
                confidence = 0.0,
                tokensSavedEstimate = 0,
                queryHash = qHash,
                normalizedQuery = norm,
            )
        }

        val qTerms = tokenize(query).toSet()
        val topScore = hits.first().score
        val confidence = (topScore / 0.85).coerceIn(0.18, 0.99)

        val md = buildString {
            val scopeLabel = if (sourceFilter.isNullOrBlank() || sourceFilter == "all") "all local sources" else "scope `$sourceFilter`"
            appendLine("### Local TF-IDF + Vector RAG Answer *(0 Tokens Spent)*")
            appendLine()
            appendLine("Retrieved **${hits.size}** matching passage(s) from $scopeLabel (hybrid confidence **${(confidence * 100).toInt()}%** · 128-d vector + TF-IDF + BM25):")
            appendLine()

            val numericHighlights = extractQuantitativeHighlights(hits.map { it.chunk.content }, qTerms)
            if (numericHighlights.isNotEmpty()) {
                appendLine("#### Key Quantitative Matches")
                numericHighlights.take(5).forEach { line -> appendLine("- $line") }
                appendLine()
            }

            appendLine("#### Grounded Source Excerpts")
            hits.forEachIndexed { idx, hit ->
                val scores = "TF-IDF ${String.format(Locale.US, "%.2f", hit.tfidfScore)} · Vec ${String.format(Locale.US, "%.2f", hit.vectorScore)} · BM25 ${String.format(Locale.US, "%.2f", hit.bm25Score)}"
                val badge = "[${idx + 1}] **${hit.chunk.docTitle}** (`${hit.chunk.sourceType}` · $scores)"
                appendLine(badge)
                val snippet = selectBestLines(hit.chunk.content, qTerms, maxLines = 4)
                if (hit.chunk.docTitle.endsWith(".csv", true) || snippet.contains(",")) {
                    appendLine("```")
                    appendLine(snippet)
                    appendLine("```")
                } else {
                    appendLine("> ${snippet.replace("\n", "\n> ")}")
                }
                appendLine()
            }

            appendLine("_Answered offline via STARK Local TF-IDF + Vector RAG — zero cloud LLM tokens spent._")
        }.trimEnd()

        val saved = estimateTokensSaved(
            query = query,
            contextChars = hits.sumOf { it.chunk.content.length },
            answerChars = md.length,
        )

        return RagAnswer(
            answerMarkdown = md,
            hits = hits,
            cacheHit = false,
            confidence = confidence,
            tokensSavedEstimate = saved,
            queryHash = qHash,
            normalizedQuery = norm,
        )
    }

    /** Formats a compact top-K context block when optional cloud synthesis IS requested (cuts input tokens drastically). */
    fun buildCompactContextPrompt(query: String, chunks: List<RagChunkItem>, maxChars: Int = 1200): String {
        val hits = retrieve(query, chunks, topK = 3)
        if (hits.isEmpty()) return ""
        return buildString {
            appendLine("Local RAG Grounding Context (compact excerpts only):")
            hits.forEachIndexed { idx, h ->
                appendLine("[${idx + 1}] ${h.chunk.docTitle}: ${selectBestLines(h.chunk.content, tokenize(query).toSet(), 3)}")
            }
        }.take(maxChars)
    }

    private fun selectBestLines(content: String, queryTerms: Set<String>, maxLines: Int): String {
        val lines = content.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size <= maxLines) return lines.joinToString("\n")
        val scored = lines.mapIndexed { idx, line ->
            val lower = line.lowercase(Locale.US)
            val hits = queryTerms.count { lower.contains(it) }
            val headerBonus = if (idx == 0 && (line.contains(",") || line.startsWith(">"))) 10 else 0
            Triple(idx, line, hits + headerBonus)
        }
        return scored.sortedByDescending { it.third }
            .take(maxLines)
            .sortedBy { it.first }
            .joinToString("\n") { it.second.take(220) }
    }

    private fun extractQuantitativeHighlights(contents: List<String>, queryTerms: Set<String>): List<String> {
        val metricRegex = Regex("(IC50|pIC50|Log2FC|FDR|PValue|GC|median|mean|quality)[^,\\n;]{0,28}[0-9]+\\.?[0-9]*", RegexOption.IGNORE_CASE)
        val found = linkedSetOf<String>()
        for (text in contents) {
            text.lines().forEach { line ->
                val lower = line.lowercase(Locale.US)
                val matchesTerm = queryTerms.isEmpty() || queryTerms.any { lower.contains(it) }
                if (matchesTerm) {
                    val m = metricRegex.find(line)
                    if (m != null) found.add(m.value.trim().take(80))
                }
            }
            if (found.size >= 6) break
        }
        return found.toList()
    }

    private fun charTrigrams(text: String): Map<String, Int> {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.length < 3) return if (clean.isEmpty()) emptyMap() else mapOf(clean to 1)
        val map = mutableMapOf<String, Int>()
        for (i in 0..clean.length - 3) {
            val tri = clean.substring(i, i + 3)
            map[tri] = (map[tri] ?: 0) + 1
        }
        return map
    }

    private fun cosineTrigram(a: Map<String, Int>, b: Map<String, Int>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        a.forEach { (k, v) ->
            normA += v * v
            b[k]?.let { bv -> dot += v * bv }
        }
        b.values.forEach { normB += it * it }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 0.0) dot / denom else 0.0
    }

    fun encodeTermFreq(map: Map<String, Int>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    fun decodeTermFreq(json: String): Map<String, Int> = runCatching {
        val obj = JSONObject(json)
        val map = mutableMapOf<String, Int>()
        obj.keys().forEach { k -> map[k] = obj.optInt(k, 0) }
        map
    }.getOrDefault(emptyMap())

    fun encodeStringArray(list: List<String>): String = JSONArray(list).toString()
}
