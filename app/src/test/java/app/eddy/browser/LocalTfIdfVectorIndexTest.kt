package app.eddy.browser

import app.eddy.browser.biotech.LocalRagEngine
import app.eddy.browser.biotech.LocalTfIdfVectorIndex
import app.eddy.browser.biotech.ScientificManualsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class LocalTfIdfVectorIndexTest {

    @Test
    fun denseVectorIsNormalizedAndBase64RoundTrips() {
        val vec = LocalTfIdfVectorIndex.embedText("Lipinski Rule of Five oral bioavailability TPSA cLogP")
        assertEquals(LocalTfIdfVectorIndex.VECTOR_DIMS, vec.size)
        val norm = sqrt(vec.sumOf { (it * it).toDouble() })
        assertEquals(1.0, norm, 1e-4)

        val encoded = LocalTfIdfVectorIndex.encodeVectorBase64(vec)
        val decoded = LocalTfIdfVectorIndex.decodeVectorBase64(encoded)
        assertNotNull(decoded)
        assertEquals(LocalTfIdfVectorIndex.VECTOR_DIMS, decoded!!.size)
        for (i in vec.indices) {
            assertEquals(vec[i], decoded[i], 1e-5f)
        }
    }

    @Test
    fun hybridSearchFindsScientificManualsByConceptAndTfIdf() {
        val allChunks = ScientificManualsCatalog.manuals.flatMap { manual ->
            LocalRagEngine.chunkDocument(manual.docId, manual.docTitle, manual.sourceType, manual.content)
        }
        val admetHits = LocalTfIdfVectorIndex.hybridSearch(
            query = "drug oral bioavailability permeability safety",
            chunks = allChunks,
            sourceFilter = "manual",
            topK = 3,
        )
        assertTrue(admetHits.isNotEmpty())
        assertEquals("manual_medchem_admet", admetHits.first().chunk.docId)
        assertTrue(admetHits.first().vectorScore > 0.0)
        assertTrue(admetHits.first().tfidfScore > 0.0)

        val statsHits = LocalTfIdfVectorIndex.hybridSearch(
            query = "Welch Benjamini Hochberg multiple testing",
            chunks = allChunks,
            sourceFilter = "manual",
            topK = 2,
        )
        assertTrue(statsHits.isNotEmpty())
        assertEquals("manual_biostats_qc", statsHits.first().chunk.docId)
    }

    @Test
    fun sourceFilterIsolatesProjectTranscriptsFromManuals() {
        val manualChunks = LocalRagEngine.chunkDocument(
            "manual_1",
            "Manual: RNA-seq Guide",
            "manual",
            "Standard Volcano plot thresholds Log2FC and adjusted FDR.",
        )
        val transcriptChunks = LocalRagEngine.chunkDocument(
            "transcript_proj_1",
            "Transcript: Kinase Sprint",
            "transcript",
            "[USER] Check Osimertinib covalent binding\n[ASSISTANT] Osimertinib achieved pIC50 7.92 in our screening run.",
        )
        val corpus = manualChunks + transcriptChunks

        val transcriptOnly = LocalTfIdfVectorIndex.hybridSearch(
            query = "Osimertinib covalent pIC50",
            chunks = corpus,
            sourceFilter = "transcript",
            topK = 5,
        )
        assertTrue(transcriptOnly.isNotEmpty())
        assertTrue(transcriptOnly.all { it.chunk.sourceType == "transcript" })
        assertEquals("transcript_proj_1", transcriptOnly.first().chunk.docId)

        val manualOnly = LocalTfIdfVectorIndex.hybridSearch(
            query = "Volcano FDR",
            chunks = corpus,
            sourceFilter = "manual",
            topK = 5,
        )
        assertTrue(manualOnly.isNotEmpty())
        assertTrue(manualOnly.all { it.chunk.sourceType == "manual" })

        val stats = LocalTfIdfVectorIndex.computeStats(corpus)
        assertEquals(corpus.size, stats.totalChunks)
        assertEquals(manualChunks.size, stats.manualChunks)
        assertEquals(transcriptChunks.size, stats.transcriptChunks)
        assertEquals(128, stats.vectorDims)
        assertTrue(stats.vocabSize > 10)
    }
}
