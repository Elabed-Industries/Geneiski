package app.eddy.browser

import app.eddy.browser.biotech.ChatSlashAndSequenceHelper
import app.eddy.browser.biotech.SlashCommandResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSlashAndSequenceHelperTest {

    @Test
    fun matchingCommandsFiltersByPrefixAndStopsAfterSpace() {
        val all = ChatSlashAndSequenceHelper.matchingCommands("/")
        assertEquals(7, all.size)

        val o = ChatSlashAndSequenceHelper.matchingCommands("/o")
        assertEquals(listOf("/orf"), o.map { it.command })

        val afterSpace = ChatSlashAndSequenceHelper.matchingCommands("/orf ATGC")
        assertTrue(afterSpace.isEmpty())

        val normal = ChatSlashAndSequenceHelper.matchingCommands("hello")
        assertTrue(normal.isEmpty())
    }

    @Test
    fun extractSequenceDetectsFastaDnaAndProteinWithoutFalsePositives() {
        val fasta = "Check this:\n>EGFR_exon\nATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAA"
        val extractedFasta = ChatSlashAndSequenceHelper.extractSequenceFromText(fasta)
        assertNotNull(extractedFasta)
        assertTrue(extractedFasta!!.startsWith(">EGFR_exon\n"))

        val inlineDna = "Please analyze ATGCGATCGTACGATCGATCGATCGTACGATC today"
        assertEquals("ATGCGATCGTACGATCGATCGATCGTACGATC", ChatSlashAndSequenceHelper.extractSequenceFromText(inlineDna))

        val protein = "Sequence: MKWVTFISLLFLFSSAYSRGVFRRDAHKSEVAHRFKDLGEENFKALVLIAFAQ"
        assertEquals(
            "MKWVTFISLLFLFSSAYSRGVFRRDAHKSEVAHRFKDLGEENFKALVLIAFAQ",
            ChatSlashAndSequenceHelper.extractSequenceFromText(protein),
        )

        assertNull(ChatSlashAndSequenceHelper.extractSequenceFromText("Check https://example.com/ATGCGATCGTACGATCGATCGATC"))
        assertNull(ChatSlashAndSequenceHelper.extractSequenceFromText("What is the function of BRCA1 in DNA repair?"))
    }

    @Test
    fun slashCommandsExecuteOnDeviceAndReuseContextSequence() {
        val help = ChatSlashAndSequenceHelper.executeSlashCommand("/help", null)
        assertTrue(help is SlashCommandResult.Handled)
        assertTrue((help as SlashCommandResult.Handled).markdown.contains("/orf"))

        val dna = "ATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAATGTCATTAATGCTATGCAGAAAATCTTAGAGTGTCCCATCTGTCTGGAGTTGTAA"
        val gc = ChatSlashAndSequenceHelper.executeSlashCommand("/gc", dna)
        assertTrue(gc is SlashCommandResult.Handled)
        assertTrue((gc as SlashCommandResult.Handled).markdown.contains("GC Content"))

        val orf = ChatSlashAndSequenceHelper.executeSlashCommand("/orf $dna", null)
        assertTrue(orf is SlashCommandResult.Handled)
        assertTrue((orf as SlashCommandResult.Handled).markdown.contains("6-Frame ORF Map"))

        val tr = ChatSlashAndSequenceHelper.executeSlashCommand("/translate $dna", null)
        assertTrue(tr is SlashCommandResult.Handled)
        assertTrue((tr as SlashCommandResult.Handled).markdown.contains("mRNA"))

        val primer = ChatSlashAndSequenceHelper.executeSlashCommand("/primer ATGCGATCGTACGATCGATC GATCGTACGATCGCATCGAT", null)
        assertTrue(primer is SlashCommandResult.Handled)
        assertTrue((primer as SlashCommandResult.Handled).markdown.contains("Primer Dimer Check"))

        assertTrue(ChatSlashAndSequenceHelper.executeSlashCommand("explain EGFR", null) is SlashCommandResult.NotASlashCommand)
    }
}
