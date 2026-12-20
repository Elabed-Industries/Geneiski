package app.eddy.browser

import app.eddy.browser.biotech.MdDocBlock
import app.eddy.browser.biotech.OnDeviceDocumentGenerator
import app.eddy.browser.biotech.OnDeviceRamAndDataManager
import app.eddy.browser.biotech.RamSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class DocumentAndRamEngineTest {

    private val sampleMarkdown = """
        # EGFR Inhibitor Lead Optimization

        Deterministic cleaning completed with **97.2/100** quality score and `Welch p = 0.012`.

        | Compound | Class | IC50_nM | pIC50 |
        | --- | --- | --- | --- |
        | Afatinib | Covalent | 0.5 | 9.30 |
        | Erlotinib | Reversible | 2.0 | 8.70 |
        | Gefitinib | Reversible | 33.0 | 7.48 |

        - Covalent inhibitors showed sub-nanomolar potency.
        - `TPSA` remained within BBB-favorable boundaries.

        ```python
        print("QC Passed")
        ```
    """.trimIndent()

    @Test
    fun parsesMarkdownBlocksAccurately() {
        val blocks = OnDeviceDocumentGenerator.parseMarkdownBlocks(sampleMarkdown)
        assertTrue(blocks.any { it is MdDocBlock.Heading && it.level == 1 })
        assertTrue(blocks.any { it is MdDocBlock.Table && it.headers.size == 4 && it.rows.size == 3 })
        assertTrue(blocks.any { it is MdDocBlock.ListBlock && !it.ordered && it.items.size == 2 })
        assertTrue(blocks.any { it is MdDocBlock.Code && it.lang == "python" })
    }

    @Test
    fun generatesValidAllSixFormatsOffline() {
        val tempDir: File = Files.createTempDirectory("stark_doc_test").toFile()
        try {
            for (fmt in listOf("docx", "xlsx", "pptx", "pdf", "html", "md")) {
                val res = OnDeviceDocumentGenerator.generateDocumentToDirectory(
                    outputDir = tempDir,
                    title = "EGFR Screening Summary",
                    markdown = sampleMarkdown,
                    format = fmt,
                    androidContext = null,
                )
                val outFile = File(res.localFilePath)
                assertTrue("Missing file for $fmt", outFile.exists())
                assertTrue("Empty file for $fmt", res.sizeBytes > 50L)

                when (fmt) {
                    "docx", "xlsx", "pptx" -> {
                        ZipFile(outFile).use { zf ->
                            val names = zf.entries().asSequence().map { it.name }.toSet()
                            assertTrue(names.contains("[Content_Types].xml"))
                            assertTrue(names.contains("_rels/.rels"))
                            if (fmt == "docx") assertTrue(names.contains("word/document.xml"))
                            if (fmt == "xlsx") {
                                assertTrue(names.contains("xl/workbook.xml"))
                                assertTrue(names.contains("xl/worksheets/sheet2.xml"))
                            }
                            if (fmt == "pptx") assertTrue(names.contains("ppt/slides/slide1.xml"))
                        }
                    }
                    "pdf" -> {
                        val header = String(outFile.readBytes().take(5).toByteArray(), Charsets.US_ASCII)
                        assertEquals("%PDF-", header)
                    }
                    "html" -> {
                        val html = outFile.readText()
                        assertTrue(html.contains("<table>") && html.contains("Afatinib"))
                    }
                }
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun inspectsCsvMemoryCompactionAndAdaptiveTiers() {
        val csv = buildString {
            appendLine("Compound,Class,IC50_nM,Plate_ID")
            repeat(200) { idx ->
                val cls = if (idx % 2 == 0) "Covalent" else "Reversible"
                appendLine("Lead_$idx,$cls,${0.5 + idx * 0.1},${(idx % 4) + 1}")
            }
        }
        val report = OnDeviceRamAndDataManager.smartInspectCsv(csv, "egfr_200.csv")
        assertEquals(200, report.rows)
        assertEquals(4, report.columns)
        assertTrue(report.plan.strategy in setOf("in_memory_optimized", "chunked_streaming", "sqlite_disk_spill"))
        assertEquals("int8", report.compressedColumnTypes["Plate_ID"])
        assertEquals("float32", report.compressedColumnTypes["IC50_nM"])
        assertTrue(report.compressedColumnTypes["Class"]?.startsWith("category(") == true)
        assertTrue("Expected positive RAM savings", report.reductionPct > 20.0)

        val healthySnap = RamSnapshot(
            systemTotalMb = 8192.0,
            systemAvailableMb = 5000.0,
            systemUsedPct = 39.0,
            processRssMb = 120.0,
            jvmHeapUsedMb = 48.0,
            jvmHeapMaxMb = 512.0,
            pressure = "LOW",
            cacheItems = 0,
            cacheUsedMb = 0.0,
            cacheBudgetMb = 32.0,
        )
        assertEquals(
            "in_memory_optimized",
            OnDeviceRamAndDataManager.chooseLoadingStrategyForSnapshot(20_000L, healthySnap).strategy,
        )

        val criticalSnap = RamSnapshot(
            systemTotalMb = 4096.0,
            systemAvailableMb = 250.0,
            systemUsedPct = 93.9,
            processRssMb = 300.0,
            jvmHeapUsedMb = 220.0,
            jvmHeapMaxMb = 256.0,
            pressure = "CRITICAL",
            cacheItems = 0,
            cacheUsedMb = 0.0,
            cacheBudgetMb = 32.0,
        )
        val spillPlan = OnDeviceRamAndDataManager.chooseLoadingStrategyForSnapshot(10_000_000L, criticalSnap)
        assertEquals("sqlite_disk_spill", spillPlan.strategy)
    }
}
