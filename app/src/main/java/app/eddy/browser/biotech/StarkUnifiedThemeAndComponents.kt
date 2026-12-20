package app.eddy.browser.biotech

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.eddy.browser.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class StarkThemeMode(val id: String, val label: String, val shortLabel: String) {
    DARK("dark", "Warm Charcoal", "Charcoal"),
    HIGH_CONTRAST_DARK("high_contrast_dark", "High-Contrast Dark", "HC Dark"),
    LIGHT("light", "Warm Alabaster", "Light"),
    ;

    val isDark: Boolean get() = this != LIGHT

    fun next(): StarkThemeMode = when (this) {
        DARK -> HIGH_CONTRAST_DARK
        HIGH_CONTRAST_DARK -> LIGHT
        LIGHT -> DARK
    }

    companion object {
        fun fromId(id: String?, fallbackDark: Boolean = true): StarkThemeMode =
            entries.firstOrNull { it.id == id } ?: if (fallbackDark) DARK else LIGHT
    }
}

@Immutable
data class StarkPalette(
    val isDark: Boolean,
    val bgOuter: Color,
    val bgSheet: Color,
    val bgCard: Color,
    val bgElevated: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentCoral: Color,
    val accentGreen: Color,
    val accentBlue: Color,
    val ctaPillBg: Color,
    val ctaPillText: Color,
    val navActiveBg: Color,
    val isHighContrast: Boolean = false,
)

val StarkDarkPalette = StarkPalette(
    isDark = true,
    bgOuter = Color(0xFF0F0F0E),
    bgSheet = Color(0xFF171715),
    bgCard = Color(0xFF1F1F1D),
    bgElevated = Color(0xFF272724),
    borderSubtle = Color(0xFF2E2E2B),
    textPrimary = Color(0xFFF3F2EE),
    textSecondary = Color(0xFFA7A6A0),
    textMuted = Color(0xFF72716B),
    accentCoral = Color(0xFFD97757),
    accentGreen = Color(0xFF4ADE80),
    accentBlue = Color(0xFF60A5FA),
    ctaPillBg = Color(0xFFF3F2EE),
    ctaPillText = Color(0xFF121210),
    navActiveBg = Color(0xFF262623),
)

val StarkHighContrastDarkPalette = StarkPalette(
    isDark = true,
    bgOuter = Color(0xFF000000),
    bgSheet = Color(0xFF080808),
    bgCard = Color(0xFF0F0F0F),
    bgElevated = Color(0xFF1A1A1A),
    borderSubtle = Color(0xFF525252),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE5E5E5),
    textMuted = Color(0xFFB8B8B8),
    accentCoral = Color(0xFFFF8F66),
    accentGreen = Color(0xFF4ADE80),
    accentBlue = Color(0xFF7CC4FF),
    ctaPillBg = Color(0xFFFFFFFF),
    ctaPillText = Color(0xFF000000),
    navActiveBg = Color(0xFF262626),
    isHighContrast = true,
)

val StarkLightPalette = StarkPalette(
    isDark = false,
    bgOuter = Color(0xFFF5F6F8),
    bgSheet = Color(0xFFFFFFFF),
    bgCard = Color(0xFFF4F5F7),
    bgElevated = Color(0xFFF2F3F5),
    borderSubtle = Color(0xFFE6E8EC),
    textPrimary = Color(0xFF111214),
    textSecondary = Color(0xFF6B7280),
    textMuted = Color(0xFF9CA3AF),
    accentCoral = Color(0xFFD97757),
    accentGreen = Color(0xFF16A34A),
    accentBlue = Color(0xFF2563EB),
    ctaPillBg = Color(0xFF111214),
    ctaPillText = Color(0xFFFFFFFF),
    navActiveBg = Color(0xFFFFFFFF),
)

val LocalStarkPalette = staticCompositionLocalOf { StarkLightPalette }

private val InterFontFamily = FontFamily(Font(R.font.inter))
private val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono))

val StarkTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 23.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 15.5.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 16.sp),
)

/**
 * Applies the selected theme palette instantaneously via [staticCompositionLocalOf]
 * and matching Material 3 color tokens so every screen, sheet, and dialog updates with zero lag.
 */
@Composable
fun StarkBioGenTheme(
    themeMode: StarkThemeMode = if (isSystemInDarkTheme()) StarkThemeMode.DARK else StarkThemeMode.LIGHT,
    content: @Composable () -> Unit,
) {
    val palette = when (themeMode) {
        StarkThemeMode.DARK -> StarkDarkPalette
        StarkThemeMode.HIGH_CONTRAST_DARK -> StarkHighContrastDarkPalette
        StarkThemeMode.LIGHT -> StarkLightPalette
    }
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accentCoral,
            onPrimary = Color.Black,
            secondary = palette.accentBlue,
            onSecondary = Color.Black,
            tertiary = palette.accentGreen,
            onTertiary = Color.Black,
            background = palette.bgOuter,
            onBackground = palette.textPrimary,
            surface = palette.bgSheet,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgCard,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.bgOuter,
            surfaceContainerLow = palette.bgSheet,
            surfaceContainer = palette.bgCard,
            surfaceContainerHigh = palette.bgElevated,
            surfaceContainerHighest = palette.navActiveBg,
            outline = palette.borderSubtle,
            outlineVariant = palette.borderSubtle,
        )
    } else {
        lightColorScheme(
            primary = palette.accentCoral,
            onPrimary = Color.White,
            secondary = palette.accentBlue,
            onSecondary = Color.White,
            tertiary = palette.accentGreen,
            onTertiary = Color.White,
            background = palette.bgOuter,
            onBackground = palette.textPrimary,
            surface = palette.bgSheet,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgCard,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.bgCard,
            surfaceContainerLow = palette.bgSheet,
            surfaceContainer = palette.bgOuter,
            surfaceContainerHigh = palette.bgElevated,
            surfaceContainerHighest = palette.navActiveBg,
            outline = palette.borderSubtle,
            outlineVariant = palette.borderSubtle,
        )
    }
    CompositionLocalProvider(LocalStarkPalette provides palette) {
        MaterialTheme(colorScheme = colorScheme, typography = StarkTypography, content = content)
    }
}

@Composable
fun StarkStarburstIcon(modifier: Modifier = Modifier, size: Dp = 36.dp, tint: Color = LocalStarkPalette.current.accentCoral) {
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension * 0.45f
        val innerR = this.size.minDimension * 0.14f
        val stroke = this.size.minDimension * 0.085f
        for (i in 0 until 12) {
            val angle = (i * 2.0 * PI / 12).toFloat()
            drawLine(
                color = tint,
                start = Offset(cx + innerR * cos(angle), cy + innerR * sin(angle)),
                end = Offset(cx + outerR * cos(angle), cy + outerR * sin(angle)),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalStarkPalette.current.bgCard,
    iconTint: Color = LocalStarkPalette.current.textPrimary,
) {
    val palette = LocalStarkPalette.current
    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, palette.borderSubtle, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
fun StarkTopBar(
    title: String,
    backendOnline: Boolean,
    themeMode: StarkThemeMode = StarkThemeMode.LIGHT,
    selectedSection: String = "chat", // "chat" | "projects"
    onSelectSection: ((String) -> Unit)? = null,
    onOpenDrawer: () -> Unit,
    onOpenWorkflowGraph: (() -> Unit)? = null,
    onCycleThemeMode: (() -> Unit)? = null,
    onOpenPaperBrowser: (() -> Unit)? = null,
    onNewChat: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
) {
    val palette = LocalStarkPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bgSheet)
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onOpenDrawer, modifier = Modifier.testTag("open_drawer_button")) {
                Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = palette.textPrimary, modifier = Modifier.size(24.dp))
            }

            if (onSelectSection != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(palette.bgCard)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf("chat" to "Chat", "projects" to "Projects").forEach { (id, label) ->
                        val active = selectedSection == id
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) palette.bgSheet else Color.Transparent)
                                .then(
                                    if (active) Modifier.border(0.5.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                                    else Modifier,
                                )
                                .clickable { onSelectSection(id) }
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("top_segment_$id"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) palette.textPrimary else palette.textSecondary,
                            )
                        }
                    }
                }
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
            }

            if (onNewChat != null) {
                IconButton(onClick = onNewChat, modifier = Modifier.testTag("top_bar_new_chat_button")) {
                    Icon(
                        if (selectedSection == "projects") Icons.Rounded.Add else Icons.Rounded.Edit,
                        contentDescription = if (selectedSection == "projects") "New project" else "New chat",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }
        if (onSelectSection != null && selectedSection == "chat") {
            Text(
                title.ifBlank { "Geneiski" },
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
fun StarkBottomNavBar(activeTab: StarkTab, onSelectTab: (StarkTab) -> Unit) {
    val palette = LocalStarkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bgOuter)
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val items = listOf(
            Triple(StarkTab.WORK, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
            Triple(StarkTab.LAB, Icons.Rounded.Science, Icons.Outlined.Science),
            Triple(StarkTab.PROJECTS, Icons.Rounded.Folder, Icons.Outlined.Folder),
            Triple(StarkTab.TERMINAL, Icons.Rounded.Terminal, Icons.Outlined.Terminal),
            Triple(StarkTab.ARTIFACTS, Icons.Rounded.AutoAwesomeMosaic, Icons.Outlined.AutoAwesomeMosaic),
        )
        items.forEach { (tab, filledIcon, outlinedIcon) ->
            val selected = tab == activeTab
            val bg = if (selected) palette.navActiveBg else Color.Transparent
            val tint = if (selected) palette.textPrimary else palette.textMuted
            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("nav_tab_${tab.name.lowercase()}")
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .then(
                        if (selected && palette.isHighContrast) {
                            Modifier.border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(if (selected) filledIcon else outlinedIcon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(21.dp))
                Text(
                    tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StarkNavigationRail(
    activeTab: StarkTab,
    themeMode: StarkThemeMode = StarkThemeMode.DARK,
    onSelectTab: (StarkTab) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenWorkflowGraph: (() -> Unit)? = null,
    onCycleThemeMode: (() -> Unit)? = null,
    onOpenPaperBrowser: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    val items = listOf(
        Triple(StarkTab.WORK, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
        Triple(StarkTab.LAB, Icons.Rounded.Science, Icons.Outlined.Science),
        Triple(StarkTab.PROJECTS, Icons.Rounded.Folder, Icons.Outlined.Folder),
        Triple(StarkTab.TERMINAL, Icons.Rounded.Terminal, Icons.Outlined.Terminal),
        Triple(StarkTab.ARTIFACTS, Icons.Rounded.AutoAwesomeMosaic, Icons.Outlined.AutoAwesomeMosaic),
    )
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(80.dp)
            .background(palette.bgOuter)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StarkStarburstIcon(size = 28.dp)
            CircleIconButton(Icons.Rounded.Menu, "Open menu", onOpenDrawer, modifier = Modifier.testTag("rail_drawer_button"))
            Spacer(Modifier.height(4.dp))
            items.forEach { (tab, filledIcon, outlinedIcon) ->
                val selected = tab == activeTab
                val bg = if (selected) palette.navActiveBg else Color.Transparent
                val tint = if (selected) palette.textPrimary else palette.textMuted
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(bg)
                        .then(
                            if (selected && palette.isHighContrast) {
                                Modifier.border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("rail_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(if (selected) filledIcon else outlinedIcon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
                    Text(tab.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onOpenWorkflowGraph != null) {
                CircleIconButton(Icons.Outlined.AccountTree, "Workflow Graph", onOpenWorkflowGraph, iconTint = palette.accentBlue, modifier = Modifier.testTag("rail_workflow_graph_button"))
            }
            if (onCycleThemeMode != null) {
                CircleIconButton(
                    icon = Icons.Rounded.Contrast,
                    contentDescription = "Theme: ${themeMode.label}",
                    onClick = onCycleThemeMode,
                    containerColor = if (themeMode == StarkThemeMode.HIGH_CONTRAST_DARK) palette.ctaPillBg else palette.bgCard,
                    iconTint = if (themeMode == StarkThemeMode.HIGH_CONTRAST_DARK) palette.ctaPillText else palette.textPrimary,
                    modifier = Modifier.testTag("rail_cycle_theme_button"),
                )
            }
            CircleIconButton(Icons.Rounded.MenuBook, "Paper Browser", onOpenPaperBrowser)
            CircleIconButton(Icons.Rounded.Settings, "Connectors & Settings", onOpenSettings)
        }
    }
}

@Composable
fun WorkflowTimelineCard(steps: List<WorkflowStepUi>, cleaningSummary: String?) {
    val palette = LocalStarkPalette.current
    var expanded by remember(steps) { mutableStateOf(false) }
    val completed = steps.count { it.status == "completed" }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.bgElevated.copy(alpha = 0.65f))
                .clickable { expanded = !expanded }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("workflow_steps_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = palette.accentGreen,
                modifier = Modifier.size(14.dp),
            )
            Text(
                "Steps ($completed/${steps.size})",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            Icon(
                if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse steps" else "Expand steps",
                tint = palette.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.bgElevated.copy(alpha = 0.45f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!cleaningSummary.isNullOrBlank()) {
                    Text(cleaningSummary, style = MaterialTheme.typography.labelMedium, color = palette.accentGreen)
                }
                steps.forEach { step ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (step.status == "completed") palette.accentGreen else palette.accentCoral,
                            modifier = Modifier.size(14.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${step.stepNumber}. ${step.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                            if (step.detail.isNotBlank()) {
                                Text(step.detail, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (step.durationMs > 0) {
                            Text("${step.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FigureArtifactCard(chart: ChartArtifact, onInspect: () -> Unit = {}, onSaveHd: () -> Unit) {
    val palette = LocalStarkPalette.current
    val plotSpec = remember(chart.plotlyJson) { InteractiveScientificCharts.parsePlotSpec(chart) }
    val previewValues = remember(chart.plotlyJson) { parseChartPreviewValues(chart.plotlyJson) }
    Surface(
        onClick = onInspect,
        shape = RoundedCornerShape(16.dp),
        color = palette.bgCard,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(chart.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    if (chart.subtitle.isNotBlank()) Text(chart.subtitle, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(99.dp))
                        .background(palette.bgElevated)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                        .clickable(onClick = onSaveHd)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Download, "Save 300 DPI PNG", tint = palette.accentCoral, modifier = Modifier.size(14.dp))
                        Text("300 DPI", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                    }
                }
            }
            if (plotSpec != null) {
                ScientificMiniPreviewCanvas(
                    spec = plotSpec,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgSheet)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            } else if (previewValues.isNotEmpty()) {
                val maxVal = (previewValues.maxOfOrNull { abs(it.second) } ?: 1.0).coerceAtLeast(1e-6)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgSheet)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    val stepW = size.width / previewValues.size
                    val barW = stepW * 0.54f
                    val colors = listOf(palette.accentCoral, palette.accentBlue, palette.accentGreen)
                    previewValues.forEachIndexed { idx, (_, value) ->
                        val ratio = (abs(value) / maxVal).toFloat().coerceIn(0.1f, 1f)
                        val barH = size.height * ratio
                        val left = stepW * idx + (stepW - barW) / 2f
                        drawRoundRect(
                            color = colors[idx % colors.size],
                            topLeft = Offset(left, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgSheet)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(chart.summaryMetric.ifBlank { "Scientific Chart" }, style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                Text("Publication-Ready · 300 DPI", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
            }
        }
    }
}

private fun parseChartPreviewValues(plotlyJson: String): List<Pair<String, Double>> {
    if (plotlyJson.isBlank()) return emptyList()
    return runCatching {
        val obj = JSONObject(plotlyJson)
        val dataArr = obj.optJSONArray("data") ?: JSONArray()
        if (dataArr.length() == 0) return emptyList()
        val trace = dataArr.getJSONObject(0)
        val xArr = trace.optJSONArray("x") ?: trace.optJSONArray("theta") ?: return emptyList()
        val yArr = trace.optJSONArray("y") ?: trace.optJSONArray("r") ?: return emptyList()
        (0 until min(xArr.length(), yArr.length())).take(8).mapNotNull { i ->
            val v = yArr.optDouble(i, Double.NaN)
            if (!v.isNaN()) xArr.optString(i) to v else null
        }
    }.getOrDefault(emptyList())
}

@Composable
fun StarkDrawerContent(
    workSessions: List<WorkSession>,
    activeWorkId: String,
    projects: List<ProjectItem> = emptyList(),
    activeSection: String = "chat",
    onSelectSection: (String) -> Unit = {},
    onSelectWork: (String) -> Unit,
    onCreateWork: () -> Unit,
    onTogglePinWork: (String) -> Unit,
    onRenameWork: (String, String) -> Unit = { _, _ -> },
    onDeleteWork: (String) -> Unit = {},
    onCloseDrawer: () -> Unit = {},
    onMoveWorkToProject: (String, String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    var searchQuery by remember { mutableStateOf("") }
    var renamingWork by remember { mutableStateOf<WorkSession?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val filtered = remember(workSessions, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) workSessions
        else workSessions.filter { it.title.contains(q, ignoreCase = true) }
    }
    val pinned = filtered.filter { it.pinned }
    val recents = filtered.filterNot { it.pinned }

    if (renamingWork != null) {
        AlertDialog(
            onDismissRequest = { renamingWork = null },
            containerColor = palette.bgSheet,
            title = { Text("Rename", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text("Title", color = palette.textMuted) },
                    modifier = Modifier.fillMaxWidth().testTag("drawer_rename_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = renamingWork
                        if (target != null && renameDraft.isNotBlank()) {
                            onRenameWork(target.id, renameDraft)
                        }
                        renamingWork = null
                    },
                    modifier = Modifier.testTag("drawer_rename_confirm"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingWork = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }

    ModalDrawerSheet(
        drawerContainerColor = palette.bgSheet,
        drawerContentColor = palette.textPrimary,
        modifier = Modifier.width(310.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Top bar: Search pill + New Chat + Collapse chevron (mirrors reference screenshot 2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text("Search", color = palette.textMuted, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = palette.textPrimary, modifier = Modifier.size(19.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = palette.bgCard,
                        unfocusedContainerColor = palette.bgCard,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.textPrimary,
                    ),
                    modifier = Modifier.weight(1f).testTag("drawer_search_input"),
                )
                IconButton(onClick = onCreateWork, modifier = Modifier.testTag("new_work_button")) {
                    Icon(Icons.Rounded.Edit, "New chat", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = onCloseDrawer, modifier = Modifier.testTag("drawer_close_button")) {
                    Icon(Icons.Rounded.KeyboardDoubleArrowRight, "Close menu", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Primary nav items (Chat, Projects, Workspace)
            listOf(
                Triple("chat", "Chat", Icons.Outlined.ChatBubbleOutline),
                Triple("projects", "Projects", Icons.Outlined.Folder),
                Triple("workspace", "Workspace", Icons.Outlined.AutoAwesomeMosaic),
            ).forEach { (id, label, icon) ->
                val selected = activeSection == id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.bgCard else Color.Transparent)
                        .clickable { onSelectSection(id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("drawer_nav_$id"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                }
            }

            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 12.dp))

            Text(
                "History",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (pinned.isNotEmpty()) {
                    items(pinned, key = { it.id }) { work ->
                        DrawerWorkRow(
                            work = work,
                            selected = work.id == activeWorkId && activeSection == "chat",
                            canDelete = workSessions.size > 1,
                            onSelect = { onSelectWork(work.id) },
                            onTogglePin = { onTogglePinWork(work.id) },
                            onRename = {
                                renameDraft = work.title
                                renamingWork = work
                            },
                            onDelete = { onDeleteWork(work.id) },
                        )
                    }
                }
                items(recents, key = { it.id }) { work ->
                    DrawerWorkRow(
                        work = work,
                        selected = work.id == activeWorkId && activeSection == "chat",
                        canDelete = workSessions.size > 1,
                        onSelect = { onSelectWork(work.id) },
                        onTogglePin = { onTogglePinWork(work.id) },
                        onRename = {
                            renameDraft = work.title
                            renamingWork = work
                        },
                        onDelete = { onDeleteWork(work.id) },
                    )
                }
            }

            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("drawer_settings_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.bgCard),
                        contentAlignment = Alignment.Center,
                    ) {
                        StarkStarburstIcon(size = 18.dp, tint = palette.textPrimary)
                    }
                    Column {
                        Text(
                            "Settings & Connections",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            "Models, accounts & preferences",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    }
                }
                Icon(Icons.Outlined.Settings, contentDescription = "Open Settings", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
private fun DrawerWorkRow(
    work: WorkSession,
    selected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.bgCard else Color.Transparent)
            .clickable { onSelect() }
            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (work.pinned) Icons.Rounded.PushPin else Icons.Outlined.ChatBubbleOutline,
            contentDescription = null,
            tint = if (work.pinned) palette.accentCoral else palette.textMuted,
            modifier = Modifier.size(15.dp),
        )
        Text(
            work.title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { showMenu = true }) {
                Icon(Icons.Rounded.MoreVert, "Chat options", tint = palette.textMuted, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = palette.bgCard,
                border = BorderStroke(1.dp, palette.borderSubtle),
            ) {
                DropdownMenuItem(
                    text = { Text("Rename", color = palette.textPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = { showMenu = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text(if (work.pinned) "Unpin" else "Pin", color = palette.textPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = palette.accentCoral, modifier = Modifier.size(18.dp)) },
                    onClick = { showMenu = false; onTogglePin() },
                )
                if (canDelete) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = palette.accentCoral) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = palette.accentCoral, modifier = Modifier.size(18.dp)) },
                        onClick = { showMenu = false; onDelete() },
                    )
                }
            }
        }
    }
}

/**
 * Rich Markdown renderer for AI scientific synthesis:
 * Supports H1-H4 headings, bold/italic/strikethrough/inline-code spans, fenced code blocks
 * with one-click Copy, horizontally scrollable formatted tables, blockquotes, lists,
 * an inline Copy + DOCX/PDF/XLSX/PPTX/HTML export footer bar, and inline generated document cards.
 */
@Composable
fun RichAiMarkdownView(
    markdown: String,
    showExportBar: Boolean = true,
    exportingFormat: String? = null,
    exportedDocs: List<ArtifactItem> = emptyList(),
    onCopyText: ((String) -> Unit)? = null,
    onExportFormat: ((String) -> Unit)? = null,
    onOpenDocumentArtifact: ((ArtifactItem) -> Unit)? = null,
    onShareDocumentArtifact: ((ArtifactItem) -> Unit)? = null,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current
    val blocks = remember(markdown) { OnDeviceDocumentGenerator.parseMarkdownBlocks(markdown) }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        onCopyText?.invoke(label)
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdDocBlock.Code -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (palette.isDark) palette.bgOuter else palette.bgElevated,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.bgCard.copy(alpha = 0.7f))
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(block.lang.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { copyToClipboard("Copied ${block.lang} snippet", block.content) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Copy", style = MaterialTheme.typography.labelSmall, color = palette.accentCoral, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(
                                text = block.content,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                            )
                        }
                    }
                }
                is MdDocBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.bodyLarge
                    }
                    Text(
                        text = parseInlineMarkdown(block.text, palette),
                        style = style,
                        fontWeight = FontWeight.SemiBold,
                        color = if (block.level >= 3) palette.accentCoral else palette.textPrimary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                is MdDocBlock.Table -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.bgCard,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.bgElevated)
                                    .padding(vertical = 7.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                block.headers.forEach { h ->
                                    Text(
                                        text = h,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accentCoral,
                                        modifier = Modifier.widthIn(min = 90.dp, max = 220.dp),
                                    )
                                }
                            }
                            block.rows.forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier
                                        .background(if (idx % 2 == 1) palette.bgSheet else Color.Transparent)
                                        .padding(vertical = 6.dp, horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    block.headers.indices.forEach { ci ->
                                        Text(
                                            text = row.getOrNull(ci).orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                            modifier = Modifier.widthIn(min = 90.dp, max = 220.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                is MdDocBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accentCoral.copy(alpha = 0.09f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.width(3.dp).height(22.dp).background(palette.accentCoral))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = parseInlineMarkdown(block.text, palette),
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = palette.textSecondary,
                        )
                    }
                }
                is MdDocBlock.ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { idx, item ->
                            val bullet = if (block.ordered) "${idx + 1}." else "•"
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(bullet, style = MaterialTheme.typography.bodyMedium, color = palette.accentCoral, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = parseInlineMarkdown(item, palette),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                is MdDocBlock.Paragraph -> {
                    // Display-math spans are rendered locally. Unsupported TeX remains readable as source.
                    val mathPattern = Regex("""\$\$(.+?)\$\$|\\\[(.+?)\\\]""", RegexOption.DOT_MATCHES_ALL)
                    var offset=0
                    val matches=mathPattern.findAll(block.text).toList()
                    matches.forEach { m ->
                        if(m.range.first>offset) Text(parseInlineMarkdown(block.text.substring(offset,m.range.first),palette),style=MaterialTheme.typography.bodyLarge,color=palette.textPrimary)
                        GeneiskiMathFormula(m.groupValues[1].ifBlank { m.groupValues[2] }.trim())
                        offset=m.range.last+1
                    }
                    if(offset<block.text.length) Text(parseInlineMarkdown(block.text.substring(offset),palette),style=MaterialTheme.typography.bodyLarge,color=palette.textPrimary)
                }
                MdDocBlock.HorizontalRule -> {
                    HorizontalDivider(color = palette.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }

        if (showExportBar && markdown.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { copyToClipboard("Copied", markdown) },
                    modifier = Modifier.testTag("ai_copy_markdown_button"),
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "Copy message",
                        tint = palette.textMuted,
                        modifier = Modifier.size(17.dp),
                    )
                }
                val iconExports = listOf(
                    Triple("pdf", Icons.Outlined.PictureAsPdf, "Export PDF"),
                    Triple("docx", Icons.Outlined.Description, "Export DOCX"),
                    Triple("xlsx", Icons.Outlined.TableChart, "Export XLSX"),
                    Triple("html", Icons.Outlined.Code, "Export HTML"),
                )
                iconExports.forEach { (fmt, icon, desc) ->
                    val isBusy = exportingFormat.equals(fmt, ignoreCase = true)
                    IconButton(
                        onClick = { onExportFormat?.invoke(fmt) },
                        enabled = exportingFormat == null,
                        modifier = Modifier.testTag("ai_export_${fmt}_button"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp, color = palette.accentCoral)
                        } else {
                            Icon(icon, contentDescription = desc, tint = palette.textMuted, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }

        if (exportedDocs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                exportedDocs.forEach { docArt ->
                    Surface(
                        onClick = { onOpenDocumentArtifact?.invoke(docArt) },
                        shape = RoundedCornerShape(12.dp),
                        color = palette.bgCard,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(docArt.title, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(docArt.subtitle, style = MaterialTheme.typography.labelSmall, color = palette.accentGreen, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(palette.bgElevated)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
                                    .clickable { onShareDocumentArtifact?.invoke(docArt) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.Download, "Share document", tint = palette.accentCoral, modifier = Modifier.size(14.dp))
                                    Text("Share", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseInlineMarkdown(text: String, palette: StarkPalette): AnnotatedString = buildAnnotatedString {
    val regex = Regex("(\\*\\*[^*]+\\*\\*|~~[^~]+~~|`[^`]+`|\\*[^*]+\\*|\\[[^\\]]+\\]\\([^)]+\\))")
    var last = 0
    for (m in regex.findAll(text)) {
        if (m.range.first > last) append(text.substring(last, m.range.first))
        val tok = m.value
        when {
            tok.startsWith("**") && tok.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.textPrimary)) {
                    append(tok.substring(2, tok.length - 2))
                }
            }
            tok.startsWith("~~") && tok.endsWith("~~") -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = palette.textMuted)) {
                    append(tok.substring(2, tok.length - 2))
                }
            }
            tok.startsWith("`") && tok.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = palette.accentCoral,
                        background = palette.bgElevated,
                    ),
                ) {
                    append(" ${tok.substring(1, tok.length - 1)} ")
                }
            }
            tok.startsWith("*") && tok.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(tok.substring(1, tok.length - 1))
                }
            }
            tok.startsWith("[") && tok.contains("](") -> {
                val label = tok.substringAfter("[").substringBefore("](")
                withStyle(SpanStyle(color = palette.accentBlue, textDecoration = TextDecoration.Underline)) {
                    append(label)
                }
            }
            else -> append(tok)
        }
        last = m.range.last + 1
    }
    if (last < text.length) append(text.substring(last))
}
