package app.eddy.browser

import app.eddy.browser.biotech.AutoWorkflowRouter
import app.eddy.browser.biotech.NotebookAndDockerExporter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AutomationAndArtifactMapTest {

    @Test
    fun keywordRouterActivatesHiddenEnginesAndTargets() {
        val plan = AutoWorkflowRouter.analyze(
            prompt = "Run RNA-seq differential expression, build a docker image and jupyter notebook to run on google colab and kaggle in background autotask",
            attachedFileNames = listOf("sample_rnaseq_de.csv"),
            backendOnline = false,
        )
        assertTrue(plan.shouldGenerateDockerBundle)
        assertTrue(plan.shouldGenerateNotebook)
        assertTrue(plan.shouldGeneratePythonScript)
        assertTrue(plan.shouldQueueBackgroundTask)
        assertTrue(plan.shouldBuildArtifactMap)
        assertTrue("docker" in plan.executionTargets)
        assertTrue("colab" in plan.executionTargets)
        assertTrue("kaggle" in plan.executionTargets)
        assertTrue("notebook" in plan.executionTargets)
        assertTrue("python_emulator" in plan.executionTargets)
        assertTrue(plan.activatedEngines.size >= 4)
        assertEquals("transcriptomics", plan.domainId)
    }

    @Test
    fun keywordRouterHandlesSimpleQuestionWithoutForcingDocker() {
        val plan = AutoWorkflowRouter.analyze(
            prompt = "Summarize Erlotinib binding mechanism",
            attachedFileNames = emptyList(),
            backendOnline = false,
        )
        assertFalse(plan.shouldGenerateDockerBundle)
        assertFalse(plan.shouldGenerateNotebook)
        assertTrue(plan.activatedEngines.any { it.contains("Drug Discovery") })
        assertTrue(plan.shouldBuildArtifactMap)
    }

    @Test
    fun notebookAndKaggleMetadataAreValidJsonSchemas() {
        val py = NotebookAndDockerExporter.buildPythonPipelineScript(
            title = "EGFR Screening Run",
            prompt = "Clean CSV and compute potency stats",
            datasetFileName = "sample_egfr_ic50.csv",
            matchedKeywords = listOf("egfr", "ic50", "python"),
        )
        assertTrue(py.contains("def inspect_csv"))
        assertTrue(py.contains("sample_egfr_ic50.csv"))

        val ipynbRaw = NotebookAndDockerExporter.buildNotebookIpynbJson(
            title = "EGFR Screening Run",
            prompt = "Clean CSV and compute potency stats",
            datasetFileName = "sample_egfr_ic50.csv",
            matchedKeywords = listOf("egfr", "ic50"),
            pythonScript = py,
            summaryMarkdown = "Median pIC50 is 8.10.",
        )
        val ipynb = JSONObject(ipynbRaw)
        assertEquals(4, ipynb.getInt("nbformat"))
        assertTrue(ipynb.getJSONObject("metadata").has("colab"))
        assertTrue(ipynb.getJSONArray("cells").length() >= 5)

        val metaRaw = NotebookAndDockerExporter.buildKaggleMetadataJson(
            title = "EGFR Screening Run",
            slug = "egfr_screening_run",
            notebookFileName = "egfr_screening_run_notebook.ipynb",
        )
        val meta = JSONObject(metaRaw)
        assertEquals("python", meta.getString("language"))
        assertEquals("notebook", meta.getString("kernel_type"))
        assertEquals("egfr_screening_run_notebook.ipynb", meta.getString("code_file"))
    }

    @Test
    fun dockerFilesContainExpectedDirectives() {
        val dockerfile = NotebookAndDockerExporter.buildDockerfile("sample_rnaseq_de.csv")
        assertTrue(dockerfile.contains("FROM python:3.11-slim"))
        assertTrue(dockerfile.contains("USER starkuser"))
        assertTrue(dockerfile.contains("sample_rnaseq_de.csv"))

        val compose = NotebookAndDockerExporter.buildDockerComposeYml("rnaseq_run", "sample_rnaseq_de.csv")
        assertTrue(compose.contains("services:"))
        assertTrue(compose.contains("stark-biogen/rnaseq_run:latest"))
    }

    @Test
    fun embeddedPythonEmulatorEvaluatesBioStatsAndCsv() {
        val tmpDir = java.nio.file.Files.createTempDirectory("stark_py_test_").toFile()
        try {
            File(tmpDir, "tiny.csv").writeText(
                """
                Compound,pIC50
                A,8.0
                B,9.0
                C,7.0
                """.trimIndent(),
            )
            val script = """
                import pandas as pd
                df = pd.read_csv('tiny.csv')
                print(df.shape)
                print(df.describe())
                print(gc_content('ATGGCCGG'))
                print(rev_comp('ATGC'))
                print(mean([7.0, 8.0, 9.0]))
                print(2 ** 3)
            """.trimIndent()
            val res = NotebookAndDockerExporter.evaluateEmbeddedPython(script, tmpDir)
            assertEquals(0, res.exitCode)
            assertEquals("python_emulator", res.engineLabel)
            assertTrue(res.stdout.contains("(3, 2)"))
            assertTrue(res.stdout.contains("75.00%"))
            assertTrue(res.stdout.contains("GCAT"))
            assertTrue(res.stdout.contains("8.0000"))
            assertTrue(res.stdout.contains("8"))
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
