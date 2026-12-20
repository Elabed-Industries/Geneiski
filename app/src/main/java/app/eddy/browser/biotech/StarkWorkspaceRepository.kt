package app.eddy.browser.biotech

import android.content.Context
import app.eddy.browser.data.database.StarkArtifactEntity
import app.eddy.browser.data.database.StarkArtifactLinkEntity
import app.eddy.browser.data.database.StarkJobExecutionEntity
import app.eddy.browser.data.database.StarkProjectEntity
import app.eddy.browser.data.database.StarkRagCacheEntity
import app.eddy.browser.data.database.StarkRagChunkEntity
import app.eddy.browser.data.database.StarkTerminalEntryEntity
import app.eddy.browser.data.database.StarkWorkMessageEntity
import app.eddy.browser.data.database.StarkWorkSessionEntity
import app.eddy.browser.data.database.StarkWorkspaceDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SampleDatasetPreset(
    val id: String,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val domain: String,
    val subtitle: String,
    val recommendedPrompt: String,
    val content: String,
)

object SampleDatasets {
    val presets: List<SampleDatasetPreset> = listOf(
        SampleDatasetPreset(
            id = "egfr_ic50",
            title = "EGFR Kinase Inhibitor Screen",
            fileName = "sample_egfr_ic50.csv",
            mimeType = "text/csv",
            domain = "Drug Discovery",
            subtitle = "12 compounds · IC50, pIC50, MW, cLogP (with dirty rows for QC)",
            recommendedPrompt = "Clean the EGFR inhibitor dataset, run descriptive statistics and Welch comparison between covalent vs reversible leads, and generate potency charts.",
            content = """
                Compound,Class,IC50_nM,pIC50,MW,cLogP,HBD,TPSA
                Osimertinib,Covalent,12.0,7.92,499.6,3.4,2,87.6
                Gefitinib,Reversible,33.0,7.48,446.9,3.2,1,68.7
                Erlotinib,Reversible,2.0,8.70,393.4,2.8,1,74.7
                Afatinib,Covalent,0.5,9.30,485.9,3.6,2,88.6
                Dacomitinib,Covalent,6.0,8.22,469.9,4.1,2,78.4
                Lapatinib,Reversible,10.8,7.97,581.1,5.1,2,106.4
                Lazertinib,Covalent,1.7,8.77,554.7,3.8,2,96.2
                Mobocertinib,Covalent,1.5,8.82,585.7,3.9,2,101.8
                Gefitinib,Reversible,33.0,7.48,446.9,3.2,1,68.7
                Vandetanib,Reversible,500.0,6.30,475.4,4.5,1,59.5
                Rociletinib,Covalent,NA,7.67,555.5,3.7,2,108.1
                Neratinib,Covalent,92.0,7.04,557.0,4.4,2,112.4
            """.trimIndent() + "\n",
        ),
        SampleDatasetPreset(
            id = "rnaseq_de",
            title = "Tumor Bulk RNA-seq Differential Expression",
            fileName = "sample_rnaseq_de.csv",
            mimeType = "text/csv",
            domain = "Transcriptomics",
            subtitle = "14 genes · Control vs Treated counts, Log2FC, PValue, FDR",
            recommendedPrompt = "Run differential expression QC on the RNA-seq table, rank top upregulated and downregulated genes by Log2FC & FDR, and propose pathway follow-ups.",
            content = """
                Gene,Control_Mean,Treated_Mean,Log2FC,PValue,FDR
                EGFR,1420.5,389.2,-1.87,0.00012,0.0014
                ERBB2,980.1,412.6,-1.25,0.00084,0.0062
                TP53,610.3,1580.4,1.37,0.00019,0.0019
                CDKN1A,210.8,1190.2,2.50,0.00001,0.0002
                MYC,2340.0,710.5,-1.72,0.00031,0.0028
                CCND1,1820.4,690.1,-1.40,0.00075,0.0058
                BAX,340.2,995.6,1.55,0.00042,0.0035
                BCL2,890.0,320.4,-1.47,0.00095,0.0069
                VEGFA,1540.9,620.3,-1.31,0.00180,0.0110
                CASP3,290.1,845.0,1.54,0.00051,0.0041
                GAPDH,8410.0,8390.2,-0.00,0.92000,0.9450
                ACTB,9120.4,9045.8,-0.01,0.88000,0.9100
                MKI67,1680.2,410.6,-2.03,0.00004,0.0006
                BIRC5,1120.7,295.4,-1.92,0.00009,0.0011
            """.trimIndent() + "\n",
        ),
        SampleDatasetPreset(
            id = "brca1_fasta",
            title = "BRCA1 & TP53 Coding Sequences (FASTA)",
            fileName = "sample_brca1_tp53.fasta",
            mimeType = "text/plain",
            domain = "Bioinformatics",
            subtitle = "Multi-FASTA nucleotide sequences for GC%, length & ORF QC",
            recommendedPrompt = "Perform sequence quality control on the attached BRCA1 and TP53 FASTA sequences, compute GC content, motif patterns, and summarize clinical variant relevance.",
            content = """
                >NM_007294.4_BRCA1_RING_region
                ATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAATGTCATTAATGCTATGCAGAAAATCTTAGAGTGTCCCATCTGTCTGGAGTTGATCAAGGAACCTGTCTCCACAAAGTGTGACCACATATTTTGCAAATTTTGCATGCTGAAACTTCTCAACCAGAAGAAAGGGCCTTCACAGTGTCCTTTATGTAAGAATGATATAACCAAAAGGAGCCTACAAGAAAGTACGAGATTTAGTCAACTTGTTGAAGAGCTATTGAAAATCATTTGTGCTTTTCAGCTTGACACAGGTTTGGAGTATGCAAACAGCTATAATTTTGCAAAAAAGGAAAATAACTCTCCTGAACATCTAAAAGATGAAGTTTCTATCATCCAAAGTATGGGCTACAGAAACCGTGCCAAAAGACTTCTACAGAGTGAACCCGAAAATCCTTCCTTGCAGGAAACCAGTCTCAGTGTCCAACTCTCTAACCTTGGAACTGTGAGAACTCTGAGGACAAAGCAGCGGATACAACCTCAAAAGACGTCTGTCTACATTGAATTGGGATCTGATTCTTCTGAAGATACCGTTAATAAGGCAACTTATTGCAGTGTGGGAGATCAAGAATTGTTACAAATCACCCCTCAAGGAACCAGGGATGAAATCAGTTTGGATTCTGCAAAAAAGGCTGCTTGTGAATTTTCTGAGACGGATGTAACAAATACTGAACATCATCAACCCAGTAATAATGATTTGAACACCACTGAGAAGCGTGCAGCTGAGAGGCATCCAGAAAAGTATCAGGGTAGTTCTGTTTCAAACTTGCATGTGGAGCCATGTGGCACAAATACTCATGCCAGCTCATTACAGCATGAGAACAGCAGTTTATTACTCACTAAAGACAGAATGAATGTAGAAAAGGCTGAATTCTGTAATAAAAGCAAACAGCCTGGCTTAGCAAGGAGCCAACATAACAGATGGGCTGGAAGTAAGGAAACATGTAATGATAGGCGGACTCCCAGCACAGAAAAAAAGGTAGATCTGAATGCTGATCCCCTGTGTGAGAGAAAAGAATGGAATAAGCAGAAACTGCCATGCTCAGAGAATCCTAGAGATACTGAAGATGTTCCTTGGATAACACTAAATAGCAGCATTCAGAAAGTTAATGAGTGGTTTTCCAGAAGTGATGAACTGTTAGGTTCTGATGACTCACATGATGGGGAGTCTGAATCAAATGCCAAAGTAGCTGATGTATTGGACGTTCTAAATGAGGTAGATGAATATTCTGGTTCTTCAGAGAAAATAGACTTACTGGCCAGTGATCCTCATGAGGCTTTAATATGTAAAAGTGAAAGAGTTCACTCCAAATCAGTAGAGAGTAATATTGAAGACAAAATATTTGGGAAAACCTATCGGAAGAAGGCAAGCCTCCCCAACTTAAGCCATGTAACTGAAAATCTAATTATAGGAGCATTTGTTACTGAGCCACAGATAATACAAGAGCGTCCCCTCACAAATAAATTAAAGCGTAAAAGGAGACCTACATCAGGCCTTCATCCTGAGGATTTTATCAAGAAAGCAGATTTGGCAGTTCAAAAGACTCCTGAAATGATAAATCAGGGAACTAACCAAACGGAGCAGAATGGTCAAGTGATGAATATTACTAATAGTGGTCATGAGAATAAAACAAAAGGTGATTCTATTCAGAATGAGAAAAATCCTAACCCAATAGAATCACTCGAAAAAGAATCTGCTTTCAAAACGAAAGCTGAACCTATAAGCAGCAGTATAAGCAATATGGAACTCGAATTAAATATCCACAATTCAAAAGCACCTAAAAAGAATAGGCTGAGGAGGAAGTCTTCTACCAGGCATATTCATGCGCTTGAACTAGTAGTCAGTAGAAATCTAAGCCCACCTAATTGTACTGAATTGCAAATTGATAGTTGTTCTAGCAGTGAAGAGATAAAGAAAAAAAAGTACAACCAAATGCCAGTCAGGCACAGCAGAAACCTACAACTCATGGAAGGTAAAGAACCTGCAACTGGAGCCAAGAAGAGTAACAAGCCAAATGAACAGACAAGTAAAAGACATGACAGCGATACTTTCCCAGAGCTGAAGTTAACAAATGCACCTGGTTCTTTTACTAAGTGTTCAAATACCAGTGAACTTAAAGAATTTGTCAATCCTAGCCTTCCAAGAGAAGAAAAAGAAGAGAAACTAGAAACAGTTAAAGTGTCTAATAATGCTGAAGACCCCAAAGATCTCATGTTAAGTGGAGAAAGGGTTTTGCAAACTGAAAGATCTGTAGAGAGTAGCAGTATTTCATTGGTACCTGGTACTGATTATGGCACTCAGGAAAGTATCTCGTTACTGGAAGTTAGCACTCTAGGGAAGGCAAAAACAGAACCAAATAAATGTGTGAGTCAGTGTGCAGCATTTGAAAACCCCAAGGGACTAATTCATGGTTGTTCCAAAGATAATAGAAATGACACAGAAGGCTTTAAGTATCCATTGGGACATGAAGTTAACCACAGTCGGGAAACAAGCATAGAAATGGAAGAAAGTGAACTTGATGCTCAGTATTTGCAGAATACATTCAAGGTTTCAAAGCGCCAGTCATTTGCTCCGTTTTCAAATCCAGGAAATGCAGAAGAGGAATGTGCAACATTCTCTGCCCACTCTGGGTCCTTAAAGAAACAAAGTCCAAAAGTCACTTTTGAATGTGAACAAAAGGAAGAAAATCAAGGAAAGAATGAGTCTAATATCAAGCCTGTACAGACAGTTAATATCACTGCAGGCTTTCCTGTGGTTGGTCAGAAAGATAAGCCAGTTGATAATGCCAAATGTAGTATCAAAGGAGGCTCTAGGTTTTGTCTATCATCTCAGTTCAGAGGCAACGAAACTGGACTCATTACTCCAAATAAACATGGACTTTTACAAAACCCATATCGTATACCACCACTTTTTCCCATCAAGTCATTTGTTAAAACTAAATGTAAGAAAAATCTGCTAGAGGAAAACTTTGAGGAACATTCAATGTCACCTGAAAGAGAAATGGGAAATGAGAACATTCCAAGTACAGTGAGCACAATTAGCCGTAATAACATTAGAGAAAATGTTTTTAAAGAAGCCAGCTCAAGCAATATTAATGAAGTAGGTTCCAGTACTAATGAAGTGGGCTCCAGTATTAATGAAATAGGTTCCAGTGATGAAAACATTCAAGCAGAACTAGGTAGAAACAGAGGGCCAAAATTGAATGCTATGCTTAGATTAGGGGTTTTGCAACCTGAGGTCTATAAACAAAGTCTTCCTGGAAGTAATTGTAAGCATCCTGAAATAAAAAAGCAAGAATATGAAGAAGTAGTTCAGACTGTTAATACAGATTTCTCTCCATATCTGATTTCAGATAACTTAGAACAGCCTATGGGAAGTAGTCATGCATCTCAGGTTTGTTCTGAGACACCTGATGACCTGTTAGATGATGGTGAAATAAAGGAAGATACTAGTTTTGCTGAAAATGACATTAAGGAAAGTTCTGCTGTTTTTAGCAAAAGCGTCCAGAAAGGAGAGCTTAGCAGGAGTCCTAGCCCTTTCACCCATACACATTTGGCTCAGGGTTACCGAAGAGGGGCCAAGAAATTAGAGTCCTCAGAAGAGAACTTATCTAGTGAGGATGAAGAGCTTCCCTGCTTCCAACACTTGTTATTTGGTAAAGTAAACAATATACCTTCTCAGTCTACTAGGCATAGCACCGTTGCTACCGAGTGTCTGTCTAAGAACACAGAGGAGAATTTATTATCATTGAAGAATAGCTTAAATGACTGCAGTAACCAGGTAATATTGGCAAAGGCATCTCAGGAACATCACCTTAGTGAGGAAACAAAATGTTCTGCTAGCTTGTTTTCTTCACAGTGCAGTGAATTGGAAGACTTGACTGCAAATACAAACACCCAGGATCCTTTCTTGATTGGTTCTTCCAAACAAATGAGGCATCAGTCTGAAAGCCAGGGAGTTGGTCTGAGTGACAAGGAATTGGTTTCAGATGATGAAGAAAGAGGAACGGGCTTGGAAGAAAATAATCAAGAAGAGCAAAGCATGGATTCAAACTTAGGTGAAGCAGCATCTGGGTGTGAGAGTGAAACAAGCGTCTCTGAAGACTGCTCAGGGCTATCCTCTCAGAGTGACATTTTAACCACTCAGCAGAGGGATACCATGCAACATAACCTGATAAAGCTCCAGCAGGAAATGGCTGAACTAGAAGCTGTGTTAGAACAGCATGGGAGCCAGCCTTCTAACAGCTACCCTTCCATCATAAGTGACTCTTCTGCCCTTGAGGACCTGCGAAATCCAGAACAAAGCACATCAGAAAAAGCAGTATTAACTTCACAGAAAAGTAGTGAATACCCTATAAGCCAGAATCCAGAAGGCCTTTCTGCTGACAAGTTTGAGGTGTCTGCAGATAGTTCTACCAGTAAAAATAAAGAACCAGGAGTGGAAAGGTCATCCCCTTCTAAATGCCCATCATTAGATGATAGGTGGTACATGCACAGTTGCTCTGGGAGTCTTCAGAATAGAAACTACCCATCTCAAGAGGAGCTCATTAAGGTTGTTGATGTGGAGGAGCAACAGCTGGAAGAGTCTGGGCCACACGATTTGACGGAAACATCTTACTTGCCAAGGCAAGATCTAGAGGGAACCCCTTACCTGGAATCTGGAATCAGCCTCTTCTCTGATGACCCTGAATCTGATCCTTCTGAAGACAGAGCCCCAGAGTCAGCTCGTGTTGGCAACATACCATCTTCAACCTCTGCATTGAAAGTTCCCCAATTGAAAGTTGCAGAATCTGCCCAGAGTCCAGCTGCTGCTCATACTACTGATACTGCTGGGTATAATGCAATGGAAGAAAGTGTGAGCAGGGAGAAGCCAGAATTGACAGCTTCAACAGAAAGGGTCAACAAAAGAATGTCCATGGTGGTGTCTGGCCTGACCCCAGAAGAATTTATGCTCGTGTACAAGTTTGCCAGAAAACACCACATCACTTTAACTAATCTAATTACTGAAGAGACTACTCATGTTGTTATGAAAACAGATGCTGAGTTTGTGTGTGAACGGACACTGAAATATTTTCTAGGAATTGCGGGAGGAAAATGGGTAGTTAGCTATTTCTGGGTGACCCAGTCTATTAAAGAAAGAAAAATGCTGAATGAGCATGATTTTGAAGTCAGAGGAGATGTGGTCAATGGAAGAAACCACCAAGGTCCAAAGCGAGCAAGAGAATCCCAGGACAGAAAGATCTTCAGGGGGCTAGAAATCTGTTGCTATGGGCCCTTCACCAACATGCCCACAGATCAACTGGAATGGATGGTACAGCTGTGTGGTGCTTCTGTGGTGAAGGAGCTTTCATCATTCACCCTTGGCACAGGTGTCCACCCAATTGTGGTTGTGCAGCCAGATGCCTGGACAGAGGACAATGGCTTCCATGCAATTGGGCAGATGTGTGAGGCACCTGTGGTGACCCGAGAGTGGGTGTTGGACAGTGTAGCACTCTACCAGTGCCAGGAGCTGGACACCTACCTGATACCCCAGATCCCCCACAGCCACTACTGA
                >NM_000546.6_TP53_DNA_binding_region
                ATGGAGGAGCCGCAGTCAGATCCTAGCGTCGAGCCCCCTCTGAGTCAGGAAACATTTTCAGACCTATGGAAACTACTTCCTGAAAACAACGTTCTGTCCCCCTTGCCGTCCCAAGCAATGGATGATTTGATGCTGTCCCCGGACGATATTGAACAATGGTTCACTGAAGACCCAGGTCCAGATGAAGCTCCCAGAATGCCAGAGGCTGCTCCCCCCGTGGCCCCTGCACCAGCAGCTCCTACACCGGCGGCCCCTGCACCAGCCCCCTCCTGGCCCCTGTCATCTTCTGTCCCTTCCCAGAAAACCTACCAGGGCAGCTACGGTTTCCGTCTGGGCTTCTTGCATTCTGGGACAGCCAAGTCTGTGACTTGCACGTACTCCCCTGCCCTCAACAAGATGTTTTGCCAACTGGCCAAGACCTGCCCTGTGCAGCTGTGGGTTGATTCCACACCCCCGCCCGGCACCCGCGTCCGCGCCATGGCCATCTACAAGCAGTCACAGCACATGACGGAGGTTGTGAGGCGCTGCCCCCACCATGAGCGCTGCTCAGATAGCGATGGTCTGGCCCCTCCTCAGCATCTTATCCGAGTGGAAGGAAATTTGCGTGTGGAGTATTTGGATGACAGAAACACTTTTCGACATAGTGTGGTGGTGCCCTATGAGCCGCCTGAGGTTGGCTCTGACTGTACCACCATCCACTACAACTACATGTGTAACAGTTCCTGCATGGGCGGCATGAACCGGAGGCCCATCCTCACCATCATCACACTGGAAGACTCCAGTGGTAATCTACTGGGACGGAACAGCTTTGAGGTGCGTGTTTGTGCCTGTCCTGGGAGAGACCGGCGCACAGAGGAAGAGAATCTCCGCAAGAAAGGGGAGCCTCACCACGAGCTGCCCCCTGGAGCACTAAGCGAGCACTGCCCAACAACACCAGCTCCTCTCCCCAGCCAAAGAAGAAACCACTGGATGGAGAATATTTCACCCTTCAGATCCGTGGGCGTGAGCGCTTCGAGATGTTCCGAGAGCTGAATGAGGCCTTGGAACTCAAGGATGCCCAGGCTGGGAAGGAGCCAGGGGGGAGCAGGGCTCACTCCAGCCACCTGAAGTCCAAAAAGGGTCAGTCTACCTCCCGCCATAAAAAACTCATGTTCAAGACAGAAGGGCCTGACTCAGACTGA
            """.trimIndent() + "\n",
        ),
    )

    fun seedWorkspaceFiles(context: Context): File {
        val dir = File(context.filesDir, "stark_local_workspace").apply { mkdirs() }
        presets.forEach { preset ->
            val target = File(dir, preset.fileName)
            if (!target.exists()) {
                runCatching { target.writeText(preset.content) }
            }
        }
        return dir
    }
}

data class JobExecutionItem(
    val id: String,
    val projectId: String? = null,
    val workSessionId: String? = null,
    val title: String,
    val target: String, // local_autotask | colab | kaggle | docker | python_emulator | backend_sse
    val prompt: String = "",
    val matchedKeywords: List<String> = emptyList(),
    val activatedEngines: List<String> = emptyList(),
    val status: String = "QUEUED", // QUEUED | RUNNING | COMPLETED | FAILED
    val progressPct: Int = 0,
    val stage: String = "INIT",
    val logOutput: String = "",
    val outputArtifactIds: List<String> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class ArtifactLinkItem(
    val id: String,
    val projectId: String? = null,
    val workSessionId: String? = null,
    val jobId: String? = null,
    val sourceArtifactId: String? = null,
    val sourceLabel: String = "",
    val targetArtifactId: String,
    val relationLabel: String = "generated",
    val createdAt: Long = System.currentTimeMillis(),
)

class StarkWorkspaceRepository(private val dao: StarkWorkspaceDao) {

    val projectsFlow: Flow<List<ProjectItem>> = dao.observeProjects().map { list ->
        list.map { e ->
            ProjectItem(
                id = e.id,
                name = e.name,
                domain = e.domain,
                description = e.description,
                pinned = e.pinned,
                updatedLabel = e.updatedLabel,
                workCount = e.workCount,
                artifactCount = e.artifactCount,
                lastZipName = e.lastZipName,
            )
        }
    }

    val workSessionsFlow: Flow<List<WorkSession>> = combine(
        dao.observeWorkSessions(),
        dao.observeAllWorkMessages(),
    ) { sessions, messages ->
        val bySession = messages.groupBy { it.sessionId }
        sessions.map { s ->
            WorkSession(
                id = s.id,
                title = s.title,
                projectId = s.projectId,
                pinned = s.pinned,
                messages = bySession[s.id].orEmpty().map { m ->
                    WorkMessage(
                        id = m.id,
                        role = m.role,
                        content = m.content,
                        routeLabel = m.routeLabel,
                        modelUsed = m.modelUsed,
                        cleaningSummary = m.cleaningSummary,
                        workflowSteps = decodeWorkflowSteps(m.workflowStepsJson),
                        charts = decodeCharts(m.chartsJson),
                        attachedFiles = decodeStringList(m.attachedFilesJson),
                    )
                },
            )
        }
    }

    val artifactsFlow: Flow<List<ArtifactItem>> = dao.observeArtifacts().map { list ->
        list.map { a ->
            ArtifactItem(
                id = a.id,
                title = a.title,
                category = a.category,
                subtitle = a.subtitle,
                projectId = a.projectId,
                downloadUrl = a.downloadUrl,
                localFilePath = a.localFilePath,
                previewMarkdown = a.previewMarkdown,
                chartRef = a.chartJson.takeIf { it.isNotBlank() }?.let { decodeChart(it) },
            )
        }
    }

    val terminalEntriesFlow: Flow<List<TerminalEntry>> = dao.observeTerminalEntries().map { list ->
        list.map { t ->
            TerminalEntry(
                id = t.id,
                command = t.command,
                stdout = t.stdout,
                stderr = t.stderr,
                exitCode = t.exitCode,
                mode = t.mode,
            )
        }
    }

    val jobExecutionsFlow: Flow<List<JobExecutionItem>> = dao.observeJobExecutions().map { list ->
        list.map { j ->
            JobExecutionItem(
                id = j.id,
                projectId = j.projectId,
                workSessionId = j.workSessionId,
                title = j.title,
                target = j.target,
                prompt = j.prompt,
                matchedKeywords = decodeStringList(j.matchedKeywordsJson),
                activatedEngines = decodeStringList(j.activatedEnginesJson),
                status = j.status,
                progressPct = j.progressPct,
                stage = j.stage,
                logOutput = j.logOutput,
                outputArtifactIds = decodeStringList(j.outputArtifactIdsJson),
                updatedAt = j.updatedAt,
            )
        }
    }

    val artifactLinksFlow: Flow<List<ArtifactLinkItem>> = dao.observeArtifactLinks().map { list ->
        list.map { l ->
            ArtifactLinkItem(
                id = l.id,
                projectId = l.projectId,
                workSessionId = l.workSessionId,
                jobId = l.jobId,
                sourceArtifactId = l.sourceArtifactId,
                sourceLabel = l.sourceLabel,
                targetArtifactId = l.targetArtifactId,
                relationLabel = l.relationLabel,
                createdAt = l.createdAt,
            )
        }
    }

    val ragChunksFlow: Flow<List<RagChunkItem>> = dao.observeRagChunks().map { list ->
        list.map { c ->
            RagChunkItem(
                id = c.id,
                docId = c.docId,
                docTitle = c.docTitle,
                sourceType = c.sourceType,
                chunkIndex = c.chunkIndex,
                content = c.content,
                keywords = decodeStringList(c.keywordsJson),
                termFreq = LocalRagEngine.decodeTermFreq(c.termFreqJson),
                vectorBase64 = c.vectorBase64,
                vectorDims = c.vectorDims,
                tokenCount = c.tokenCount,
                createdAt = c.createdAt,
            )
        }
    }

    val ragCacheFlow: Flow<List<RagCacheItem>> = dao.observeRagCache().map { list ->
        list.map { c ->
            RagCacheItem(
                queryHash = c.queryHash,
                normalizedQuery = c.normalizedQuery,
                originalQuery = c.originalQuery,
                answerMarkdown = c.answerMarkdown,
                sourceChunkIds = decodeStringList(c.sourceChunkIdsJson),
                hitCount = c.hitCount,
                tokensSavedEstimate = c.tokensSavedEstimate,
                lastHitAt = c.lastHitAt,
            )
        }
    }

    suspend fun seedDefaultsIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        // Keep a single clean blank chat ready on first launch with zero demo projects, artifacts, or terminal entries.
        if (dao.countWorkSessions() == 0) {
            dao.upsertWorkSession(
                StarkWorkSessionEntity(
                    id = "work_default_1",
                    title = "New Chat",
                    projectId = null,
                    pinned = false,
                ),
            )
        }

        // Keep bundled scientific manuals indexed silently under the hood for chat retrieval.
        val existingChunks = dao.getAllRagChunks()
        val hasManuals = existingChunks.any { it.sourceType == "manual" && it.vectorBase64.isNotBlank() }
        if (!hasManuals) {
            ScientificManualsCatalog.manuals.forEach { m ->
                indexDocumentForRag(
                    docId = m.docId,
                    docTitle = m.docTitle,
                    sourceType = m.sourceType,
                    rawText = m.content,
                )
            }
        }
    }

    suspend fun upsertProject(project: ProjectItem) = dao.upsertProject(
        StarkProjectEntity(
            id = project.id,
            name = project.name,
            domain = project.domain,
            description = project.description,
            pinned = project.pinned,
            updatedLabel = project.updatedLabel,
            workCount = project.workCount,
            artifactCount = project.artifactCount,
            lastZipName = project.lastZipName,
        ),
    )

    suspend fun deleteProject(projectId: String) = dao.deleteProject(projectId)

    suspend fun upsertWorkSession(session: WorkSession) = dao.upsertWorkSession(
        StarkWorkSessionEntity(
            id = session.id,
            title = session.title,
            projectId = session.projectId,
            pinned = session.pinned,
        ),
    )

    suspend fun upsertWorkMessage(sessionId: String, msg: WorkMessage) = dao.upsertWorkMessage(
        StarkWorkMessageEntity(
            id = msg.id,
            sessionId = sessionId,
            role = msg.role,
            content = msg.content,
            routeLabel = msg.routeLabel,
            modelUsed = msg.modelUsed,
            cleaningSummary = msg.cleaningSummary,
            workflowStepsJson = encodeWorkflowSteps(msg.workflowSteps),
            chartsJson = encodeCharts(msg.charts),
            attachedFilesJson = encodeStringList(msg.attachedFiles),
        ),
    )

    suspend fun deleteWorkSession(sessionId: String) = dao.deleteWorkSession(sessionId)

    suspend fun upsertArtifact(item: ArtifactItem) = dao.upsertArtifact(
        StarkArtifactEntity(
            id = item.id,
            title = item.title,
            category = item.category,
            subtitle = item.subtitle,
            projectId = item.projectId,
            downloadUrl = item.downloadUrl,
            localFilePath = item.localFilePath,
            previewMarkdown = item.previewMarkdown,
            chartJson = item.chartRef?.let { encodeChart(it) }.orEmpty(),
        ),
    )

    suspend fun deleteArtifact(id: String) {
        dao.deleteArtifact(id)
        dao.deleteArtifactLinksForArtifact(id)
    }

    suspend fun insertTerminalEntry(entry: TerminalEntry) = dao.upsertTerminalEntry(
        StarkTerminalEntryEntity(
            id = entry.id,
            command = entry.command,
            stdout = entry.stdout,
            stderr = entry.stderr,
            exitCode = entry.exitCode,
            mode = entry.mode,
        ),
    )

    suspend fun clearTerminalEntries() = dao.clearTerminalEntries()

    suspend fun upsertJobExecution(job: JobExecutionItem) = dao.upsertJobExecution(
        StarkJobExecutionEntity(
            id = job.id,
            projectId = job.projectId,
            workSessionId = job.workSessionId,
            title = job.title,
            target = job.target,
            prompt = job.prompt,
            matchedKeywordsJson = encodeStringList(job.matchedKeywords),
            activatedEnginesJson = encodeStringList(job.activatedEngines),
            status = job.status,
            progressPct = job.progressPct,
            stage = job.stage,
            logOutput = job.logOutput,
            outputArtifactIdsJson = encodeStringList(job.outputArtifactIds),
            updatedAt = System.currentTimeMillis(),
        ),
    )

    suspend fun deleteJobExecution(id: String) = dao.deleteJobExecution(id)

    suspend fun upsertArtifactLink(link: ArtifactLinkItem) = dao.upsertArtifactLink(
        StarkArtifactLinkEntity(
            id = link.id,
            projectId = link.projectId,
            workSessionId = link.workSessionId,
            jobId = link.jobId,
            sourceArtifactId = link.sourceArtifactId,
            sourceLabel = link.sourceLabel,
            targetArtifactId = link.targetArtifactId,
            relationLabel = link.relationLabel,
            createdAt = link.createdAt,
        ),
    )

    suspend fun indexDocumentForRag(
        docId: String,
        docTitle: String,
        sourceType: String,
        rawText: String,
    ): Int = withContext(Dispatchers.IO) {
        val chunks = LocalRagEngine.chunkDocument(docId, docTitle, sourceType, rawText)
        dao.deleteRagChunksForDoc(docId)
        if (chunks.isNotEmpty()) {
            dao.upsertRagChunks(
                chunks.map { c ->
                    StarkRagChunkEntity(
                        id = c.id,
                        docId = c.docId,
                        docTitle = c.docTitle,
                        sourceType = c.sourceType,
                        chunkIndex = c.chunkIndex,
                        content = c.content,
                        keywordsJson = LocalRagEngine.encodeStringArray(c.keywords),
                        termFreqJson = LocalRagEngine.encodeTermFreq(c.termFreq),
                        vectorBase64 = c.vectorBase64,
                        vectorDims = c.vectorDims,
                        tokenCount = c.tokenCount,
                        createdAt = c.createdAt,
                    )
                },
            )
        }
        chunks.size
    }

    suspend fun deleteRagDoc(docId: String) = dao.deleteRagChunksForDoc(docId)

    suspend fun clearRagCache() = dao.clearRagCache()

    suspend fun saveRagCache(entry: RagCacheItem) = dao.upsertRagCache(
        StarkRagCacheEntity(
            queryHash = entry.queryHash,
            normalizedQuery = entry.normalizedQuery,
            originalQuery = entry.originalQuery,
            answerMarkdown = entry.answerMarkdown,
            sourceChunkIdsJson = LocalRagEngine.encodeStringArray(entry.sourceChunkIds),
            hitCount = entry.hitCount,
            tokensSavedEstimate = entry.tokensSavedEstimate,
            lastHitAt = System.currentTimeMillis(),
        ),
    )

    suspend fun queryLocalRag(
        query: String,
        topK: Int = 5,
        sourceFilter: String? = null,
        scopePrefix: String? = null,
    ): RagAnswer = withContext(Dispatchers.IO) {
        val chunks = dao.getAllRagChunks().filter { scopePrefix == null || it.docId.startsWith(scopePrefix) }.map { c ->
            RagChunkItem(
                id = c.id,
                docId = c.docId,
                docTitle = c.docTitle,
                sourceType = c.sourceType,
                chunkIndex = c.chunkIndex,
                content = c.content,
                keywords = decodeStringList(c.keywordsJson),
                termFreq = LocalRagEngine.decodeTermFreq(c.termFreqJson),
                vectorBase64 = c.vectorBase64,
                vectorDims = c.vectorDims,
                tokenCount = c.tokenCount,
                createdAt = c.createdAt,
            )
        }
        val cache = dao.getAllRagCache().filter { scopePrefix == null }.map { c ->
            RagCacheItem(
                queryHash = c.queryHash,
                normalizedQuery = c.normalizedQuery,
                originalQuery = c.originalQuery,
                answerMarkdown = c.answerMarkdown,
                sourceChunkIds = decodeStringList(c.sourceChunkIdsJson),
                hitCount = c.hitCount,
                tokensSavedEstimate = c.tokensSavedEstimate,
                lastHitAt = c.lastHitAt,
            )
        }
        val res = LocalRagEngine.answerLocally(query, chunks, cache, topK = topK, sourceFilter = sourceFilter)
        if (res.cacheHit) {
            val prev = cache.firstOrNull { it.queryHash == res.queryHash }
            if (prev != null) {
                saveRagCache(
                    prev.copy(
                        hitCount = prev.hitCount + 1,
                        tokensSavedEstimate = prev.tokensSavedEstimate + res.tokensSavedEstimate,
                    ),
                )
            }
        } else if (scopePrefix == null && res.hits.isNotEmpty() && res.tokensSavedEstimate > 0) {
            saveRagCache(
                RagCacheItem(
                    queryHash = res.queryHash,
                    normalizedQuery = res.normalizedQuery,
                    originalQuery = query,
                    answerMarkdown = res.answerMarkdown,
                    sourceChunkIds = res.hits.map { it.chunk.id },
                    hitCount = 1,
                    tokensSavedEstimate = res.tokensSavedEstimate,
                ),
            )
        }
        res
    }

    private fun encodeStringList(list: List<String>): String = JSONArray(list).toString()

    private fun decodeStringList(json: String): List<String> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { arr.optString(it) }
    }.getOrDefault(emptyList())

    private fun encodeWorkflowSteps(steps: List<WorkflowStepUi>): String {
        val arr = JSONArray()
        steps.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("stepNumber", s.stepNumber)
                    .put("title", s.title)
                    .put("subtitle", s.subtitle)
                    .put("status", s.status)
                    .put("detail", s.detail)
                    .put("durationMs", s.durationMs),
            )
        }
        return arr.toString()
    }

    private fun decodeWorkflowSteps(json: String): List<WorkflowStepUi> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            WorkflowStepUi(
                id = o.optString("id"),
                stepNumber = o.optInt("stepNumber"),
                title = o.optString("title"),
                subtitle = o.optString("subtitle"),
                status = o.optString("status"),
                detail = o.optString("detail"),
                durationMs = o.optInt("durationMs"),
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeChart(c: ChartArtifact): String = JSONObject()
        .put("id", c.id)
        .put("title", c.title)
        .put("subtitle", c.subtitle)
        .put("plotlyJson", c.plotlyJson)
        .put("summaryMetric", c.summaryMetric)
        .toString()

    private fun decodeChart(json: String): ChartArtifact? = runCatching {
        val o = JSONObject(json)
        ChartArtifact(
            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            title = o.optString("title"),
            subtitle = o.optString("subtitle"),
            plotlyJson = o.optString("plotlyJson"),
            summaryMetric = o.optString("summaryMetric"),
        )
    }.getOrNull()

    private fun encodeCharts(charts: List<ChartArtifact>): String {
        val arr = JSONArray()
        charts.forEach { arr.put(JSONObject(encodeChart(it))) }
        return arr.toString()
    }

    private fun decodeCharts(json: String): List<ChartArtifact> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.toString()?.let { decodeChart(it) }
        }
    }.getOrDefault(emptyList())
}
