package app.eddy.browser.biotech

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.browser.BrowserRoot
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.ui.onboarding.WelcomeSlideMapScreen
import kotlinx.coroutines.launch

/**
 * Single cohesive root composable for STARK BioGen directly inside `app.eddy.browser.biotech`.
 * Zero separate paths — all UI screens and chained analysis scripts live together cleanly.
 */
@Composable
fun StarkBioGenApp(
    starkVm: StarkAppViewModel,
    browserVm: BrowserViewModel,
    onPickFiles: () -> Unit,
) {
    val ui by starkVm.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(ui.toastMessage) {
        val msg = ui.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        starkVm.clearToast()
    }

    if (ui.showLegacyBrowser) {
        Box(modifier = Modifier.fillMaxSize()) { BrowserRoot(browserVm) }
        return
    }

    StarkBioGenTheme(darkTheme = ui.darkTheme) {
        val palette = LocalStarkPalette.current

        when {
            !ui.preLaunchApproved -> PreLaunchApprovalScreen(
                autoConnectedCount = ui.autoConnectedCount,
                onApprove = starkVm::approvePreLaunchAutoConnect,
            )
            ui.showSlideMap -> WelcomeSlideMapScreen(onFinished = starkVm::dismissSlideMap)
            ui.showSettings -> ConnectorsSettingsScreen(
                backendUrl = ui.backendUrl,
                backendOnline = ui.backendOnline,
                darkTheme = ui.darkTheme,
                autoConnectorDiscovery = ui.autoConnectorDiscovery,
                connectors = ui.connectors,
                onBack = { starkVm.openSettings(false) },
                onToggleAutoDiscovery = starkVm::setAutoConnectorDiscovery,
                onToggleDarkTheme = starkVm::toggleDarkTheme,
                onSaveBackendUrl = starkVm::updateBackendUrl,
                onReopenSlideMap = starkVm::reopenSlideMap,
                onOpenFullBrowser = { starkVm.openLegacyBrowser(true) },
            )
            ui.showPaperBrowser -> PaperBrowserScreen(
                results = ui.paperResults,
                isSearching = ui.isSearchingPapers,
                onBack = { starkVm.openPaperBrowser(false) },
                onSearch = starkVm::searchPapers,
                onEvaluatePaper = starkVm::evaluatePaper,
                onOpenFullWebBrowser = { starkVm.openLegacyBrowser(true) },
            )
            else -> {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        StarkDrawerContent(
                            workSessions = ui.workSessions,
                            activeWorkId = ui.activeWork.id,
                            projects = ui.projects,
                            onSelectWork = { id -> starkVm.selectWork(id); scope.launch { drawerState.close() } },
                            onCreateWork = { starkVm.createNewWork(); scope.launch { drawerState.close() } },
                            onTogglePinWork = starkVm::togglePinWork,
                            onMoveWorkToProject = { wid, pid -> starkVm.moveWorkToProject(wid, pid); scope.launch { drawerState.close() } },
                            onOpenSettings = { scope.launch { drawerState.close() }; starkVm.openSettings(true) },
                        )
                    },
                ) {
                    Scaffold(
                        containerColor = palette.bgOuter,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            val title = when (ui.activeTab) {
                                StarkTab.WORK -> ui.activeWork.title
                                StarkTab.PROJECTS -> "Projects"
                                StarkTab.TERMINAL -> "Local Terminal"
                                StarkTab.ARTIFACTS -> "Artifacts"
                            }
                            StarkTopBar(
                                title = title,
                                backendOnline = ui.backendOnline,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenPaperBrowser = { starkVm.openPaperBrowser(true) },
                                onOpenSettings = { starkVm.openSettings(true) },
                            )
                        },
                        bottomBar = { StarkBottomNavBar(activeTab = ui.activeTab, onSelectTab = starkVm::selectTab) },
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            Crossfade(targetState = ui.activeTab, label = "starkTab") { tab ->
                                when (tab) {
                                    StarkTab.WORK -> WorkScreen(
                                        activeWork = ui.activeWork,
                                        domains = ui.domains,
                                        domainsExpanded = ui.domainsExpanded,
                                        pendingAttachments = ui.pendingAttachments,
                                        isRunning = ui.isRunningWork,
                                        onToggleDomains = starkVm::toggleDomainsExpanded,
                                        onAttachFiles = onPickFiles,
                                        onRemoveAttachment = starkVm::removeAttachment,
                                        onSendPrompt = { starkVm.sendWorkPrompt(it) },
                                        onSaveFigureHd = { starkVm.notify("Saved \"$it\" (300 DPI PNG)") },
                                    )
                                    StarkTab.PROJECTS -> ProjectsScreen(
                                        projects = ui.projects,
                                        onCreateProject = starkVm::createProject,
                                        onTogglePin = starkVm::togglePinProject,
                                        onStartWorkInProject = { starkVm.createNewWork(projectId = it) },
                                        onOpenManuscript = starkVm::openManuscriptStudio,
                                        onOpenFinalizeZip = starkVm::openFinalizeZip,
                                    )
                                    StarkTab.TERMINAL -> TerminalScreen(
                                        entries = ui.terminalEntries,
                                        preferDeviceShell = ui.preferDeviceShell,
                                        isRunning = ui.isRunningTerminal,
                                        onToggleMode = starkVm::toggleTerminalMode,
                                        onRunCommand = starkVm::runTerminalCommand,
                                        onAskAi = starkVm::askTerminalAi,
                                    )
                                    StarkTab.ARTIFACTS -> ArtifactsScreen(
                                        artifacts = ui.artifacts,
                                        projects = ui.projects,
                                        onOpenManuscriptStudio = starkVm::openManuscriptStudio,
                                        onOpenFinalizeZip = starkVm::openFinalizeZip,
                                        onDownloadArtifact = { starkVm.notify("Ready: ${it.title}") },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (ui.showManuscriptSheet) {
            ManuscriptStudioDialog(ui.manuscript, starkVm::updateManuscriptConfig, starkVm::generateManuscript, starkVm::closeManuscriptStudio)
        }
        if (ui.finalizeZip.isOpen) {
            FinalizeZipDialog(ui.finalizeZip, starkVm::updateFinalizeEmail, starkVm::toggleFinalizeSatisfied, starkVm::executeFinalizeZip, starkVm::closeFinalizeZip)
        }
    }
}

@Composable
private fun WorkScreen(
    activeWork: WorkSession,
    domains: List<ScientificDomain>,
    domainsExpanded: Boolean,
    pendingAttachments: List<AttachedDataset>,
    isRunning: Boolean,
    onToggleDomains: () -> Unit,
    onAttachFiles: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onSaveFigureHd: (String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    var draft by remember { mutableStateOf("") }

    Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = palette.bgSheet, modifier = Modifier.fillMaxSize().imePadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (activeWork.messages.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        Spacer(Modifier.height(40.dp))
                        StarkStarburstIcon(size = 44.dp)
                        Spacer(Modifier.height(16.dp))
                        Text("Ready for your next discovery", style = MaterialTheme.typography.displaySmall, color = palette.textPrimary, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Drop any dataset or ask a scientific question. All cleaning, omics, ADMET, and chart scripts chain together automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        Spacer(Modifier.height(22.dp))
                        Surface(onClick = onToggleDomains, shape = RoundedCornerShape(99.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle)) {
                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("8 Scientific Domains & Examples", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                                Icon(if (domainsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    item {
                        AnimatedVisibility(visible = domainsExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                domains.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        pair.forEach { domain ->
                                            Surface(
                                                onClick = { onSendPrompt(domain.examplePrompt) },
                                                shape = RoundedCornerShape(16.dp),
                                                color = palette.bgCard,
                                                border = BorderStroke(1.dp, palette.borderSubtle),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(domain.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(domain.tagline, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                    Text("Tap to run →", style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                                                }
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(activeWork.messages, key = { it.id }) { msg ->
                        if (msg.role == "user") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(shape = RoundedCornerShape(20.dp), color = palette.bgElevated, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth(0.84f)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (msg.attachedFiles.isNotEmpty()) Text("Attached: ${msg.attachedFiles.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                                        RichAiMarkdownView(markdown = msg.content, title = msg.routeLabel.ifBlank { "STARK BioGen Report" }, onExportFormat = { fmt -> onSaveFigureHd("${msg.routeLabel.ifBlank { "STARK_Report" }}.$fmt") })
                                    }
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StarkStarburstIcon(size = 18.dp)
                                    Text(msg.routeLabel.ifBlank { "STARK BioGen" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                                }
                                if (msg.workflowSteps.isNotEmpty()) WorkflowTimelineCard(msg.workflowSteps, msg.cleaningSummary)
                                Text(msg.content, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                                msg.charts.forEach { chart -> FigureArtifactCard(chart) { onSaveFigureHd(chart.title) } }
                            }
                        }
                    }
                    if (isRunning) {
                        item {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accentCoral)
                                Text("Running chained cleaning, omics & visualization...", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }

            if (pendingAttachments.isNotEmpty()) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pendingAttachments, key = { it.id }) { att ->
                        Surface(shape = RoundedCornerShape(99.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle)) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(att.fileName, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Rounded.Close, "Remove", tint = palette.textMuted, modifier = Modifier.size(15.dp).clickable { onRemoveAttachment(att.id) })
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = palette.bgCard,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = onAttachFiles, shape = CircleShape, color = palette.bgElevated, modifier = Modifier.size(38.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Attach", tint = palette.textPrimary, modifier = Modifier.size(20.dp)) }
                    }
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Ask STARK BioGen or drop a file...", color = palette.textMuted) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            cursorColor = palette.accentCoral,
                        ),
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                    )
                    val canSend = draft.isNotBlank() || pendingAttachments.isNotEmpty()
                    Surface(
                        onClick = { if (canSend && !isRunning) { val t = draft; draft = ""; onSendPrompt(t) } },
                        shape = CircleShape,
                        color = if (canSend) palette.ctaPillBg else palette.bgElevated,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.ArrowUpward, "Send", tint = if (canSend) palette.ctaPillText else palette.textMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsScreen(
    projects: List<ProjectItem>,
    onCreateProject: (String, String, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onStartWorkInProject: (String) -> Unit,
    onOpenManuscript: (ProjectItem) -> Unit,
    onOpenFinalizeZip: (ProjectItem) -> Unit,
) {
    val palette = LocalStarkPalette.current
    var showCreate by remember { mutableStateOf(false) }
    val pinned = projects.filter { it.pinned }

    Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = palette.bgSheet, modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("Projects", style = MaterialTheme.typography.displaySmall, color = palette.textPrimary)
                    Spacer(Modifier.height(14.dp))
                    Text("Pinned", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = RoundedCornerShape(18.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                        if (pinned.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp, horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text("Pin projects you use often. They'll show here.", style = MaterialTheme.typography.bodyMedium, color = palette.textMuted)
                            }
                        } else {
                            Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pinned.forEach { proj -> ProjectRow(proj, { onTogglePin(proj.id) }, { onStartWorkInProject(proj.id) }, { onOpenManuscript(proj) }, { onOpenFinalizeZip(proj) }) }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("All", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                }
                items(projects, key = { it.id }) { proj ->
                    ProjectRow(proj, { onTogglePin(proj.id) }, { onStartWorkInProject(proj.id) }, { onOpenManuscript(proj) }, { onOpenFinalizeZip(proj) })
                }
            }
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                shape = RoundedCornerShape(99.dp),
                containerColor = palette.ctaPillBg,
                contentColor = palette.ctaPillText,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("New project") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            )
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var domain by remember { mutableStateOf("Drug Discovery") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = palette.bgCard,
            title = { Text("New Scientific Project", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Scientific domain") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Goal or dataset summary") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { if (name.isNotBlank()) { onCreateProject(name, domain, desc); showCreate = false } }, colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText)) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel", color = palette.textSecondary) } },
        )
    }
}

@Composable
private fun ProjectRow(project: ProjectItem, onPin: () -> Unit, onWork: () -> Unit, onManuscript: () -> Unit, onZip: () -> Unit) {
    val palette = LocalStarkPalette.current
    Surface(shape = RoundedCornerShape(16.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth().clickable { onWork() }) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Folder, null, tint = palette.accentCoral, modifier = Modifier.size(20.dp))
                    Column {
                        Text(project.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${project.domain} · ${project.workCount} work · ${project.artifactCount} artifacts", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    }
                }
                Text(project.updatedLabel, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniPill("Manuscript", Icons.Outlined.Description, onManuscript)
                MiniPill("Finalize ZIP", Icons.Outlined.FolderZip, onZip)
                MiniPill(if (project.pinned) "Unpin" else "Pin", Icons.Rounded.PushPin, onPin)
            }
        }
    }
}

@Composable
private fun MiniPill(label: String, icon: ImageVector, onClick: () -> Unit) {
    val palette = LocalStarkPalette.current
    Surface(onClick = onClick, shape = RoundedCornerShape(99.dp), color = palette.bgElevated, border = BorderStroke(1.dp, palette.borderSubtle)) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
        }
    }
}

@Composable
private fun TerminalScreen(
    entries: List<TerminalEntry>,
    preferDeviceShell: Boolean,
    isRunning: Boolean,
    onToggleMode: (Boolean) -> Unit,
    onRunCommand: (String) -> Unit,
    onAskAi: (String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current
    val termuxReady = remember { TermuxLocalExecutor.isTermuxInstalled(context) }
    var commandText by remember { mutableStateOf("") }
    var aiGoalText by remember { mutableStateOf("") }

    Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = palette.bgSheet, modifier = Modifier.fillMaxSize().imePadding()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Local Terminal", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                    Text(if (termuxReady) "Termux + Embedded Shell + AI Assistant" else "Embedded Android Shell + AI Assistant", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                }
                Surface(onClick = { onToggleMode(!preferDeviceShell) }, shape = RoundedCornerShape(99.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle)) {
                    Text(if (preferDeviceShell) "● Device Local" else "● Docker Sandbox", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("stark-status", "ls -la", "uname -a", "df -h", "stark-distill")) { cmd ->
                    Surface(onClick = { onRunCommand(cmd) }, shape = RoundedCornerShape(99.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle)) {
                        Text(cmd, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                    }
                }
            }
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().background(palette.bgOuter, RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(entries, key = { it.id }) { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("[${item.mode}] $ ${item.command}", color = if (item.mode == "ai") palette.accentCoral else palette.accentBlue, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (item.stdout.isNotBlank()) Text(item.stdout, color = palette.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        if (item.stderr.isNotBlank()) Text(item.stderr, color = palette.accentCoral, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = aiGoalText, onValueChange = { aiGoalText = it }, placeholder = { Text("Ask AI Assistant...", fontSize = 13.sp) }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                Button(onClick = { if (aiGoalText.isNotBlank() && !isRunning) { val g = aiGoalText; aiGoalText = ""; onAskAi(g) } }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.accentCoral)) {
                    Icon(Icons.Rounded.AutoAwesome, "Ask AI", modifier = Modifier.size(18.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = commandText, onValueChange = { commandText = it }, placeholder = { Text("$ Enter local shell command...", fontFamily = FontFamily.Monospace, fontSize = 13.sp) }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                Button(onClick = { if (commandText.isNotBlank() && !isRunning) { val c = commandText; commandText = ""; onRunCommand(c) } }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText)) {
                    Icon(Icons.Rounded.PlayArrow, "Run", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ArtifactsScreen(
    artifacts: List<ArtifactItem>,
    projects: List<ProjectItem>,
    onOpenManuscriptStudio: (ProjectItem) -> Unit,
    onOpenFinalizeZip: (ProjectItem) -> Unit,
    onDownloadArtifact: (ArtifactItem) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val defaultProj = projects.firstOrNull()
    Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = palette.bgSheet, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Artifacts", style = MaterialTheme.typography.displaySmall, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text("Cleaned datasets, 300-DPI figures, academic manuscripts, and finalized ZIP project bundles.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(Modifier.height(12.dp))
                if (defaultProj != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(onClick = { onOpenManuscriptStudio(defaultProj) }, shape = RoundedCornerShape(16.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Outlined.Description, null, tint = palette.accentCoral, modifier = Modifier.size(20.dp))
                                Text("Manuscript Studio", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("Control sections & style", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                            }
                        }
                        Surface(onClick = { onOpenFinalizeZip(defaultProj) }, shape = RoundedCornerShape(16.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Outlined.FolderZip, null, tint = palette.accentGreen, modifier = Modifier.size(20.dp))
                                Text("Finalize & Email ZIP", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("Bundle data, PNGs & report", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                            }
                        }
                    }
                }
            }
            items(artifacts, key = { it.id }) { item ->
                val icon = when (item.category) {
                    "300 DPI Figure" -> Icons.Outlined.Image
                    "Manuscript" -> Icons.Outlined.Description
                    "ZIP Bundle" -> Icons.Outlined.FolderZip
                    else -> Icons.Outlined.TableChart
                }
                Surface(onClick = { onDownloadArtifact(item) }, shape = RoundedCornerShape(16.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(icon, null, tint = palette.accentCoral, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.category} · ${item.subtitle}", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectorsSettingsScreen(
    backendUrl: String,
    backendOnline: Boolean,
    darkTheme: Boolean,
    autoConnectorDiscovery: Boolean,
    connectors: List<ConnectorItem>,
    onBack: () -> Unit,
    onToggleAutoDiscovery: (Boolean) -> Unit,
    onToggleDarkTheme: () -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onReopenSlideMap: () -> Unit,
    onOpenFullBrowser: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    var urlDraft by remember(backendUrl) { mutableStateOf(backendUrl) }
    Surface(color = palette.bgOuter, modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Text("Connectors & Settings", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
            }
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Connector Discovery", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("Chain on-device omics, ADMET, PubChem, ChEMBL & PubMed automatically.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                        Switch(checked = autoConnectorDiscovery, onCheckedChange = onToggleAutoDiscovery)
                    }
                }
            }
            item {
                Text("Connected Engines & APIs", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                Spacer(Modifier.height(6.dp))
                Surface(shape = RoundedCornerShape(18.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        connectors.forEachIndexed { idx, item ->
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text(item.subtitle, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                                }
                                Surface(shape = RoundedCornerShape(99.dp), color = palette.bgElevated) {
                                    Text(item.statusBadge, style = MaterialTheme.typography.labelSmall, color = palette.accentGreen, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }
                            if (idx < connectors.lastIndex) HorizontalDivider(color = palette.borderSubtle)
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (backendOnline) "● Connected to Docker API" else "● Offline (On-Device Chained Engines Active)", style = MaterialTheme.typography.labelMedium, color = if (backendOnline) palette.accentGreen else palette.accentCoral)
                        OutlinedTextField(value = urlDraft, onValueChange = { urlDraft = it }, label = { Text("Backend URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { onSaveBackendUrl(urlDraft) }, colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText)) { Text("Save & Test Connection") }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SettingsRow(Icons.Rounded.DarkMode, if (darkTheme) "Warm Charcoal (Dark)" else "Warm Alabaster (Light)", "Tap to switch theme", onToggleDarkTheme)
                        HorizontalDivider(color = palette.borderSubtle)
                        SettingsRow(Icons.Rounded.Slideshow, "Replay Entrance Slide Map", "View animated capability overview", onReopenSlideMap)
                        HorizontalDivider(color = palette.borderSubtle)
                        SettingsRow(Icons.Rounded.Public, "Open Full Web Browser", "Launch integrated research browser", onOpenFullBrowser)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val palette = LocalStarkPalette.current
    Row(modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = palette.accentCoral, modifier = Modifier.size(20.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        }
    }
}

@Composable
private fun PaperBrowserScreen(
    results: List<PaperSearchHit>,
    isSearching: Boolean,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onEvaluatePaper: (PaperSearchHit) -> Unit,
    onOpenFullWebBrowser: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    var query by remember { mutableStateOf("") }
    Surface(color = palette.bgOuter, modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Text("Paper Browser", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
                OutlinedButton(onClick = onOpenFullWebBrowser, shape = RoundedCornerShape(99.dp), border = BorderStroke(1.dp, palette.borderSubtle)) {
                    Icon(Icons.Rounded.Public, null, modifier = Modifier.size(16.dp), tint = palette.accentCoral)
                    Spacer(Modifier.size(6.dp))
                    Text("Web View", color = palette.textPrimary, style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = query, onValueChange = { query = it }, placeholder = { Text("Search PubMed, bioRxiv, or drug target...") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f))
                Button(onClick = { onSearch(query) }, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText)) {
                    Icon(Icons.Rounded.Search, "Search")
                }
            }
            if (isSearching) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accentCoral)
                    Text("Searching Europe PMC & PubMed...", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(results, key = { it.pmid + it.title }) { hit ->
                    Surface(shape = RoundedCornerShape(18.dp), color = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(hit.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("${hit.authors} · ${hit.journal} (${hit.year})", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                            if (hit.abstractText.isNotBlank()) Text(hit.abstractText.take(260), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            Button(onClick = { onEvaluatePaper(hit) }, shape = RoundedCornerShape(99.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.accentCoral)) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Copy & Evaluate in Work")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManuscriptStudioDialog(state: ManuscriptState, onUpdate: ((ManuscriptState) -> ManuscriptState) -> Unit, onGenerate: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalStarkPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgCard,
        title = { Text("Manuscript Studio — ${state.projectName}", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = state.journalStyle, onValueChange = { v -> onUpdate { it.copy(journalStyle = v) } }, label = { Text("Target Journal Style") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CheckLine("Abstract", state.includeAbstract) { c -> onUpdate { it.copy(includeAbstract = c) } }
                CheckLine("Methods (Cleaning + Stats)", state.includeMethods) { c -> onUpdate { it.copy(includeMethods = c) } }
                CheckLine("Results & 300-DPI Figures", state.includeResults) { c -> onUpdate { it.copy(includeResults = c) } }
                CheckLine("Discussion", state.includeDiscussion) { c -> onUpdate { it.copy(includeDiscussion = c) } }
                CheckLine("References", state.includeReferences) { c -> onUpdate { it.copy(includeReferences = c) } }
                if (state.contentMarkdown.isNotBlank()) Text(state.contentMarkdown.take(320), style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
            }
        },
        confirmButton = { Button(onClick = onGenerate, enabled = !state.isGenerating, colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText)) { Text("Generate Draft") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = palette.textSecondary) } },
    )
}

@Composable
private fun FinalizeZipDialog(state: FinalizeZipState, onEmail: (String) -> Unit, onSatisfied: (Boolean) -> Unit, onFinalize: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalStarkPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgCard,
        title = { Text("Finalize Project ZIP", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bundles cleaned datasets, 300-DPI PNG figures, manuscript report, and analysis summary into one ZIP stored in the app and emailed to you.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                OutlinedTextField(value = state.userEmail, onValueChange = onEmail, label = { Text("Your email for ZIP delivery") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CheckLine("I am satisfied with all results & figures", state.satisfiedConfirmed, onSatisfied)
                if (!state.resultZipName.isNullOrBlank()) Text("Created: ${state.resultZipName}\n${state.emailStatus.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen)
            }
        },
        confirmButton = { Button(onClick = onFinalize, enabled = !state.isFinalizing && state.satisfiedConfirmed, colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText)) { Text("Build ZIP & Send") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = palette.textSecondary) } },
    )
}

@Composable
private fun CheckLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}


@Composable
private fun PreLaunchApprovalScreen(
    autoConnectedCount: Int,
    onApprove: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Surface(color = palette.bgOuter, modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.bgCard,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StarkStarburstIcon(size = 40.dp)
                    Text(
                        text = "Auto-Connect Scientific Engines",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Before launching STARK BioGen, allow automatic silent connection for all open scientific APIs and on-device omics engines that do not require login. They remain hidden to keep your workspace calm.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.bgSheet,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("● No-Login Engines (Hidden)", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                                Text("$autoConnectedCount Auto", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("○ Optional Login Connectors", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                                Text("19 On Demand", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.ctaPillBg,
                            contentColor = palette.ctaPillText,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("Approve & Launch STARK BioGen")
                    }
                }
            }
        }
    }
}
