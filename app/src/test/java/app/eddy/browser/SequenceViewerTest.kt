package app.eddy.browser

import app.eddy.browser.biotech.SequenceHighlighter
import app.eddy.browser.biotech.SequenceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SequenceViewerTest {

    @Test
    fun detectsDnaRnaAndProteinCorrectly() {
        val dna = SequenceHighlighter.parseSequenceInput(">BRCA1\natggatttatctgctcttc 123\n")
        assertEquals("BRCA1", dna.header)
        assertEquals("ATGGATTTATCTGCTCTTC", dna.cleaned)
        assertEquals(SequenceType.DNA, dna.detectedType)

        val rna = SequenceHighlighter.parseSequenceInput(">mRNA_demo\nAUGGAUUUAUCUGCUCUUC")
        assertEquals(SequenceType.RNA, rna.detectedType)

        val protein = SequenceHighlighter.parseSequenceInput(">INS\nMALWMRLLPLLALLALWGPDPAAAFVNQHLCGSHLVEALYLVCGERGFFYTPKTRR*")
        assertEquals(SequenceType.PROTEIN, protein.detectedType)
    }

    @Test
    fun dnaToRnaAndStatsWorkAsExpected() {
        val dna = "ATGGATTTATAA"
        assertEquals("AUGGAUUUAUAA", SequenceHighlighter.dnaToRna(dna))

        val dnaStats = SequenceHighlighter.computeStats(dna, SequenceType.DNA)
        assertEquals(12, dnaStats.length)
        assertEquals(1, dnaStats.stopCount)
        assertNotNull(dnaStats.gcPercent)

        val protStats = SequenceHighlighter.computeStats("MALWMR*", SequenceType.PROTEIN)
        assertEquals(7, protStats.length)
        assertEquals(1, protStats.stopCount)
        assertNotNull(protStats.molecularWeightKda)
        assertTrue(protStats.molecularWeightKda!! > 0.5)
    }

    @Test
    fun chunkedLinesAndOffsetsMapAccurately() {
        val seq = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val lines = SequenceHighlighter.buildChunkedLines(seq, charsPerLine = 20, blockSize = 10)
        assertEquals(2, lines.size)
        assertEquals(1, lines[0].startIndex1Based)
        assertEquals("ABCDEFGHIJ KLMNOPQRST", lines[0].displayText)
        assertEquals(-1, lines[0].charOffsetToSeqIndex[10])
        assertEquals(10, lines[0].charOffsetToSeqIndex[11])
        assertEquals(21, lines[1].startIndex1Based)
    }

    @Test
    fun findsMotifMatchesAndStartStopCodons() {
        val seq = "ATGCCCGAATTCTAGATGAAA"
        val matches = SequenceHighlighter.findMatches(seq, "atg")
        assertEquals(2, matches.size)
        assertEquals(0..2, matches[0])
        assertEquals(15..17, matches[1])

        val (starts, stops) = SequenceHighlighter.findStartStopIndices(seq, SequenceType.DNA)
        assertTrue(0 in starts && 2 in starts)
        assertTrue(12 in stops && 14 in stops)
    }

    @Test
    fun describesResidueWithCodonOrAminoAcidDetails() {
        val dnaDesc = SequenceHighlighter.describeResidue("ATGGAT", 0, SequenceType.DNA)
        assertTrue(dnaDesc.contains("Pos 1"))
        assertTrue(dnaDesc.contains("ATG"))
        assertTrue(dnaDesc.contains("Methionine"))

        val protDesc = SequenceHighlighter.describeResidue("MKD*", 2, SequenceType.PROTEIN)
        assertTrue(protDesc.contains("Aspartate"))
        assertTrue(protDesc.contains("Acidic"))
    }

    @Test
    fun calculatesGcAndMeltingTemperatureForShortAndLongDna() {
        val shortMetrics = app.eddy.browser.biotech.SequenceUtilities.calculateDnaThermalMetrics("ATGCATGC")
        assertEquals(8, shortMetrics.lengthBp)
        assertEquals(50.0, shortMetrics.gcPercent, 0.01)
        assertEquals(24.0, shortMetrics.tmWallaceCelsius, 0.01)
        assertEquals("Wallace (<14 nt)", shortMetrics.recommendedFormulaLabel)

        val longSeq = "ATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAATGTCATTAATGCTATGCAGAAA"
        val tm50 = app.eddy.browser.biotech.SequenceUtilities.calculateDnaThermalMetrics(longSeq, naConcMm = 50.0)
        val tm150 = app.eddy.browser.biotech.SequenceUtilities.calculateDnaThermalMetrics(longSeq, naConcMm = 150.0)
        assertTrue(tm150.tmSaltAdjustedCelsius > tm50.tmSaltAdjustedCelsius)
        assertEquals(60, tm50.lengthBp)
        assertEquals(100.0, tm50.gcPercent + tm50.atPercent, 0.2)
    }

    @Test
    fun transcribesAndTranslatesAcrossFramesAndFormatsFasta() {
        val dna = "ATGGATTTATAA"
        assertEquals("AUGGAUUUAUAA", app.eddy.browser.biotech.SequenceUtilities.transcribeCodingToRna(dna))
        assertEquals("UUAUAAAUCCAU", app.eddy.browser.biotech.SequenceUtilities.transcribeTemplateToMrna(dna))

        assertEquals("MDL*", app.eddy.browser.biotech.SequenceUtilities.translateNucleic(dna, frameOffset = 0))
        assertEquals("WIY", app.eddy.browser.biotech.SequenceUtilities.translateNucleic(dna, frameOffset = 1))
        assertEquals("Met-Asp-Leu-Stop", app.eddy.browser.biotech.SequenceUtilities.toThreeLetterProtein("MDL*"))

        val longDna = "ACGT".repeat(20) // 80 bp
        val fasta = app.eddy.browser.biotech.SequenceUtilities.formatAsFasta(">BRCA1 Demo", longDna, lineWidth = 60, metadata = "DNA len=80bp")
        val lines = fasta.lines()
        assertEquals(">BRCA1 Demo | DNA len=80bp", lines[0])
        assertEquals(60, lines[1].length)
        assertEquals(20, lines[2].length)

        val safeName = app.eddy.browser.biotech.SequenceUtilities.sanitizeFastaFilename(">BRCA1 / Exon 11!", SequenceType.DNA)
        assertTrue(safeName.endsWith(".fasta"))
        assertTrue(!safeName.contains('/'))
    }

    @Test
    fun parsesMultiRecordAndHeaderlessFastaAccurately() {
        val multi = """
            >BRCA1_Exon11
            ATGGATTTATCTGCTCTTC
            GCGTTGAAGAAGTACAAAA

            >TP53_DBD
            AUGGAGGAGCCGCAGUCAG
            >INS_Frag
            MALWMRLLPLLALLALW*
        """.trimIndent()

        val records = app.eddy.browser.biotech.SequenceUtilities.parseMultiFastaRecords(multi)
        assertEquals(3, records.size)
        assertEquals("BRCA1_Exon11", records[0].header)
        assertEquals(SequenceType.DNA, records[0].detectedType)
        assertEquals("ATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAA", records[0].cleaned)
        assertEquals("TP53_DBD", records[1].header)
        assertEquals(SequenceType.RNA, records[1].detectedType)
        assertEquals("INS_Frag", records[2].header)
        assertEquals(SequenceType.PROTEIN, records[2].detectedType)

        val single = app.eddy.browser.biotech.SequenceUtilities.parseMultiFastaRecords("atgcgtacg")
        assertEquals(1, single.size)
        assertEquals("ATGCGTACG", single[0].cleaned)
        assertTrue(app.eddy.browser.biotech.SequenceUtilities.parseMultiFastaRecords("   \n  ").isEmpty())

        assertTrue(app.eddy.browser.biotech.StarkKeystoreCrypto.isEncryptedEnvelope("enc_v1:abc:def"))
        assertTrue(app.eddy.browser.biotech.StarkKeystoreCrypto.needsMigration("legacy-plain-key"))
        assertTrue(!app.eddy.browser.biotech.StarkKeystoreCrypto.needsMigration("enc_v1:abc:def"))
    }
}
