package app.eddy.browser.biotech

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.browser.BrowserViewModel
import kotlinx.coroutines.launch

/**
 * Minimal airy chat-and-projects root composable for STARK BioGen.
 * All computation, omics, RAG, and terminal engines stay active under the hood and hidden from UI chrome.
 */
@Composable
fun StarkBioGenApp(
    starkVm: StarkAppViewModel,
    @Suppress("UNUSED_PARAMETER") browserVm: BrowserViewModel,
    onPickFiles: () -> Unit,
) {
    val ui by starkVm.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var activeSection by remember { mutableStateOf("chat") } // "chat" | "projects"
    var showCreateProject by remember { mutableStateOf(false) }

    LaunchedEffect(ui.toastMessage) {
        val msg = ui.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        starkVm.clearToast()
    }

    StarkBioGenTheme(themeMode = ui.themeMode) {
        val palette = LocalStarkPalette.current
        val activeViewerArtifact = ui.selectedArtifact

        if (showCreateProject) {
            CreateProjectDialog(
                onDismiss = { showCreateProject = false },
                onCreate = { name ->
                    starkVm.createProject(name, "", "")
                    showCreateProject = false
                },
            )
        }

        when {
            ui.showSettings -> {
                PreferencesScreen(
                    prefs = ui.userPrefs,
                    themeMode = ui.themeMode,
                    backendCheckState = ui.backendCheckState,
                    isCheckingBackend = ui.isCheckingBackend,
                    prefsFeedback = ui.prefsFeedback,
                    onSetThemeMode = starkVm::setThemeMode,
                    onSaveBackendUrl = starkVm::saveBackendUrl,
                    onSaveCredentials = starkVm::saveCredentials,
                    onClearCredentials = starkVm::clearCredentials,
                    onTogglePref = starkVm::updatePrefToggle,
                    onTestBackend = starkVm::testBackendConnectivity,
                    onResetDefaults = starkVm::resetAllPreferences,
                    onClose = { starkVm.openSettings(false) },
                )
            }
            activeViewerArtifact != null -> {
                BackHandler { starkVm.closeArtifactViewer() }
                ArtifactViewerPane(
                    item = activeViewerArtifact,
                    isEmbeddedPane = false,
                    onBack = starkVm::closeArtifactViewer,
                    onShare = starkVm::shareArtifact,
                    onExportChartPng = starkVm::exportChartAs300DpiPng,
                    onDelete = starkVm::deleteArtifact,
                    onNotify = starkVm::notify,
                )
            }
            else -> {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        StarkDrawerContent(
                            workSessions = ui.workSessions,
                            activeWorkId = ui.activeWork.id,
                            activeSection = activeSection,
                            onSelectSection = { section ->
                                activeSection = section
                                scope.launch { drawerState.close() }
                            },
                            onSelectWork = { id ->
                                activeSection = "chat"
                                starkVm.selectWork(id)
                                scope.launch { drawerState.close() }
                            },
                            onCreateWork = {
                                activeSection = "chat"
                                starkVm.createNewWork()
                                scope.launch { drawerState.close() }
                            },
                            onTogglePinWork = starkVm::togglePinWork,
                            onRenameWork = starkVm::renameWorkSession,
                            onDeleteWork = starkVm::deleteWorkSession,
                            onCloseDrawer = { scope.launch { drawerState.close() } },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                starkVm.openSettings(true)
                            },
                        )
                    },
                ) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = palette.bgSheet,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            StarkTopBar(
                                title = if (ui.activeWork.messages.isEmpty()) "Geneiski" else ui.activeWork.title,
                                backendOnline = ui.backendOnline,
                                themeMode = ui.themeMode,
                                selectedSection = activeSection,
                                onSelectSection = { activeSection = it },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNewChat = {
                                    if (activeSection == "projects") showCreateProject = true
                                    else starkVm.createNewWork()
                                },
                            )
                        },
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            if (activeSection == "connections") {
                                GeneiskiConnectionsPanel()
                            } else if (activeSection == "workspace") {
                                GeneiskiWorkspacePanel(ui,starkVm)
                            } else if (activeSection == "projects") {
                                MinimalProjectsView(
                                    projects = ui.projects,
                                    workSessions = ui.workSessions,
                                    onCreateProjectClick = { showCreateProject = true },
                                    onOpenProjectChat = { project ->
                                        val existing = ui.workSessions.firstOrNull { it.projectId == project.id }
                                        if (existing != null) starkVm.selectWork(existing.id)
                                        else starkVm.createNewWork(projectId = project.id)
                                        activeSection = "chat"
                                    },
                                )
                            } else {
                                WorkScreen(
                                    activeWork = ui.activeWork,
                                    streamingMessage = ui.streamingMessage,
                                    draft = ui.composerDraft,
                                    pendingAttachments = ui.pendingAttachments,
                                    artifacts = ui.artifacts,
                                    exportedDocIdsByMessage = ui.exportedDocIdsByMessage,
                                    exportingMessageId = ui.exportingMessageId,
                                    exportingFormat = ui.exportingFormat,
                                    isRunning = ui.isRunningWork,
                                    jobStage = ui.activeJobStage,
                                    jobProgress = ui.activeJobProgress,
                                    localMode = ui.ragOnlyMode,
                                    onToggleLocalMode = { starkVm.toggleRagOnlyMode(!ui.ragOnlyMode) },
                                    onDraftChange = starkVm::updateComposerDraft,
                                    onAttachFiles = onPickFiles,
                                    onRemoveAttachment = starkVm::removeAttachment,
                                    onSendPrompt = { starkVm.sendWorkPrompt(it) },
                                    onStopGeneration = starkVm::stopWorkGeneration,
                                    onInspectChart = starkVm::openChartInViewer,
                                    onSaveFigureHd = starkVm::exportChartAs300DpiPng,
                                    onNotify = starkVm::notify,
                                    onExportDocument = { msgId, title, md, fmt ->
                                        starkVm.exportMessageAsDocument(msgId, title, md, fmt)
                                    },
                                    onOpenArtifact = starkVm::openArtifactViewer,
                                    onShareArtifact = starkVm::shareArtifact,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalProjectsView(
    projects: List<ProjectItem>,
    workSessions: List<WorkSession>,
    onCreateProjectClick: () -> Unit,
    onOpenProjectChat: (ProjectItem) -> Unit,
) {
    val palette = LocalStarkPalette.current

    if (projects.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(palette.bgSheet).padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(48.dp),
                )
                Text(
                    "No projects yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Button(
                    onClick = onCreateProjectClick,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.ctaPillBg,
                        contentColor = palette.ctaPillText,
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("create_project_button"),
                ) {
                    Text("Create project", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(palette.bgSheet),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(projects, key = { it.id }) { proj ->
                val count = workSessions.count { it.projectId == proj.id }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.bgCard)
                        .clickable { onOpenProjectChat(proj) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(22.dp))
                    Text(
                        proj.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (count > 0) {
                        Text("$count", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSheet,
        title = { Text("New project", color = palette.textPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Project name", color = palette.textMuted) },
                modifier = Modifier.fillMaxWidth().testTag("new_project_name_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier.testTag("confirm_create_project_button"),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        },
    )
}

private data class QuickChipItem(
    val label: String,
    val icon: ImageVector,
    val action: () -> Unit,
    val testTag: String,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkScreen(
    activeWork: WorkSession,
    streamingMessage: WorkMessage?,
    draft: String,
    pendingAttachments: List<AttachedDataset>,
    artifacts: List<ArtifactItem>,
    exportedDocIdsByMessage: Map<String, List<String>>,
    exportingMessageId: String?,
    exportingFormat: String?,
    isRunning: Boolean,
    jobStage: String,
    jobProgress: Int,
    localMode: Boolean,
    onToggleLocalMode: () -> Unit,
    onDraftChange: (String) -> Unit,
    onAttachFiles: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onInspectChart: (ChartArtifact) -> Unit,
    onSaveFigureHd: (ChartArtifact) -> Unit,
    onNotify: (String) -> Unit,
    onExportDocument: (messageId: String, title: String, markdown: String, format: String) -> Unit,
    onOpenArtifact: (ArtifactItem) -> Unit,
    onShareArtifact: (ArtifactItem) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val displayedMessages = remember(activeWork.messages, streamingMessage) {
        if (streamingMessage != null && activeWork.messages.none { it.id == streamingMessage.id }) {
            activeWork.messages + streamingMessage
        } else {
            activeWork.messages
        }
    }

    val slashSuggestions = remember(draft) { ChatSlashAndSequenceHelper.matchingCommands(draft) }

    val quickChips = remember(onAttachFiles, onDraftChange) {
        listOf(
            QuickChipItem("Upload File", Icons.Outlined.UploadFile, onAttachFiles, "chip_upload_file"),
            QuickChipItem("Sequence QC", Icons.Outlined.Science, { onDraftChange("/gc ") }, "chip_sequence_qc"),
            QuickChipItem("ORF Map", Icons.Outlined.Description, { onDraftChange("/orf ") }, "chip_orf_map"),
            QuickChipItem("Primer Check", Icons.Rounded.Tune, { onDraftChange("/primer ") }, "chip_primer_check"),
        )
    }

    val isNearBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 2
            }
        }
    }

    LaunchedEffect(activeWork.id) {
        if (displayedMessages.isNotEmpty()) {
            listState.scrollToItem(displayedMessages.lastIndex)
        }
    }

    LaunchedEffect(displayedMessages.size, streamingMessage?.content?.length, isRunning) {
        if (displayedMessages.isEmpty()) return@LaunchedEffect
        val targetIndex = displayedMessages.lastIndex + if (isRunning && streamingMessage == null) 1 else 0
        if (isNearBottom || streamingMessage == null) {
            listState.animateScrollToItem(targetIndex.coerceAtLeast(0))
        }
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        onNotify("Copied")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgSheet)
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (displayedMessages.isEmpty() && !isRunning) {
            // Pure airy empty state mirroring reference screenshots 1 & 3
            Box(
                modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    StarkStarburstIcon(size=50.dp,tint=palette.accentCoral)
                    Text("What are we investigating?",style=MaterialTheme.typography.headlineSmall,color=palette.textPrimary)
                    Text("Ask a research question or attach your data.",style=MaterialTheme.typography.bodyMedium,color=palette.textSecondary)
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(displayedMessages, key = { it.id }) { msg ->
                    val detectedSeq = remember(msg.id, msg.content, streamingMessage?.id) {
                        if (msg.id == streamingMessage?.id) null
                        else ChatSlashAndSequenceHelper.extractSequenceFromText(msg.content)
                    }

                    if (msg.role == "user") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 520.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(palette.bgElevated)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { copyText("Message", msg.content) },
                                    )
                                    .padding(horizontal = 15.dp, vertical = 11.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (msg.attachedFiles.isNotEmpty()) {
                                        Text(
                                            msg.attachedFiles.joinToString(", "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accentBlue,
                                        )
                                    }
                                    Text(
                                        msg.content,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = palette.textPrimary,
                                    )
                                }
                            }
                            if (detectedSeq != null) {
                                InlineSequenceBlock(
                                    rawSequence = detectedSeq,
                                    defaultExpanded = true,
                                    onCopySequence = { _, seq -> copyText("Sequence", seq) },
                                )
                            }
                        }
                    } else {
                        val isStreamingThis = msg.id == streamingMessage?.id
                        val linkedDocIds = exportedDocIdsByMessage[msg.id].orEmpty()
                        val msgDocs = remember(linkedDocIds, artifacts) {
                            if (linkedDocIds.isEmpty()) emptyList()
                            else artifacts.filter { it.id in linkedDocIds }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (msg.workflowSteps.isNotEmpty()) {
                                WorkflowTimelineCard(msg.workflowSteps, msg.cleaningSummary)
                            }
                            RichAiMarkdownView(
                                markdown = msg.content,
                                showExportBar = !isStreamingThis,
                                exportingFormat = if (exportingMessageId == msg.id) exportingFormat else null,
                                exportedDocs = msgDocs,
                                onCopyText = onNotify,
                                onExportFormat = { fmt ->
                                    onExportDocument(
                                        msg.id,
                                        activeWork.title.ifBlank { "STARK BioGen" },
                                        msg.content,
                                        fmt,
                                    )
                                },
                                onOpenDocumentArtifact = onOpenArtifact,
                                onShareDocumentArtifact = onShareArtifact,
                            )
                            if (detectedSeq != null) {
                                InlineSequenceBlock(
                                    rawSequence = detectedSeq,
                                    defaultExpanded = false,
                                    onCopySequence = { _, seq -> copyText("Sequence", seq) },
                                )
                            }
                            msg.charts.forEach { chart ->
                                FigureArtifactCard(
                                    chart = chart,
                                    onInspect = { onInspectChart(chart) },
                                    onSaveHd = { onSaveFigureHd(chart) },
                                )
                            }
                        }
                    }
                }
                if (isRunning && streamingMessage == null) {
                    item(key = "thinking_indicator") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = palette.textMuted,
                            )
                            Text("${jobStage.replace('_', ' ')} · $jobProgress%", style = MaterialTheme.typography.bodyMedium, color = palette.textMuted)
                        }
                    }
                }
            }
        }

        // Slash command autocomplete (only visible while typing /)
        AnimatedVisibility(visible = slashSuggestions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.bgCard)
                    .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(18.dp)),
            ) {
                slashSuggestions.forEach { cmd ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable {
                                val next = if (cmd.argsHint.isBlank()) cmd.command else "${cmd.command} "
                                onDraftChange(next)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("slash_cmd_${cmd.command.removePrefix("/")}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            cmd.command,
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(cmd.summary, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                }
            }
        }

        if (pendingAttachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pendingAttachments, key = { it.id }) { att ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(palette.bgCard)
                            .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                            .padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(att.fileName, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { onRemoveAttachment(att.id) }) {
                            Icon(Icons.Rounded.Close, "Remove ${att.fileName}", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Clean horizontal quick action chips above composer (empty state only, mirrors reference screenshots 1 & 3)
        if (displayedMessages.isEmpty() && slashSuggestions.isEmpty()) {
            LazyRow(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(quickChips, key = { it.label }) { chip ->
                    Surface(
                        onClick = chip.action,
                        shape = RoundedCornerShape(16.dp),
                        color = palette.bgSheet,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag(chip.testTag),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(chip.icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                            Text(chip.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                        }
                    }
                }
            }
        }

        // Two-row rounded hairline composer card mirroring reference screenshots 1 & 3
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.bgSheet,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                TextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = { Text("Ask Geneiski or attach data", color = palette.textMuted) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.textPrimary,
                    ),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("prompt_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComposerCircleIcon(
                            icon = Icons.Rounded.Add,
                            contentDescription = "Attach file",
                            active = false,
                            onClick = onAttachFiles,
                            testTag = "attach_file_button",
                        )
                        ComposerCircleIcon(
                            icon = Icons.Rounded.Search,
                            contentDescription = "Commands",
                            active = draft.startsWith("/"),
                            onClick = { onDraftChange(if (draft.startsWith("/")) "" else "/") },
                            testTag = "composer_commands_button",
                        )
                        ComposerCircleIcon(
                            icon = Icons.Outlined.Science,
                            contentDescription = if (localMode) "Local only on" else "Local only off",
                            active = localMode,
                            onClick = onToggleLocalMode,
                            testTag = "composer_local_toggle",
                        )
                    }
                    if (isRunning) {
                        IconButton(
                            onClick = onStopGeneration,
                            modifier = Modifier.testTag("stop_generation_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(palette.ctaPillBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Stop, "Stop", tint = palette.ctaPillText, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else {
                        val canSend = draft.isNotBlank() || pendingAttachments.isNotEmpty()
                        IconButton(
                            onClick = { if (canSend) onSendPrompt(draft) },
                            modifier = Modifier.testTag("send_prompt_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (canSend) palette.ctaPillBg else palette.borderSubtle),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowUpward,
                                    "Send",
                                    tint = if (canSend) palette.ctaPillText else palette.bgSheet,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerCircleIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = LocalStarkPalette.current
    IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (active) palette.accentBlue.copy(alpha = 0.08f) else palette.bgSheet)
                .border(1.dp, if (active) palette.accentBlue else palette.borderSubtle, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (active) palette.accentBlue else palette.textPrimary,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun InlineSequenceBlock(
    rawSequence: String,
    defaultExpanded: Boolean,
    onCopySequence: (label: String, sequence: String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val parsed = remember(rawSequence) { SequenceHighlighter.parseSequenceInput(rawSequence) }
    var expanded by remember(rawSequence) { mutableStateOf(defaultExpanded) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(99.dp))
                .background(palette.bgCard)
                .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("inline_sequence_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Science, contentDescription = null, tint = palette.accentBlue, modifier = Modifier.size(14.dp))
            Text(
                "${parsed.detectedType.name} · ${parsed.cleaned.length} ${if (parsed.detectedType == SequenceType.PROTEIN) "aa" else "nt"}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            Icon(
                if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Hide sequence" else "Show sequence",
                tint = palette.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Box(modifier = Modifier.padding(top = 6.dp)) {
                SequenceViewerCard(rawSequence = rawSequence, onCopySequence = onCopySequence)
            }
        }
    }
}
