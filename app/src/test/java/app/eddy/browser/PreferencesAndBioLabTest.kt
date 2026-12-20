package app.eddy.browser

import app.eddy.browser.biotech.BioComputation
import app.eddy.browser.biotech.InteractiveScientificCharts
import app.eddy.browser.biotech.ScientificAllowlist
import app.eddy.browser.biotech.StarkUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesAndBioLabTest {

    @Test
    fun urlValidatorAcceptsValidHttpAndHttpsAndRejectsUnsafeSchemes() {
        assertTrue(StarkUrlValidator.isValidHttpUrl("https://api.ncbi.nlm.nih.gov/"))
        assertTrue(StarkUrlValidator.isValidHttpUrl("http://10.0.2.2:8000"))
        assertFalse(StarkUrlValidator.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(StarkUrlValidator.isValidHttpUrl("file:///etc/passwd"))
        assertFalse(StarkUrlValidator.isValidHttpUrl("https://example.com/with space"))
        assertFalse(StarkUrlValidator.isValidHttpUrl("https://evil..com/"))

        assertTrue(StarkUrlValidator.isValidEndpointPath("/health"))
        assertFalse(StarkUrlValidator.isValidEndpointPath("health"))
        assertFalse(StarkUrlValidator.isValidEndpointPath("/api/../secret"))
        assertFalse(StarkUrlValidator.isValidEndpointPath("https://other.com/api"))
    }

    @Test
    fun scientificAllowlistExcludesRemovedAdmetPortals() {
        assertFalse(ScientificAllowlist.isApprovedUrl("https://tox.charite.de/protox3/"))
        assertFalse(ScientificAllowlist.isApprovedUrl("https://admetlab3.scbdd.com/"))
        assertFalse(ScientificAllowlist.isApprovedUrl("https://admet.ai.greenstonebio.com/"))

        val ids = ScientificAllowlist.PORTALS.map { it.id }.toSet()
        assertFalse("protox3" in ids)
        assertFalse("admetlab3" in ids)
        assertFalse("admetai" in ids)
    }

    @Test
    fun dnaAnalysisComputesGcProfileAndOrfMetrics() {
        val fasta = ">TestORF\nATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAATGTCATTAATGCTATGCAGAAAATCTTAGAGTGTCCCATCTGTCTGGAGTTGTAA"
        val res = BioComputation.analyzeDnaSequence(fasta)
        assertEquals("TestORF", res.header)
        assertTrue(res.lengthBp > 80)
        assertTrue(res.gcWindowProfile.isNotEmpty())
        assertTrue(res.orfCount >= 1)
        assertTrue(res.longestOrfAa >= 20)

        val chart = InteractiveScientificCharts.fromDnaSequence(fasta)
        assertNotNull(chart)
        val spec = InteractiveScientificCharts.parsePlotSpec(chart)
        assertNotNull(spec)
        assertTrue(spec!!.traces.isNotEmpty())
    }
}
