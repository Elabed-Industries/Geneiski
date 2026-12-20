package app.eddy.browser.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.R
import app.eddy.browser.biotech.BiogenStudioMode
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.data.database.AiChatSessionEntity
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.DocumentFormat
import app.eddy.browser.ui.theme.FormatBadge
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioBottomNavBar
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.ui.theme.StudioCircleIconButton
import app.eddy.browser.ui.theme.StudioDrawerButton
import app.eddy.browser.ui.theme.StudioTab
import app.eddy.browser.ui.theme.TintedIconTile
import app.eddy.browser.ui.theme.springPressScale
import app.eddy.browser.util.str
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class BentoTileSpec(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit,
)

private data class FormatTileSpec(
    val id: String,
    val label: String,
    val format: DocumentFormat,
    val onClick: () -> Unit,
)

/**
 * WPS Office Files Hub + Claude Artifacts Gallery fused into a single Layered Dark Studio screen.
 * Surfaces the signature 4x2 color-coded format grid, real local downloads, Room-persisted AI
 * Research Artifacts with preview cards, and Local Vault quick links.
 */
@Composable
fun StudioFilesScreen(vm: BrowserViewModel) {
    val studio = LocalStudioColors.current
    val downloads by vm.downloadItems.collectAsStateWithLifecycle(emptyList())
    val sessions by vm.biotechAgent.sessions.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var readerArtifact by remember { mutableStateOf<AiChatSessionEntity?>(null) }

    val formatTiles = remember(vm) {
        listOf(
            FormatTileSpec("fmt_docs", "Docs", DocumentFormat.WORD) { vm.screen = Screen.DOWNLOADS },
            FormatTileSpec("fmt_slides", "Slides", DocumentFormat.SLIDE) { vm.screen = Screen.DOWNLOADS },
            FormatTileSpec("fmt_sheets", "Runs", DocumentFormat.SHEET) { vm.openBiogenStudio(BiogenStudioMode.RUNS) },
            FormatTileSpec("fmt_pdf", "PDF", DocumentFormat.PDF) { vm.screen = Screen.DOWNLOADS },
            FormatTileSpec("fmt_images", "Images", DocumentFormat.IMAGE) { vm.screen = Screen.DOWNLOADS },
            FormatTileSpec("fmt_reports", "Reports", DocumentFormat.GENERIC) { vm.screen = Screen.BIOTECH_AGENT },
            FormatTileSpec("fmt_seq", "Seq Lab", DocumentFormat.SEQUENCE) { vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN) },
            FormatTileSpec("fmt_dl", "Downloads", DocumentFormat.ARCHIVE) { vm.screen = Screen.DOWNLOADS },
        )
    }

    val filteredArtifacts = remember(sessions, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) sessions else sessions.filter {
            it.title.lowercase().contains(q) || it.preview.lowercase().contains(q)
        }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }

    Surface(Modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar: Drawer + Search Pill + AI Shortcut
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
                    modifier = Modifier.testTag("files_open_drawer"),
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search files & artifacts…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = studio.elevatedPill,
                        focusedContainerColor = studio.elevatedPill,
                        unfocusedBorderColor = studio.hairlineBorder,
                        focusedBorderColor = studio.aiPurple,
                    ),
                    modifier = Modifier.weight(1f).testTag("files_search_input"),
                )
                StudioCircleIconButton(
                    icon = Icons.Rounded.AutoAwesome,
                    contentDescription = str(R.string.biotech_agent_title),
                    tint = studio.aiPurple,
                    onClick = { vm.screen = Screen.BIOTECH_AGENT },
                    modifier = Modifier.testTag("files_open_ai"),
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Dimens.gutter, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // WPS-style 4x2 Custom Format Badge Grid
                item {
                    StudioCard(
                        containerColor = studio.elevatedCard,
                        borderColor = studio.hairlineBorder,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().testTag("files_format_grid"),
                    ) {
                        Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            formatTiles.chunked(4).forEach { rowTiles ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    rowTiles.forEach { tile ->
                                        val interaction = remember { MutableInteractionSource() }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .springPressScale(interaction)
                                                .clickable(
                                                    interactionSource = interaction,
                                                    indication = androidx.compose.material3.ripple(bounded = true),
                                                    role = Role.Button,
                                                    onClick = tile.onClick,
                                                )
                                                .padding(vertical = 4.dp)
                                                .testTag(tile.id),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            FormatBadge(format = tile.format, size = 44.dp)
                                            Text(
                                                text = tile.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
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

                // Claude-style AI Artifacts Visual Preview Cards
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            str(R.string.studio_artifacts_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "${filteredArtifacts.size} saved",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = studio.aiPurple,
                        )
                    }
                }

                if (filteredArtifacts.isEmpty()) {
                    item {
                        StudioCard(
                            onClick = { vm.screen = Screen.BIOTECH_AGENT },
                            containerColor = studio.elevatedCard,
                            borderColor = studio.hairlineBorder,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TintedIconTile(
                                    icon = Icons.Rounded.Description,
                                    tint = studio.aiPurple,
                                    size = 44.dp,
                                    iconSize = 22.dp,
                                )
                                Text(
                                    "Generate a scientific dossier or omics report",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "AI research reports and multi-omics summaries appear here as readable artifacts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filteredArtifacts.take(6), key = { it.id }) { session ->
                        // Claude Screenshot 9 Artifact Preview Card
                        StudioCard(
                            onClick = { readerArtifact = session },
                            containerColor = studio.elevatedCard,
                            borderColor = studio.hairlineBorder,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth().testTag("artifact_card_${session.id}"),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Miniature document preview window
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = studio.obsidianBackground,
                                    border = BorderStroke(1.dp, studio.hairlineBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (session.preview.isNotBlank()) {
                                            Text(
                                                text = session.preview,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${session.omicsModality.ifBlank { "Docs" }} · ${dateFmt.format(Date(session.updatedAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = studio.aiPurpleSoft,
                                        border = BorderStroke(1.dp, studio.aiPurpleBorder),
                                    ) {
                                        Text(
                                            "Read",
                                            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studio.aiPurple,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Local Research Vault Section (WPS Storage & Vault list style)
                item {
                    Text(
                        "Local Research Vault",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }

                item {
                    StudioCard(
                        containerColor = studio.elevatedCard,
                        borderColor = studio.hairlineBorder,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            VaultRow(
                                title = "Downloaded Files",
                                subtitle = "${downloads.size} local files",
                                icon = Icons.Rounded.Download,
                                tint = Color(0xFF3B82F6),
                                onClick = { vm.screen = Screen.DOWNLOADS },
                                tag = "vault_downloads",
                            )
                            HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                            VaultRow(
                                title = "Bookmarks",
                                subtitle = "Saved papers & scientific portals",
                                icon = Icons.Rounded.Bookmark,
                                tint = studio.coralAccent,
                                onClick = { vm.screen = Screen.BOOKMARKS },
                                tag = "vault_bookmarks",
                            )
                            HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                            VaultRow(
                                title = "Browsing History",
                                subtitle = "Recent literature & pages",
                                icon = Icons.Rounded.History,
                                tint = Color(0xFF10B981),
                                onClick = { vm.screen = Screen.HISTORY },
                                tag = "vault_history",
                            )
                            HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                            VaultRow(
                                title = "Saved Passwords",
                                subtitle = "Android Keystore encrypted logins",
                                icon = Icons.Rounded.Key,
                                tint = studio.aiPurple,
                                onClick = { vm.screen = Screen.PASSWORDS },
                                tag = "vault_passwords",
                            )
                        }
                    }
                }
            }

            StudioBottomNavBar(
                activeTab = StudioTab.FILES,
                onSelect = vm::openStudioTab,
            )
        }
    }

    readerArtifact?.let { session ->
        ArtifactReaderSheet(
            title = session.title,
            subtitle = "${session.omicsModality.ifBlank { "Biotech Research Artifact" }} · ${session.messageCount} messages",
            bodyText = session.preview.ifBlank { "Open the full conversation in Biotech AI Agent to continue exploring this research report." },
            onDismiss = { readerArtifact = null },
            onCopy = { vm.copyText("${session.title}\n\n${session.preview}", str(R.string.copied)) },
            onOpenInAgent = {
                readerArtifact = null
                vm.biotechAgent.openSession(session.id)
                vm.screen = Screen.BIOTECH_AGENT
            },
        )
    }
}

/**
 * ChatGPT 2x4 Bento Workspace Grid + Claude Projects screen.
 * Gives 1-tap access to every research engine, stealth tool, and saved project/session.
 */
@Composable
fun StudioHubScreen(vm: BrowserViewModel) {
    val studio = LocalStudioColors.current
    val sessions by vm.biotechAgent.sessions.collectAsStateWithLifecycle()
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }

    val bentoTiles = remember(vm) {
        listOf(
            BentoTileSpec("bento_ai", "AI Copilot", Icons.Rounded.AutoAwesome, studio.aiPurple) {
                vm.screen = Screen.BIOTECH_AGENT
            },
            BentoTileSpec("bento_decide", "Sort & Decide", Icons.Rounded.Tune, Color(0xFFA855F7)) {
                vm.screen = Screen.DECISION_LAB
            },
            BentoTileSpec("bento_shield", "Ad & Privacy", Icons.Rounded.Shield, Color(0xFF10B981)) {
                vm.privacyShieldVisible = true
            },
            BentoTileSpec("bento_biogen", "BioGen 2.0", Icons.Rounded.Biotech, Color(0xFF14B8A6)) {
                vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN)
            },
            BentoTileSpec("bento_files", "Files & Artifacts", Icons.Rounded.Folder, Color(0xFF38BDF8)) {
                vm.screen = Screen.STUDIO_FILES
            },
            BentoTileSpec("bento_downloads", "Downloads", Icons.Rounded.Download, Color(0xFF22C55E)) {
                vm.screen = Screen.DOWNLOADS
            },
            BentoTileSpec("bento_bookmarks", "Bookmarks", Icons.Rounded.Bookmark, Color(0xFFF59E0B)) {
                vm.screen = Screen.BOOKMARKS
            },
            BentoTileSpec("bento_history", "History", Icons.Rounded.History, studio.coralAccent) {
                vm.screen = Screen.HISTORY
            },
        )
    }

    Surface(Modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                // Top bar (ChatGPT Screenshot 3 style)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StudioDrawerButton(
                        contentDescription = str(R.string.studio_open_drawer),
                        onClick = { vm.studioDrawerOpen = true },
                        modifier = Modifier.testTag("hub_open_drawer"),
                    )
                    Text(
                        str(R.string.studio_hub_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StudioCircleIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = str(R.string.settings),
                        onClick = {
                            vm.settingsStack.clear()
                            vm.screen = Screen.SETTINGS
                        },
                        modifier = Modifier.testTag("hub_settings_btn"),
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = Dimens.gutter, end = Dimens.gutter, top = 8.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "bento_runs") {
                        StudioCard(
                            onClick = { vm.openBiogenStudio(BiogenStudioMode.RUNS) },
                            containerColor = studio.elevatedCard,
                            borderColor = studio.hairlineBorder,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp)
                                .testTag("bento_runs"),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                TintedIconTile(
                                    icon = Icons.Rounded.Assessment,
                                    tint = Color(0xFF38BDF8),
                                    size = 42.dp,
                                    iconSize = 22.dp,
                                    cornerRadius = 12.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = str(R.string.biogen_runs_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = str(R.string.biogen_runs_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // 2x4 ChatGPT Bento Grid
                    items(bentoTiles.chunked(2)) { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { tile ->
                                StudioCard(
                                    onClick = tile.onClick,
                                    containerColor = studio.elevatedCard,
                                    borderColor = studio.hairlineBorder,
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 104.dp)
                                        .testTag(tile.id),
                                ) {
                                    Column(
                                        Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = tile.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(18.dp))
                                        TintedIconTile(
                                            icon = tile.icon,
                                            tint = tile.tint,
                                            size = 34.dp,
                                            iconSize = 18.dp,
                                            cornerRadius = 10.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Claude Screenshot 1 Projects / Sessions Section
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            str(R.string.studio_projects_section),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    item {
                        StudioCard(
                            containerColor = studio.elevatedCard,
                            borderColor = studio.hairlineBorder,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    "All Projects & Chats",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (sessions.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = studio.elevatedPill,
                                        border = BorderStroke(1.dp, studio.hairlineBorder),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "Start an AI mission or research chat. Your projects will show here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(18.dp),
                                        )
                                    }
                                } else {
                                    sessions.take(8).forEachIndexed { idx, session ->
                                        if (idx > 0) HorizontalDivider(color = studio.hairlineBorder)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable(role = Role.Button) {
                                                    vm.biotechAgent.openSession(session.id)
                                                    vm.screen = Screen.BIOTECH_AGENT
                                                }
                                                .padding(vertical = 8.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = studio.aiPurple,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Text(
                                                text = session.title,
                                                style = MaterialTheme.typography.bodyLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = dateFmt.format(Date(session.updatedAt)),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                StudioBottomNavBar(
                    activeTab = StudioTab.HUB,
                    onSelect = vm::openStudioTab,
                )
            }

            // Claude Screenshot 1 high-contrast floating "+ New project" pill FAB above bottom nav
            Surface(
                onClick = {
                    vm.biotechAgent.startNewSession()
                    vm.screen = Screen.BIOTECH_AGENT
                },
                shape = CircleShape,
                color = studio.highContrastCta,
                contentColor = studio.onHighContrastCta,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 78.dp)
                    .heightIn(min = 48.dp)
                    .testTag("hub_new_project_fab"),
            ) {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Text(
                        "New project",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TintedIconTile(
            icon = icon,
            tint = tint,
            size = 38.dp,
            iconSize = 20.dp,
            cornerRadius = 11.dp,
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Full-Screen Editorial Artifact Reader Sheet inspired by Claude Screenshot 6.
 * Renders scientific reports, dossiers, and pharmacology/omics notes with spacious typography,
 * section hierarchy, Copy, and Open in Chat actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtifactReaderSheet(
    title: String,
    subtitle: String,
    bodyText: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onOpenInAgent: (() -> Unit)? = null,
) {
    val studio = LocalStudioColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = studio.elevatedCard,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 12.dp),
        ) {
            // Editorial Reader Header (Claude Screenshot 6 style)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("artifact_reader_close"),
                ) {
                    Icon(Icons.Rounded.Close, str(R.string.close))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(48.dp).testTag("artifact_reader_copy"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, str(R.string.copy, title), Modifier.size(20.dp))
                }
                if (onOpenInAgent != null) {
                    IconButton(
                        onClick = onOpenInAgent,
                        modifier = Modifier.size(48.dp).testTag("artifact_reader_open_chat"),
                    ) {
                        Icon(Icons.Rounded.Share, str(R.string.biotech_agent_title), Modifier.size(20.dp), tint = studio.aiPurple)
                    }
                }
            }

            HorizontalDivider(color = studio.hairlineBorder)

            SelectionContainer {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 32.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    bodyText.lines().forEach { rawLine ->
                        val line = rawLine.trim()
                        when {
                            line.isEmpty() -> Spacer(Modifier.height(2.dp))
                            line.startsWith("### ") -> Text(
                                text = line.removePrefix("### "),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = studio.aiPurple,
                            )
                            line.startsWith("## ") || line.startsWith("# ") -> Text(
                                text = line.trimStart('#', ' '),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            else -> Text(
                                text = line,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                            )
                        }
                    }
                }
            }
        }
    }
}
