package app.eddy.browser.biotech

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ProjectsOverviewScreen(
    ui: StarkUiState,
    onCreateProjectClick: () -> Unit,
    onSelectProjectDetail: (ProjectItem) -> Unit,
    onTogglePinProject: (String) -> Unit,
    onRenameProject: (projectId: String, name: String, domain: String, description: String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onCreateChatInProject: (String) -> Unit,
    onMoveChatToProject: (workId: String, projectId: String) -> Unit,
    onUnlinkChatFromProject: (workId: String) -> Unit,
    onRenameChat: (workId: String, title: String) -> Unit,
    onTogglePinChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenArtifact: (ArtifactItem) -> Unit,
    onShareArtifact: (ArtifactItem) -> Unit,
    onDeleteArtifact: (ArtifactItem) -> Unit,
    onGenerateManuscript: (ProjectItem, journalStyle: String) -> Unit,
    onOpenFinalizeZip: (ProjectItem) -> Unit,
    onUpdateFinalizeEmail: (String) -> Unit,
    onToggleFinalizeSatisfied: (Boolean) -> Unit,
    onExecuteFinalizeZip: () -> Unit,
    onCloseFinalizeZip: () -> Unit,
    onShareZipBundle: (localZipPath: String?, email: String, projectName: String) -> Unit,
) {
    var detailProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingProject by remember { mutableStateOf<ProjectItem?>(null) }
    var deletingProject by remember { mutableStateOf<ProjectItem?>(null) }

    val detailProject = remember(detailProjectId, ui.projects) {
        detailProjectId?.let { id -> ui.projects.firstOrNull { it.id == id } }
    }

    if (detailProject != null) {
        BackHandler { detailProjectId = null }
        ProjectDetailView(
            project = detailProject,
            ui = ui,
            onBack = { detailProjectId = null },
            onEditProject = { editingProject = detailProject },
            onOpenChat = onOpenChat,
            onCreateChat = { onCreateChatInProject(detailProject.id) },
            onMoveChatToProject = { workId -> onMoveChatToProject(workId, detailProject.id) },
            onUnlinkChatFromProject = onUnlinkChatFromProject,
            onRenameChat = onRenameChat,
            onTogglePinChat = onTogglePinChat,
            onDeleteChat = onDeleteChat,
            onOpenArtifact = onOpenArtifact,
            onShareArtifact = onShareArtifact,
            onDeleteArtifact = onDeleteArtifact,
            onGenerateManuscript = { style -> onGenerateManuscript(detailProject, style) },
            onOpenFinalizeZip = { onOpenFinalizeZip(detailProject) },
            onUpdateFinalizeEmail = onUpdateFinalizeEmail,
            onToggleFinalizeSatisfied = onToggleFinalizeSatisfied,
            onExecuteFinalizeZip = onExecuteFinalizeZip,
            onCloseFinalizeZip = onCloseFinalizeZip,
            onShareZipBundle = onShareZipBundle,
        )
    } else {
        ProjectListView(
            projects = ui.projects,
            workSessions = ui.workSessions,
            artifacts = ui.artifacts,
            onCreateProjectClick = onCreateProjectClick,
            onOpenProjectDetail = { proj ->
                onSelectProjectDetail(proj)
                detailProjectId = proj.id
            },
            onCreateChatInProject = onCreateChatInProject,
            onTogglePinProject = onTogglePinProject,
            onEditProject = { editingProject = it },
            onExportZip = onOpenFinalizeZip,
            onDeleteProject = { deletingProject = it },
        )
    }

    editingProject?.let { proj ->
        ProjectFormDialog(
            title = "Edit project",
            confirmLabel = "Save",
            initialName = proj.name,
            initialDomain = proj.domain,
            initialDescription = proj.description,
            onDismiss = { editingProject = null },
            onConfirm = { name, domain, desc ->
                onRenameProject(proj.id, name, domain, desc)
                editingProject = null
            },
        )
    }

    deletingProject?.let { proj ->
        val palette = LocalStarkPalette.current
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            containerColor = palette.bgSheet,
            title = { Text("Delete \"${proj.name}\"?", color = palette.textPrimary) },
            text = {
                Text(
                    "Chats and artifacts will stay in your workspace history, detached from this project.",
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (detailProjectId == proj.id) detailProjectId = null
                        onDeleteProject(proj.id)
                        deletingProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentCoral, contentColor = palette.ctaPillText),
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier.testTag("confirm_delete_project_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingProject = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun ProjectListView(
    projects: List<ProjectItem>,
    workSessions: List<WorkSession>,
    artifacts: List<ArtifactItem>,
    onCreateProjectClick: () -> Unit,
    onOpenProjectDetail: (ProjectItem) -> Unit,
    onCreateChatInProject: (String) -> Unit,
    onTogglePinProject: (String) -> Unit,
    onEditProject: (ProjectItem) -> Unit,
    onExportZip: (ProjectItem) -> Unit,
    onDeleteProject: (ProjectItem) -> Unit,
) {
    val palette = LocalStarkPalette.current

    if (projects.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgSheet)
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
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
                Text(
                    "Group related chats, datasets, figures, manuscripts, and ZIP exports in one project.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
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
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create project", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgSheet),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "projects_header_actions") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${projects.size} project${if (projects.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textSecondary,
                    )
                    OutlinedButton(
                        onClick = onCreateProjectClick,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("create_project_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New project", color = palette.textPrimary)
                    }
                }
            }

            items(projects, key = { it.id }) { proj ->
                val chatCount = workSessions.count { it.projectId == proj.id }
                val artifactCount = artifacts.count { it.projectId == proj.id }
                var menuOpen by remember { mutableStateOf(false) }

                Surface(
                    onClick = { onOpenProjectDetail(proj) },
                    shape = RoundedCornerShape(18.dp),
                    color = palette.bgCard,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .testTag("project_card_${proj.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.bgSheet)
                                .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (proj.pinned) Icons.Rounded.PushPin else Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = if (proj.pinned) palette.accentCoral else palette.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    proj.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (proj.domain.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(palette.bgSheet)
                                            .border(0.6.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(proj.domain, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                    }
                                }
                            }
                            if (proj.description.isNotBlank()) {
                                Text(
                                    proj.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "$chatCount chat${if (chatCount == 1) "" else "s"} · $artifactCount artifact${if (artifactCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                )
                                if (!proj.lastZipName.isNullOrBlank()) {
                                    Text(
                                        "· ZIP ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentGreen,
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag("project_menu_${proj.id}"),
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Project options", tint = palette.textMuted)
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Open workspace", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                                    onClick = { menuOpen = false; onOpenProjectDetail(proj) },
                                )
                                DropdownMenuItem(
                                    text = { Text("New chat in project", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Add, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                                    onClick = { menuOpen = false; onCreateChatInProject(proj.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (proj.pinned) "Unpin" else "Pin", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = palette.accentCoral, modifier = Modifier.size(18.dp)) },
                                    onClick = { menuOpen = false; onTogglePinProject(proj.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Rename / edit", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                                    onClick = { menuOpen = false; onEditProject(proj) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export ZIP", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Outlined.Archive, null, tint = palette.accentBlue, modifier = Modifier.size(18.dp)) },
                                    onClick = { menuOpen = false; onOpenProjectDetail(proj); onExportZip(proj) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = palette.accentCoral) },
                                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = palette.accentCoral, modifier = Modifier.size(18.dp)) },
                                    onClick = { menuOpen = false; onDeleteProject(proj) },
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
private fun ProjectDetailView(
    project: ProjectItem,
    ui: StarkUiState,
    onBack: () -> Unit,
    onEditProject: () -> Unit,
    onOpenChat: (String) -> Unit,
    onCreateChat: () -> Unit,
    onMoveChatToProject: (String) -> Unit,
    onUnlinkChatFromProject: (String) -> Unit,
    onRenameChat: (String, String) -> Unit,
    onTogglePinChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenArtifact: (ArtifactItem) -> Unit,
    onShareArtifact: (ArtifactItem) -> Unit,
    onDeleteArtifact: (ArtifactItem) -> Unit,
    onGenerateManuscript: (String) -> Unit,
    onOpenFinalizeZip: () -> Unit,
    onUpdateFinalizeEmail: (String) -> Unit,
    onToggleFinalizeSatisfied: (Boolean) -> Unit,
    onExecuteFinalizeZip: () -> Unit,
    onCloseFinalizeZip: () -> Unit,
    onShareZipBundle: (localZipPath: String?, email: String, projectName: String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    var activeTab by rememberSaveable(project.id) { mutableStateOf("chats") } // chats | artifacts | export
    var showAddExistingChat by remember { mutableStateOf(false) }
    var renamingChat by remember { mutableStateOf<WorkSession?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var selectedJournalStyle by rememberSaveable { mutableStateOf(ui.manuscript.journalStyle.ifBlank { "Nature Biotechnology" }) }

    val projectChats = remember(ui.workSessions, project.id) {
        ui.workSessions.filter { it.projectId == project.id }
    }
    val unlinkedChats = remember(ui.workSessions) {
        ui.workSessions.filter { it.projectId == null && it.messages.isNotEmpty() }
    }
    val projectArtifacts = remember(ui.artifacts, project.id) {
        ui.artifacts.filter { it.projectId == project.id }
    }
    val projectJobs = remember(ui.jobExecutions, project.id) {
        ui.jobExecutions.filter { it.projectId == project.id }
    }

    if (showAddExistingChat) {
        AlertDialog(
            onDismissRequest = { showAddExistingChat = false },
            containerColor = palette.bgSheet,
            title = { Text("Add chat to ${project.name}", color = palette.textPrimary) },
            text = {
                if (unlinkedChats.isEmpty()) {
                    Text("No unlinked chats with messages are available.", color = palette.textSecondary)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(240.dp)) {
                        items(unlinkedChats, key = { it.id }) { session ->
                            Surface(
                                onClick = {
                                    onMoveChatToProject(session.id)
                                    showAddExistingChat = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.bgCard,
                                border = BorderStroke(0.8.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(session.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${session.messages.size} message(s)", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddExistingChat = false }) {
                    Text("Close", color = palette.textPrimary)
                }
            },
        )
    }

    renamingChat?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingChat = null },
            containerColor = palette.bgSheet,
            title = { Text("Rename chat", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("project_rename_chat_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameDraft.isNotBlank()) onRenameChat(target.id, renameDraft.trim())
                        renamingChat = null
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingChat = null }) { Text("Cancel", color = palette.textSecondary) }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgSheet),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Detail header
        Row(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("project_detail_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to projects", tint = palette.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    project.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        if (project.domain.isNotBlank()) append(project.domain)
                        if (project.description.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(project.description)
                        }
                    }.ifBlank { "${projectChats.size} chats · ${projectArtifacts.size} artifacts" },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onEditProject,
                modifier = Modifier.testTag("project_detail_edit_button"),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit project", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
            }
        }

        // Section segmented tabs
        Row(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(palette.bgCard)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                "chats" to "Chats (${projectChats.size})",
                "artifacts" to "Artifacts (${projectArtifacts.size})",
                "export" to "Export",
            ).forEach { (id, label) ->
                val selected = activeTab == id
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (selected) palette.bgSheet else Color.Transparent)
                        .then(if (selected) Modifier.border(0.6.dp, palette.borderSubtle, RoundedCornerShape(99.dp)) else Modifier)
                        .clickable { activeTab = id }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("project_tab_$id"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        when (activeTab) {
            "chats" -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "project_chats_actions") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onCreateChat,
                                shape = RoundedCornerShape(99.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("project_new_chat_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New chat")
                            }
                            if (unlinkedChats.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showAddExistingChat = true },
                                    shape = RoundedCornerShape(99.dp),
                                    border = BorderStroke(1.dp, palette.borderSubtle),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("project_link_chat_button"),
                                ) {
                                    Text("Add existing", color = palette.textPrimary)
                                }
                            }
                        }
                    }

                    if (projectChats.isEmpty()) {
                        item(key = "project_chats_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(32.dp))
                                    Text("No chats in this project yet", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    Text("Start a new chat or attach an existing session to keep figures and artifacts linked.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                    } else {
                        items(projectChats, key = { it.id }) { session ->
                            var chatMenu by remember { mutableStateOf(false) }
                            Surface(
                                onClick = { onOpenChat(session.id) },
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth().testTag("project_chat_row_${session.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        if (session.pinned) Icons.Rounded.PushPin else Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = if (session.pinned) palette.accentCoral else palette.textSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(session.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val lastMsg = session.messages.lastOrNull()?.content?.replace("\n", " ")?.take(72)
                                        Text(
                                            if (lastMsg.isNullOrBlank()) "Empty chat" else "${session.messages.size} msg(s) · $lastMsg",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { chatMenu = true }) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Chat actions", tint = palette.textMuted)
                                        }
                                        DropdownMenu(
                                            expanded = chatMenu,
                                            onDismissRequest = { chatMenu = false },
                                            containerColor = palette.bgCard,
                                            border = BorderStroke(1.dp, palette.borderSubtle),
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Rename", color = palette.textPrimary) },
                                                onClick = { chatMenu = false; renameDraft = session.title; renamingChat = session },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(if (session.pinned) "Unpin" else "Pin", color = palette.textPrimary) },
                                                onClick = { chatMenu = false; onTogglePinChat(session.id) },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Remove from project", color = palette.textPrimary) },
                                                onClick = { chatMenu = false; onUnlinkChatFromProject(session.id) },
                                            )
                                            if (ui.workSessions.size > 1) {
                                                DropdownMenuItem(
                                                    text = { Text("Delete chat", color = palette.accentCoral) },
                                                    onClick = { chatMenu = false; onDeleteChat(session.id) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "artifacts" -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (projectArtifacts.isEmpty()) {
                        item(key = "project_artifacts_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(32.dp))
                                    Text("No artifacts in this project", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    Text("Cleaned CSVs, 300 DPI figures, Python reports, manuscripts, and ZIP exports saved inside project chats appear here.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                    } else {
                        items(projectArtifacts, key = { it.id }) { artifact ->
                            Surface(
                                onClick = { onOpenArtifact(artifact) },
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth().testTag("project_artifact_${artifact.id}"),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(palette.bgSheet)
                                                .border(0.6.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(artifact.category, style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                                        }
                                        Text(
                                            artifact.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (artifact.subtitle.isNotBlank()) {
                                        Text(artifact.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(
                                            onClick = { onOpenArtifact(artifact) },
                                            shape = RoundedCornerShape(99.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("Open", color = palette.textPrimary)
                                        }
                                        OutlinedButton(
                                            onClick = { onShareArtifact(artifact) },
                                            shape = RoundedCornerShape(99.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Outlined.Share, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Share", color = palette.textPrimary)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(onClick = { onDeleteArtifact(artifact) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${artifact.title}", tint = palette.accentCoral)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val finalizeActiveForThis = ui.finalizeZip.isOpen && ui.finalizeZip.projectId == project.id
                val zipReadyForThis = ui.finalizeZip.resultZipName != null && ui.finalizeZip.projectId == project.id
                LazyColumn(
                    modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Manuscript generator card
                    item(key = "export_manuscript_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.bgCard,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Manuscript draft", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                Text(
                                    "Compile assistant findings and figures from ${projectChats.size} project chat(s) into a structured Markdown manuscript.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf("Nature Biotechnology", "Bioinformatics", "PLOS ONE")) { style ->
                                        val selected = selectedJournalStyle == style
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(if (selected) palette.ctaPillBg else palette.bgSheet)
                                                .border(0.8.dp, if (selected) palette.ctaPillBg else palette.borderSubtle, RoundedCornerShape(99.dp))
                                                .clickable { selectedJournalStyle = style }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                style,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) palette.ctaPillText else palette.textPrimary,
                                            )
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onGenerateManuscript(selectedJournalStyle) },
                                    enabled = !ui.manuscript.isGenerating,
                                    shape = RoundedCornerShape(99.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("project_generate_manuscript_button"),
                                ) {
                                    if (ui.manuscript.isGenerating) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.ctaPillText)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Generating…")
                                    } else {
                                        Text("Generate Manuscript")
                                    }
                                }
                            }
                        }
                    }

                    // ZIP archive card
                    item(key = "export_zip_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.bgCard,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.Archive, contentDescription = null, tint = palette.accentBlue, modifier = Modifier.size(20.dp))
                                    Text("Project ZIP bundle", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                }
                                Text(
                                    "Packages ${projectChats.size} chat transcript(s), ${projectArtifacts.size} artifact(s), and ${projectJobs.size} run log(s) into a portable on-device ZIP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )

                                if (!finalizeActiveForThis) {
                                    Button(
                                        onClick = onOpenFinalizeZip,
                                        shape = RoundedCornerShape(99.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("project_start_zip_button"),
                                    ) {
                                        Text("Prepare ZIP Export")
                                    }
                                } else {
                                    HorizontalDivider(color = palette.borderSubtle)
                                    OutlinedTextField(
                                        value = ui.finalizeZip.userEmail,
                                        onValueChange = onUpdateFinalizeEmail,
                                        label = { Text("Recipient email (optional)") },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = palette.textPrimary,
                                            unfocusedBorderColor = palette.borderSubtle,
                                            focusedTextColor = palette.textPrimary,
                                            unfocusedTextColor = palette.textPrimary,
                                        ),
                                        modifier = Modifier.fillMaxWidth().testTag("project_zip_email_input"),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable { onToggleFinalizeSatisfied(!ui.finalizeZip.satisfiedConfirmed) },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = ui.finalizeZip.satisfiedConfirmed,
                                            onCheckedChange = onToggleFinalizeSatisfied,
                                        )
                                        Text(
                                            "Include project files, transcripts, and reports locally",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textPrimary,
                                        )
                                    }
                                    if (ui.finalizeZip.isFinalizing) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onExecuteFinalizeZip,
                                            enabled = !ui.finalizeZip.isFinalizing && ui.finalizeZip.satisfiedConfirmed,
                                            shape = RoundedCornerShape(99.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("project_confirm_zip_button"),
                                        ) {
                                            Text("Create ZIP")
                                        }
                                        TextButton(
                                            onClick = onCloseFinalizeZip,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("Cancel", color = palette.textSecondary)
                                        }
                                    }
                                }

                                if (zipReadyForThis) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.bgSheet)
                                            .border(0.8.dp, palette.accentGreen, RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.accentGreen, modifier = Modifier.size(18.dp))
                                        Text(
                                            ui.finalizeZip.resultZipName.orEmpty(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.textPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Button(
                                            onClick = {
                                                onShareZipBundle(
                                                    ui.finalizeZip.localZipPath,
                                                    ui.finalizeZip.userEmail,
                                                    ui.finalizeZip.projectName,
                                                )
                                            },
                                            shape = RoundedCornerShape(99.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("project_share_zip_button"),
                                        ) {
                                            Text("Share ZIP")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectFormDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    initialDomain: String = "",
    initialDescription: String = "",
    onDismiss: () -> Unit,
    onConfirm: (name: String, domain: String, description: String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    var name by remember { mutableStateOf(initialName) }
    var domain by remember { mutableStateOf(initialDomain) }
    var description by remember { mutableStateOf(initialDescription) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.textPrimary,
        unfocusedBorderColor = palette.borderSubtle,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        cursorColor = palette.textPrimary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSheet,
        title = { Text(title, color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Project name") },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_name_input"),
                )
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    singleLine = true,
                    label = { Text("Domain (optional)") },
                    placeholder = { Text("e.g., Genomics, Drug Discovery", color = palette.textMuted) },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_domain_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    maxLines = 3,
                    label = { Text("Description (optional)") },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_desc_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim(), domain.trim(), description.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier.testTag("confirm_create_project_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        },
    )
}
