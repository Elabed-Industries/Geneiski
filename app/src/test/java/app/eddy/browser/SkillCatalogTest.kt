package app.eddy.browser

import app.eddy.browser.biotech.SkillCatalog
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SkillCatalogTest {
    private val catalog = SkillCatalog { File("src/main/assets/biogen/skills-index.json").readText() }
    @Test fun exactSkillAndRoute() {
        val s = catalog.byId("clinical-biostatistics/survival-analysis")!!
        assertEquals("statistics", s.route)
        assertTrue(s.scope.contains("log-rank"))
        assertEquals("external", catalog.byId("differential-expression/deseq2-basics")!!.route)
        assertEquals("reference", catalog.byId("clawhub-installer/clawhub-installer")!!.route)
        assertNull(catalog.byId("../../secret"))
    }
    @Test fun searchesAreBoundedAndRelevant() {
        assertEquals("differential-expression/deseq2-basics", catalog.rank("differential-expression/deseq2-basics").first().id)
        assertTrue(catalog.rank("DESeq2 differential expression").any { it.family == "differential-expression" })
        assertTrue(catalog.rank("Kaplan Meier survival analysis").any { it.id == "clinical-biostatistics/survival-analysis" })
        assertTrue(catalog.rank("hello").isEmpty())
        assertTrue(catalog.rank("RNA seq single cell", 100).size <= 3)
    }
    @Test fun scientificSourcesAndPlans() {
        assertEquals("qc", catalog.byId("scientific-genomics/biopython")!!.route)
        assertEquals("reference", catalog.byId("scientific-clinical-research/treatment-plans")!!.route)
        assertTrue(catalog.rank("scientific-genomics/biopython").first().id == "scientific-genomics/biopython")
        val plan = catalog.byId("stark-workflows/data-to-paper")!!
        assertTrue(plan.workflow)
        assertTrue(plan.dependencies.any { it.startsWith("scientific-") })
        assertTrue(plan.dependencies.any { it.startsWith("experimental-design/") })
        assertTrue(catalog.context("scientific-genomics/biopython").length <= 1050)
    }
    @Test fun contextIsMetadataNotExecution() {
        val c = catalog.context("workflows/atacseq-pipeline")
        assertTrue(c.contains("advisory only"))
        assertTrue(c.contains("external"))
        assertTrue(c.length <= 1050)
        assertFalse(c.contains("samtools ampliconclip"))
        val skill=catalog.byId("workflows/atacseq-pipeline")!!
        assertTrue(skill.dependencies.isNotEmpty())
        assertTrue(catalog.draft(skill).contains("Do not run anything"))
    }
}
