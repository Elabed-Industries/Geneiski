package app.eddy.browser

import app.eddy.browser.biotech.BioComputation
import app.eddy.browser.biotech.DimerRiskLevel
import app.eddy.browser.biotech.OrfAndPrimerEngine
import app.eddy.browser.biotech.OrfStartMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrfAndPrimerEngineTest {

    @Test
    fun detectsForwardStrandOrfsAcrossFramesAndFiltersByMinLength() {
        // Frame +1: ATG + 10 sense codons + TAA (11 aa before stop, 36 bp)
        val fwdOrf1 = "ATG" + "GCT".repeat(10) + "TAA"
        // Prefix 1 bp so second ORF sits in frame +2
        val seq = "C" + "TAG" + fwdOrf1 // frame +2: starts at index 4 (1-based pos 5)

        val map = OrfAndPrimerEngine.scanSixFrames(seq, minAa = 10, startMode = OrfStartMode.ATG_ONLY)
        val target = map.orfs.firstOrNull { it.frame == "+2" }
        assertNotNull(target)
        assertEquals('+', target!!.strand)
        assertEquals(5, target.fwdStartNt1Based)
        assertEquals(40, target.fwdEndNt1Based)
        assertEquals(11, target.lengthAa)
        assertEquals("ATG", target.startCodon)
        assertEquals("TAA", target.stopCodon)
        assertEquals("M" + "A".repeat(10) + "*", target.proteinSeq)

        val stricter = OrfAndPrimerEngine.scanSixFrames(seq, minAa = 15, startMode = OrfStartMode.ATG_ONLY)
        assertTrue(stricter.orfs.none { it.frame == "+2" })
    }

    @Test
    fun detectsReverseStrandOrfAndMapsForwardCoordinatesAccurately() {
        // Reverse-strand ORF: ATG + 12 codons + TGA on reverse complement
        val revCoding = "ATG" + "AAA".repeat(12) + "TGA" // 42 bp
        val flankLeft = "CCCCC"  // 5 bp
        val flankRight = "GGGGG" // 5 bp
        val forwardSeq = flankLeft + BioComputation.reverseComplement(revCoding) + flankRight

        val map = OrfAndPrimerEngine.scanSixFrames(forwardSeq, minAa = 10, startMode = OrfStartMode.ATG_ONLY)
        val revOrf = map.orfs.firstOrNull { it.strand == '-' && it.lengthAa == 13 }
        assertNotNull(revOrf)
        assertEquals(6, revOrf!!.fwdStartNt1Based)
        assertEquals(47, revOrf.fwdEndNt1Based)
        assertEquals(42, revOrf.lengthBp)
        assertEquals("M" + "K".repeat(12) + "*", revOrf.proteinSeq)
        assertEquals(revCoding, revOrf.nucleotideSeq)
    }

    @Test
    fun supportsAlternativeStartCodonsAndPartialBoundaryOrf() {
        val altSeq = "GTG" + "GGA".repeat(11) // 36 bp, no stop codon, GTG start
        val atgOnly = OrfAndPrimerEngine.scanSixFrames(altSeq, minAa = 10, startMode = OrfStartMode.ATG_ONLY)
        assertTrue(atgOnly.orfs.none { it.frame == "+1" })

        val altMode = OrfAndPrimerEngine.scanSixFrames(altSeq, minAa = 10, startMode = OrfStartMode.ALTERNATIVE)
        val partial = altMode.orfs.firstOrNull { it.frame == "+1" }
        assertNotNull(partial)
        assertTrue(partial!!.isPartial)
        assertEquals("GTG", partial.startCodon)
        assertEquals("—", partial.stopCodon)
        assertEquals(12, partial.lengthAa)
    }

    @Test
    fun flagsHighRisk3PrimeCrossDimerAndSelfDimer() {
        val fwd = "ATGGATTTATCTGCTCTTCGGATCC"
        val rev = "CAGTACGTTTGACGAATTGGGATCC" // GGATCC palindrome at 3' ends

        val report = OrfAndPrimerEngine.evaluatePrimerPair(fwd, rev, naConcMm = 50.0)
        assertNotNull(report.crossDimer)
        assertEquals(DimerRiskLevel.HIGH, report.crossDimer!!.riskLevel)
        assertTrue(report.crossDimer.involves3PrimeEnd)
        assertTrue(report.crossDimer.maxConsecutiveMatches >= 6)
        assertTrue(report.crossDimer.estimatedDeltaGKcal < -5.0)
        assertEquals(DimerRiskLevel.HIGH, report.overallRisk)
    }

    @Test
    fun evaluatesCleanPrimerPairHairpinAndDesignWarnings() {
        val cleanFwd = "ATGACCTGGAAGAGCTTCAG"
        val cleanRev = "CTGAATCCTGCTCCACATGC"
        val cleanReport = OrfAndPrimerEngine.evaluatePrimerPair(cleanFwd, cleanRev, naConcMm = 50.0)
        assertTrue(cleanReport.tmDiffCelsius <= 5.0)
        assertEquals(20, cleanReport.forward.lengthNt)
        assertTrue(cleanReport.forward.hasGcClamp3Prime)

        // Strong stem-loop hairpin: 6-bp GC-rich stem around 4-nt loop
        val hairpinPrimer = "GCGCGCAAAAGCGCGCAAAA"
        val hp = OrfAndPrimerEngine.findBestHairpin(hairpinPrimer, "Hairpin Test")
        assertNotNull(hp)
        assertTrue(hp!!.maxConsecutiveMatches >= 6)
        assertTrue(hp.estimatedDeltaGKcal < -4.0)
        assertEquals(DimerRiskLevel.HIGH, hp.riskLevel)

        // Homopolymer + no GC clamp warnings
        val badSingle = OrfAndPrimerEngine.evaluatePrimerPair("AAAAATTTTTAAAAAATTTT", "GCGCGCGCGCGCGCGCGC")
        assertTrue(badSingle.forward.maxPolyXRun >= 5)
        assertTrue(badSingle.forward.warnings.any { it.contains("Homopolymer") })
        assertTrue(badSingle.reverse.warnings.any { it.contains("High GC") })
    }

    @Test
    fun suggestFlankingPrimersProducesValidReverseComplement() {
        val template = "ATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAATGTCATTAATGCTATGCAGAAA"
        val (fwd, rev) = OrfAndPrimerEngine.suggestFlankingPrimers(template, targetLength = 20)
        assertEquals(template.take(20), fwd)
        assertEquals(BioComputation.reverseComplement(template.takeLast(20)), rev)
    }
}
