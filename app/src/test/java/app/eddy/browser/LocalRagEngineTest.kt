package app.eddy.browser

import app.eddy.browser.biotech.LocalRagEngine
import app.eddy.browser.biotech.RagCacheItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRagEngineTest {

    @Test
    fun chunksCsvKeepingHeaderAndMarkdownWithOverlap() {
        val csv = buildString {
            appendLine("Compound,IC50_nM,pIC50")
            for (i in 1..25) appendLine("Cmp_$i,${i * 2}.0,${9.0 - i * 0.1}")
        }
        val csvChunks = LocalRagEngine.chunkDocument("doc1", "egfr.csv", "sample_dataset", csv)
        assertEquals(3, csvChunks.size)
        assertTrue(csvChunks.all { it.content.startsWith("Compound,IC50_nM,pIC50") })

        val longText = "EGFR kinase domain inhibition metrics. ".repeat(40)
        val mdChunks = LocalRagEngine.chunkDocument("doc2", "notes.md", "custom_doc", longText)
        assertTrue(mdChunks.size >= 2)
    }

    @Test
    fun hybridRetrievalRanksRelevantBioChunkFirstWithSynonyms() {
        val egfr = LocalRagEngine.chunkDocument(
            "egfr",
            "sample_egfr_ic50.csv",
            "sample_dataset",
            "Compound,Class,IC50_nM,pIC50\nAfatinib,Covalent,0.5,9.30\nOsimertinib,Covalent,12.0,7.92",
        )
        val rna = LocalRagEngine.chunkDocument(
            "rna",
            "sample_rnaseq_de.csv",
            "sample_dataset",
            "Gene,Log2FC,FDR\nTP53,1.37,0.0019\nCDKN1A,2.50,0.0002",
        )
        val all = egfr + rna

        val ic50Hits = LocalRagEngine.retrieve("What is Afatinib potency?", all, topK = 2)
        assertTrue(ic50Hits.isNotEmpty())
        assertEquals("sample_egfr_ic50.csv", ic50Hits.first().chunk.docTitle)

        val degHits = LocalRagEngine.retrieve("TP53 differential expression Log2FC", all, topK = 2)
        assertTrue(degHits.isNotEmpty())
        assertEquals("sample_rnaseq_de.csv", degHits.first().chunk.docTitle)
    }

    @Test
    fun zeroTokenAnswerAndCacheReuseWorkEndToEnd() {
        val chunks = LocalRagEngine.chunkDocument(
            "egfr",
            "sample_egfr_ic50.csv",
            "sample_dataset",
            "Compound,Class,IC50_nM,pIC50\nAfatinib,Covalent,0.5,9.30\nErlotinib,Reversible,2.0,8.70",
        )
        val first = LocalRagEngine.answerLocally("Afatinib IC50 pIC50", chunks, emptyList())
        assertFalse(first.cacheHit)
        assertTrue(first.hits.isNotEmpty())
        assertTrue(first.tokensSavedEstimate > 0)
        assertTrue(first.answerMarkdown.contains("0 Tokens Spent"))
        assertTrue(first.answerMarkdown.contains("sample_egfr_ic50.csv"))

        val cache = listOf(
            RagCacheItem(
                queryHash = first.queryHash,
                normalizedQuery = first.normalizedQuery,
                originalQuery = "Afatinib IC50 pIC50",
                answerMarkdown = first.answerMarkdown,
                sourceChunkIds = first.hits.map { it.chunk.id },
                hitCount = 1,
                tokensSavedEstimate = first.tokensSavedEstimate,
            ),
        )

        val hit = LocalRagEngine.findCacheHit("pIC50 IC50 Afatinib", cache)
        assertNotNull(hit)

        val second = LocalRagEngine.answerLocally("pIC50 IC50 Afatinib", chunks, cache)
        assertTrue(second.cacheHit)
        assertEquals(1.0, second.confidence, 0.001)
        assertTrue(second.answerMarkdown.contains("cache"))
    }

    @Test
    fun compactContextPromptRespectsCharBudget() {
        val chunks = LocalRagEngine.chunkDocument(
            "d1",
            "report.md",
            "artifact",
            "TP53 upregulation drives CDKN1A and BAX apoptotic signaling. ".repeat(30),
        )
        val ctx = LocalRagEngine.buildCompactContextPrompt("TP53 CDKN1A", chunks, maxChars = 400)
        assertTrue(ctx.isNotBlank())
        assertTrue(ctx.length <= 400)
    }
}
