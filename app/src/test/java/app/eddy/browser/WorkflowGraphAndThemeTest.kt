package app.eddy.browser

import androidx.compose.ui.graphics.Color
import app.eddy.browser.biotech.StarkHighContrastDarkPalette
import app.eddy.browser.biotech.StarkThemeMode
import app.eddy.browser.biotech.WorkflowGraphBuilder
import app.eddy.browser.biotech.WorkflowStepUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowGraphAndThemeTest {

    @Test
    fun highContrastDarkPaletteUsesPureBlackAndHighContrastForeground() {
        assertTrue(StarkHighContrastDarkPalette.isDark)
        assertTrue(StarkHighContrastDarkPalette.isHighContrast)
        assertEquals(Color(0xFF000000), StarkHighContrastDarkPalette.bgOuter)
        assertEquals(Color(0xFFFFFFFF), StarkHighContrastDarkPalette.textPrimary)
        assertNotEquals(StarkHighContrastDarkPalette.bgCard, StarkHighContrastDarkPalette.borderSubtle)
        assertEquals(Color(0xFFFFFFFF), StarkHighContrastDarkPalette.ctaPillBg)
        assertEquals(Color(0xFF000000), StarkHighContrastDarkPalette.ctaPillText)
    }

    @Test
    fun themeModeCycleAndPersistenceFallback() {
        assertEquals(StarkThemeMode.HIGH_CONTRAST_DARK, StarkThemeMode.DARK.next())
        assertEquals(StarkThemeMode.LIGHT, StarkThemeMode.HIGH_CONTRAST_DARK.next())
        assertEquals(StarkThemeMode.DARK, StarkThemeMode.LIGHT.next())
        assertEquals(StarkThemeMode.HIGH_CONTRAST_DARK, StarkThemeMode.fromId("high_contrast_dark"))
        assertEquals(StarkThemeMode.DARK, StarkThemeMode.fromId(null, fallbackDark = true))
        assertEquals(StarkThemeMode.LIGHT, StarkThemeMode.fromId(null, fallbackDark = false))
    }

    @Test
    fun presetWorkflowGraphsAreValidDagsWithReasoningAndCode() {
        val presets = WorkflowGraphBuilder.presetGraphs()
        assertEquals(3, presets.size)
        presets.forEach { graph ->
            assertTrue("Graph ${graph.id} must have nodes", graph.nodes.isNotEmpty())
            val ids = graph.nodes.map { it.id }.toSet()
            graph.edges.forEach { edge ->
                assertTrue("Edge source ${edge.fromId} missing in ${graph.id}", edge.fromId in ids)
                assertTrue("Edge target ${edge.toId} missing in ${graph.id}", edge.toId in ids)
            }
            graph.nodes.forEach { node ->
                assertTrue("Node ${node.id} reasoning blank", node.reasoningMarkdown.isNotBlank())
                assertTrue("Node ${node.id} pythonCode blank", node.pythonCode.isNotBlank())
            }
        }
    }

    @Test
    fun buildGraphFromPromptAndStepsSynthesizesValidDag() {
        val custom = WorkflowGraphBuilder.buildGraphFromPrompt(
            prompt = "Analyze bulk RNA-seq volcano plot and export Docker notebook",
            attachedFiles = listOf("sample_rnaseq_de.csv"),
        )
        val ids = custom.nodes.map { it.id }.toSet()
        assertTrue(custom.nodes.size >= 4)
        assertTrue(custom.edges.all { it.fromId in ids && it.toId in ids })
        assertTrue(custom.nodes.all { it.reasoningMarkdown.isNotBlank() && it.pythonCode.isNotBlank() })

        val steps = listOf(
            WorkflowStepUi("s1", 1, "Ingest CSV", "Read table", "completed", "Loaded 14 genes", 40),
            WorkflowStepUi("s2", 2, "QC Clean", "Check NAs", "completed", "0 missing rows", 60),
            WorkflowStepUi("s3", 3, "AI Reasoning", "Pathway call", "completed", "TP53 axis active", 120),
            WorkflowStepUi("s4", 4, "Plot Figure", "Volcano 300 DPI", "completed", "Saved PNG", 140),
        )
        val fromSteps = WorkflowGraphBuilder.buildGraphFromPrompt(
            prompt = "RNA-seq differential expression",
            workflowSteps = steps,
        )
        assertEquals(4, fromSteps.nodes.size)
        assertEquals(3, fromSteps.edges.size)
    }
}
