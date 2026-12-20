package app.eddy.browser.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.R
import app.eddy.browser.biotech.BiogenStudioMode
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.ui.animation.effectSpring
import app.eddy.browser.ui.animation.spatialSpring
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.StudioPillCluster
import app.eddy.browser.ui.theme.StudioTab
import app.eddy.browser.util.str

private data class PinnedWorkspaceItem(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val tint: Color? = null,
    val onClick: () -> Unit,
)

/**
 * Slide-out Studio Sidebar inspired by ChatGPT & Notion mobile:
 * - Primary destinations with rounded pill active state
 * - Collapsible "Pinned" research workspaces
 * - Live Room-persisted Gemini AI Chats list
 * - Floating bottom dock: crisp "+ New" CTA pill + clustered [Search | Settings] pill
 */
@Composable
fun StudioNavigationDrawerOverlay(
    vm: BrowserViewModel,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val sessions by vm.biotechAgent.sessions.collectAsStateWithLifecycle()
    var showAllPinned by remember { mutableStateOf(false) }

    val runsTitle = str(R.string.biogen_runs_title)
    val pinnedItems = remember(vm, runsTitle) {
        listOf(
            PinnedWorkspaceItem("pin_runs", runsTitle, Icons.Rounded.Assessment) {
                onDismiss()
                vm.openBiogenStudio(BiogenStudioMode.RUNS)
            },
            // Hidden from simple UI: handled automatically by backend API
            PinnedWorkspaceItem("pin_shield", "Ad & Privacy Shield", Icons.Rounded.Shield) {
                onDismiss()
                vm.privacyShieldVisible = true
            },
            // Hidden from simple UI: handled automatically by backend API
            PinnedWorkspaceItem("pin_downloads", "Downloads", Icons.Rounded.Download) {
                onDismiss()
                vm.screen = Screen.DOWNLOADS
            },
            PinnedWorkspaceItem("pin_bookmarks", "Bookmarks", Icons.Rounded.BookmarkBorder) {
                onDismiss()
                vm.screen = Screen.BOOKMARKS
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
        // Scrim
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(effectSpring()),
            exit = fadeOut(effectSpring()),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = str(R.string.close),
                        onClick = onDismiss,
                    ),
            )
        }

        // Slide-out dark graphite drawer sheet
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(spatialSpring(bouncy = false)) { -it },
            exit = slideOutHorizontally(spatialSpring(bouncy = false)) { -it },
        ) {
            Surface(
                color = studio.recessedBar,
                border = BorderStroke(1.dp, studio.hairlineBorder),
                shape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.82f)
                    .widthIn(max = 330.dp)
                    .testTag("studio_navigation_drawer"),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // Top primary navigation destinations (ChatGPT style active pill)
                        item {
                            DrawerPrimaryItem(
                                label = "Home",
                                icon = Icons.Rounded.Home,
                                selected = vm.screen == Screen.BROWSER,
                                onClick = { vm.openStudioTab(StudioTab.HOME) },
                                tag = "drawer_nav_home",
                            )
                            DrawerPrimaryItem(
                                label = "Biotech AI Agent",
                                icon = Icons.Rounded.AutoAwesome,
                                selected = vm.screen == Screen.BIOTECH_AGENT,
                                accentTint = studio.aiPurple,
                                onClick = { vm.openStudioTab(StudioTab.AGENT) },
                                tag = "drawer_nav_agent",
                            )
                            DrawerPrimaryItem(
                                label = "Files & Artifacts",
                                icon = Icons.Rounded.Folder,
                                selected = vm.screen == Screen.STUDIO_FILES,
                                onClick = { vm.openStudioTab(StudioTab.FILES) },
                                tag = "drawer_nav_files",
                            )
                            DrawerPrimaryItem(
                                label = "Workspace Hub",
                                icon = Icons.Rounded.GridView,
                                selected = vm.screen == Screen.STUDIO_HUB,
                                onClick = { vm.openStudioTab(StudioTab.HUB) },
                                tag = "drawer_nav_hub",
                            )
                        }

                        item {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                color = studio.hairlineBorder,
                            )
                            Text(
                                text = str(R.string.studio_drawer_pinned),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        val visiblePins = if (showAllPinned) pinnedItems else pinnedItems.take(4)
                        items(visiblePins, key = { it.id }) { pin ->
                            DrawerRowItem(
                                label = pin.title,
                                icon = pin.icon,
                                onClick = pin.onClick,
                                tag = pin.id,
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { showAllPinned = !showAllPinned }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (showAllPinned) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (showAllPinned) str(R.string.studio_see_less) else str(R.string.studio_see_more),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        item {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                color = studio.hairlineBorder,
                            )
                            Text(
                                text = str(R.string.studio_drawer_chats),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        if (sessions.isEmpty()) {
                            item {
                                Text(
                                    text = "Start a conversation to save it here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        } else {
                            items(sessions.take(12), key = { it.id }) { session ->
                                val active = vm.screen == Screen.BIOTECH_AGENT && vm.biotechAgent.currentSessionId == session.id
                                DrawerRowItem(
                                    label = session.title,
                                    icon = Icons.Outlined.ChatBubbleOutline,
                                    highlighted = active,
                                    onClick = {
                                        onDismiss()
                                        vm.biotechAgent.openSession(session.id)
                                        vm.screen = Screen.BIOTECH_AGENT
                                    },
                                    tag = "drawer_chat_${session.id}",
                                )
                            }
                        }
                    }

                    // Floating Bottom Dock inside Drawer (ChatGPT signature: bright New pill + [Search | Settings])
                    HorizontalDivider(color = studio.hairlineBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            onClick = {
                                onDismiss()
                                vm.biotechAgent.startNewSession()
                                vm.screen = Screen.BIOTECH_AGENT
                            },
                            shape = CircleShape,
                            color = studio.coralAccent,
                            contentColor = studio.onCoralAccent,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drawer_new_chat_btn"),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.EditNote, null, Modifier.size(20.dp))
                                Text(
                                    "New",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        StudioPillCluster {
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    vm.screen = Screen.BROWSER
                                    vm.startEditing()
                                },
                                modifier = Modifier.size(48.dp).testTag("drawer_search_btn"),
                            ) {
                                Icon(Icons.Rounded.Search, str(R.string.search), Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    vm.settingsStack.clear()
                                    vm.screen = Screen.SETTINGS
                                },
                                modifier = Modifier.size(48.dp).testTag("drawer_settings_btn"),
                            ) {
                                Icon(Icons.Rounded.Settings, str(R.string.settings), Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerPrimaryItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    accentTint: Color? = null,
) {
    val studio = LocalStudioColors.current
    val fg = when {
        selected && accentTint != null -> accentTint
        selected -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) studio.elevatedPill else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = fg)
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DrawerRowItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String,
    highlighted: Boolean = false,
) {
    val studio = LocalStudioColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) studio.elevatedPill else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
