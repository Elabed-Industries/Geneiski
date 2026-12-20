package app.eddy.browser.biotech

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.eddy.browser.BuildConfig
import app.eddy.browser.EddyApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class StarkTab(val label: String) {
    WORK("Work"),
    LAB("Lab"),
    PROJECTS("Projects"),
    TERMINAL("Terminal"),
    ARTIFACTS("Artifacts"),
}

data class ScientificDomain(
    val id: String,
    val name: String,
    val tagline: String,
    val examplePrompt: String,
    val sampleType: String,
)

data class WorkflowStepUi(
    val id: String,
    val stepNumber: Int,
    val title: String,
    val subtitle: String,
    val status: String,
    val detail: String = "",
    val durationMs: Int = 0,
)

data class AttachedDataset(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val localPath: String? = null,
)

data class ChartArtifact(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String = "",
    val plotlyJson: String = "",
    val summaryMetric: String = "",
)

data class WorkMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val content: String,
    val routeLabel: String = "",
    val modelUsed: String = "",
    val cleaningSummary: String? = null,
    val workflowSteps: List<WorkflowStepUi> = emptyList(),
    val charts: List<ChartArtifact> = emptyList(),
    val attachedFiles: List<String> = emptyList(),
)

data class WorkSession(
    val id: String = "work_${UUID.randomUUID().toString().take(8)}",
    val title: String = "New Work",
    val projectId: String? = null,
    val pinned: Boolean = false,
    val messages: List<WorkMessage> = emptyList(),
)

data class ProjectItem(
    val id: String,
    val name: String,
    val domain: String = "Drug Discovery",
    val description: String = "",
    val pinned: Boolean = false,
    val updatedLabel: String = "Today",
    val workCount: Int = 0,
    val artifactCount: Int = 0,
    val lastZipName: String? = null,
)

data class ArtifactItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String,
    val subtitle: String,
    val projectId: String? = null,
    val downloadUrl: String? = null,
    val localFilePath: String? = null,
    val previewMarkdown: String = "",
    val chartRef: ChartArtifact? = null,
)

data class PaperSearchHit(
    val pmid: String,
    val title: String,
    val authors: String,
    val journal: String,
    val year: String,
    val abstractText: String,
    val url: String,
)

data class TerminalEntry(
    val id: String = UUID.randomUUID().toString(),
    val command: String,
    val stdout: String,
    val stderr: String = "",
    val exitCode: Int = 0,
    val mode: String = "local",
)

data class ConnectorItem(
    val id: String,
    val name: String,
    val subtitle: String,
    val statusBadge: String,
    val connected: Boolean = true,
    val requiresAuth: Boolean = false,
)

data class ManuscriptState(
    val projectId: String = "",
    val projectName: String = "",
    val journalStyle: String = "Nature Biotechnology",
    val includeAbstract: Boolean = true,
    val includeMethods: Boolean = true,
    val includeResults: Boolean = true,
    val includeDiscussion: Boolean = true,
    val includeReferences: Boolean = true,
    val contentMarkdown: String = "",
    val isGenerating: Boolean = false,
)

data class FinalizeZipState(
    val isOpen: Boolean = false,
    val projectId: String = "",
    val projectName: String = "",
    val userEmail: String = "",
    val satisfiedConfirmed: Boolean = false,
    val isFinalizing: Boolean = false,
    val resultZipName: String? = null,
    val localZipPath: String? = null,
    val emailStatus: String? = null,
)

data class StarkUiState(
    val activeTab: StarkTab = StarkTab.WORK,
    val themeMode: StarkThemeMode = StarkThemeMode.LIGHT,
    val darkTheme: Boolean = false,
    val preLaunchApproved: Boolean = false,
    val autoConnectedCount: Int = 0,
    val llmProvider: String = "gemini",
    val activeJobStage: String = "INIT",
    val activeJobProgress: Int = 0,
    val showHiddenConnectors: Boolean = false,
    val showSlideMap: Boolean = false,
    val showSettings: Boolean = false,
    val showBioLab: Boolean = false,
    val bioLabSubTab: Int = 0,
    val userPrefs: StarkUserPreferences = StarkUserPreferences(),
    val backendCheckState: ConnectivityCheckResult? = null,
    val isCheckingBackend: Boolean = false,
    val prefsFeedback: String? = null,
    val geneSequenceInput: String = "",
    val fastaRecords: List<ParsedSequence> = emptyList(),
    val selectedFastaIndex: Int = 0,
    val geneAnalysis: DnaAnalysisResult? = null,
    val geneChatHistory: List<GeneChatTurn> = emptyList(),
    val geneAiBusy: Boolean = false,
    val showWorkflowGraph: Boolean = false,
    val activeGraph: PipelineGraph = WorkflowGraphBuilder.buildEgfrKinaseGraph(),
    val nodeEvalOutputs: Map<String, String> = emptyMap(),
    val isEvaluatingNode: Boolean = false,
    val showPaperBrowser: Boolean = false,
    val showLegacyBrowser: Boolean = false,
    val showSkillBrowser: Boolean = false,
    val skillBrowserTargetTerminal: Boolean = false,
    val backendOnline: Boolean = false,
    val backendUrl: String = BuildConfig.STARK_BACKEND_URL,
    val autoConnectorDiscovery: Boolean = false,
    val domainsExpanded: Boolean = false,
    val domains: List<ScientificDomain> = emptyList(),
    val connectors: List<ConnectorItem> = emptyList(),
    val workSessions: List<WorkSession> = listOf(WorkSession()),
    val activeWorkId: String = "",
    val composerDraft: String = "",
    val pendingAttachments: List<AttachedDataset> = emptyList(),
    val isRunningWork: Boolean = false,
    val streamingMessage: WorkMessage? = null,
    val projects: List<ProjectItem> = emptyList(),
    val selectedProjectId: String? = null,
    val artifacts: List<ArtifactItem> = emptyList(),
    val selectedArtifactId: String? = null,
    val artifactsSubTab: String = "vault", // vault | map | jobs
    val jobExecutions: List<JobExecutionItem> = emptyList(),
    val artifactLinks: List<ArtifactLinkItem> = emptyList(),
    val isRunningAutomation: Boolean = false,
    val ragChunks: List<RagChunkItem> = emptyList(),
    val ragCache: List<RagCacheItem> = emptyList(),
    val ragOnlyMode: Boolean = false,
    val lastRagAnswer: RagAnswer? = null,
    val isQueryingRag: Boolean = false,
    val manuscript: ManuscriptState = ManuscriptState(),
    val showManuscriptSheet: Boolean = false,
    val finalizeZip: FinalizeZipState = FinalizeZipState(),
    val paperResults: List<PaperSearchHit> = emptyList(),
    val isSearchingPapers: Boolean = false,
    val terminalEntries: List<TerminalEntry> = emptyList(),
    val preferDeviceShell: Boolean = true,
    val terminalPythonMode: Boolean = false,
    val isRunningTerminal: Boolean = false,
    val ramSnapshot: RamSnapshot? = null,
    val isOptimizingRam: Boolean = false,
    val exportingMessageId: String? = null,
    val exportingFormat: String? = null,
    val exportedDocIdsByMessage: Map<String, List<String>> = emptyMap(),
    val guidedState: GuidedAnalysisState = GuidedAnalysisState(),
    val toastMessage: String? = null,
) {
    val activeWork: WorkSession
        get() = workSessions.firstOrNull { it.id == activeWorkId } ?: workSessions.firstOrNull() ?: WorkSession()

    val selectedArtifact: ArtifactItem?
        get() = selectedArtifactId?.let { id -> artifacts.firstOrNull { it.id == id } }

    val selectedProject: ProjectItem?
        get() = selectedProjectId?.let { id -> projects.firstOrNull { it.id == id } } ?: projects.firstOrNull()
}

class StarkAppViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("stark_biogen_prefs", Context.MODE_PRIVATE)
    private val prefsRepo = StarkPreferencesRepository(application)
    private val workspaceRepo: StarkWorkspaceRepository = (application as EddyApp).container.starkWorkspace

    private var lastCleanedCsv: String? = null
    private var activeWorkJob: Job? = null
    private val generatedCharts = mutableListOf<ChartArtifact>()

    private val _state = MutableStateFlow(
        run {
            val savedMode = StarkThemeMode.fromId(
                id = prefs.getString("theme_mode", null),
                fallbackDark = prefs.getBoolean("dark_theme", false),
            )
            StarkUiState(
                preLaunchApproved = false,
                showSlideMap = false,
                themeMode = savedMode,
                darkTheme = savedMode.isDark,
                ragOnlyMode = prefs.getBoolean("rag_only_mode", false),
                backendUrl = prefs.getString("backend_url", BuildConfig.STARK_BACKEND_URL) ?: BuildConfig.STARK_BACKEND_URL,
                domains = StarkUnifiedHub.defaultDomains,
                connectors = StarkUnifiedHub.defaultConnectors,
                exportedDocIdsByMessage = loadMsgDocLinks(application),
            )
        },
    )
    val state: StateFlow<StarkUiState> = _state.asStateFlow()

    init {
        StarkUnifiedHub.baseUrl = _state.value.backendUrl.trimEnd('/')
        restoreBioLabSession()
        observeDataStorePreferences()
        observeRoomWorkspace()
        refreshBootstrap()
        refreshRamTelemetry()
    }

    private fun observeDataStorePreferences() {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { ds ->
                val mode = StarkThemeMode.fromId(ds.themeModeId, fallbackDark = false)
                StarkUnifiedHub.baseUrl = ds.backendUrl.trimEnd('/')
                _state.update { st ->
                    st.copy(
                        userPrefs = ds,
                        backendUrl = ds.backendUrl,
                        themeMode = mode,
                        darkTheme = mode.isDark,
                        autoConnectorDiscovery = ds.autoConnectorDiscovery,
                        showHiddenConnectors = ds.showHiddenConnectors,
                        ragOnlyMode = ds.ragOnlyMode,
                        preferDeviceShell = ds.preferDeviceShell,
                    )
                }
            }
        }
    }

    private fun observeRoomWorkspace() {
        viewModelScope.launch {
            workspaceRepo.seedDefaultsIfNeeded(getApplication())
        }
        viewModelScope.launch {
            workspaceRepo.projectsFlow.collect { projects ->
                _state.update { st ->
                    val nextSel = st.selectedProjectId?.takeIf { id -> projects.any { it.id == id } } ?: projects.firstOrNull()?.id
                    st.copy(projects = projects, selectedProjectId = nextSel)
                }
            }
        }
        viewModelScope.launch {
            workspaceRepo.workSessionsFlow.collect { sessions ->
                if (sessions.isEmpty()) return@collect
                _state.update { st ->
                    val nextActive = st.activeWorkId.takeIf { id -> sessions.any { it.id == id } } ?: sessions.first().id
                    st.copy(workSessions = sessions, activeWorkId = nextActive)
                }
            }
        }
        viewModelScope.launch {
            workspaceRepo.artifactsFlow.collect { artifacts ->
                _state.update { st ->
                    val stillValid = st.selectedArtifactId?.takeIf { id -> artifacts.any { it.id == id } }
                    st.copy(artifacts = artifacts, selectedArtifactId = stillValid)
                }
            }
        }
        viewModelScope.launch {
            workspaceRepo.terminalEntriesFlow.collect { entries ->
                _state.update { it.copy(terminalEntries = entries) }
            }
        }
        viewModelScope.launch {
            workspaceRepo.jobExecutionsFlow.collect { jobs ->
                _state.update { it.copy(jobExecutions = jobs) }
            }
        }
        viewModelScope.launch {
            workspaceRepo.artifactLinksFlow.collect { links ->
                _state.update { it.copy(artifactLinks = links) }
            }
        }
        viewModelScope.launch {
            workspaceRepo.ragChunksFlow.collect { chunks ->
                _state.update { it.copy(ragChunks = chunks) }
            }
        }
        viewModelScope.launch {
            workspaceRepo.ragCacheFlow.collect { cache ->
                _state.update { it.copy(ragCache = cache) }
            }
        }
    }

    fun refreshBootstrap() {
        _state.update { it.copy(backendOnline=false,domains=StarkUnifiedHub.defaultDomains) }
        refreshRamTelemetry()
    }

    fun refreshRamTelemetry() {
        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) {
                OnDeviceRamAndDataManager.getRamSnapshot(getApplication())
            }
            _state.update { it.copy(ramSnapshot = snap) }
        }
    }

    fun optimizeRamNow() {
        if (_state.value.isOptimizingRam) return
        _state.update { it.copy(isOptimizingRam = true) }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                if (_state.value.backendOnline) {
                    runCatching { BackendApiClient.optimizeRam(clearCache = true) }
                }
                OnDeviceRamAndDataManager.optimizeRamNow(getApplication(), clearCache = true)
            }
            _state.update {
                it.copy(
                    isOptimizingRam = false,
                    ramSnapshot = res.ramStatus,
                    toastMessage = "Optimized RAM · reclaimed ${res.heapFreedMb} MB heap (${res.evictedCacheItems} cache, ${res.removedSpillFiles} spill)",
                )
            }
        }
    }

    fun exportMessageAsDocument(messageId: String, title: String, markdown: String, format: String) {
        if (_state.value.exportingMessageId != null || markdown.isBlank()) return
        val cleanTitle = title.ifBlank { "STARK BioGen Report" }
        _state.update { it.copy(exportingMessageId = messageId, exportingFormat = format) }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val docRes = withContext(Dispatchers.IO) {
                val remote = if (false && _state.value.backendOnline) {
                    BackendApiClient.generateDocument(cleanTitle, markdown, format)
                } else null
                if (remote != null) {
                    val bytes = BackendApiClient.downloadDocumentBytes(remote.downloadUrl)
                    val outDir = File(ctx.filesDir, "stark_artifacts").apply { mkdirs() }
                    val localFile = if (bytes != null) {
                        File(outDir, remote.filename).apply { writeBytes(bytes) }
                    } else null
                    if (localFile != null) {
                        remote.copy(localFilePath = localFile.absolutePath)
                    } else {
                        OnDeviceDocumentGenerator.generateDocument(ctx, cleanTitle, markdown, format)
                    }
                } else {
                    OnDeviceDocumentGenerator.generateDocument(ctx, cleanTitle, markdown, format)
                }
            }

            val artId = "doc_${messageId}_${format}_${System.currentTimeMillis()}"
            val sizeLabel = when {
                docRes.sizeBytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.2f MB", docRes.sizeBytes / 1_048_576.0)
                docRes.sizeBytes >= 1_024L -> String.format(java.util.Locale.US, "%.1f KB", docRes.sizeBytes / 1_024.0)
                else -> "${docRes.sizeBytes} B"
            }
            val newArtifact = ArtifactItem(
                id = artId,
                title = docRes.filename,
                category = "Document (${docRes.format.uppercase(java.util.Locale.US)})",
                subtitle = "$sizeLabel · ${if (docRes.source == "backend") "Backend" else "On-Device"}",
                projectId = _state.value.activeWork.projectId,
                downloadUrl = docRes.downloadUrl,
                localFilePath = docRes.localFilePath,
                previewMarkdown = markdown,
            )
            workspaceRepo.upsertArtifact(newArtifact)
            val updatedLinks = _state.value.exportedDocIdsByMessage.toMutableMap()
            val curList = updatedLinks[messageId].orEmpty()
            updatedLinks[messageId] = curList + artId
            saveMsgDocLinks(ctx, updatedLinks)

            _state.update {
                it.copy(
                    exportingMessageId = null,
                    exportingFormat = null,
                    exportedDocIdsByMessage = updatedLinks,
                    toastMessage = "Exported ${docRes.filename} ($sizeLabel) to Artifacts",
                )
            }
        }
    }

    fun selectTab(tab: StarkTab) = _state.update {
        it.copy(
            activeTab = tab,
            showSettings = false,
            selectedArtifactId = if (tab != StarkTab.ARTIFACTS) null else it.selectedArtifactId,
        )
    }

    fun toggleDomainsExpanded() = _state.update { it.copy(domainsExpanded = !it.domainsExpanded) }
    fun openSettings(open: Boolean) = _state.update { it.copy(showSettings = open) }
    fun openPaperBrowser(open: Boolean) = _state.update { it.copy(showPaperBrowser = open) }
    fun openLegacyBrowser(open: Boolean) = _state.update { it.copy(showLegacyBrowser = open) }
    fun setAutoConnectorDiscovery(enabled: Boolean) = _state.update { it.copy(autoConnectorDiscovery = enabled) }
    fun clearToast() = _state.update { it.copy(toastMessage = null) }
    fun notify(msg: String) = _state.update { it.copy(toastMessage = msg) }
    fun updateComposerDraft(text: String) = _state.update { it.copy(composerDraft = text) }

    fun openSkillBrowser(forTerminal: Boolean) = _state.update {
        it.copy(showSkillBrowser = true, skillBrowserTargetTerminal = forTerminal)
    }

    fun closeSkillBrowser() = _state.update { it.copy(showSkillBrowser = false) }

    fun applySkillToWork(skillId: String, draftPrompt: String) {
        _state.update {
            it.copy(
                showSkillBrowser = false,
                activeTab = StarkTab.WORK,
                composerDraft = draftPrompt,
                toastMessage = "Drafted skill $skillId for review",
            )
        }
    }

    fun applySkillToTerminal(skillId: String, command: String) {
        _state.update { it.copy(showSkillBrowser = false, activeTab = StarkTab.TERMINAL) }
        runTerminalCommand(command)
        notify("Loaded reference $skillId in Terminal")
    }

    fun selectProject(projectId: String) = _state.update { it.copy(selectedProjectId = projectId) }

    fun openArtifactViewer(item: ArtifactItem) = _state.update {
        it.copy(selectedArtifactId = item.id, activeTab = StarkTab.ARTIFACTS)
    }

    fun closeArtifactViewer() = _state.update { it.copy(selectedArtifactId = null) }

    fun openChartInViewer(chart: ChartArtifact) {
        val existing = _state.value.artifacts.firstOrNull { it.chartRef?.id == chart.id || it.title == chart.title }
        if (existing != null) {
            _state.update { it.copy(selectedArtifactId = existing.id) }
            return
        }
        val tempItem = ArtifactItem(
            id = "chart_${chart.id}",
            title = chart.title,
            category = "300 DPI Figure",
            subtitle = chart.subtitle.ifBlank { chart.summaryMetric },
            chartRef = chart,
        )
        viewModelScope.launch {
            workspaceRepo.upsertArtifact(tempItem)
            _state.update { it.copy(selectedArtifactId = tempItem.id) }
        }
    }

    fun deleteArtifact(item: ArtifactItem) {
        viewModelScope.launch {
            workspaceRepo.deleteArtifact(item.id)
            item.localFilePath?.let { path ->
                withContext(Dispatchers.IO) {
                    val f = File(path)
                    if (f.exists() && f.parentFile?.name in setOf("stark_artifacts", "stark_bundles")) {
                        runCatching { f.delete() }
                    }
                }
            }
            _state.update {
                it.copy(
                    selectedArtifactId = if (it.selectedArtifactId == item.id) null else it.selectedArtifactId,
                    toastMessage = "Deleted ${item.title}",
                )
            }
        }
    }

    fun deleteWorkSession(workId: String) {
        if (_state.value.workSessions.size <= 1) {
            notify("At least one chat is required.")
            return
        }
        viewModelScope.launch {
            workspaceRepo.deleteWorkSession(workId)
        }
    }

    fun renameWorkSession(workId: String, newTitle: String) {
        val clean = newTitle.trim().take(64)
        if (clean.isBlank()) return
        val session = _state.value.workSessions.firstOrNull { it.id == workId } ?: return
        viewModelScope.launch {
            workspaceRepo.upsertWorkSession(session.copy(title = clean))
        }
    }

    fun stopWorkGeneration() {
        val partial = _state.value.streamingMessage
        val workId = _state.value.activeWork.id
        activeWorkJob?.cancel()
        activeWorkJob = null
        _state.update {
            it.copy(
                isRunningWork = false,
                streamingMessage = null,
                activeJobStage = "STOPPED",
            )
        }
        if (partial != null && partial.content.isNotBlank()) {
            viewModelScope.launch {
                workspaceRepo.upsertWorkMessage(workId, partial)
            }
        }
    }

    private suspend fun streamAndPersistMessage(sessionId: String, finalMessage: WorkMessage) {
        workspaceRepo.upsertWorkMessage(sessionId, finalMessage)
        _state.update { it.copy(streamingMessage = null) }
    }

    private fun lastSequenceInSession(work: WorkSession): String? {
        for (msg in work.messages.asReversed()) {
            val found = ChatSlashAndSequenceHelper.extractSequenceFromText(msg.content)
            if (found != null) return found
        }
        return null
    }

    fun approvePreLaunchAutoConnect() {
        prefs.edit().putBoolean("pre_launch_approved", true).apply()
        _state.update { it.copy(preLaunchApproved = true, toastMessage = "82 open scientific engines auto-connected silently") }
        refreshBootstrap()
    }

    fun toggleShowHiddenConnectors(show: Boolean) = _state.update { it.copy(showHiddenConnectors = show) }

    fun dismissSlideMap() {
        prefs.edit().putBoolean("seen_slide_map", true).apply()
        _state.update { it.copy(showSlideMap = false) }
    }

    fun reopenSlideMap() = _state.update { it.copy(showSlideMap = true, showSettings = false) }

    fun setThemeMode(mode: StarkThemeMode) {
        prefs.edit()
            .putString("theme_mode", mode.id)
            .putBoolean("dark_theme", mode.isDark)
            .apply()
        _state.update { it.copy(themeMode = mode, darkTheme = mode.isDark) }
        viewModelScope.launch { prefsRepo.setThemeMode(mode.id) }
    }

    fun cycleThemeMode() {
        val next = _state.value.themeMode.next()
        setThemeMode(next)
        _state.update { it.copy(toastMessage = "Theme: ${next.label}") }
    }

    fun toggleDarkTheme() {
        val next = if (_state.value.themeMode == StarkThemeMode.LIGHT) StarkThemeMode.HIGH_CONTRAST_DARK else StarkThemeMode.LIGHT
        setThemeMode(next)
    }

    fun openWorkflowGraph(open: Boolean, fromActiveWork: Boolean = false) {
        if (!open) {
            _state.update { it.copy(showWorkflowGraph = false) }
            return
        }
        val activeWork = _state.value.activeWork
        val lastAssistantWithSteps = activeWork.messages.lastOrNull { it.role == "assistant" && it.workflowSteps.isNotEmpty() }
        val lastUserPrompt = activeWork.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
        val nextGraph = if (fromActiveWork && (lastAssistantWithSteps != null || lastUserPrompt.isNotBlank())) {
            WorkflowGraphBuilder.buildGraphFromPrompt(
                prompt = lastUserPrompt.ifBlank { activeWork.title },
                workflowSteps = lastAssistantWithSteps?.workflowSteps.orEmpty(),
                attachedFiles = _state.value.pendingAttachments.map { it.fileName },
            )
        } else {
            _state.value.activeGraph
        }
        _state.update {
            it.copy(
                showWorkflowGraph = true,
                showSettings = false,
                showPaperBrowser = false,
                activeGraph = nextGraph,
            )
        }
    }

    fun selectWorkflowGraph(graph: PipelineGraph) {
        _state.update { it.copy(activeGraph = graph) }
    }

    fun buildWorkflowGraphFromActiveWork() {
        val activeWork = _state.value.activeWork
        val lastAssistantWithSteps = activeWork.messages.lastOrNull { it.role == "assistant" && it.workflowSteps.isNotEmpty() }
        val lastUserPrompt = activeWork.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
        val graph = WorkflowGraphBuilder.buildGraphFromPrompt(
            prompt = lastUserPrompt.ifBlank { activeWork.title },
            workflowSteps = lastAssistantWithSteps?.workflowSteps.orEmpty(),
            attachedFiles = _state.value.pendingAttachments.map { it.fileName },
        )
        _state.update { it.copy(activeGraph = graph, toastMessage = "Built pipeline graph from active work") }
    }

    fun buildWorkflowGraphFromPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        val graph = WorkflowGraphBuilder.buildGraphFromPrompt(
            prompt = clean,
            attachedFiles = _state.value.pendingAttachments.map { it.fileName },
        )
        _state.update { it.copy(activeGraph = graph, toastMessage = "Synthesized ${graph.nodes.size}-node pipeline DAG") }
    }

    fun runWorkflowNodeCode(node: PipelineNode) {
        if (_state.value.isEvaluatingNode) return
        _state.update { it.copy(isEvaluatingNode = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                NotebookAndDockerExporter.executePython(getApplication(), node.pythonCode)
            }
            val combined = buildString {
                appendLine("[engine: ${result.engineLabel} · exit=${result.exitCode}]")
                if (result.stdout.isNotBlank()) appendLine(result.stdout.trim())
                if (result.stderr.isNotBlank()) appendLine("ERR: ${result.stderr.trim()}")
                if (result.stdout.isBlank() && result.stderr.isBlank()) appendLine("(completed with no stdout)")
            }.trim()
            _state.update {
                it.copy(
                    isEvaluatingNode = false,
                    nodeEvalOutputs = it.nodeEvalOutputs + (node.id to combined),
                )
            }
        }
    }

    fun sendWorkflowNodeToTerminal(node: PipelineNode) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    showWorkflowGraph = false,
                    activeTab = StarkTab.TERMINAL,
                    terminalPythonMode = true,
                )
            }
            runTerminalCommand(node.pythonCode)
            notify("Sent '${node.title}' Python code to Terminal")
        }
    }

    fun exportWorkflowGraphBundle(graph: PipelineGraph) {
        launchAutomationTask(
            target = "docker",
            customPrompt = "${graph.title}: ${graph.summary} (${graph.nodes.size} nodes, ${graph.edges.size} edges)",
        )
    }

    fun updateBackendUrl(newUrl: String) {
        val clean = newUrl.trim().trimEnd('/')
        if (clean.isBlank()) return
        prefs.edit().putString("backend_url", clean).apply()
        StarkUnifiedHub.baseUrl = clean
        _state.update { it.copy(backendUrl = clean, toastMessage = "Backend URL updated") }
        refreshBootstrap()
    }

    fun createNewWork(projectId: String? = null) {
        val session = WorkSession(projectId = projectId)
        viewModelScope.launch {
            workspaceRepo.upsertWorkSession(session)
            if (projectId != null) {
                val proj = _state.value.projects.firstOrNull { it.id == projectId }
                if (proj != null) workspaceRepo.upsertProject(proj.copy(workCount = proj.workCount + 1))
            }
            _state.update {
                it.copy(
                    activeWorkId = session.id,
                    activeTab = StarkTab.WORK,
                    showSettings = false,
                )
            }
        }
    }

    fun selectWork(workId: String) = _state.update { it.copy(activeWorkId = workId, activeTab = StarkTab.WORK, showSettings = false) }

    fun togglePinWork(workId: String) {
        val work = _state.value.workSessions.firstOrNull { it.id == workId } ?: return
        viewModelScope.launch {
            workspaceRepo.upsertWorkSession(work.copy(pinned = !work.pinned))
        }
    }

    fun loadSampleDatasetPreset(preset: SampleDatasetPreset) {
        val attached = AttachedDataset(
            fileName = preset.fileName,
            mimeType = preset.mimeType,
            bytes = preset.content.toByteArray(Charsets.UTF_8),
        )
        _state.update {
            it.copy(
                pendingAttachments = it.pendingAttachments.filterNot { existing -> existing.fileName == preset.fileName } + attached,
                composerDraft = preset.recommendedPrompt,
                toastMessage = "Loaded ${preset.title} — tap Send to run",
            )
        }
    }

    fun attachDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val remaining = (GeneiskiAgentRuntime.MAX_ATTACHMENTS - _state.value.pendingAttachments.size).coerceAtLeast(0)
            val errors = mutableListOf<String>()
            val loaded = withContext(Dispatchers.IO) {
                uris.take(remaining).mapNotNull { uri ->
                    val name = queryFileName(ctx, uri) ?: "dataset"
                    try { GeneiskiAgentRuntime.stage(ctx,uri,name,ctx.contentResolver.getType(uri) ?: "application/octet-stream") }
                    catch(e: Exception) { errors += "$name: ${e.message?.take(100)}"; null }
                }
            }
            _state.update { it.copy(pendingAttachments = (it.pendingAttachments+loaded).take(GeneiskiAgentRuntime.MAX_ATTACHMENTS),
                toastMessage = if(errors.isEmpty()) "Attached ${loaded.size} file(s); maximum 4 per run" else errors.joinToString("; ")) }
        }
    }

    fun removeAttachment(id: String) {
        val path = _state.value.pendingAttachments.firstOrNull { it.id==id }?.localPath
        _state.update { it.copy(pendingAttachments = it.pendingAttachments.filterNot { a -> a.id==id }) }
        if(path!=null) viewModelScope.launch(Dispatchers.IO) { File(path).delete() }
    }

    fun sendWorkPrompt(prompt: String, paperText: String = "", paperTitle: String = "", paperUrl: String = "") {
        val cleanPrompt = prompt.trim()
        if (_state.value.isRunningWork || (cleanPrompt.isBlank() && _state.value.pendingAttachments.isEmpty())) return

        val currentWork = _state.value.activeWork
        val attachments = _state.value.pendingAttachments
        val effectivePrompt = cleanPrompt.ifBlank { "Clean, inspect, analyze, and visualize the attached dataset(s)." }
        val userMsg = WorkMessage(role = "user", content = effectivePrompt, attachedFiles = attachments.map { it.fileName })
        val updatedTitle = if (currentWork.messages.isEmpty()) effectivePrompt.take(42) else currentWork.title
        val updatedSession = currentWork.copy(title = updatedTitle)

        activeWorkJob?.cancel()
        _state.update { st ->
            st.copy(
                isRunningWork = true,
                streamingMessage = null,
                activeJobStage = "INGEST",
                activeJobProgress = 10,
                composerDraft = "",
                pendingAttachments = emptyList(),
                showPaperBrowser = false,
                activeTab = StarkTab.WORK,
            )
        }

        val slashResult = ChatSlashAndSequenceHelper.executeSlashCommand(
            rawPrompt = effectivePrompt,
            lastSequenceInChat = lastSequenceInSession(currentWork),
        )
        if (slashResult is SlashCommandResult.Handled && attachments.isEmpty() && !effectivePrompt.startsWith("/python ") && !effectivePrompt.startsWith("/calc ")) {
            activeWorkJob = viewModelScope.launch {
                try {
                    workspaceRepo.upsertWorkSession(updatedSession)
                    workspaceRepo.upsertWorkMessage(updatedSession.id, userMsg)
                    val assistantMsg = WorkMessage(
                        role = "assistant",
                        content = slashResult.markdown,
                        routeLabel = slashResult.routeLabel,
                        modelUsed = "On-Device",
                    )
                    streamAndPersistMessage(updatedSession.id, assistantMsg)
                    _state.update {
                        it.copy(
                            isRunningWork = false,
                            streamingMessage = null,
                            activeJobStage = "COMPLETE",
                            activeJobProgress = 100,
                        )
                    }
                } catch (_: CancellationException) {
                    _state.update { it.copy(isRunningWork = false, streamingMessage = null) }
                }
            }
            return
        }

        activeWorkJob = viewModelScope.launch {
            val jobId = "job_${UUID.randomUUID().toString().take(8)}"
            try {
            workspaceRepo.upsertWorkSession(updatedSession)
            workspaceRepo.upsertWorkMessage(updatedSession.id, userMsg)

            val autoPlan = AutoWorkflowRouter.analyze(
                prompt = effectivePrompt,
                attachedFileNames = attachments.map { it.fileName },
                backendOnline = _state.value.backendOnline,
            )

            // Zero-token path: index newly attached text datasets immediately, then answer locally when
            // strict 0-Token RAG mode is active OR when a high-similarity cached answer matches (no new build requested).
            if (attachments.isNotEmpty()) {
                attachments.forEach { att ->
                    val ext = att.fileName.substringAfterLast('.', "").lowercase(java.util.Locale.US)
                    if (ext in setOf("csv", "tsv", "txt", "md", "fasta", "fa", "py", "json")) {
                        val txt = runCatching { att.bytes.toString(Charsets.UTF_8) }.getOrDefault("")
                        if (txt.isNotBlank()) {
                            workspaceRepo.indexDocumentForRag(
                                docId = "${updatedSession.id}_att_${att.id}",
                                docTitle = att.fileName,
                                sourceType = "artifact",
                                rawText = txt.take(40_000),
                            )
                        }
                    }
                }
            }

            val wantsBuild = autoPlan.shouldGenerateDockerBundle || autoPlan.shouldGenerateNotebook ||
                autoPlan.shouldGeneratePythonScript || "autotask" in autoPlan.matchedKeywords
            val isKernelCommand = effectivePrompt.startsWith("/python ") || effectivePrompt.startsWith("/calc ")
            if (_state.value.ragOnlyMode && !wantsBuild && attachments.isEmpty() && !isKernelCommand) {
                val ragRes = workspaceRepo.queryLocalRag(effectivePrompt, scopePrefix = updatedSession.id + "_")
                val ragMsg = WorkMessage(
                    role = "assistant",
                    content = ragRes.answerMarkdown,
                    routeLabel = if (ragRes.cacheHit) "Local RAG Cache · 0 Tokens" else "Local RAG · 0 Tokens (~${ragRes.tokensSavedEstimate} saved)",
                    modelUsed = "On-Device BM25 RAG (0 Tokens)",
                )
                workspaceRepo.upsertWorkMessage(updatedSession.id, ragMsg)
                workspaceRepo.upsertJobExecution(
                    JobExecutionItem(
                        id = jobId,
                        projectId = updatedSession.projectId,
                        workSessionId = updatedSession.id,
                        title = "0-Token RAG: ${autoPlan.suggestedJobTitle}",
                        target = "local_rag",
                        prompt = effectivePrompt,
                        matchedKeywords = autoPlan.matchedKeywords,
                        activatedEngines = listOf("Zero-Token Local BM25 + Trigram RAG"),
                        status = "COMPLETED",
                        progressPct = 100,
                        stage = "COMPLETED",
                        logOutput = "[RAG] ${if (ragRes.cacheHit) "Cache hit" else "Retrieved ${ragRes.hits.size} chunk(s)"} · 0 LLM tokens spent (~${ragRes.tokensSavedEstimate} estimated saved).",
                    ),
                )
                _state.update {
                    it.copy(
                        isRunningWork = false,
                        activeJobStage = "COMPLETE",
                        activeJobProgress = 100,
                        lastRagAnswer = ragRes,
                        toastMessage = if (ragRes.cacheHit) "Instant cache hit · 0 tokens spent" else "Answered locally · 0 tokens spent",
                    )
                }
                return@launch
            }

            workspaceRepo.upsertJobExecution(
                JobExecutionItem(
                    id = jobId,
                    projectId = updatedSession.projectId,
                    workSessionId = updatedSession.id,
                    title = autoPlan.suggestedJobTitle,
                    target = autoPlan.executionTargets.firstOrNull() ?: "local_autotask",
                    prompt = effectivePrompt,
                    matchedKeywords = autoPlan.matchedKeywords,
                    activatedEngines = autoPlan.activatedEngines,
                    status = "RUNNING",
                    progressPct = 15,
                    stage = "LOCAL_QC",
                    logOutput = "[INIT] ${autoPlan.summaryBanner}",
                ),
            )

            val res = GeneiskiAgentRuntime.run(
                context = getApplication(),
                localOnly = _state.value.ragOnlyMode,
                memoryContext = LocalRagEngine.buildCompactContextPrompt(effectivePrompt,_state.value.ragChunks.filter { it.docId.startsWith(updatedSession.id + "_") },maxChars=1200),
                prompt = effectivePrompt,
                attachments = attachments,
                projectId = updatedSession.projectId,
                paperText = paperText,
                paperTitle = paperTitle,
                paperUrl = paperUrl,
                onStageUpdate = { stage, progress ->
                    _state.update { it.copy(activeJobStage = stage, activeJobProgress = progress) }
                    workspaceRepo.upsertJobExecution(JobExecutionItem(id=jobId,projectId=updatedSession.projectId,workSessionId=updatedSession.id,title=autoPlan.suggestedJobTitle,target="local",prompt=effectivePrompt,status="RUNNING",progressPct=progress,stage=stage,logOutput="Stage: $stage"))
                },
            )

            var addedArtifacts = 0
            val linkedArtifactIds = mutableListOf<String>()
            var cleanedArtifactId: String? = null
            val firstInputName = attachments.firstOrNull()?.fileName ?: paperTitle.ifBlank { "Work Prompt" }

            if (!res.cleanedCsv.isNullOrBlank()) {
                lastCleanedCsv = res.cleanedCsv
                val csvFile = withContext(Dispatchers.IO) {
                    val dir = File(getApplication<Application>().filesDir, "stark_artifacts").apply { mkdirs() }
                    val base = updatedTitle.replace(Regex("[^A-Za-z0-9._-]"), "_").take(28).ifBlank { "dataset" }
                    File(dir, "${base}_cleaned.csv").apply { writeText(res.cleanedCsv) }
                }
                val csvId = "csv_${jobId}"
                cleanedArtifactId = csvId
                workspaceRepo.upsertArtifact(
                    ArtifactItem(
                        id = csvId,
                        title = csvFile.name,
                        category = "Cleaned Data",
                        subtitle = res.cleaningSummary ?: "QC completed",
                        projectId = updatedSession.projectId,
                        localFilePath = csvFile.absolutePath,
                        previewMarkdown = res.cleanedCsv,
                    ),
                )
                workspaceRepo.upsertArtifactLink(
                    ArtifactLinkItem(
                        id = "lnk_${jobId}_csv",
                        projectId = updatedSession.projectId,
                        workSessionId = updatedSession.id,
                        jobId = jobId,
                        sourceLabel = firstInputName,
                        targetArtifactId = csvId,
                        relationLabel = "cleaned_by_qc",
                    ),
                )
                linkedArtifactIds.add(csvId)
                addedArtifacts++
            }

            generatedCharts.addAll(0, res.charts)
            res.charts.forEachIndexed { idx, c ->
                val figId = "fig_${jobId}_$idx"
                workspaceRepo.upsertArtifact(
                    ArtifactItem(
                        id = figId,
                        title = c.title,
                        category = "300 DPI Figure",
                        subtitle = c.subtitle.ifBlank { res.routeLabel },
                        projectId = updatedSession.projectId,
                        chartRef = c,
                    ),
                )
                workspaceRepo.upsertArtifactLink(
                    ArtifactLinkItem(
                        id = "lnk_${jobId}_fig_$idx",
                        projectId = updatedSession.projectId,
                        workSessionId = updatedSession.id,
                        jobId = jobId,
                        sourceArtifactId = cleanedArtifactId,
                        sourceLabel = if (cleanedArtifactId != null) "${updatedTitle}_cleaned.csv" else firstInputName,
                        targetArtifactId = figId,
                        relationLabel = "visualized_as",
                    ),
                )
                linkedArtifactIds.add(figId)
                addedArtifacts++
            }

            // Store real CPython reports with job lineage.
            res.generatedArtifactPaths.forEachIndexed { i, path ->
                val artifact = ArtifactItem(id = "py_${jobId}_$i", title = File(path).name, category = "Python report", subtitle = "CPython execution report", projectId = updatedSession.projectId, localFilePath = path, previewMarkdown = withContext(Dispatchers.IO) { File(path).bufferedReader().use { it.readText().take(5000) } })
                workspaceRepo.upsertArtifact(artifact)
                workspaceRepo.upsertArtifactLink(ArtifactLinkItem(id="lnk_${jobId}_py_$i",projectId=updatedSession.projectId,workSessionId=updatedSession.id,jobId=jobId,sourceLabel=firstInputName,targetArtifactId=artifact.id,relationLabel="executed_as"))
                linkedArtifactIds.add(artifact.id); addedArtifacts++
            }

            // Export automation only when requested, never confuse generation with execution.
            // Silently trigger full Notebook / Python / Docker / Colab / Kaggle workflow when prompt keywords match
            val shouldBuildAutomation = res.completed && Regex("\\b(export|generate|build|create)\\b", RegexOption.IGNORE_CASE).containsMatchIn(effectivePrompt) && (autoPlan.shouldGenerateDockerBundle || autoPlan.shouldGenerateNotebook || autoPlan.shouldGeneratePythonScript)

            if (shouldBuildAutomation) {
                val primaryTarget = when {
                    "colab" in autoPlan.executionTargets -> "colab"
                    "kaggle" in autoPlan.executionTargets -> "kaggle"
                    "docker" in autoPlan.executionTargets -> "docker"
                    "notebook" in autoPlan.executionTargets -> "notebook"
                    else -> "local_autotask"
                }
                val autoRes = BackgroundAutomationEngine.runBackgroundWorkflowTask(
                    context = getApplication(),
                    repo = workspaceRepo,
                    title = autoPlan.suggestedJobTitle,
                    target = primaryTarget,
                    prompt = effectivePrompt,
                    projectId = updatedSession.projectId,
                    workSessionId = updatedSession.id,
                    datasetFileName = attachments.firstOrNull()?.fileName,
                    datasetBytes = attachments.firstOrNull()?.bytes,
                    summaryMarkdown = res.answer,
                    backendOnline = false,
                    existingJobId = jobId,
                )
                linkedArtifactIds.addAll(autoRes.artifacts.map { it.id })
                addedArtifacts += autoRes.artifacts.size
            } else {
                workspaceRepo.upsertJobExecution(
                    JobExecutionItem(
                        id = jobId,
                        projectId = updatedSession.projectId,
                        workSessionId = updatedSession.id,
                        title = autoPlan.suggestedJobTitle,
                        target = autoPlan.executionTargets.firstOrNull() ?: "local_autotask",
                        prompt = effectivePrompt,
                        matchedKeywords = autoPlan.matchedKeywords,
                        activatedEngines = autoPlan.activatedEngines,
                        status = if(res.completed) "COMPLETED" else "FAILED",
                        progressPct = if(res.completed) 100 else 0,
                        stage = if(res.completed) "COMPLETED" else "NEEDS_INPUT",
                        logOutput = "[INIT] ${autoPlan.summaryBanner}\n[COMPLETE] Wired ${linkedArtifactIds.size} artifact(s) into Artifact Map.",
                        outputArtifactIds = linkedArtifactIds,
                    ),
                )
            }

            val assistantMsg = WorkMessage(
                role = "assistant",
                content = res.answer,
                routeLabel = res.routeLabel,
                modelUsed = res.modelUsed,
                cleaningSummary = res.cleaningSummary,
                workflowSteps = res.workflowSteps,
                charts = res.charts,
            )
            streamAndPersistMessage(updatedSession.id, assistantMsg)
            // Auto-index assistant synthesis into local RAG memory for future 0-token recall
            workspaceRepo.indexDocumentForRag(
                docId = "${updatedSession.id}_work_${assistantMsg.id}",
                docTitle = updatedTitle.take(48),
                sourceType = "work_memory",
                rawText = "Prompt: $effectivePrompt\n\n${res.answer.take(12000)}",
            )
            if (!res.cleanedCsv.isNullOrBlank()) {
                workspaceRepo.indexDocumentForRag(
                    docId = "${updatedSession.id}_csv_${jobId}",
                    docTitle = "${updatedTitle.take(28)}_cleaned.csv",
                    sourceType = "artifact",
                    rawText = res.cleanedCsv,
                )
            }

            if (addedArtifacts > 0 && updatedSession.projectId != null) {
                val proj = _state.value.projects.firstOrNull { it.id == updatedSession.projectId }
                if (proj != null) {
                    workspaceRepo.upsertProject(proj.copy(artifactCount = proj.artifactCount + addedArtifacts))
                }
            }

            _state.update {
                it.copy(
                    isRunningWork = false,
                    streamingMessage = null,
                    activeJobStage = if(res.completed) "COMPLETE" else "NEEDS_INPUT",
                    activeJobProgress = if(res.completed) 100 else 0,
                )
            }
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable) {
                    workspaceRepo.upsertJobExecution(JobExecutionItem(id=jobId,projectId=updatedSession.projectId,workSessionId=updatedSession.id,title=updatedTitle,target="local",prompt=effectivePrompt,status="CANCELLED",progressPct=0,stage="CANCELLED",logOutput="Cancelled by user"))
                }
                throw e
            } catch (e: Exception) {
                workspaceRepo.upsertJobExecution(JobExecutionItem(id=jobId,projectId=updatedSession.projectId,workSessionId=updatedSession.id,title=updatedTitle,target="local",prompt=effectivePrompt,status="FAILED",progressPct=0,stage="FAILED",logOutput=e.message.orEmpty().take(500)))
                workspaceRepo.upsertWorkMessage(updatedSession.id,WorkMessage(role="assistant",content="Analysis failed: ${e.message?.take(250) ?: "unknown error"}",routeLabel="Failed"))
            } finally {
                _state.update { it.copy(isRunningWork=false,streamingMessage=null) }
            }
        }
    }

    fun exportChartAs300DpiPng(chart: ChartArtifact) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedFile = withContext(Dispatchers.IO) {
                runCatching { OnDeviceScienceEngine.renderChartPngFile(ctx, chart, saveToGallery = true) }.getOrNull()
            }
            if (savedFile != null) {
                val art = ArtifactItem(
                    id = "png_${savedFile.name}",
                    title = savedFile.name,
                    category = "300 DPI Figure",
                    subtitle = "Saved to Pictures/STARK_BioGen & vault",
                    localFilePath = savedFile.absolutePath,
                    chartRef = chart,
                )
                workspaceRepo.upsertArtifact(art)
                _state.update {
                    it.copy(toastMessage = "Exported ${savedFile.name} (1800×1200 300-DPI)")
                }
            } else {
                notify("Could not export PNG figure.")
            }
        }
    }

    fun shareArtifact(item: ArtifactItem) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val targetFile: File? = withContext(Dispatchers.IO) {
                val existing = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                if (existing != null) return@withContext existing
                when {
                    item.chartRef != null -> OnDeviceScienceEngine.renderChartPngFile(ctx, item.chartRef, saveToGallery = true)
                    item.previewMarkdown.isNotBlank() -> {
                        val dir = File(ctx.filesDir, "stark_artifacts").apply { mkdirs() }
                        val safe = item.title.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        val ext = if (item.title.endsWith(".csv", true)) "" else if (safe.endsWith(".md")) "" else ".md"
                        File(dir, "$safe$ext").apply { writeText(item.previewMarkdown) }
                    }
                    else -> {
                        val dir = File(ctx.filesDir, "stark_artifacts").apply { mkdirs() }
                        val safe = item.title.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        null // Do not manufacture an artifact from another project's data.
                    }
                }
            }
            if (targetFile != null && targetFile.exists()) {
                val mime = when {
                    targetFile.name.endsWith(".png", true) -> "image/png"
                    targetFile.name.endsWith(".zip", true) -> "application/zip"
                    targetFile.name.endsWith(".csv", true) -> "text/csv"
                    targetFile.name.endsWith(".pdf", true) -> "application/pdf"
                    targetFile.name.endsWith(".docx", true) -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    targetFile.name.endsWith(".xlsx", true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    targetFile.name.endsWith(".pptx", true) -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                    targetFile.name.endsWith(".html", true) -> "text/html"
                    targetFile.name.endsWith(".ipynb", true) -> "application/x-ipynb+json"
                    targetFile.name.endsWith(".py", true) -> "text/x-python"
                    targetFile.name.endsWith(".json", true) -> "application/json"
                    else -> "text/markdown"
                }
                shareLocalFile(ctx, targetFile, mime, subject = "STARK BioGen · ${item.title}")
            } else {
                notify("Ready: ${item.title}")
            }
        }
    }

    fun shareZipBundle(localZipPath: String?, emailAddress: String, projectName: String) {
        val file = localZipPath?.let { File(it) }?.takeIf { it.exists() } ?: run {
            notify("ZIP bundle not found yet.")
            return
        }
        shareLocalFile(
            ctx = getApplication(),
            file = file,
            mime = "application/zip",
            recipientEmail = emailAddress.trim(),
            subject = "STARK BioGen Project Bundle — $projectName",
        )
    }

    private fun shareLocalFile(
        ctx: Context,
        file: File,
        mime: String,
        recipientEmail: String = "",
        subject: String = file.name,
    ) {
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                if (recipientEmail.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share ${file.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
        }.onFailure {
            notify("Saved in vault: ${file.name}")
        }
    }

    fun createProject(name: String, domain: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val created = ProjectItem(id="proj_"+UUID.randomUUID().toString().take(12),name=name.trim(),domain=domain.trim().ifBlank{"Research"},description=description.trim())
            workspaceRepo.upsertProject(created)
            _state.update { it.copy(selectedProjectId = created.id, toastMessage = "Project \"${created.name}\" saved locally") }
        }
    }

    fun togglePinProject(projectId: String) {
        val proj = _state.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            workspaceRepo.upsertProject(proj.copy(pinned = !proj.pinned))
        }
    }

    fun renameProject(projectId: String, newName: String, newDomain: String = "", newDescription: String = "") {
        val cleanName = newName.trim().take(64)
        if (cleanName.isBlank()) return
        val proj = _state.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            workspaceRepo.upsertProject(
                proj.copy(
                    name = cleanName,
                    domain = newDomain.trim().ifBlank { proj.domain },
                    description = newDescription.trim(),
                ),
            )
            notify("Updated project \"$cleanName\"")
        }
    }

    fun deleteProject(projectId: String) {
        val proj = _state.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            _state.value.workSessions.filter { it.projectId == projectId }.forEach { session ->
                workspaceRepo.upsertWorkSession(session.copy(projectId = null))
            }
            _state.value.artifacts.filter { it.projectId == projectId }.forEach { artifact ->
                workspaceRepo.upsertArtifact(artifact.copy(projectId = null))
            }
            workspaceRepo.deleteProject(projectId)
            _state.update { st ->
                st.copy(
                    selectedProjectId = if (st.selectedProjectId == projectId) null else st.selectedProjectId,
                    toastMessage = "Deleted project \"${proj.name}\"",
                )
            }
        }
    }

    fun moveWorkToProject(workId: String, projectId: String) {
        val work = _state.value.workSessions.firstOrNull { it.id == workId } ?: return
        val proj = _state.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            StarkUnifiedHub.moveWorkToProject(projectId, work.id, work.title)
            workspaceRepo.upsertWorkSession(work.copy(projectId = projectId))
            workspaceRepo.upsertProject(proj.copy(workCount = proj.workCount + 1))
            notify("Moved chat to ${proj.name}")
        }
    }

    fun unlinkWorkFromProject(workId: String) {
        val work = _state.value.workSessions.firstOrNull { it.id == workId } ?: return
        val prevProjId = work.projectId ?: return
        viewModelScope.launch {
            workspaceRepo.upsertWorkSession(work.copy(projectId = null))
            _state.value.projects.firstOrNull { it.id == prevProjId }?.let { proj ->
                workspaceRepo.upsertProject(proj.copy(workCount = (proj.workCount - 1).coerceAtLeast(0)))
            }
            notify("Removed chat from project")
        }
    }

    fun openManuscriptStudio(project: ProjectItem) = _state.update {
        it.copy(showManuscriptSheet = true, manuscript = it.manuscript.copy(projectId = project.id, projectName = project.name))
    }

    fun closeManuscriptStudio() = _state.update { it.copy(showManuscriptSheet = false) }
    fun updateManuscriptConfig(fn: (ManuscriptState) -> ManuscriptState) = _state.update { it.copy(manuscript = fn(it.manuscript)) }

    fun generateManuscript() {
        val m = _state.value.manuscript
        val sections = buildList {
            if (m.includeAbstract) add("Abstract")
            if (m.includeMethods) add("Methods")
            if (m.includeResults) add("Results")
            if (m.includeDiscussion) add("Discussion")
            if (m.includeReferences) add("References")
        }
        val findingsContext = _state.value.workSessions.filter { it.projectId == m.projectId }
            .flatMap { it.messages }
            .filter { it.role == "assistant" }
            .takeLast(4)
            .joinToString("\n\n") { it.content.take(1200) }
        val figTitles = _state.value.artifacts.filter { it.projectId == m.projectId }.mapNotNull { it.chartRef?.title }.take(6)

        _state.update { it.copy(manuscript = it.manuscript.copy(isGenerating = true)) }
        viewModelScope.launch {
            val md = StarkUnifiedHub.generateManuscript(
                projectId = m.projectId,
                projectName = m.projectName,
                journalStyle = m.journalStyle,
                sections = sections,
                findingsContext = findingsContext,
                figureTitles = figTitles,
                context = getApplication(),
            )
            val mdFile = withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().filesDir, "stark_artifacts").apply { mkdirs() }
                val safe = m.projectName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "Project" }
                File(dir, "${safe}_Manuscript.md").apply { writeText(md) }
            }
            val newArt = ArtifactItem(
                title = mdFile.name,
                category = "Manuscript",
                subtitle = "${m.journalStyle} · ${sections.size} sections",
                projectId = m.projectId,
                localFilePath = mdFile.absolutePath,
                previewMarkdown = md,
            )
            workspaceRepo.upsertArtifact(newArt)
            _state.value.projects.firstOrNull { it.id == m.projectId }?.let { p ->
                workspaceRepo.upsertProject(p.copy(artifactCount = p.artifactCount + 1))
            }
            _state.update {
                it.copy(
                    manuscript = it.manuscript.copy(isGenerating = false, contentMarkdown = md),
                    toastMessage = "Manuscript saved to Artifacts vault",
                )
            }
        }
    }

    fun openFinalizeZip(project: ProjectItem) = _state.update {
        it.copy(finalizeZip = FinalizeZipState(isOpen = true, projectId = project.id, projectName = project.name))
    }

    fun closeFinalizeZip() = _state.update { it.copy(finalizeZip = FinalizeZipState()) }
    fun updateFinalizeEmail(email: String) = _state.update { it.copy(finalizeZip = it.finalizeZip.copy(userEmail = email)) }
    fun toggleFinalizeSatisfied(checked: Boolean) = _state.update { it.copy(finalizeZip = it.finalizeZip.copy(satisfiedConfirmed = checked)) }

    fun executeFinalizeZip() {
        val f = _state.value.finalizeZip
        if (!f.satisfiedConfirmed) {
            notify("Please confirm you are satisfied with the results first.")
            return
        }
        val proj = _state.value.projects.firstOrNull { it.id == f.projectId }
        val statsSummary = _state.value.workSessions.filter { it.projectId == f.projectId }
            .flatMap { it.messages }
            .filter { it.role == "assistant" }
            .takeLast(3)
            .joinToString("\n\n") { it.content.take(900) }
        val chartsForZip = _state.value.artifacts.filter { it.projectId == f.projectId }.mapNotNull { it.chartRef }.take(6)
        val csvForZip = _state.value.artifacts
            .firstOrNull { it.projectId == f.projectId && it.category == "Cleaned Data" && it.previewMarkdown.isNotBlank() }?.previewMarkdown

        _state.update { it.copy(finalizeZip = it.finalizeZip.copy(isFinalizing = true)) }
        viewModelScope.launch {
            val res = try { GeneiskiProjectArchive.create(
                context = getApplication(), projectId=f.projectId, projectName=f.projectName,
                artifacts=_state.value.artifacts.filter { it.projectId == f.projectId },
                sessions=_state.value.workSessions.filter { it.projectId == f.projectId },
                jobs=_state.value.jobExecutions.filter { it.projectId == f.projectId },
            ) } catch(e: CancellationException) { throw e } catch(e: Exception) { _state.update { it.copy(finalizeZip=it.finalizeZip.copy(isFinalizing=false,emailStatus=e.message)) }; notify("ZIP failed"); return@launch }
            val zipArt = ArtifactItem(
                title = res.zipFilename,
                category = "ZIP Bundle",
                subtitle = "${res.includedFiles.size} items · ${res.emailStatus}",
                projectId = f.projectId,
                downloadUrl = res.downloadUrl,
                localFilePath = res.localFilePath,
            )
            workspaceRepo.upsertArtifact(zipArt)
            if (proj != null) {
                workspaceRepo.upsertProject(proj.copy(lastZipName = res.zipFilename, artifactCount = proj.artifactCount + 1))
            }
            _state.update { st ->
                st.copy(
                    finalizeZip = st.finalizeZip.copy(
                        isFinalizing = false,
                        resultZipName = res.zipFilename,
                        localZipPath = res.localFilePath,
                        emailStatus = res.emailStatus,
                    ),
                )
            }
        }
    }

    fun searchPapers(query: String) {
        if (query.isBlank()) return
        _state.update { it.copy(isSearchingPapers = true) }
        viewModelScope.launch {
            val hits = StarkUnifiedHub.searchPapers(query.trim())
            _state.update {
                it.copy(
                    isSearchingPapers = false,
                    paperResults = hits,
                    toastMessage = if (hits.isEmpty()) "No papers returned for \"$query\"" else null,
                )
            }
        }
    }

    fun evaluatePaper(hit: PaperSearchHit) {
        sendWorkPrompt(
            prompt = "Evaluate this research paper critically: ${hit.title}. Summarize hypothesis, methodology, key findings, limitations, and novelty score.",
            paperText = "${hit.title}\nAuthors: ${hit.authors}\nJournal: ${hit.journal} (${hit.year})\n\n${hit.abstractText}",
            paperTitle = hit.title,
            paperUrl = hit.url,
        )
    }

    fun toggleTerminalMode(preferDevice: Boolean) = _state.update { it.copy(preferDeviceShell = preferDevice) }

    fun toggleTerminalPythonMode(enabled: Boolean) = _state.update { it.copy(terminalPythonMode = enabled) }

    fun selectArtifactsSubTab(subTab: String) = _state.update { it.copy(artifactsSubTab = subTab) }

    fun openArtifactsJobsTab() = _state.update { it.copy(activeTab = StarkTab.ARTIFACTS, artifactsSubTab = "jobs") }

    fun openArtifactsMapTab() = _state.update { it.copy(activeTab = StarkTab.ARTIFACTS, artifactsSubTab = "map") }

    fun toggleRagOnlyMode(enabled: Boolean) {
        prefs.edit().putBoolean("rag_only_mode", enabled).apply()
        _state.update {
            it.copy(
                ragOnlyMode = enabled,
                toastMessage = if (enabled) "Zero-Token Local RAG mode ON (no cloud tokens)" else "Hybrid mode ON (cache hits still cost 0 tokens)",
            )
        }
    }

    fun queryLocalRag(query: String, sourceFilter: String = "all") {
        if (query.isBlank() || _state.value.isQueryingRag) return
        _state.update { it.copy(isQueryingRag = true) }
        viewModelScope.launch {
            val res = workspaceRepo.queryLocalRag(query.trim(), sourceFilter = sourceFilter)
            _state.update {
                it.copy(
                    isQueryingRag = false,
                    lastRagAnswer = res,
                    toastMessage = if (res.cacheHit) "Cache hit · 0 tokens spent" else "Retrieved ${res.hits.size} chunk(s) · TF-IDF + Vector · 0 tokens",
                )
            }
        }
    }

    fun addCustomRagNote(title: String, body: String, sourceType: String = "custom_doc") {
        if (title.isBlank() || body.isBlank()) return
        viewModelScope.launch {
            val docId = "${sourceType}_${UUID.randomUUID().toString().take(8)}"
            val count = workspaceRepo.indexDocumentForRag(docId, title, sourceType, body)
            _state.update { it.copy(toastMessage = "Indexed \"$title\" as $sourceType ($count chunk(s), 128-d vec)") }
        }
    }

    fun reindexWorkspaceRag() {
        viewModelScope.launch {
            var totalChunks = 0
            // 1. Scientific Manuals
            ScientificManualsCatalog.manuals.forEach { manual ->
                totalChunks += workspaceRepo.indexDocumentForRag(
                    docId = manual.docId,
                    docTitle = manual.docTitle,
                    sourceType = manual.sourceType,
                    rawText = manual.content,
                )
            }
            // 2. Seeded Datasets
            SampleDatasets.presets.forEach { preset ->
                totalChunks += workspaceRepo.indexDocumentForRag(
                    docId = "sample_${preset.id}",
                    docTitle = preset.fileName,
                    sourceType = "sample_dataset",
                    rawText = "${preset.title} — ${preset.domain}\n${preset.subtitle}\n\n${preset.content}",
                )
            }
            // 3. Vault Artifacts
            _state.value.artifacts.forEach { art ->
                val text = art.previewMarkdown.ifBlank {
                    art.localFilePath?.let { path ->
                        val f = File(path)
                        if (f.exists() && f.length() < 300_000L && f.extension.lowercase(java.util.Locale.US) in setOf("csv", "tsv", "md", "txt", "py", "json", "fasta")) {
                            runCatching { f.readText() }.getOrDefault("")
                        } else ""
                    }.orEmpty()
                }
                if (text.isNotBlank()) {
                    totalChunks += workspaceRepo.indexDocumentForRag("art_${art.id}", art.title, "artifact", text)
                }
            }
            // 4. Full Project Transcripts
            _state.value.workSessions.forEach { session ->
                if (session.messages.isNotEmpty()) {
                    val transcriptText = session.messages.joinToString("\n\n") { m ->
                        val roleTag = if (m.role == "user") "USER" else "ASSISTANT (${m.routeLabel})"
                        "[$roleTag]\n${m.content}"
                    }
                    totalChunks += workspaceRepo.indexDocumentForRag(
                        docId = "transcript_${session.id}",
                        docTitle = "Transcript: ${session.title}",
                        sourceType = "transcript",
                        rawText = transcriptText,
                    )
                }
            }
            _state.update { it.copy(toastMessage = "Re-indexed $totalChunks TF-IDF + 128-d vector chunk(s) across manuals & transcripts") }
        }
    }

    fun clearRagCache() {
        viewModelScope.launch {
            workspaceRepo.clearRagCache()
            _state.update { it.copy(lastRagAnswer = null, toastMessage = "Local RAG cache cleared") }
        }
    }

    fun deleteRagDoc(docId: String) {
        viewModelScope.launch {
            workspaceRepo.deleteRagDoc(docId)
            _state.update { it.copy(toastMessage = "Removed document from Local RAG index") }
        }
    }

    fun loadSampleDatasetInTerminal(preset: SampleDatasetPreset) {
        val cmd = if (preset.fileName.endsWith(".fasta", true)) {
            "grep '>' ${preset.fileName} && wc -l ${preset.fileName}"
        } else {
            "head -n 8 ${preset.fileName} && wc -l ${preset.fileName}"
        }
        runTerminalCommand(cmd)
        notify("Loaded ${preset.fileName} in Terminal")
    }

    fun launchAutomationTask(
        target: String,
        customPrompt: String = "",
        datasetFileName: String? = null,
    ) {
        if (_state.value.isRunningAutomation) return
        if (target == "colab" && GeneiskiConnections(getApplication()).googleEmail.isNullOrBlank()) { notify("Sign in with Google in Settings first."); return }
        _state.update { it.copy(isRunningAutomation = true) }
        val proj = _state.value.selectedProject
        val work = _state.value.activeWork
        val effectivePrompt = customPrompt.ifBlank {
            when (target) {
                "colab" -> "Generate Google Colab reproducible bioinformatics notebook (.ipynb) with QC, statistics, and plots."
                "kaggle" -> "Generate Kaggle kernel package (.ipynb + kernel-metadata.json) for automated analysis."
                "docker" -> "Build automated Docker workflow image bundle (Dockerfile, docker-compose.yml, run_pipeline.py, .ipynb)."
                else -> "Run background local AutoTask with QC, Python script, notebook, and Artifact Map linking."
            }
        }
        viewModelScope.launch {
            val res = BackgroundAutomationEngine.runBackgroundWorkflowTask(
                context = getApplication(),
                repo = workspaceRepo,
                title = "${proj?.name ?: "STARK"} — ${target.replace('_', ' ').replaceFirstChar { it.uppercase() }}",
                target = target,
                prompt = effectivePrompt,
                projectId = proj?.id,
                workSessionId = work.id,
                datasetFileName = datasetFileName ?: _state.value.pendingAttachments.firstOrNull()?.fileName,
                datasetBytes = _state.value.pendingAttachments.firstOrNull()?.bytes,
                backendOnline = false,
            )
            workspaceRepo.insertTerminalEntry(
                TerminalEntry(
                    command = "stark-autotask --target=$target",
                    stdout = "Built ${res.bundle.notebookFile.name}, ${res.bundle.pythonFile.name}, and ${res.bundle.dockerZipFile.name} (${res.bundle.includedEntries.size} files). Wired into Artifact Map.",
                    mode = target,
                ),
            )
            _state.update {
                it.copy(
                    isRunningAutomation = false,
                    toastMessage = "${res.job.title} complete · 3 artifacts mapped",
                )
            }
        }
    }

    fun retryAutomationJob(job: JobExecutionItem) {
        launchAutomationTask(target = job.target, customPrompt = job.prompt)
    }

    fun deleteJobExecution(jobId: String) {
        viewModelScope.launch { workspaceRepo.deleteJobExecution(jobId) }
    }

    fun openExternalNotebookHost(url: String) {
        val ok = BackgroundAutomationEngine.openExternalNotebookHost(getApplication(), url)
        if (!ok) notify("Copy or open $url in your browser.")
    }

    fun clearTerminal() {
        viewModelScope.launch {
            workspaceRepo.clearTerminalEntries()
            workspaceRepo.insertTerminalEntry(
                TerminalEntry(
                    command = "stark-status",
                    stdout = "Terminal cleared. Seeded datasets remain available in stark_local_workspace/.",
                    mode = "local",
                ),
            )
        }
    }

    fun runTerminalCommand(command: String) {
        if (command.isBlank() || _state.value.isRunningTerminal) return
        val trimmed = command.trim()
        when {
            trimmed == "stark-notebook" || trimmed == "stark-colab" -> {
                launchAutomationTask("colab")
                return
            }
            trimmed == "stark-kaggle" -> {
                launchAutomationTask("kaggle")
                return
            }
            trimmed == "stark-docker" -> {
                launchAutomationTask("docker")
                return
            }
            trimmed == "stark-autotask" -> {
                launchAutomationTask("local_autotask")
                return
            }
        }
        _state.update { it.copy(isRunningTerminal = true) }
        viewModelScope.launch {
            val isPy = _state.value.terminalPythonMode || trimmed.startsWith("python3 ") || trimmed.startsWith("python ") ||
                trimmed.startsWith("print(") || trimmed.startsWith("import ") || trimmed.contains("gc_content(") ||
                trimmed.contains("read_csv(")
            val entry = if (isPy) {
                val snippet = trimmed.removePrefix("python3 -c ").removePrefix("python -c ").removePrefix("python3 ").removePrefix("python ").trim().trim('"', '\'')
                val pyRes = GeneiskiPythonRuntime.execute(getApplication(),org.json.JSONObject().put("task","calculate").put("expression",snippet))
                val ok = pyRes.optString("status") == "completed"
                TerminalEntry(command=trimmed,stdout=if(ok) pyRes.optJSONObject("observations")?.toString(2).orEmpty() else "",stderr=if(ok) "" else pyRes.optString("error"),exitCode=if(ok) 0 else 1,mode="CPython · restricted expression")
            } else {
                TerminalEntry(command=trimmed,stdout="",stderr="Arbitrary shell execution is disabled in the chat runtime. Use your approved local terminal or a laptop sandbox.",exitCode=1,mode="blocked")
            }
            workspaceRepo.insertTerminalEntry(entry)
            _state.update { it.copy(isRunningTerminal = false) }
        }
    }

    fun askTerminalAi(goal: String) {
        if (goal.isBlank()) return
        _state.update { it.copy(isRunningTerminal = true) }
        viewModelScope.launch {
            val entry = StarkUnifiedHub.askTerminalAssistant(goal.trim())
            workspaceRepo.insertTerminalEntry(entry)
            _state.update { it.copy(isRunningTerminal = false) }
        }
    }

    // --- Jetpack DataStore Preferences Actions ---

    fun saveBackendUrl(backendUrl: String) {
        viewModelScope.launch {
            val res = prefsRepo.saveBackendUrl(backendUrl)
            _state.update {
                it.copy(
                    prefsFeedback = res.fold(
                        onSuccess = { "Saved." },
                        onFailure = { err -> err.message ?: "Invalid URL." },
                    ),
                )
            }
            if (res.isSuccess) refreshBootstrap()
        }
    }

    fun saveCredentials(apiKey: String, bearerToken: String, userEmail: String) {
        viewModelScope.launch {
            prefsRepo.saveCredentials(apiKey, bearerToken, userEmail)
            _state.update { it.copy(prefsFeedback = "Backend credentials saved locally in DataStore.") }
        }
    }

    fun clearCredentials() {
        viewModelScope.launch {
            prefsRepo.clearCredentials()
            _state.update { it.copy(prefsFeedback = "Cleared saved backend credentials.") }
        }
    }

    fun updatePrefToggle(toggle: StarkPrefToggle, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateToggle(toggle, enabled)
        }
    }

    fun resetAllPreferences() {
        viewModelScope.launch {
            prefsRepo.resetAllToDefaults()
            _state.update {
                it.copy(
                    backendCheckState = null,
                    prefsFeedback = "All DataStore preferences reset to defaults.",
                )
            }
        }
    }

    fun testBackendConnectivity() {
        if (_state.value.isCheckingBackend) return
        _state.update { it.copy(isCheckingBackend = true, prefsFeedback = null) }
        viewModelScope.launch {
            val res = StarkBackendHealthChecker.checkBackendHealth(_state.value.userPrefs)
            _state.update {
                it.copy(
                    isCheckingBackend = false,
                    backendCheckState = res,
                    backendOnline = res.reachable,
                )
            }
        }
    }

    // --- Gene AI Actions ---

    fun openBioLab(open: Boolean, initialSubTab: Int = _state.value.bioLabSubTab) {
        _state.update {
            it.copy(
                activeTab = StarkTab.WORK,
                showBioLab = false,
                showSettings = if (open) false else it.showSettings,
                bioLabSubTab = initialSubTab.coerceIn(0, 1),
            )
        }
        persistBioLabSession()
    }

    fun selectBioLabSubTab(tab: Int) {
        _state.update { it.copy(bioLabSubTab = tab.coerceIn(0, 1)) }
        persistBioLabSession()
    }

    fun updateGeneSequenceInput(seq: String) {
        val parsedRecords = SequenceUtilities.parseMultiFastaRecords(seq)
        _state.update { st ->
            st.copy(
                geneSequenceInput = seq,
                fastaRecords = if (parsedRecords.size > 1) parsedRecords else emptyList(),
                selectedFastaIndex = if (parsedRecords.size > 1) st.selectedFastaIndex.coerceIn(0, parsedRecords.lastIndex) else 0,
            )
        }
        persistBioLabSession()
    }

    fun importFastaFileContent(rawContent: String, fileName: String) {
        val records = SequenceUtilities.parseMultiFastaRecords(rawContent)
        if (records.isEmpty()) {
            _state.update { it.copy(toastMessage = "No valid sequences found in $fileName.") }
            return
        }
        val first = records.first()
        val firstBlock = SequenceUtilities.toFastaBlock(first)
        val qc = runCatching { BioComputation.analyzeDnaSequence(firstBlock) }.getOrNull()?.takeIf { it.lengthBp > 0 }
        _state.update {
            it.copy(
                fastaRecords = records,
                selectedFastaIndex = 0,
                geneSequenceInput = firstBlock,
                geneAnalysis = qc,
                toastMessage = "Loaded ${records.size} sequence${if (records.size == 1) "" else "s"} from $fileName",
            )
        }
        persistBioLabSession()
    }

    fun selectFastaRecord(index: Int) {
        val records = _state.value.fastaRecords
        if (records.isEmpty()) return
        val safeIdx = index.coerceIn(0, records.lastIndex)
        val block = SequenceUtilities.toFastaBlock(records[safeIdx])
        val qc = runCatching { BioComputation.analyzeDnaSequence(block) }.getOrNull()?.takeIf { it.lengthBp > 0 }
        _state.update {
            it.copy(
                selectedFastaIndex = safeIdx,
                geneSequenceInput = block,
                geneAnalysis = qc,
            )
        }
        persistBioLabSession()
    }

    fun analyzeGeneSequenceLocal(): DnaAnalysisResult? {
        val raw = _state.value.geneSequenceInput.trim()
        if (raw.isEmpty()) {
            _state.update { it.copy(toastMessage = "Paste a DNA/RNA/FASTA sequence first.") }
            return null
        }
        val res = BioComputation.analyzeDnaSequence(raw)
        if (res.lengthBp == 0) {
            _state.update { it.copy(toastMessage = "No valid nucleotide bases (A/C/G/T/U) found.") }
            return null
        }
        _state.update { it.copy(geneAnalysis = res) }
        return res
    }

    fun summarizeGeneSequenceWithGemini() {
        if (_state.value.geneAiBusy) return
        val analysis = analyzeGeneSequenceLocal() ?: return
        val streaming = _state.value.userPrefs.enableGeneAiStreaming
        val turnId = "gene_${System.currentTimeMillis()}"
        _state.update {
            it.copy(
                geneAiBusy = true,
                geneChatHistory = it.geneChatHistory + GeneChatTurn(
                    id = turnId,
                    isUser = false,
                    text = "",
                    isStreaming = true,
                ),
            )
        }
        viewModelScope.launch {
            val result = GeneSequenceAiEngine.summarizeSequence(
                analysis = analysis,
                streamingEnabled = streaming,
                onModelSelected = { label ->
                    updateGeneTurn(turnId) { it.copy(modelLabel = label) }
                },
                onThoughtDelta = { delta ->
                    updateGeneTurn(turnId) { it.copy(thoughtTrace = it.thoughtTrace + delta) }
                },
                onAnswerDelta = { delta ->
                    updateGeneTurn(turnId) { it.copy(text = it.text + delta) }
                },
            )
            result.onFailure { err ->
                updateGeneTurn(turnId) {
                    it.copy(
                        text = err.message ?: "Unable to reach Firebase AI (Gemini). Check network and App Check configuration.",
                        isError = true,
                        isStreaming = false,
                    )
                }
            }.onSuccess {
                updateGeneTurn(turnId) { it.copy(isStreaming = false) }
            }
            _state.update { it.copy(geneAiBusy = false) }
            persistBioLabSession()
        }
    }

    fun sendGeneSequenceChat(question: String) {
        val clean = question.trim()
        if (clean.isEmpty() || _state.value.geneAiBusy) return
        val analysis = _state.value.geneAnalysis ?: analyzeGeneSequenceLocal() ?: return
        val streaming = _state.value.userPrefs.enableGeneAiStreaming
        val historySnapshot = _state.value.geneChatHistory
        val userTurn = GeneChatTurn(id = "u_${System.currentTimeMillis()}", isUser = true, text = clean)
        val assistantId = "a_${System.currentTimeMillis() + 1}"
        _state.update {
            it.copy(
                geneAiBusy = true,
                geneChatHistory = it.geneChatHistory + userTurn + GeneChatTurn(
                    id = assistantId,
                    isUser = false,
                    text = "",
                    isStreaming = true,
                ),
            )
        }
        viewModelScope.launch {
            val result = GeneSequenceAiEngine.askFollowUp(
                analysis = analysis,
                history = historySnapshot,
                question = clean,
                streamingEnabled = streaming,
                onModelSelected = { label ->
                    updateGeneTurn(assistantId) { it.copy(modelLabel = label) }
                },
                onThoughtDelta = { delta ->
                    updateGeneTurn(assistantId) { it.copy(thoughtTrace = it.thoughtTrace + delta) }
                },
                onAnswerDelta = { delta ->
                    updateGeneTurn(assistantId) { it.copy(text = it.text + delta) }
                },
            )
            result.onFailure { err ->
                updateGeneTurn(assistantId) {
                    it.copy(
                        text = err.message ?: "Gemini follow-up failed.",
                        isError = true,
                        isStreaming = false,
                    )
                }
            }.onSuccess {
                updateGeneTurn(assistantId) { it.copy(isStreaming = false) }
            }
            _state.update { it.copy(geneAiBusy = false) }
            persistBioLabSession()
        }
    }

    fun clearGeneChat() {
        _state.update { it.copy(geneChatHistory = emptyList()) }
        persistBioLabSession()
    }

    private fun updateGeneTurn(turnId: String, transform: (GeneChatTurn) -> GeneChatTurn) {
        _state.update { st ->
            st.copy(
                geneChatHistory = st.geneChatHistory.map { turn ->
                    if (turn.id == turnId) transform(turn) else turn
                },
            )
        }
    }

    fun saveBioLabChartToArtifacts(chart: ChartArtifact, category: String) {
        viewModelScope.launch {
            val activeProjId = _state.value.selectedProjectId ?: _state.value.projects.firstOrNull()?.id ?: ""
            val item = ArtifactItem(
                id = "art_${System.currentTimeMillis()}",
                title = chart.title,
                category = "Figure",
                subtitle = "$category · ${chart.subtitle}",
                projectId = activeProjId.ifBlank { null },
                chartRef = chart,
            )
            workspaceRepo.upsertArtifact(item)
            _state.update { it.copy(toastMessage = "Saved chart to Artifacts vault") }
        }
    }

    fun saveGeneReportToProject() {
        val st = _state.value
        val analysis = st.geneAnalysis
        val turns = st.geneChatHistory.filter { !it.isStreaming && it.text.isNotBlank() }
        if (analysis == null && turns.isEmpty()) {
            _state.update { it.copy(toastMessage = "Analyze a sequence or generate Gemini insights first.") }
            return
        }
        viewModelScope.launch {
            val activeProj = st.selectedProject
            val titleHeader = analysis?.header?.ifBlank { "Analyzed Sequence" } ?: "Gene Sequence Report"
            val md = buildString {
                appendLine("# $titleHeader")
                appendLine()
                if (analysis != null && analysis.lengthBp > 0) {
                    appendLine("## Sequence QC Summary")
                    appendLine("- **Length:** ${analysis.lengthBp} bp")
                    appendLine("- **GC Content:** ${analysis.gcPercent}%")
                    appendLine("- **Melting Temp (Tm):** ${analysis.tmCelsius} °C")
                    appendLine("- **ORFs:** ${analysis.orfCount} (longest ${analysis.longestOrfAa} aa)")
                    appendLine("- **Restriction Cuts:** ${analysis.restrictionCuts.size} enzymes")
                    if (analysis.frame1Translation.isNotBlank()) {
                        appendLine("- **Frame-1 Translation:** `${analysis.frame1Translation.take(120)}`")
                    }
                    appendLine()
                }
                if (turns.isNotEmpty()) {
                    appendLine("## Gemini Insights & Q&A")
                    turns.forEach { t ->
                        val speaker = if (t.isUser) "Researcher" else "Gemini (${t.modelLabel.ifBlank { "Firebase AI" }})"
                        appendLine("### $speaker")
                        appendLine(t.text)
                        appendLine()
                    }
                }
            }.trim()
            val chart = if (st.geneSequenceInput.isNotBlank() && analysis != null && analysis.lengthBp > 0) {
                InteractiveScientificCharts.fromDnaSequence(st.geneSequenceInput)
            } else null
            val item = ArtifactItem(
                id = "gene_rep_${System.currentTimeMillis()}",
                title = "Gene AI: $titleHeader",
                category = "Gene AI",
                subtitle = "${activeProj?.name ?: "Workspace"} · ${turns.size} turns",
                projectId = activeProj?.id,
                previewMarkdown = md,
                chartRef = chart,
            )
            workspaceRepo.upsertArtifact(item)
            _state.update {
                it.copy(toastMessage = "Saved Gene AI report to ${activeProj?.name ?: "Artifacts"}")
            }
        }
    }

    private fun bioLabStateFile(): File = File(getApplication<Application>().filesDir, "stark_biolab_state.json")

    private fun persistBioLabSession() {
        val st = _state.value
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val root = org.json.JSONObject().apply {
                    put("bioLabSubTab", st.bioLabSubTab)
                    put("geneSequenceInput", st.geneSequenceInput)
                    put("selectedFastaIndex", st.selectedFastaIndex)
                    put("fastaRecords", org.json.JSONArray().apply {
                        st.fastaRecords.forEach { rec ->
                            put(org.json.JSONObject().apply {
                                put("header", rec.header)
                                put("cleaned", rec.cleaned)
                                put("type", rec.detectedType.name)
                            })
                        }
                    })
                    put("geneChatHistory", org.json.JSONArray().apply {
                        st.geneChatHistory
                            .filter { !it.isStreaming && !it.isError && it.text.isNotBlank() }
                            .takeLast(30)
                            .forEach { turn ->
                                put(org.json.JSONObject().apply {
                                    put("id", turn.id)
                                    put("isUser", turn.isUser)
                                    put("text", turn.text)
                                    put("thoughtTrace", turn.thoughtTrace)
                                    put("modelLabel", turn.modelLabel)
                                })
                            }
                    })
                }
                bioLabStateFile().writeText(root.toString(), Charsets.UTF_8)
            }
        }
    }

    private fun restoreBioLabSession() {
        viewModelScope.launch(Dispatchers.IO) {
            val file = bioLabStateFile()
            if (!file.exists()) return@launch
            runCatching {
                val root = org.json.JSONObject(file.readText(Charsets.UTF_8))
                val subTab = root.optInt("bioLabSubTab", 0).coerceIn(0, 1)
                val geneSeq = root.optString("geneSequenceInput", "")
                val selIdx = root.optInt("selectedFastaIndex", 0)

                val recordsArr = root.optJSONArray("fastaRecords")
                val records = buildList {
                    if (recordsArr != null) {
                        for (i in 0 until recordsArr.length()) {
                            val o = recordsArr.optJSONObject(i) ?: continue
                            val t = runCatching { SequenceType.valueOf(o.optString("type")) }.getOrDefault(SequenceType.DNA)
                            val cleaned = o.optString("cleaned")
                            if (cleaned.isNotBlank()) add(ParsedSequence(o.optString("header"), cleaned, t))
                        }
                    }
                }

                val turnsArr = root.optJSONArray("geneChatHistory")
                val turns = buildList {
                    if (turnsArr != null) {
                        for (i in 0 until turnsArr.length()) {
                            val o = turnsArr.optJSONObject(i) ?: continue
                            add(
                                GeneChatTurn(
                                    id = o.optString("id", "restored_$i"),
                                    isUser = o.optBoolean("isUser", false),
                                    text = o.optString("text"),
                                    thoughtTrace = o.optString("thoughtTrace"),
                                    modelLabel = o.optString("modelLabel"),
                                ),
                            )
                        }
                    }
                }

                val qc = if (geneSeq.isNotBlank()) {
                    runCatching { BioComputation.analyzeDnaSequence(geneSeq) }.getOrNull()?.takeIf { it.lengthBp > 0 }
                } else null

                _state.update { st ->
                    st.copy(
                        bioLabSubTab = subTab,
                        geneSequenceInput = if (st.geneSequenceInput.isBlank()) geneSeq else st.geneSequenceInput,
                        fastaRecords = if (st.fastaRecords.isEmpty()) records else st.fastaRecords,
                        selectedFastaIndex = if (records.isNotEmpty()) selIdx.coerceIn(0, records.lastIndex) else 0,
                        geneAnalysis = st.geneAnalysis ?: qc,
                        geneChatHistory = if (st.geneChatHistory.isEmpty()) turns else st.geneChatHistory,
                    )
                }
            }
        }
    }

    private fun queryFileName(ctx: Context, uri: Uri): String? =
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun loadMsgDocLinks(ctx: Context): Map<String, List<String>> {
        val raw = ctx.getSharedPreferences("stark_biogen_prefs", Context.MODE_PRIVATE)
            .getString("msg_doc_links_json", "") ?: ""
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = org.json.JSONObject(raw)
            val map = linkedMapOf<String, List<String>>()
            obj.keys().forEach { k ->
                val arr = obj.optJSONArray(k)
                if (arr != null) {
                    map[k] = (0 until arr.length()).map { arr.optString(it) }
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun inspectAttachedTable(attachment: AttachedDataset? = null) {
        val target = attachment ?: _state.value.pendingAttachments.firstOrNull { att ->
            val ext = att.fileName.substringAfterLast('.', "").lowercase(java.util.Locale.US)
            ext == "csv" || ext == "tsv"
        }
        if (target == null) {
            notify("Attach a CSV or TSV file first to inspect it locally.")
            return
        }
        _state.update {
            it.copy(
                guidedState = GuidedAnalysisState(
                    isOpen = true,
                    isBusy = true,
                    busyLabel = "Inspecting ${target.fileName} locally…",
                    attachment = target,
                ),
            )
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file = GeneiskiAgentRuntime.materialize(ctx, target)
                    val req = org.json.JSONObject()
                        .put("task", "guided_inspect")
                        .put("path", file.absolutePath)
                        .put("name", target.fileName)
                    val resp = GeneiskiPythonRuntime.execute(ctx, req)
                    require(resp.optString("status") == "completed") {
                        resp.optString("error", "Local inspection failed.")
                    }
                    GuidedAnalysisEngine.parseProfile(resp)
                }
            }
            result.onSuccess { profile ->
                val localPlan = GuidedAnalysisEngine.localPlan(profile)
                val hint = profile.twoGroupHint
                val defaultDesign = if (localPlan.action == "matrix_qc") "matrix_qc" else "describe"
                val suggestedPair = profile.columns.firstOrNull { c ->
                    val k = c.name.lowercase(java.util.Locale.US)
                    k in setOf("pair_id", "pair", "subject", "subject_id", "patient", "patient_id", "id")
                }?.name.orEmpty()
                _state.update {
                    it.copy(
                        guidedState = it.guidedState.copy(
                            isBusy = false,
                            busyLabel = "",
                            error = null,
                            profile = profile,
                            plan = localPlan,
                            design = defaultDesign,
                            outcome = hint?.outcome.orEmpty(),
                            group = hint?.group.orEmpty(),
                            groupA = hint?.groupA.orEmpty(),
                            groupB = hint?.groupB.orEmpty(),
                            pairId = suggestedPair,
                        ),
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        guidedState = it.guidedState.copy(
                            isBusy = false,
                            busyLabel = "",
                            error = err.message ?: "Inspection failed.",
                        ),
                    )
                }
            }
        }
    }

    fun requestMistralTablePlan() {
        val gs = _state.value.guidedState
        val profile = gs.profile ?: return
        if (gs.isBusy) return
        val connector = GeneiskiConnections(getApplication())
        if (!connector.enabled) {
            notify("Enable Mistral in Settings first to request a redacted plan.")
            return
        }
        _state.update {
            it.copy(
                guidedState = it.guidedState.copy(
                    isBusy = true,
                    busyLabel = "Sending redacted fingerprint to Mistral…",
                    error = null,
                ),
            )
        }
        viewModelScope.launch {
            val outcome = runCatching {
                connector.proposeTablePlan(profile.fingerprintJson, profile.localActions.toSet())
            }
            outcome.onSuccess { (action, rationale) ->
                val nextPlan = AnalysisPlanV1(
                    action = action,
                    rationale = rationale,
                    source = "Mistral suggestion, not executed",
                )
                val nextDesign = if (action == "matrix_qc" && profile.localActions.contains("matrix_qc")) "matrix_qc" else gs.design
                _state.update {
                    it.copy(
                        guidedState = it.guidedState.copy(
                            isBusy = false,
                            busyLabel = "",
                            plan = nextPlan,
                            design = nextDesign,
                        ),
                    )
                }
            }.onFailure {
                val fallback = GuidedAnalysisEngine.localPlan(
                    profile,
                    status = "Provider unavailable or returned an incompatible suggestion; local plan kept.",
                )
                _state.update {
                    it.copy(
                        guidedState = it.guidedState.copy(
                            isBusy = false,
                            busyLabel = "",
                            plan = fallback,
                        ),
                    )
                }
            }
        }
    }

    fun updateGuidedConfig(transform: GuidedAnalysisState.() -> GuidedAnalysisState) {
        _state.update { it.copy(guidedState = it.guidedState.transform()) }
    }

    fun dismissGuidedAnalysis() {
        _state.update { it.copy(guidedState = GuidedAnalysisState()) }
    }

    fun runGuidedAnalysis() {
        val gs = _state.value.guidedState
        val att = gs.attachment ?: return
        val profile = gs.profile ?: return
        if (gs.isBusy) return
        val config = org.json.JSONObject().put("design", gs.design)
        if (gs.design == "independent" || gs.design == "paired") {
            if (gs.outcome.isBlank() || gs.group.isBlank() || gs.groupA.isBlank() || gs.groupB.isBlank()) {
                _state.update { it.copy(guidedState = it.guidedState.copy(error = "Enter outcome, group, Group A, and Group B columns.")) }
                return
            }
            config.put("outcome", gs.outcome.trim())
                .put("group", gs.group.trim())
                .put("group_a", gs.groupA.trim())
                .put("group_b", gs.groupB.trim())
            if (gs.design == "paired") {
                if (gs.pairId.isBlank()) {
                    _state.update { it.copy(guidedState = it.guidedState.copy(error = "Enter a pair_id column for paired t-test.")) }
                    return
                }
                config.put("pair_id", gs.pairId.trim())
            }
        }

        _state.update {
            it.copy(
                guidedState = it.guidedState.copy(
                    isBusy = true,
                    busyLabel = "Running ${gs.design} locally in CPython…",
                    error = null,
                ),
            )
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val workSession = _state.value.activeWork
            val execResult = withContext(Dispatchers.IO) {
                runCatching {
                    val file = GeneiskiAgentRuntime.materialize(ctx, att)
                    val req = org.json.JSONObject()
                        .put("task", "guided_analyze")
                        .put("path", file.absolutePath)
                        .put("name", att.fileName)
                        .put("config", config)
                    val resp = GeneiskiPythonRuntime.execute(ctx, req)
                    require(resp.optString("status") == "completed") {
                        resp.optString("error", "Local guided analysis failed.")
                    }
                    resp
                }
            }
            execResult.onFailure { err ->
                _state.update {
                    it.copy(
                        guidedState = it.guidedState.copy(
                            isBusy = false,
                            busyLabel = "",
                            error = err.message ?: "Analysis failed.",
                        ),
                    )
                }
                return@launch
            }

            val resp = execResult.getOrThrow()
            val report = resp.getJSONObject("report")
            val scrubbed = resp.optJSONObject("scrubbed_report")?.toString() ?: "{}"
            var modelStatus = "not requested"
            var modelNotes: Pair<String, String>? = null
            if (gs.allowMistralDraft) {
                val connector = GeneiskiConnections(ctx)
                if (connector.enabled) {
                    _state.update { it.copy(guidedState = it.guidedState.copy(busyLabel = "Requesting discussion draft (aggregates only)…")) }
                    val draftRes = runCatching { connector.draftDiscussionNotes(scrubbed) }
                    if (draftRes.isSuccess) {
                        modelNotes = draftRes.getOrThrow()
                        modelStatus = "included; requires author review"
                    } else {
                        modelStatus = "unavailable or rejected; local draft kept"
                    }
                } else {
                    modelStatus = "Mistral not enabled; local draft kept"
                }
            }

            val bundle = withContext(Dispatchers.IO) {
                GuidedAnalysisEngine.exportBundle(
                    context = ctx,
                    fileName = att.fileName,
                    report = report,
                    configJson = config,
                    inputSha256 = resp.optString("sha256", profile.inputSha256),
                    modelNotes = modelNotes,
                    modelStatus = modelStatus,
                )
            }

            val md = GuidedAnalysisEngine.formatReportMarkdown(att.fileName, report, modelNotes, modelStatus)
            val updatedTitle = if (workSession.messages.isEmpty()) "Guided: ${att.fileName}".take(42) else workSession.title
            workspaceRepo.upsertWorkSession(workSession.copy(title = updatedTitle))
            workspaceRepo.upsertWorkMessage(
                workSession.id,
                WorkMessage(role = "user", content = "/analyze ${gs.design} (${att.fileName})", attachedFiles = listOf(att.fileName)),
            )
            workspaceRepo.upsertWorkMessage(
                workSession.id,
                WorkMessage(
                    role = "assistant",
                    content = md,
                    routeLabel = "Guided · Local CPython",
                    modelUsed = if (modelNotes != null) "CPython + Mistral draft" else "Local CPython",
                    charts = listOf(bundle.chart),
                ),
            )
            bundle.artifactFiles.forEach { (label, file) ->
                workspaceRepo.upsertArtifact(
                    ArtifactItem(
                        id = "guided_${file.nameWithoutExtension}_${UUID.randomUUID().toString().take(6)}",
                        title = "${att.fileName.substringBeforeLast('.')}_${file.name}",
                        category = label,
                        subtitle = "Guided ${gs.design} · Local artifact",
                        projectId = workSession.projectId,
                        localFilePath = file.absolutePath,
                        previewMarkdown = if (file.extension in setOf("md", "json")) runCatching { file.readText().take(8000) }.getOrDefault("") else "",
                    ),
                )
            }
            _state.update {
                it.copy(
                    guidedState = it.guidedState.copy(
                        isBusy = false,
                        busyLabel = "",
                        lastZipPath = bundle.zipFile.absolutePath,
                        lastEmlPath = bundle.emlFile.absolutePath,
                        lastRunSummary = "Completed ${gs.design}",
                    ),
                    toastMessage = "Guided ${gs.design} complete · ZIP & draft saved to Vault",
                )
            }
        }
    }

    fun shareGuidedBundle(isEml: Boolean) {
        val path = if (isEml) _state.value.guidedState.lastEmlPath else _state.value.guidedState.lastZipPath
        if (path.isNullOrBlank()) {
            notify("Run the guided analysis first to generate the bundle.")
            return
        }
        val file = File(path)
        if (!file.exists()) {
            notify("Generated artifact file was not found.")
            return
        }
        val ctx = getApplication<Application>()
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val mime = if (isEml) "message/rfc822" else "application/zip"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Geneiski analysis package for review")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, if (isEml) "Share email draft (.eml)" else "Share research ZIP").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun saveMsgDocLinks(ctx: Context, map: Map<String, List<String>>) {
        val obj = org.json.JSONObject()
        map.forEach { (k, v) -> obj.put(k, org.json.JSONArray(v)) }
        ctx.getSharedPreferences("stark_biogen_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("msg_doc_links_json", obj.toString())
            .apply()
    }
}
