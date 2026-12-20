package app.eddy.browser

import app.eddy.browser.biotech.BioComputation
import app.eddy.browser.biotech.EdgeMultiOmicsEngine
import app.eddy.browser.biotech.OmicsModality
import app.eddy.browser.biotech.ScientificAllowlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BiotechTest {

    @Test
    fun edgeRejectsIncompleteOrInvalidMeasurements() {
        val modality = OmicsModality.TRANSCRIPTOMICS
        val csv = EdgeMultiOmicsEngine.sampleCsvFor(modality).lines()
        val valid = csv.take(2).joinToString("\n")
        assertTrue(EdgeMultiOmicsEngine.runEdgePipeline(valid, modality).isSuccess)
        for (row in listOf("x,1", "x,NaN,1", "x,1,-1", "x,1,Infinity", csv[1].lowercase())) {
            assertTrue(EdgeMultiOmicsEngine.runEdgePipeline(valid + "\n" + row, modality).isFailure)
        }
    }

    @Test
    fun edgeNeverRestoresExcludedRows() {
        val modality = OmicsModality.TRANSCRIPTOMICS
        val csv = EdgeMultiOmicsEngine.sampleCsvFor(modality)
        assertTrue(EdgeMultiOmicsEngine.runEdgePipeline(csv, modality, 10.0).isFailure)
        assertTrue(EdgeMultiOmicsEngine.runEdgePipeline("feature,value,cohort_variance\nunknown,8,9", modality, useTargetedPanelFilter = false).isFailure)
    }

    @Test
    fun scientificAllowlistApprovesCoreBiomedicalHostsAndBlocksOpenWeb() {
        assertTrue(ScientificAllowlist.isApprovedUrl("https://pubmed.ncbi.nlm.nih.gov/38000001/"))
        assertTrue(ScientificAllowlist.isApprovedUrl("https://rest.ensembl.org/lookup/symbol/homo_sapiens/TP53"))
        assertTrue(ScientificAllowlist.isApprovedUrl("https://www.uniprot.org/uniprotkb/P04637/entry"))
        assertTrue(ScientificAllowlist.isApprovedUrl("https://alphafold.ebi.ac.uk/entry/P04637"))
        assertTrue(ScientificAllowlist.isApprovedUrl("https://pubchem.ncbi.nlm.nih.gov/compound/71496458"))
        assertTrue(ScientificAllowlist.isApprovedUrl("https://appassets.androidplatform.net/assets/biogen/stark-biogen.html"))

        assertFalse(ScientificAllowlist.isApprovedUrl("https://www.reddit.com/r/science"))
        assertFalse(ScientificAllowlist.isApprovedUrl("https://evil-pubmed.ncbi.nlm.nih.gov.attacker.example/"))
        assertEquals("Literature", ScientificAllowlist.categoryForHost("pubmed.ncbi.nlm.nih.gov"))
    }

    @Test
    fun dnaAnalyzerComputesRestrictionMapTranslationAndPrimers() {
        val fasta = """
            >TP53_MCS_Test
            ATGGAGGAGCCGCAGTCAGATCCTAGCGTCGAGGAATTCGGATCCAAGCTTTAA
        """.trimIndent()
        val res = BioComputation.analyzeDnaSequence(fasta)

        assertEquals("TP53_MCS_Test", res.header)
        assertEquals(54, res.lengthBp)
        assertTrue(res.gcPercent in 50.0..60.0)
        assertTrue(res.frame1Translation.startsWith("MEEPQSDPS"))
        assertTrue(res.frame1Translation.endsWith("*"))

        val enzymeNames = res.restrictionCuts.map { it.enzyme }.toSet()
        assertTrue("EcoRI" in enzymeNames)
        assertTrue("BamHI" in enzymeNames)
        assertTrue("HindIII" in enzymeNames)

        assertNotNull(res.forwardPrimer)
        assertNotNull(res.reversePrimer)
        assertEquals(20, res.forwardPrimer!!.lengthBp)
        assertEquals(20, res.reversePrimer!!.lengthBp)
        assertEquals("ATG", BioComputation.reverseComplement("CAT"))
    }

    @Test
    fun admetAndBoiledEggClassifyCnsPeripheralAndLargeMolecules() {
        // Small CNS-like drug (e.g. caffeine/diazepam-like descriptors)
        val cns = BioComputation.computeAdmetProfile(
            mw = 284.7,
            xLogP = 2.8,
            tpsa = 32.7,
            hbd = 0,
            hba = 3,
            rotatableBonds = 1,
            smiles = "CN1C(=O)CN=C(c2ccccc2)c2cc(Cl)ccc21",
        )
        assertTrue(cns.lipinskiPass)
        assertTrue(cns.veberPass)
        assertEquals("High", cns.giAbsorption)
        assertTrue(cns.bbbPermeant)

        // Large polar macrocycle (outside BOILED-Egg & >1 Lipinski violation)
        val large = BioComputation.computeAdmetProfile(
            mw = 820.0,
            xLogP = 6.2,
            tpsa = 195.0,
            hbd = 7,
            hba = 14,
            rotatableBonds = 15,
            smiles = "CCCCCCCCCCCCCCCCCCCC",
        )
        assertFalse(large.lipinskiPass)
        assertFalse(large.veberPass)
        assertEquals("Low", large.giAbsorption)
        assertFalse(large.bbbPermeant)
    }

    @Test
    fun offline2dQsarFitsRidgeModelWithLooQ2() {
        val csv = """
            id,smiles,pIC50
            C1,c1ccccc1,5.1
            C2,c1ccc(O)cc1,5.6
            C3,c1ccc(O)c(O)c1,6.2
            C4,c1ccc(Cl)cc1O,6.0
            C5,c1ccc(N)cc1O,6.1
            C6,c1ccc(C(=O)O)cc1O,6.7
            C7,c1ccc(C(=O)N)cc1O,6.6
            C8,c1ccc2c(c1)ccc(O)c2O,7.2
        """.trimIndent()
        val result = BioComputation.fit2dQsar(csv).getOrThrow()
        assertEquals(8, result.sampleCount)
        assertEquals(7, result.featureCount)
        assertTrue("Expected positive R2, got ${result.r2}", result.r2 > 0.7)
        assertTrue("Expected positive LOO-Q2, got ${result.looQ2}", result.looQ2 > 0.2)
        assertTrue(result.rmse < 0.5)
    }

    @Test
    fun edgeMultiOmicsPipelineFiltersHighDimensionsQuantizesInt8AndSeparatesCohorts() {
        app.eddy.browser.biotech.OmicsModality.entries.forEach { modality ->
            val anomalousCsv = app.eddy.browser.biotech.EdgeMultiOmicsEngine.sampleCsvFor(modality, anomalousCohort = true)
            val baselineCsv = app.eddy.browser.biotech.EdgeMultiOmicsEngine.sampleCsvFor(modality, anomalousCohort = false)

            val anomalous = app.eddy.browser.biotech.EdgeMultiOmicsEngine.runEdgePipeline(
                csvText = anomalousCsv,
                modality = modality,
                useTargetedPanelFilter = true,
            ).getOrThrow()

            val baseline = app.eddy.browser.biotech.EdgeMultiOmicsEngine.runEdgePipeline(
                csvText = baselineCsv,
                modality = modality,
                useTargetedPanelFilter = true,
            ).getOrThrow()

            // Stage 1: >85% variance & targeted-panel dimensionality reduction
            assertTrue("Expected >85% feature cut for $modality, got ${anomalous.filteredReductionPct}%", anomalous.filteredReductionPct >= 85.0)
            assertEquals(6, anomalous.pcaDimensions)
            assertEquals(6, anomalous.pcScores.size)
            assertEquals(3, anomalous.aeLatentVector.size)

            // Stage 2: Pruned GBDT + INT8 quantized autoencoder (4x memory reduction vs FP32)
            assertEquals(anomalous.int8ModelBytes * 4, anomalous.fp32EquivalentBytes)
            assertTrue(
                "Expected anomalous GBDT (${anomalous.gbdtAnomalyScore}) > baseline (${baseline.gbdtAnomalyScore}) for $modality",
                anomalous.gbdtAnomalyScore > baseline.gbdtAnomalyScore,
            )
            assertEquals(app.eddy.browser.biotech.TriageDecision.ESCALATE_TO_CLOUD_HPC, anomalous.decisionGate)
            assertEquals(app.eddy.browser.biotech.TriageDecision.LOCAL_SUFFICIENT, baseline.decisionGate)

            // Stage 3: Compact JSON trace stays within ~300-600 token LLM budget
            assertTrue("Expected compact trace under 600 tokens, got ${anomalous.estimatedTokens}", anomalous.estimatedTokens in 100..600)
            assertTrue(anomalous.compactTraceJson.contains("\"pca_projection\""))
            assertTrue(anomalous.compactTraceJson.contains("\"lightweight_inference\""))
            assertTrue(anomalous.compactTraceJson.contains("\"decision_gate\""))
            assertTrue(anomalous.compactTraceJson.contains("\"top_markers\""))
        }
    }

    @Test
    fun omicsSuiteEngineAnd45ScriptCatalogExecuteAllEightPipelines() {
        // Verify all 45 numbered scripts + 2 shared modules (ph_lite.py, mo_common.py) = 47 entries
        assertEquals(47, app.eddy.browser.biotech.OmicsScriptCatalog.SCRIPTS.size)
        for (num in 1..45) {
            val found = app.eddy.browser.biotech.OmicsScriptCatalog.findByNumberOrQuery(num.toString())
            assertNotNull("Missing script #$num in OmicsScriptCatalog", found)
            assertEquals(num, found!!.number)
        }

        // Verify Benjamini-Hochberg FDR properties
        val rawP = doubleArrayOf(0.0001, 0.004, 0.015, 0.20, 0.85)
        val bh = app.eddy.browser.biotech.OmicsSuiteEngine.benjaminiHochberg(rawP)
        assertEquals(5, bh.size)
        assertTrue(bh[0] < 0.01)
        assertTrue(bh[0] <= bh[1] && bh[1] <= bh[2] && bh[2] <= bh[3] && bh[3] <= bh[4])

        // Verify all 8 on-device Omics Lab modes run cleanly and produce chart points, rows, and JSON
        app.eddy.browser.biotech.OmicsLabMode.entries.forEach { mode ->
            val report = app.eddy.browser.biotech.OmicsSuiteEngine.runLab(
                mode,
                app.eddy.browser.biotech.OmicsSuiteEngine.defaultInputFor(mode),
            ).getOrThrow()
            assertTrue("Empty chart points for $mode", report.chartPoints.isNotEmpty())
            assertTrue("Empty table rows for $mode", report.tableRows.isNotEmpty())
            assertTrue("Empty JSON for $mode", report.compactJson.contains("\"pipeline\""))
        }
    }

    @Test
    fun reasoningDurationTokenEstimationAndFormatBadgesWork() {
        // Duration formatting
        assertEquals("0.1s", app.eddy.browser.biotech.formatThinkingDuration(0L))
        assertEquals("1.5s", app.eddy.browser.biotech.formatThinkingDuration(1450L))
        assertEquals("1m 15s", app.eddy.browser.biotech.formatThinkingDuration(75_000L))

        // Token estimation
        assertEquals(0, app.eddy.browser.biotech.AiChatRepository.estimateTokens("   "))
        assertEquals(3, app.eddy.browser.biotech.AiChatRepository.estimateTokens("EGFR target!"))

        // Format badge detection
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.WORD, app.eddy.browser.ui.theme.DocumentFormat.fromFile("protocol.docx"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.SHEET, app.eddy.browser.ui.theme.DocumentFormat.fromFile("counts.csv"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.SLIDE, app.eddy.browser.ui.theme.DocumentFormat.fromFile("deck.pptx"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.PDF, app.eddy.browser.ui.theme.DocumentFormat.fromFile("paper.pdf"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.IMAGE, app.eddy.browser.ui.theme.DocumentFormat.fromFile("volcano.png"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.PYTHON, app.eddy.browser.ui.theme.DocumentFormat.fromFile("37_mofa_lite.py"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.SEQUENCE, app.eddy.browser.ui.theme.DocumentFormat.fromFile("tp53.fasta"))
        assertEquals(app.eddy.browser.ui.theme.DocumentFormat.VARIANT, app.eddy.browser.ui.theme.DocumentFormat.fromFile("calls.vcf"))
    }

    @Test
    fun decisionScoreEngineComputesWeightedScoresAndSortsCorrectly() {
        val criteria = listOf(
            app.eddy.browser.decision.DecisionCriterion(id = "eff", name = "Efficacy", weight = 8, higherIsBetter = true),
            app.eddy.browser.decision.DecisionCriterion(id = "tox", name = "Toxicity", weight = 2, higherIsBetter = false),
        )
        val encodedCriteria = app.eddy.browser.decision.DecisionScoreEngine.encodeCriteria(criteria)
        val decodedCriteria = app.eddy.browser.decision.DecisionScoreEngine.decodeCriteria(encodedCriteria)
        assertEquals(2, decodedCriteria.size)
        assertEquals("eff", decodedCriteria[0].id)
        assertFalse(decodedCriteria[1].higherIsBetter)

        val highScoreMap = mapOf("eff" to 9.0, "tox" to 1.0) // effective: 9*8 + (10-1)*2 = 72+18=90 / 10 * 10 = 90.0
        val lowScoreMap = mapOf("eff" to 4.0, "tox" to 8.0)  // effective: 4*8 + (10-8)*2 = 32+4=36 / 10 * 10 = 36.0
        assertEquals(90.0, app.eddy.browser.decision.DecisionScoreEngine.computeWeightedScore(criteria, highScoreMap), 0.01)
        assertEquals(36.0, app.eddy.browser.decision.DecisionScoreEngine.computeWeightedScore(criteria, lowScoreMap), 0.01)

        val candA = app.eddy.browser.data.database.DecisionCandidateEntity(
            id = "a", matrixId = "m1", name = "ZebraLead", notes = "",
            scoresJson = app.eddy.browser.decision.DecisionScoreEngine.encodeScores(highScoreMap),
            weightedScore = 90.0, createdAt = 1L, updatedAt = 1L,
        )
        val candB = app.eddy.browser.data.database.DecisionCandidateEntity(
            id = "b", matrixId = "m1", name = "AlphaLead", notes = "",
            scoresJson = app.eddy.browser.decision.DecisionScoreEngine.encodeScores(lowScoreMap),
            weightedScore = 36.0, createdAt = 1L, updatedAt = 1L,
        )

        val desc = app.eddy.browser.decision.DecisionScoreEngine.sortCandidates(
            listOf(candB, candA),
            app.eddy.browser.decision.DecisionSortMode.SCORE_DESC,
        )
        assertEquals(listOf("ZebraLead", "AlphaLead"), desc.map { it.name })

        val asc = app.eddy.browser.decision.DecisionScoreEngine.sortCandidates(
            listOf(candA, candB),
            app.eddy.browser.decision.DecisionSortMode.SCORE_ASC,
        )
        assertEquals(listOf("AlphaLead", "ZebraLead"), asc.map { it.name })

        val alpha = app.eddy.browser.decision.DecisionScoreEngine.sortCandidates(
            listOf(candA, candB),
            app.eddy.browser.decision.DecisionSortMode.NAME_ASC,
        )
        assertEquals(listOf("AlphaLead", "ZebraLead"), alpha.map { it.name })

        val byTox = app.eddy.browser.decision.DecisionScoreEngine.sortCandidates(
            listOf(candA, candB),
            app.eddy.browser.decision.DecisionSortMode.CRITERION_DESC,
            sortCriterionId = "tox",
        )
        assertEquals(listOf("AlphaLead", "ZebraLead"), byTox.map { it.name })
    }

    @Test
    fun unifiedOmicsRouterMergesScriptsRnaLiteEdgeAndSuiteAndHidesSteps() {
        // 1. Method / RNA-Lite reference lookup without CSV returns schema guidance and never invents results
        val methodRef = app.eddy.browser.biotech.UnifiedOmicsRouter.execute("rna_lite volcano differential expression", "")
        assertTrue(methodRef.payload.contains("Method & Input Schema Reference"))
        assertTrue(methodRef.payload.contains("Benjamini-Hochberg FDR"))
        assertTrue(methodRef.payload.contains(app.eddy.browser.biotech.WelchTable.HEADER))

        // 2. Script #37 (MOFA) method lookup resolves through UnifiedOmicsRouter
        val mofaRef = app.eddy.browser.biotech.UnifiedOmicsRouter.execute("37", "")
        assertTrue(mofaRef.summary.contains("MOFA"))
        assertTrue(mofaRef.payload.contains("Method & Input Schema Reference"))

        // 3. Real Welch DE CSV executes deterministic stats through UnifiedOmicsRouter
        val welchCsv = """
            gene,ctrl_mean,case_mean,ctrl_sd,case_sd,ctrl_n,case_n
            TP53,4.2,8.9,0.5,0.7,6,6
            EGFR,5.0,5.1,0.4,0.5,6,6
        """.trimIndent()
        val deOut = app.eddy.browser.biotech.UnifiedOmicsRouter.execute("bulk_de", welchCsv)
        assertTrue(deOut.payload.contains("TP53"))
        assertTrue(deOut.payload.contains("Unified Omics Analysis"))

        // 4. Edge PCA/INT8 CSV executes through UnifiedOmicsRouter
        val edgeCsv = app.eddy.browser.biotech.EdgeMultiOmicsEngine.sampleCsvFor(
            app.eddy.browser.biotech.OmicsModality.TRANSCRIPTOMICS,
            anomalousCohort = true,
        )
        val edgeOut = app.eddy.browser.biotech.UnifiedOmicsRouter.execute("transcriptomics", edgeCsv)
        assertTrue(edgeOut.payload.contains("pca_projection"))
        assertTrue(edgeOut.payload.contains("Unified Omics Result"))

        // 5. AgentToolStep supports hidden flag for internal routing
        val hiddenStep = app.eddy.browser.biotech.AgentToolStep(
            toolName = "run_unified_omics",
            displayTitle = "Bioinformatics Analysis",
            argumentSummary = "rna_lite",
            isHidden = true,
        )
        assertTrue(hiddenStep.isHidden)
        assertFalse(
            app.eddy.browser.biotech.AgentToolStep(
                toolName = "search_literature",
                displayTitle = "Literature Search",
                argumentSummary = "TP53",
            ).isHidden,
        )
    }
}
