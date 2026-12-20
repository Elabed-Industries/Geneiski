package app.eddy.browser.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.R
import app.eddy.browser.biotech.BiogenStudioMode
import app.eddy.browser.biotech.ScientificAllowlist
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.data.database.AiChatSessionEntity
import app.eddy.browser.data.database.DownloadEntity
import app.eddy.browser.data.database.SiteVisit
import app.eddy.browser.data.models.HomeDensity
import app.eddy.browser.data.models.Settings
import app.eddy.browser.data.models.Shortcut
import app.eddy.browser.ui.animation.entrance
import app.eddy.browser.ui.components.SiteIcon
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.DocumentFormat
import app.eddy.browser.ui.theme.FormatBadge
import app.eddy.browser.ui.theme.LocalReducedMotion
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
import java.util.UUID

private enum class HomeSectionTab(val label: String, val tag: String) {
    RECENT("Recent", "home_tab_recent"),
    SESSIONS("AI Chats", "home_tab_sessions"),
    SHORTCUTS("Shortcuts", "home_tab_shortcuts"),
    PORTALS("Portals", "home_tab_portals"),
}

/**
 * Rebuilt Layered Dark Studio Home Dashboard fusing WPS Office speed, Notion workspace clarity,
 * and Claude/ChatGPT obsidian depth:
 * - Top bar: Drawer (`=`) + pill Search/URL bar + Tabs count + Menu
 * - Soft pastel hero carousel (Blush, Lavender, Ice) spotlighting AI Agent, BioGen 2.0, and Research Runs
 * - Quick-tool pill strip (Sort & Decide, Ad Shield, Research Runs, Downloads, Scientific Portals)
 * - Clean underline-segmented tabs (`Recent`, `AI Chats`, `Shortcuts`, `Portals`)
 * - Warm Coral circular `+` Quick-Create FAB + 4-tab Studio bottom navigation bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: BrowserViewModel,
    settings: Settings,
    incognito: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val studio = LocalStudioColors.current
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    var selectedSection by remember { mutableIntStateOf(0) }
    var showCreateSheet by remember { mutableStateOf(false) }
    val compact = settings.homeDensity == HomeDensity.COMPACT

    if (incognito) {
        IncognitoHomeLayout(vm, settings, contentPadding, compact, modifier)
        return
    }

    if (!vm.advancedHome) {
        SimpleHomeScreen(vm, settings, modifier)
        return
    }

    val downloads by vm.downloadItems.collectAsStateWithLifecycle(emptyList())
    val sessions by vm.biotechAgent.sessions.collectAsStateWithLifecycle()
    val recentSites by remember { vm.history.recentSites(8) }.collectAsStateWithLifecycle(emptyList())
    val tabCount = vm.tabs.tabs.count { !it.incognito }

    Surface(modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                // Top Studio Search & Navigation Row (WPS Screenshot 10 + ChatGPT Drawer)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StudioDrawerButton(
                        contentDescription = str(R.string.studio_open_drawer),
                        onClick = { vm.studioDrawerOpen = true },
                        modifier = Modifier.testTag("home_open_drawer"),
                    )
                    HomeCompactSearchBar(
                        settings = settings,
                        onClick = vm::startEditing,
                        onPickEngine = { id -> vm.launchSettings { it.copy(searchEngineId = id) } },
                        modifier = Modifier.weight(1f),
                    )
                    val shieldOn = settings.adBlock || settings.trackerProtection
                    StudioCircleIconButton(
                        icon = Icons.Rounded.Shield,
                        contentDescription = str(R.string.privacy_shield_title),
                        tint = if (shieldOn) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { vm.privacyShieldVisible = true },
                        modifier = Modifier.testTag("home_privacy_shield_btn"),
                    )
                    StudioTabCountButton(
                        count = tabCount,
                        onClick = vm::openTabSwitcher,
                        modifier = Modifier.testTag("home_tabs_btn"),
                    )
                    StudioCircleIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = str(R.string.menu),
                        onClick = { vm.menuVisible = true },
                        modifier = Modifier.testTag("home_menu_btn"),
                    )
                }

                // Scrollable Studio Dashboard Body
                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val columns = settings.homeColumns.takeIf { it > 0 } ?: if (maxWidth >= 600.dp) 6 else 4
                    Column(
                        modifier = Modifier
                            .widthIn(max = Dimens.screenMaxWidth)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Keep the original dashboard accessible, without making it the default.
                        androidx.compose.material3.TextButton(
                            onClick = { vm.advancedHome = false },
                            modifier = Modifier.padding(horizontal = Dimens.gutter).testTag("home_simple_mode"),
                        ) { Text(str(R.string.simple_home_return)) }
                        Spacer(Modifier.height(2.dp))

                        // 1. WPS-Style Horizontal Soft Pastel Hero Cards (Blush, Ice, Lavender)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Dimens.gutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().entrance(0),
                        ) {
                            item(key = "hero_agent") {
                                PastelHeroCarouselCard(
                                    title = str(R.string.biotech_agent_title),
                                    subtitle = str(R.string.biotech_home_agent_desc),
                                    icon = Icons.Rounded.AutoAwesome,
                                    bg = studio.heroBlush,
                                    fg = studio.onHeroBlush,
                                    border = studio.heroBlushBorder,
                                    iconColor = studio.coralAccent,
                                    onClick = { vm.screen = Screen.BIOTECH_AGENT },
                                    modifier = Modifier.testTag("home_biotech_agent_card"),
                                )
                            }
                            item(key = "hero_studio") {
                                PastelHeroCarouselCard(
                                    title = str(R.string.biogen_studio_short),
                                    subtitle = str(R.string.biotech_home_studio_desc),
                                    icon = Icons.Rounded.Biotech,
                                    bg = studio.heroLavender,
                                    fg = studio.onHeroLavender,
                                    border = studio.heroLavenderBorder,
                                    iconColor = Color(0xFF7C3AED),
                                    onClick = { vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN) },
                                    modifier = Modifier.testTag("home_biogen_studio_card"),
                                )
                            }
                            item(key = "hero_runs") {
                                PastelHeroCarouselCard(
                                    title = str(R.string.biogen_runs_title),
                                    subtitle = str(R.string.biogen_runs_subtitle),
                                    icon = Icons.Rounded.Assessment,
                                    bg = studio.heroIce,
                                    fg = studio.onHeroIce,
                                    border = studio.heroIceBorder,
                                    iconColor = Color(0xFF0284C7),
                                    onClick = { vm.openBiogenStudio(BiogenStudioMode.RUNS) },
                                    modifier = Modifier.testTag("home_biogen_runs"),
                                )
                            }
                        }

                        // 2. Quick Tool Pill Strip (WPS Screenshot 10 charcoal chips with vibrant mini icons)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Dimens.gutter),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().entrance(1).testTag("home_scientific_portals_row"),
                        ) {
                            item(key = "pill_decide_sql") {
                                QuickToolPill(
                                    label = "Sort & Decide",
                                    icon = Icons.Rounded.Tune,
                                    tint = studio.aiPurple,
                                    onClick = { vm.screen = Screen.DECISION_LAB },
                                    modifier = Modifier.testTag("home_decide_sql_chip"),
                                )
                            }
                            item(key = "pill_ad_shield") {
                                QuickToolPill(
                                    label = if (settings.adBlock || settings.trackerProtection) "Ad Shield On" else "Ad Shield Off",
                                    icon = Icons.Rounded.Shield,
                                    tint = if (settings.adBlock || settings.trackerProtection) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                                    onClick = { vm.privacyShieldVisible = true },
                                    modifier = Modifier.testTag("home_ad_shield_chip"),
                                )
                            }
                            item(key = "pill_runs") {
                                QuickToolPill(
                                    label = str(R.string.biogen_runs_title),
                                    icon = Icons.Rounded.Assessment,
                                    tint = Color(0xFF38BDF8),
                                    onClick = { vm.openBiogenStudio(BiogenStudioMode.RUNS) },
                                    modifier = Modifier.testTag("home_runs_chip"),
                                )
                            }
                            item(key = "pill_downloads") {
                                QuickToolPill(
                                    label = "Downloads",
                                    icon = Icons.Rounded.Download,
                                    tint = Color(0xFF34D399),
                                    onClick = { vm.screen = Screen.DOWNLOADS },
                                    modifier = Modifier.testTag("home_downloads_chip"),
                                )
                            }
                            items(ScientificAllowlist.PORTALS.take(5), key = { it.id }) { portal ->
                                QuickToolPill(
                                    label = portal.name,
                                    badge = portal.shortBadge,
                                    tint = studio.aiPurple,
                                    onClick = { vm.navigate(portal.url) },
                                    modifier = Modifier.testTag("portal_${portal.id}"),
                                )
                            }
                        }

                        // 3. WPS-Style Segmented Underline Tab Row (Recent | AI Chats | Shortcuts | Portals)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.gutter),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HomeSectionTab.entries.forEachIndexed { idx, tab ->
                                val active = selectedSection == idx
                                Column(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            role = Role.Tab,
                                            onClick = { selectedSection = idx },
                                        )
                                        .padding(vertical = 8.dp)
                                        .testTag(tab.tag),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Box(
                                        Modifier
                                            .size(width = 24.dp, height = 3.dp)
                                            .clip(CircleShape)
                                            .background(if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent),
                                    )
                                }
                            }
                        }

                        // 4. Active Section Content
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.gutter),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (HomeSectionTab.entries[selectedSection]) {
                                HomeSectionTab.RECENT -> HomeRecentFeed(
                                    downloads = downloads,
                                    recentSites = recentSites,
                                    sessions = sessions,
                                    onOpenDownload = { d ->
                                        if (d.contentUri.isNotBlank()) vm.openFile(d.contentUri, d.mimeType, d.fileName)
                                        else vm.screen = Screen.DOWNLOADS
                                    },
                                    onOpenSite = { vm.navigate(it.url) },
                                    onOpenSession = {
                                        vm.biotechAgent.openSession(it.id)
                                        vm.screen = Screen.BIOTECH_AGENT
                                    },
                                    onStartAgent = { vm.screen = Screen.BIOTECH_AGENT },
                                )

                                HomeSectionTab.SESSIONS -> HomeSessionsFeed(
                                    sessions = sessions,
                                    onOpenSession = {
                                        vm.biotechAgent.openSession(it.id)
                                        vm.screen = Screen.BIOTECH_AGENT
                                    },
                                    onStartNew = {
                                        vm.biotechAgent.startNewSession()
                                        vm.screen = Screen.BIOTECH_AGENT
                                    },
                                )

                                HomeSectionTab.SHORTCUTS -> ShortcutGrid(
                                    shortcuts = settings.shortcuts,
                                    style = settings.shortcutStyle,
                                    columns = columns,
                                    tileSize = if (compact) Dimens.shortcutSizeCompact else Dimens.shortcutSize,
                                    onOpen = { vm.navigate(it.url) },
                                    onEdit = { editing = it },
                                    onRemove = { s -> vm.launchSettings { it.copy(shortcuts = it.shortcuts.filterNot { x -> x.id == s.id }) } },
                                    onReorder = { list -> vm.launchSettings { it.copy(shortcuts = list) } },
                                    onAdd = { editing = Shortcut(UUID.randomUUID().toString(), "", "https://", settings.shortcuts.size, settings.shortcuts.size) },
                                    onHide = {
                                        vm.launchSettings { it.copy(homeShowShortcuts = false) }
                                        vm.snackbar(str(R.string.shortcuts_hidden_show_them_again_in_sett), str(R.string.undo)) {
                                            vm.launchSettings { it.copy(homeShowShortcuts = true) }
                                        }
                                    },
                                )

                                HomeSectionTab.PORTALS -> HomePortalsFeed(
                                    scientificFocusMode = settings.scientificFocusMode,
                                    onOpenPortal = { vm.navigate(it) },
                                )
                            }
                        }
                    }
                }

                // 5. Persistent 5-Tab Studio Bottom Nav Bar
                StudioBottomNavBar(
                    activeTab = StudioTab.HOME,
                    onSelect = vm::openStudioTab,
                )
            }

            // Warm Coral Circular '+' FAB (WPS Screenshot 10 signature creation anchor)
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                shape = CircleShape,
                containerColor = studio.coralAccent,
                contentColor = studio.onCoralAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 78.dp)
                    .size(56.dp)
                    .testTag("home_coral_fab"),
            ) {
                Icon(Icons.Rounded.Add, str(R.string.studio_new_action), Modifier.size(28.dp))
            }
        }
    }

    if (showCreateSheet) {
        HomeQuickCreateSheet(
            onDismiss = { showCreateSheet = false },
            onNewAiChat = {
                showCreateSheet = false
                vm.biotechAgent.startNewSession()
                vm.screen = Screen.BIOTECH_AGENT
            },
            onOpenRuns = {
                showCreateSheet = false
                vm.openBiogenStudio(BiogenStudioMode.RUNS)
            },
            onOpenStudio = {
                showCreateSheet = false
                vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN)
            },
            onOpenSearch = {
                showCreateSheet = false
                vm.startEditing()
            },
        )
    }

    editing?.let { shortcut ->
        ShortcutEditor(
            initial = shortcut,
            isNew = settings.shortcuts.none { it.id == shortcut.id },
            onDismiss = { editing = null },
            onSave = { saved ->
                vm.launchSettings { s ->
                    val exists = s.shortcuts.any { it.id == saved.id }
                    s.copy(shortcuts = if (exists) s.shortcuts.map { if (it.id == saved.id) saved else it } else s.shortcuts + saved)
                }
                editing = null
            },
        )
    }
}

@Composable
private fun HomeCompactSearchBar(
    settings: Settings,
    onClick: () -> Unit,
    onPickEngine: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = LocalStudioColors.current
    var picking by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = studio.elevatedPill,
        border = BorderStroke(1.dp, studio.hairlineBorder),
        modifier = modifier.heightIn(min = 48.dp).testTag("home_search_pill"),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = str(R.string.search_or_type_a_url),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (LocalDensity.current.fontScale <= 1.3f) {
                Box {
                    Text(
                        settings.searchEngine.name,
                        Modifier
                            .clip(CircleShape)
                            .clickable(onClickLabel = str(R.string.default_search_engine), role = Role.Button) { picking = true }
                            .heightIn(min = 48.dp)
                            .wrapContentHeight()
                            .padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                        settings.allEngines.forEach { engine ->
                            DropdownMenuItem(
                                text = { Text(engine.name) },
                                trailingIcon = { if (engine.id == settings.searchEngineId) Icon(Icons.Rounded.Check, null) },
                                onClick = { picking = false; onPickEngine(engine.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTabCountButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = LocalStudioColors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .springPressScale(interaction, 0.92f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Button,
                onClickLabel = str(R.string.open_tab_switcher),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = studio.elevatedPill,
            border = BorderStroke(1.dp, studio.hairlineBorder),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (count > 99) ":D" else count.coerceAtLeast(1).toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun PastelHeroCarouselCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    bg: Color,
    fg: Color,
    border: Color,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(22.dp),
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .width(236.dp)
            .heightIn(min = 104.dp)
            .springPressScale(interaction),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TintedIconTile(
                icon = icon,
                tint = iconColor,
                size = 44.dp,
                iconSize = 22.dp,
                cornerRadius = 13.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickToolPill(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: String? = null,
) {
    val studio = LocalStudioColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = studio.elevatedCard,
        border = BorderStroke(1.dp, studio.hairlineBorder),
        modifier = modifier.heightIn(min = 48.dp).springPressScale(interaction),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            } else if (badge != null) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = tint,
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HomeRecentFeed(
    downloads: List<DownloadEntity>,
    recentSites: List<SiteVisit>,
    sessions: List<AiChatSessionEntity>,
    onOpenDownload: (DownloadEntity) -> Unit,
    onOpenSite: (SiteVisit) -> Unit,
    onOpenSession: (AiChatSessionEntity) -> Unit,
    onStartAgent: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.US) }

    if (downloads.isEmpty() && recentSites.isEmpty() && sessions.isEmpty()) {
        StudioCard(
            onClick = onStartAgent,
            containerColor = studio.elevatedCard,
            borderColor = studio.hairlineBorder,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TintedIconTile(
                    icon = Icons.Rounded.AutoAwesome,
                    tint = studio.aiPurple,
                    size = 44.dp,
                    iconSize = 22.dp,
                    cornerRadius = 12.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Ready for research", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Tap here to launch an autonomous Biotech AI mission or browse scientific portals above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    if (sessions.isNotEmpty()) {
        Text("Recent AI Research", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        sessions.take(3).forEach { session ->
            StudioCard(
                onClick = { onOpenSession(session) },
                containerColor = studio.elevatedCard,
                borderColor = studio.hairlineBorder,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FormatBadge(
                        format = if (session.omicsModality.isNotBlank()) DocumentFormat.SHEET else DocumentFormat.WORD,
                        size = 42.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(session.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${session.messageCount} msgs · ${dateFmt.format(Date(session.updatedAt))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = studio.elevatedPill,
                    ) {
                        Text(
                            "Local",
                            Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (downloads.isNotEmpty()) {
        Text("Recent Files", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        downloads.take(4).forEach { item ->
            StudioCard(
                onClick = { onOpenDownload(item) },
                containerColor = studio.elevatedCard,
                borderColor = studio.hairlineBorder,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FormatBadge(format = DocumentFormat.fromFile(item.fileName, item.mimeType), size = 42.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            item.url.substringAfter("://").substringBefore('/'),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (recentSites.isNotEmpty()) {
        Text(str(R.string.recently_visited), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        StudioCard(
            containerColor = studio.elevatedCard,
            borderColor = studio.hairlineBorder,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                recentSites.take(5).forEachIndexed { idx, site ->
                    if (idx > 0) HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable(role = Role.Button) { onOpenSite(site) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SiteIcon(site.host, size = Dimens.faviconLarge, fetch = true)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(site.title.ifBlank { site.host }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(site.host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSessionsFeed(
    sessions: List<AiChatSessionEntity>,
    onOpenSession: (AiChatSessionEntity) -> Unit,
    onStartNew: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }
    if (sessions.isEmpty()) {
        StudioCard(
            onClick = onStartNew,
            containerColor = studio.elevatedCard,
            borderColor = studio.hairlineBorder,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("No saved AI sessions yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Start a conversation with STARK BioGen Agent and it will automatically sync to your local Room database.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    sessions.forEach { session ->
        StudioCard(
            onClick = { onOpenSession(session) },
            containerColor = studio.elevatedCard,
            borderColor = studio.hairlineBorder,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TintedIconTile(
                    icon = Icons.Rounded.AutoAwesome,
                    tint = studio.aiPurple,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(session.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        session.preview.ifBlank { "${session.messageCount} messages" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(dateFmt.format(Date(session.updatedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HomePortalsFeed(
    scientificFocusMode: Boolean,
    onOpenPortal: (String) -> Unit,
) {
    val studio = LocalStudioColors.current
    if (scientificFocusMode) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = studio.aiPurpleSoft,
            border = BorderStroke(1.dp, studio.aiPurpleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Science, null, Modifier.size(18.dp), tint = studio.aiPurple)
                Text(
                    str(R.string.biotech_focus_badge) + " active · Approved biomedical databases only",
                    style = MaterialTheme.typography.labelMedium,
                    color = studio.aiPurple,
                )
            }
        }
    }
    ScientificAllowlist.PORTALS.forEach { portal ->
        StudioCard(
            onClick = { onOpenPortal(portal.url) },
            containerColor = studio.elevatedCard,
            borderColor = studio.hairlineBorder,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(studio.aiPurpleSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        portal.shortBadge,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = studio.aiPurple,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(portal.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(portal.url.substringAfter("://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeQuickCreateSheet(
    onDismiss: () -> Unit,
    onNewAiChat: () -> Unit,
    onOpenRuns: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = studio.elevatedCard,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.gutter, vertical = 8.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                str(R.string.studio_new_action),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            QuickCreateRow("New Biotech AI Chat", "Live thinking trace & tool-calling copilot", Icons.Rounded.AutoAwesome, studio.aiPurple, onNewAiChat)
            QuickCreateRow(str(R.string.biogen_runs_title), str(R.string.biogen_runs_subtitle), Icons.Rounded.Assessment, Color(0xFF38BDF8), onOpenRuns)
            QuickCreateRow("Open BioGen 2.0 Studio", "2D QSAR, Docking & Sequence Workspace", Icons.Rounded.Biotech, Color(0xFF14B8A6), onOpenStudio)
            QuickCreateRow("Search or Browse Web", "Open a URL or scientific database", Icons.Rounded.Tab, Color(0xFF38BDF8), onOpenSearch)
        }
    }
}

@Composable
private fun QuickCreateRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val studio = LocalStudioColors.current
    StudioCard(
        onClick = onClick,
        containerColor = studio.obsidianBackground,
        borderColor = studio.hairlineBorder,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TintedIconTile(icon = icon, tint = tint, size = 40.dp, iconSize = 20.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IncognitoHomeLayout(
    vm: BrowserViewModel,
    settings: Settings,
    contentPadding: PaddingValues,
    compact: Boolean,
    modifier: Modifier,
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            if (settings.homeShowBackground) AmbientShapes()
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = Dimens.gutterLarge)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(if (compact) 48.dp else 80.dp))
                Text(
                    str(R.string.incognito_2),
                    style = MaterialTheme.typography.displayMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(24.dp))
                Surface(
                    onClick = vm::startEditing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VisibilityOff, null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            str(R.string.search_or_type_a_url),
                            Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(str(R.string.private_browsing), style = MaterialTheme.typography.titleMedium)
                    Text(
                        str(R.string.eddy_does_not_save_the_pages_you_open_he) +
                            (if (vm.incognitoIsolated) str(R.string.it_erases_cookies_and_site_data_when_you)
                            else str(R.string.this_device_s_webview_shares_cookies_and)) +
                            str(R.string.websites_and_your_network_can_still_see),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AmbientShapes() {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "ambient")
    val spin by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(90_000, easing = LinearEasing), RepeatMode.Restart), label = "spin",
    )
    val drift by transition.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(14_000), RepeatMode.Reverse), label = "drift",
    )
    val first = MaterialTheme.colorScheme.primaryContainer
    val second = MaterialTheme.colorScheme.tertiaryContainer
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.TopEnd).size(280.dp)
                .graphicsLayer {
                    translationX = 90.dp.toPx() + if (reduced) 0f else drift * 16.dp.toPx()
                    translationY = -70.dp.toPx()
                    rotationZ = if (reduced) 0f else spin
                    alpha = 0.45f
                }
                .background(first, MaterialShapes.Cookie9Sided.toShape()),
        )
        Box(
            Modifier.align(Alignment.BottomStart).size(220.dp)
                .graphicsLayer {
                    translationX = -80.dp.toPx()
                    translationY = 60.dp.toPx() + if (reduced) 0f else drift * 12.dp.toPx()
                    rotationZ = if (reduced) 0f else -spin * 0.8f
                    alpha = 0.35f
                }
                .background(second, MaterialShapes.Clover4Leaf.toShape()),
        )
    }
}
