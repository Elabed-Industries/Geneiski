package app.eddy.browser.biotech

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.R
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.data.database.AiChatSessionEntity
import app.eddy.browser.home.ArtifactReaderSheet
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.DocumentFormat
import app.eddy.browser.ui.theme.FormatBadge
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioBottomNavBar
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.ui.theme.StudioDrawerButton
import app.eddy.browser.ui.theme.StudioPillCluster
import app.eddy.browser.ui.theme.StudioTab
import app.eddy.browser.ui.theme.TintedIconTile
import app.eddy.browser.ui.theme.springPressScale
import app.eddy.browser.util.UrlUtils
import app.eddy.browser.util.str
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private data class StarterMission(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val attachPage: Boolean = false,
    val deepResearch: Boolean = false,
    val pickDoc: Boolean = false,
)

private data class StudioCommandItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val format: DocumentFormat? = null,
    val icon: ImageVector? = null,
    val action: () -> Unit,
)

/**
 * Claude-inspired Agentic Biotech Copilot UI:
 * - Circular drawer trigger (`=`) + truncated conversation title + clustered pill actions
 * - Slate-blue user pills, minimal inline collapsible thinking traces, editorial response prose,
 *   and inline Artifact Cards that open the Full-Screen Artifact Reader
 * - Floating pill composer bar sitting cleanly above the 5-tab Studio bottom nav bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BiotechAgentScreen(vm: BrowserViewModel) {
    val studio = LocalStudioColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val agent = vm.biotechAgent
    val sessions by agent.sessions.collectAsStateWithLifecycle()
    val activeTab = vm.tabs.selected
    val hasWebPage = activeTab != null && UrlUtils.isWebUrl(activeTab.url)
    var input by remember { mutableStateOf("") }
    var attachPage by remember(activeTab?.url) { mutableStateOf(false) }
    val skillDraft = vm.pendingSkillDraft
    LaunchedEffect(skillDraft) {
        if (skillDraft != null) {
            input = skillDraft
            attachPage = false
            agent.deepResearchMode = false
            vm.consumeSkillDraft()
        }
    }
    var showSessionsSheet by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var readerMessage by remember { mutableStateOf<AgentMessage?>(null) }
    val listState = rememberLazyListState()

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                readUriAsAgentAttachment(context, uri)
                    .onSuccess { agent.addPendingAttachment(it) }
                    .onFailure { vm.snackbar(it.localizedMessage ?: "Could not attach document.") }
            }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                readUriAsAgentAttachment(context, uri, fallbackName = "image.png", fallbackMime = "image/png")
                    .onSuccess { agent.addPendingAttachment(it) }
                    .onFailure { vm.snackbar(it.localizedMessage ?: "Could not attach image.") }
            }
        }
    }

    val lastMsg = agent.messages.lastOrNull()
    LaunchedEffect(agent.messages.size, lastMsg?.text?.length, lastMsg?.reasoningText?.length) {
        if (agent.messages.isNotEmpty()) {
            listState.animateScrollToItem(agent.messages.lastIndex)
        }
    }

    // Suggestions are editable drafts. No provider is called until the user presses Send.
    val starterMissions = remember(hasWebPage, activeTab?.host) {
        buildList {
            add(StarterMission(
                title = "Help me plan an analysis",
                subtitle = "Choose a method based on your question and study design.",
                prompt = "Help me choose an analysis for my study. Ask me about my question, measurements, groups and replicates.",
                icon = Icons.Rounded.Assessment,
            ))
            add(StarterMission(
                title = "Explain my results",
                subtitle = "Get a clear explanation with limitations and next steps.",
                prompt = "Help me interpret these research results. Explain the effect, uncertainty and limitations in plain language: ",
                icon = Icons.Rounded.Science,
            ))
            add(StarterMission(
                title = "Find research papers",
                subtitle = "Search scientific literature when you send the request.",
                prompt = "Find peer-reviewed studies about the following topic and summarize the findings with verifiable references: ",
                icon = Icons.Rounded.Public,
            ))
            add(StarterMission(
                title = "Attach a file",
                subtitle = "Select a file, then ask a question about it.",
                prompt = "",
                icon = Icons.Rounded.AttachFile,
                pickDoc = true,
            ))
            if (hasWebPage && activeTab != null) {
                add(StarterMission(
                    title = "Explain this open page",
                    subtitle = "Include the selected page only when you send.",
                    prompt = "Summarize this page, distinguish evidence from claims, and explain what to check.",
                    icon = Icons.Rounded.Description,
                    attachPage = true,
                ))
            }
        }
    }

    fun prepareMission(mission: StarterMission) {
        if (mission.pickDoc) {
            docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/csv", "*/*"))
        } else {
            input = mission.prompt
            attachPage = mission.attachPage && hasWebPage
            agent.deepResearchMode = mission.deepResearch
            if (mission.deepResearch) agent.useGoogleSearch = true
        }
    }

    Surface(Modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
        ) {
            // Claude Screenshot 4 Top Bar: Circular Drawer (=) + Title + Right Pill Cluster
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioDrawerButton(
                    contentDescription = str(R.string.studio_open_drawer),
                    onClick = { vm.studioDrawerOpen = true },
                    modifier = Modifier.testTag("biotech_agent_back"),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = agent.currentSessionTitle.ifBlank { str(R.string.biotech_agent_title) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val statusSubtitle = when {
                        agent.activeStatus.isNotBlank() -> agent.activeStatus
                        agent.economy && !agent.deepResearchMode -> str(R.string.biotech_economy_mode_summary)
                        else -> str(R.string.biotech_full_mode_summary)
                    }
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (agent.activeStatus.isNotBlank()) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StudioPillCluster {
                    IconButton(
                        onClick = { showSessionsSheet = true },
                        modifier = Modifier.size(48.dp).testTag("biotech_agent_sessions"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (sessions.isNotEmpty()) {
                                    Badge(containerColor = studio.aiPurple, contentColor = Color.White) {
                                        Text(if (sessions.size > 99) "99+" else sessions.size.toString())
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.History, str(R.string.biotech_saved_sessions), Modifier.size(20.dp))
                        }
                    }
                    IconButton(
                        onClick = { agent.startNewSession() },
                        modifier = Modifier.size(48.dp).testTag("biotech_agent_new_chat"),
                    ) {
                        Icon(Icons.Rounded.EditNote, str(R.string.biotech_new_session), Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { showCommandPalette = true },
                        modifier = Modifier.size(48.dp).testTag("biotech_command_palette"),
                    ) {
                        Icon(Icons.Rounded.Search, str(R.string.studio_open_commands), Modifier.size(20.dp))
                    }
                }
            }

            // Active web page attachment chip
            AnimatedVisibility(visible = hasWebPage && activeTab != null) {
                if (activeTab != null) {
                    StudioCard(
                        onClick = { attachPage = !attachPage },
                        containerColor = if (attachPage) studio.aiPurpleSoft else studio.elevatedCard,
                        borderColor = if (attachPage) studio.aiPurpleBorder else studio.hairlineBorder,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.gutter, vertical = 4.dp)
                            .testTag("biotech_agent_page_context_toggle"),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = studio.elevatedPill,
                                border = BorderStroke(1.dp, studio.hairlineBorder),
                            ) {
                                Text(
                                    "PAGE",
                                    Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = if (attachPage) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = activeTab.title.ifBlank { activeTab.host },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (attachPage) "Attached" else "Tap to attach",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (attachPage) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Main Conversation Sheet Container (Claude elevated dark inner canvas)
            Surface(
                color = studio.recessedBar.copy(alpha = 0.55f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                border = BorderStroke(1.dp, studio.hairlineBorder.copy(alpha = 0.65f)),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (agent.messages.isEmpty()) {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = Dimens.gutter, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            HeroAgentDeck(
                                onOpenRuns = { vm.openBiogenStudio(BiogenStudioMode.RUNS) },
                                onOpenStark = { vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN) },
                                onOpenDecisionLab = { vm.screen = Screen.DECISION_LAB },
                            )
                        }
                        item {
                            Text(
                                str(R.string.guided_ai_draft_hint),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                            )
                        }
                        items(starterMissions) { mission ->
                            StudioCard(
                                onClick = {
                                    prepareMission(mission)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("biotech_mission_${mission.title.lowercase().replace(' ', '_')}"),
                            ) {
                                Row(
                                    Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    TintedIconTile(
                                        icon = mission.icon,
                                        tint = if (mission.attachPage) studio.coralAccent else studio.aiPurple,
                                        size = 40.dp,
                                        iconSize = 20.dp,
                                        cornerRadius = 12.dp,
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            mission.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            mission.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = Dimens.gutter, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(agent.messages, key = { it.id }) { msg ->
                            AgentMessageBubble(
                                message = msg,
                                sessionTitle = agent.currentSessionTitle,
                                onOpenCitation = { url -> vm.openInNewTab(url) },
                                onCopy = { vm.copyText(msg.text, str(R.string.copied)) },
                                onOpenArtifact = { readerMessage = msg },
                            )
                        }
                    }
                }
            }

            // Pending attachments + Research modes + Floating Pill Composer Bar
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(studio.recessedBar)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedVisibility(visible = agent.pendingAttachments.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(agent.pendingAttachments, key = { it.id }) { att ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = studio.elevatedCard,
                                border = BorderStroke(1.dp, studio.aiPurpleBorder),
                            ) {
                                Row(
                                    Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FormatBadge(
                                        format = DocumentFormat.fromFile(att.fileName, att.mimeType),
                                        size = 26.dp,
                                    )
                                    Column(Modifier.widthIn(max = 150.dp)) {
                                        Text(
                                            att.fileName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${(att.sizeBytes / 1024L).coerceAtLeast(1L)} KB",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { agent.removePendingAttachment(att.id) },
                                        modifier = Modifier.testTag("remove_attachment_${att.fileName}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = str(R.string.close, att.fileName),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item {
                        FilterChip(
                            selected = agent.economy && !agent.deepResearchMode,
                            enabled = !agent.isBusy,
                            onClick = { agent.economy = !agent.economy },
                            label = {
                                Text(if (agent.economy) str(R.string.biotech_economy_mode) else "Full")
                            },
                            leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = studio.elevatedCard,
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                selectedLeadingIconColor = studio.aiPurple,
                            ),
                            modifier = Modifier.testTag("biotech_toggle_economy"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = agent.useGoogleSearch,
                            onClick = { agent.useGoogleSearch = !agent.useGoogleSearch },
                            label = { Text(str(R.string.biotech_google_search)) },
                            leadingIcon = { Icon(Icons.Rounded.Public, null, Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = studio.aiPurpleSoft,
                                selectedLabelColor = studio.aiPurple,
                                selectedLeadingIconColor = studio.aiPurple,
                            ),
                            modifier = Modifier.testTag("biotech_toggle_google_search"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = agent.deepResearchMode,
                            onClick = {
                                agent.deepResearchMode = !agent.deepResearchMode
                                if (agent.deepResearchMode) agent.useGoogleSearch = true
                            },
                            label = { Text(str(R.string.biotech_deep_research)) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = studio.coralAccent.copy(alpha = 0.16f),
                                selectedLabelColor = studio.coralAccent,
                                selectedLeadingIconColor = studio.coralAccent,
                            ),
                            modifier = Modifier.testTag("biotech_toggle_deep_research"),
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/csv", "*/*")) },
                            label = { Text(str(R.string.biotech_attach_doc)) },
                            leadingIcon = { Icon(Icons.Rounded.AttachFile, null, Modifier.size(16.dp)) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = studio.elevatedCard),
                            modifier = Modifier.testTag("biotech_attach_doc"),
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            label = { Text(str(R.string.biotech_attach_image)) },
                            leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(16.dp)) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = studio.elevatedCard),
                            modifier = Modifier.testTag("biotech_attach_image"),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = studio.elevatedCard,
                    border = BorderStroke(
                        1.dp,
                        if (agent.deepResearchMode) studio.coralAccent.copy(alpha = 0.7f) else studio.hairlineBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { showCommandPalette = true },
                            modifier = Modifier.size(48.dp).testTag("biotech_composer_plus"),
                        ) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(studio.elevatedPill),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, str(R.string.studio_open_commands), Modifier.size(20.dp))
                            }
                        }

                        Box(
                            Modifier.weight(1f).padding(vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (input.isEmpty()) {
                                Text(
                                    text = if (agent.deepResearchMode) str(R.string.biotech_deep_research_placeholder) else str(R.string.studio_ask_ai_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = { input = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(studio.aiPurple),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if ((input.isNotBlank() || agent.pendingAttachments.isNotEmpty()) && !agent.isBusy) {
                                            val q = input
                                            input = ""
                                            agent.send(q, includeActivePage = attachPage && hasWebPage)
                                        }
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("biotech_agent_input"),
                            )
                        }

                        if (agent.isBusy) {
                            IconButton(
                                onClick = { agent.cancelActive() },
                                modifier = Modifier.size(48.dp).testTag("biotech_agent_stop"),
                            ) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Stop,
                                        str(R.string.stop),
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        } else {
                            val canSend = input.isNotBlank() || agent.pendingAttachments.isNotEmpty()
                            IconButton(
                                onClick = {
                                    if (canSend) {
                                        val q = input
                                        input = ""
                                        agent.send(q, includeActivePage = attachPage && hasWebPage)
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier.size(48.dp).testTag("biotech_agent_send"),
                            ) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (canSend) studio.highContrastCta else studio.elevatedPill),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        str(R.string.biotech_agent_send),
                                        tint = if (canSend) studio.onHighContrastCta else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            StudioBottomNavBar(
                activeTab = StudioTab.AGENT,
                onSelect = vm::openStudioTab,
            )
        }
    }

    readerMessage?.let { msg ->
        ArtifactReaderSheet(
            title = agent.currentSessionTitle.ifBlank { "Biotech Research Report" },
            subtitle = "${msg.modelLabel.ifBlank { "STARK BioGen Agent" }} · ${msg.streamedTokenCount} tokens",
            bodyText = msg.text,
            onDismiss = { readerMessage = null },
            onCopy = { vm.copyText(msg.text, str(R.string.copied)) },
        )
    }

    if (showSessionsSheet) {
        SavedSessionsSheet(
            sessions = sessions,
            currentSessionId = agent.currentSessionId,
            onDismiss = { showSessionsSheet = false },
            onSelect = { session ->
                agent.openSession(session.id)
                showSessionsSheet = false
            },
            onDelete = { session -> agent.deleteSession(session.id) },
            onNewSession = {
                agent.startNewSession()
                showSessionsSheet = false
            },
            onClearAll = {
                agent.clearAllSessions()
                showSessionsSheet = false
            },
        )
    }

    if (showCommandPalette) {
        val commands = remember(starterMissions, hasWebPage, activeTab?.url) {
            buildList {
                add(
                    StudioCommandItem(
                        id = "cmd_decision_lab",
                        title = "Sort, Score & Decide + SQL Database",
                        subtitle = "Weighted candidate ranking & live Room SQLite inspector",
                        badge = "SQL",
                        icon = Icons.Rounded.TableChart,
                        action = { vm.screen = Screen.DECISION_LAB },
                    ),
                )
                add(
                    StudioCommandItem(
                        id = "cmd_attach_doc",
                        title = "Analyze Document or Dataset",
                        subtitle = "Pick PDF, CSV, JSON, FASTA, VCF, or text for Gemini",
                        badge = "DOC",
                        icon = Icons.Rounded.AttachFile,
                        action = { docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "application/csv", "*/*")) },
                    ),
                )
                add(
                    StudioCommandItem(
                        id = "cmd_biogen_runs",
                        title = str(R.string.biogen_runs_title),
                        subtitle = str(R.string.biogen_runs_subtitle),
                        badge = "STATS",
                        icon = Icons.Rounded.Assessment,
                        action = { vm.openBiogenStudio(BiogenStudioMode.RUNS) },
                    ),
                )
                add(
                    StudioCommandItem(
                        id = "cmd_stark_biogen",
                        title = "STARK BioGen 2.0 Studio",
                        subtitle = "2D QSAR, Docking & Sequence Workspace",
                        badge = "STUDIO",
                        icon = Icons.Rounded.Biotech,
                        action = { vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN) },
                    ),
                )
                add(
                    StudioCommandItem(
                        id = "cmd_downloads",
                        title = "Downloads & Research Files",
                        subtitle = "PDF papers, datasets & format-coded documents",
                        badge = "FILES",
                        icon = Icons.Rounded.Download,
                        action = { vm.screen = Screen.DOWNLOADS },
                    ),
                )
                starterMissions.forEachIndexed { idx, m ->
                    add(
                        StudioCommandItem(
                            id = "cmd_mission_$idx",
                            title = m.title,
                            subtitle = m.subtitle,
                            badge = "AI",
                            icon = m.icon,
                            action = { prepareMission(m) },
                        ),
                    )
                }
            }
        }
        CommandPaletteSheet(
            commands = commands,
            onDismiss = { showCommandPalette = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommandPaletteSheet(
    commands: List<StudioCommandItem>,
    onDismiss: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, commands) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) commands
        else commands.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.badge.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = studio.elevatedCard,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.gutter)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                str(R.string.studio_command_palette),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(str(R.string.studio_command_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = studio.aiPurple) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = studio.elevatedPill,
                    focusedContainerColor = studio.elevatedPill,
                    unfocusedBorderColor = studio.hairlineBorder,
                    focusedBorderColor = studio.aiPurple,
                ),
                modifier = Modifier.fillMaxWidth().testTag("command_palette_search"),
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { cmd ->
                    StudioCard(
                        onClick = {
                            onDismiss()
                            cmd.action()
                        },
                        containerColor = studio.obsidianBackground,
                        borderColor = studio.hairlineBorder,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag(cmd.id),
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (cmd.format != null) {
                                FormatBadge(format = cmd.format, size = 36.dp)
                            } else {
                                TintedIconTile(
                                    icon = cmd.icon ?: Icons.Rounded.AutoAwesome,
                                    tint = if (cmd.badge == "AI") studio.aiPurple else studio.coralAccent,
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 10.dp,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(cmd.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(cmd.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Surface(
                                shape = CircleShape,
                                color = studio.elevatedPill,
                                border = BorderStroke(1.dp, studio.hairlineBorder),
                            ) {
                                Text(
                                    cmd.badge,
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedSessionsSheet(
    sessions: List<AiChatSessionEntity>,
    currentSessionId: String?,
    onDismiss: () -> Unit,
    onSelect: (AiChatSessionEntity) -> Unit,
    onDelete: (AiChatSessionEntity) -> Unit,
    onNewSession: () -> Unit,
    onClearAll: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = studio.elevatedCard,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.gutter)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    str(R.string.biotech_saved_sessions),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(
                        onClick = onNewSession,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("saved_sessions_new"),
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(str(R.string.biotech_new_session), style = MaterialTheme.typography.labelLarge)
                    }
                    if (sessions.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAll,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("saved_sessions_clear_all"),
                        ) {
                            Text(str(R.string.biotech_clear_all_sessions), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            HorizontalDivider(color = studio.hairlineBorder)

            if (sessions.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        str(R.string.biotech_no_saved_sessions),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sessions, key = { it.id }) { session ->
                        val active = session.id == currentSessionId
                        StudioCard(
                            onClick = { onSelect(session) },
                            containerColor = if (active) studio.aiPurpleSoft else studio.obsidianBackground,
                            borderColor = if (active) studio.aiPurpleBorder else studio.hairlineBorder,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().testTag("saved_session_${session.id}"),
                        ) {
                            Row(
                                Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            session.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (session.omicsModality.isNotBlank()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = studio.aiPurple.copy(alpha = 0.16f),
                                            ) {
                                                Text(
                                                    session.omicsModality,
                                                    Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = studio.aiPurple,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                    if (session.preview.isNotBlank()) {
                                        Text(
                                            session.preview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        "${session.messageCount} msgs · ${dateFormat.format(Date(session.updatedAt))}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(session) },
                                    modifier = Modifier.size(48.dp).testTag("delete_session_${session.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        str(R.string.biotech_delete_session),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun HeroAgentDeck(
    onOpenRuns: () -> Unit,
    onOpenStark: () -> Unit,
    onOpenDecisionLab: () -> Unit,
) {
    val studio = LocalStudioColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TintedIconTile(
                icon = Icons.Rounded.AutoAwesome,
                tint = studio.aiPurple,
                size = 44.dp,
                iconSize = 22.dp,
                cornerRadius = 14.dp,
                filled = true,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "STARK BioGen Agent",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Live reasoning · Multi-omics · Verified papers",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        StudioCard(
            onClick = onOpenRuns,
            containerColor = studio.aiPurpleSoft,
            borderColor = studio.aiPurpleBorder,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("hero_open_runs"),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TintedIconTile(
                    icon = Icons.Rounded.Assessment,
                    tint = studio.aiPurple,
                    size = 36.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        str(R.string.biogen_runs_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        str(R.string.biogen_runs_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PastelSpotlightCard(
                title = "BioGen 2.0",
                subtitle = "QSAR · Seq Lab",
                icon = Icons.Rounded.Biotech,
                bg = studio.heroIce,
                fg = studio.onHeroIce,
                border = studio.heroIceBorder,
                onClick = onOpenStark,
                modifier = Modifier.weight(1f).testTag("hero_open_stark_biogen"),
            )
            PastelSpotlightCard(
                title = "Sort & Decide",
                subtitle = "Weighted · SQL",
                icon = Icons.Rounded.Tune,
                bg = studio.heroBlush,
                fg = studio.onHeroBlush,
                border = studio.heroBlushBorder,
                onClick = onOpenDecisionLab,
                modifier = Modifier.weight(1f).testTag("hero_open_decision_lab"),
            )
        }
    }
}

@Composable
private fun PastelSpotlightCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    bg: Color,
    fg: Color,
    border: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(18.dp),
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, border),
        modifier = modifier.heightIn(min = 96.dp).springPressScale(interactionSource),
    ) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TintedIconTile(
                icon = icon,
                tint = fg,
                size = 30.dp,
                iconSize = 16.dp,
                cornerRadius = 9.dp,
            )
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AgentMessageBubble(
    message: AgentMessage,
    sessionTitle: String,
    onOpenCitation: (String) -> Unit,
    onCopy: () -> Unit,
    onOpenArtifact: () -> Unit,
) {
    val studio = LocalStudioColors.current
    if (message.isUser) {
        // Claude Screenshot 4 slate-blue pill user bubble
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = studio.userBubbleBlue,
                contentColor = studio.onUserBubbleBlue,
                modifier = Modifier.widthIn(max = 316.dp),
            ) {
                Text(
                    message.text,
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        return
    }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ReasoningResponseCard(
            reasoningText = message.reasoningText,
            responseText = message.text,
            isThinking = message.isThinking,
            isStreaming = message.isStreaming,
            thinkingDurationMs = message.thinkingDurationMs,
            streamedTokenCount = message.streamedTokenCount,
            modelLabel = message.modelLabel,
            steps = message.steps,
            error = message.error,
            onCopy = onCopy,
            artifactTitle = sessionTitle,
            onOpenArtifact = onOpenArtifact,
        )

        if (message.citations.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(message.citations, key = { it.url }) { cite ->
                    StudioCard(
                        onClick = { onOpenCitation(cite.url) },
                        containerColor = studio.elevatedCard,
                        borderColor = studio.hairlineBorder,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.widthIn(min = 176.dp, max = 250.dp),
                    ) {
                        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = studio.aiPurpleSoft,
                                    border = BorderStroke(1.dp, studio.aiPurpleBorder),
                                ) {
                                    Text(
                                        cite.badge,
                                        Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = studio.aiPurple,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = str(R.string.open_in_new_tab),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                cite.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (cite.subtitle.isNotBlank()) {
                                Text(
                                    cite.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
