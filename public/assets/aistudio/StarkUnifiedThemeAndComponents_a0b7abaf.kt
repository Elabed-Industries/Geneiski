package app.eddy.browser.biotech
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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

val StarkLightPalette = StarkPalette(
    isDark = false,
    bgOuter = Color(0xFFF4F3EE),
    bgSheet = Color(0xFFFAF9F5),
    bgCard = Color(0xFFFFFFFF),
    bgElevated = Color(0xFFEFEDE6),
    borderSubtle = Color(0xFFE3E0D7),
    textPrimary = Color(0xFF1C1B18),
    textSecondary = Color(0xFF5F5E58),
    textMuted = Color(0xFF8B8980),
    accentCoral = Color(0xFFC86445),
    accentGreen = Color(0xFF16A34A),
    accentBlue = Color(0xFF2563EB),
    ctaPillBg = Color(0xFF1C1B18),
    ctaPillText = Color(0xFFFAF9F5),
    navActiveBg = Color(0xFFEAE8E0),
)

val LocalStarkPalette = staticCompositionLocalOf { StarkDarkPalette }

val StarkTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 23.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.5.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 16.sp),
)

@Composable
fun StarkBioGenTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (darkTheme) StarkDarkPalette else StarkLightPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accentCoral,
            onPrimary = Color.White,
            background = palette.bgOuter,
            onBackground = palette.textPrimary,
            surface = palette.bgSheet,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgCard,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle,
        )
    } else {
        lightColorScheme(
            primary = palette.accentCoral,
            onPrimary = Color.White,
            background = palette.bgOuter,
            onBackground = palette.textPrimary,
            surface = palette.bgSheet,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgCard,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle,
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
    containerColor: Color = LocalStarkPalette.current.bgCard,
    iconTint: Color = LocalStarkPalette.current.textPrimary,
) {
    val palette = LocalStarkPalette.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
fun StarkTopBar(
    title: String,
    backendOnline: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenPaperBrowser: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bgOuter)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CircleIconButton(Icons.Rounded.Menu, "Open menu", onOpenDrawer)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (backendOnline) palette.accentGreen else palette.accentCoral),
            )
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircleIconButton(Icons.Rounded.MenuBook, "Paper Browser", onOpenPaperBrowser)
            CircleIconButton(Icons.Rounded.Settings, "Connectors & Settings", onOpenSettings)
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
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val items = listOf(
            Triple(StarkTab.WORK, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
            Triple(StarkTab.PROJECTS, Icons.Rounded.Folder, Icons.Outlined.Folder),
            Triple(StarkTab.TERMINAL, Icons.Rounded.Terminal, Icons.Outlined.Terminal),
            Triple(StarkTab.ARTIFACTS, Icons.Rounded.AutoAwesomeMosaic, Icons.Outlined.AutoAwesomeMosaic),
        )
        items.forEach { (tab, filledIcon, outlinedIcon) ->
            val selected = tab == activeTab
            val bg by animateColorAsState(if (selected) palette.navActiveBg else Color.Transparent, label = "navBg")
            val tint by animateColorAsState(if (selected) palette.textPrimary else palette.textMuted, label = "navTint")
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(bg)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 20.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (selected) filledIcon else outlinedIcon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun WorkflowTimelineCard(steps: List<WorkflowStepUi>, cleaningSummary: String?) {
    val palette = LocalStarkPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.bgCard,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Unified Chained Pipeline", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Text("${steps.count { it.status == "completed" }}/${steps.size} steps", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen)
            }
            if (!cleaningSummary.isNullOrBlank()) {
                Text(cleaningSummary, style = MaterialTheme.typography.bodyMedium, color = palette.accentGreen, fontSize = 12.5.sp)
            }
            steps.forEach { step ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = if (step.status == "completed") palette.accentGreen else palette.accentCoral, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${step.stepNumber}. ${step.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                        if (step.detail.isNotBlank()) {
                            Text(step.detail, style = MaterialTheme.typography.labelMedium, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
fun FigureArtifactCard(chart: ChartArtifact, onSaveHd: () -> Unit) {
    val palette = LocalStarkPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.bgCard,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(chart.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    if (chart.subtitle.isNotBlank()) Text(chart.subtitle, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Surface(onClick = onSaveHd, shape = RoundedCornerShape(99.dp), color = palette.bgElevated, border = BorderStroke(1.dp, palette.borderSubtle)) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Download, "Save 300 DPI PNG", tint = palette.accentCoral, modifier = Modifier.size(14.dp))
                        Text("300 DPI", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgSheet)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(chart.summaryMetric.ifBlank { "Plotly Scientific Chart" }, style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                Text("Publication-Ready · Exportable", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
            }
        }
    }
}

@Composable
fun StarkDrawerContent(
    workSessions: List<WorkSession>,
    activeWorkId: String,
    projects: List<ProjectItem>,
    onSelectWork: (String) -> Unit,
    onCreateWork: () -> Unit,
    onTogglePinWork: (String) -> Unit,
    onMoveWorkToProject: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    val pinned = workSessions.filter { it.pinned }
    val recents = workSessions.filterNot { it.pinned }

    ModalDrawerSheet(drawerContainerColor = palette.bgOuter, drawerContentColor = palette.textPrimary, modifier = Modifier.width(304.dp)) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                StarkStarburstIcon(size = 24.dp)
                Text("STARK BioGen", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (pinned.isNotEmpty()) {
                    item { Text("Pinned", style = MaterialTheme.typography.labelMedium, color = palette.textMuted, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp, start = 6.dp)) }
                    items(pinned, key = { it.id }) { work ->
                        DrawerWorkRow(work, work.id == activeWorkId, projects, { onSelectWork(work.id) }, { onTogglePinWork(work.id) }, { pid -> onMoveWorkToProject(work.id, pid) })
                    }
                }
                item { Text("Recents", style = MaterialTheme.typography.labelMedium, color = palette.textMuted, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 6.dp)) }
                items(recents, key = { it.id }) { work ->
                    DrawerWorkRow(work, work.id == activeWorkId, projects, { onSelectWork(work.id) }, { onTogglePinWork(work.id) }, { pid -> onMoveWorkToProject(work.id, pid) })
                }
            }
            HorizontalDivider(color = palette.borderSubtle, modifier = Modifier.padding(vertical = 12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(Icons.Rounded.Settings, "Settings & Connectors", onOpenSettings)
                Surface(onClick = onCreateWork, shape = CircleShape, color = palette.ctaPillBg, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Edit, "New Work", tint = palette.ctaPillText, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerWorkRow(
    work: WorkSession,
    selected: Boolean,
    projects: List<ProjectItem>,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveToProject: (String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    var showMoveMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.bgCard else palette.bgOuter)
            .clickable { onSelect() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(work.title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val projectName = projects.firstOrNull { it.id == work.projectId }?.name
            if (!projectName.isNullOrBlank()) {
                Text(projectName, style = MaterialTheme.typography.labelSmall, color = palette.accentCoral, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            Icon(Icons.Rounded.DriveFileMove, "Move Work", tint = palette.textMuted, modifier = Modifier.size(18.dp).clickable { showMoveMenu = true })
            DropdownMenu(expanded = showMoveMenu, onDismissRequest = { showMoveMenu = false }, containerColor = palette.bgCard, border = BorderStroke(1.dp, palette.borderSubtle)) {
                DropdownMenuItem(
                    text = { Text(if (work.pinned) "Unpin Work" else "Pin Work", color = palette.textPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = palette.accentCoral) },
                    onClick = { showMoveMenu = false; onTogglePin() },
                )
                projects.forEach { proj ->
                    DropdownMenuItem(
                        text = { Text("Move to ${proj.name}", color = palette.textPrimary) },
                        onClick = { showMoveMenu = false; onMoveToProject(proj.id) },
                    )
                }
            }
        }
    }
}


/**
 * ChatGPT / Claude / Gemini-style rich Markdown renderer for Jetpack Compose.
 * Renders headings, bold/italic/inline-code spans, fenced code blocks with Copy button,
 * bordered Markdown tables, blockquotes, lists, and a one-tap DOCX/PDF/XLSX/PPTX export bar.
 */
@Composable
fun RichAiMarkdownView(
    markdown: String,
    title: String = "STARK BioGen Report",
    showExportBar: Boolean = true,
    onExportFormat: ((String) -> Unit)? = null,
) {
    val palette = LocalStarkPalette.current
    val clipboard = LocalClipboardManager.current
    val lines = remember(markdown) { markdown.replace("\r\n", "\n").split("\n") }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var i = 0
        while (i < lines.size) {
            val trimmed = lines[i].trim()
            if (trimmed.isEmpty()) { i++; continue }

            // Fenced code block
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim().ifBlank { "code" }
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                i++
                val codeText = codeLines.joinToString("\n")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF141312),
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(lang.uppercase(), style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            Text(
                                "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentCoral,
                                modifier = Modifier.clickable { clipboard.setText(AnnotatedString(codeText)) },
                            )
                        }
                        Text(
                            text = codeText,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE8E6E1),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        )
                    }
                }
                continue
            }

            // Headings
            val hMatch = Regex("^(#{1,4})\s+(.+)$").find(trimmed)
            if (hMatch != null) {
                val lvl = hMatch.groupValues[1].length
                val txt = hMatch.groupValues[2]
                val style = when (lvl) {
                    1 -> MaterialTheme.typography.titleLarge
                    2 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                }
                Text(
                    text = parseInlineMarkdown(txt, palette),
                    style = style,
                    fontWeight = FontWeight.SemiBold,
                    color = if (lvl >= 3) palette.accentCoral else palette.textPrimary,
                )
                i++
                continue
            }

            // Markdown table
            if (trimmed.contains("|") && i + 1 < lines.size && Regex("^\s*\|?[\s:-]+\|[\s|:-]*$").matches(lines[i + 1].trim())) {
                fun splitRow(r: String) = r.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
                val headers = splitRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].contains("|") && lines[i].trim().isNotEmpty()) {
                    rows.add(splitRow(lines[i]))
                    i++
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.bgCard,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(8.dp)) {
                        Row(
                            modifier = Modifier.background(Color.White.copy(alpha = 0.07f)).padding(vertical = 6.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            headers.forEach { h ->
                                Text(h, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, modifier = Modifier.widthIn(min = 84.dp))
                            }
                        }
                        rows.forEachIndexed { idx, row ->
                            Row(
                                modifier = Modifier
                                    .background(if (idx % 2 == 1) Color.White.copy(alpha = 0.03f) else Color.Transparent)
                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                headers.indices.forEach { ci ->
                                    Text(row.getOrNull(ci).orEmpty(), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.widthIn(min = 84.dp))
                                }
                            }
                        }
                    }
                }
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                val qText = trimmed.removePrefix(">").trim()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accentCoral.copy(alpha = 0.08f))
                        .padding(10.dp),
                ) {
                    Box(modifier = Modifier.width(3.dp).height(20.dp).background(palette.accentCoral))
                    Spacer(Modifier.width(10.dp))
                    Text(parseInlineMarkdown(qText, palette), style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = palette.textSecondary)
                }
                i++
                continue
            }

            // Bullet or numbered list item
            val ulMatch = Regex("^[-*+]\s+(.+)$").find(trimmed)
            val olMatch = Regex("^(\d+)\.\s+(.+)$").find(trimmed)
            if (ulMatch != null || olMatch != null) {
                val bullet = if (olMatch != null) "${olMatch.groupValues[1]}." else "•"
                val content = olMatch?.groupValues?.get(2) ?: ulMatch!!.groupValues[1]
                Row(modifier = Modifier.fillMaxWidth().padding(start = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(bullet, style = MaterialTheme.typography.bodyMedium, color = palette.accentCoral, fontWeight = FontWeight.SemiBold)
                    Text(parseInlineMarkdown(content, palette), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
                i++
                continue
            }

            // Default paragraph
            Text(
                text = parseInlineMarkdown(trimmed, palette),
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
            )
            i++
        }

        if (showExportBar && markdown.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.bgCard,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.clickable { clipboard.setText(AnnotatedString(markdown)) },
                ) {
                    Text("Copy", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                listOf("docx", "pdf", "xlsx", "pptx").forEach { fmt ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.bgCard,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.clickable { onExportFormat?.invoke(fmt) },
                    ) {
                        Text(fmt.uppercase(), style = MaterialTheme.typography.labelSmall, color = palette.accentCoral, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }
        }
    }
}

private fun parseInlineMarkdown(text: String, palette: StarkPalette): AnnotatedString = buildAnnotatedString {
    val regex = Regex("(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*)")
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
            tok.startsWith("`") && tok.endsWith("`") -> {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = palette.accentCoral, background = Color.White.copy(alpha = 0.08f))) {
                    append(" ${tok.substring(1, tok.length - 1)} ")
                }
            }
            tok.startsWith("*") && tok.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(tok.substring(1, tok.length - 1))
                }
            }
            else -> append(tok)
        }
        last = m.range.last + 1
    }
    if (last < text.length) append(text.substring(last))
}
