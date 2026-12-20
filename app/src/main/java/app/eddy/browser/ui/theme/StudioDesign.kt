package app.eddy.browser.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Layered Dark Studio + Focused Accents semantic color tokens.
 * Fuses stepped matte obsidian-charcoal depth (Claude / ChatGPT / Notion) with crisp
 * pastel spotlight cards and warm coral/purple focused accents (WPS Office / AI Studio).
 */
@Immutable
data class StudioColors(
    val isDark: Boolean,
    val obsidianBackground: Color,
    val recessedBar: Color,
    val elevatedCard: Color,
    val elevatedPill: Color,
    val hairlineBorder: Color,
    val coralAccent: Color,
    val onCoralAccent: Color,
    val aiPurple: Color,
    val aiPurpleSoft: Color,
    val aiPurpleBorder: Color,
    val userBubbleBlue: Color,
    val onUserBubbleBlue: Color,
    val heroBlush: Color,
    val onHeroBlush: Color,
    val heroBlushBorder: Color,
    val heroIce: Color,
    val onHeroIce: Color,
    val heroIceBorder: Color,
    val heroLavender: Color,
    val onHeroLavender: Color,
    val heroLavenderBorder: Color,
    val highContrastCta: Color,
    val onHighContrastCta: Color,
)

val DarkStudioColors = StudioColors(
    isDark = true,
    obsidianBackground = Color(0xFF0E0E10),
    recessedBar = Color(0xFF141417),
    elevatedCard = Color(0xFF1B1C20),
    elevatedPill = Color(0xFF25262C),
    hairlineBorder = Color(0xFF2C2E36),
    coralAccent = Color(0xFFF25C43),
    onCoralAccent = Color(0xFFFFFFFF),
    aiPurple = Color(0xFFA78BFA),
    aiPurpleSoft = Color(0xFF1F192E),
    aiPurpleBorder = Color(0xFF423269),
    userBubbleBlue = Color(0xFF1A2F4D),
    onUserBubbleBlue = Color(0xFFEAF2FF),
    // Soft pastel spotlight cards with crisp dark typography (WPS studio signature)
    heroBlush = Color(0xFFF1DCD8),
    onHeroBlush = Color(0xFF231311),
    heroBlushBorder = Color(0xFFE3C2BC),
    heroIce = Color(0xFFDCEBF8),
    onHeroIce = Color(0xFF0E2336),
    heroIceBorder = Color(0xFFBDD8F0),
    heroLavender = Color(0xFFE9E2FA),
    onHeroLavender = Color(0xFF20153D),
    heroLavenderBorder = Color(0xFFD0C2F2),
    highContrastCta = Color(0xFFF4F4F6),
    onHighContrastCta = Color(0xFF111215),
)

val LightStudioColors = StudioColors(
    isDark = false,
    obsidianBackground = Color(0xFFF5F6F9),
    recessedBar = Color(0xFFECEEF3),
    elevatedCard = Color(0xFFFFFFFF),
    elevatedPill = Color(0xFFEFEFF4),
    hairlineBorder = Color(0xFFDFE2EC),
    coralAccent = Color(0xFFE5533F),
    onCoralAccent = Color(0xFFFFFFFF),
    aiPurple = Color(0xFF7C3AED),
    aiPurpleSoft = Color(0xFFF3EEFF),
    aiPurpleBorder = Color(0xFFD8C6FF),
    userBubbleBlue = Color(0xFF1E40AF),
    onUserBubbleBlue = Color(0xFFFFFFFF),
    heroBlush = Color(0xFFFFEFEF),
    onHeroBlush = Color(0xFF3E1418),
    heroBlushBorder = Color(0xFFF6C8CE),
    heroIce = Color(0xFFEBF6FF),
    onHeroIce = Color(0xFF0E324B),
    heroIceBorder = Color(0xFFC2E1FA),
    heroLavender = Color(0xFFF2EEFF),
    onHeroLavender = Color(0xFF2B1B54),
    heroLavenderBorder = Color(0xFFD9CCFF),
    highContrastCta = Color(0xFF15161A),
    onHighContrastCta = Color(0xFFFFFFFF),
)

val LocalStudioColors = staticCompositionLocalOf { DarkStudioColors }

/** Tactile spring press scale modifier for studio cards and pills. */
@Composable
fun Modifier.springPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Signature circular elevated chrome icon button (48dp touch target, dark charcoal pill + hairline border),
 * matching Claude/ChatGPT mobile top controls.
 */
@Composable
fun StudioCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = LocalStudioColors.current.elevatedPill,
    borderColor: Color = LocalStudioColors.current.hairlineBorder,
    iconSize: Dp = 20.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .springPressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Custom asymmetric two-bar menu glyph inside a circular button (Claude/ChatGPT drawer trigger).
 */
@Composable
fun StudioDrawerButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = LocalStudioColors.current
    val fg = MaterialTheme.colorScheme.onSurface
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .springPressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(studio.elevatedPill)
                .border(1.dp, studio.hairlineBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Box(Modifier.size(width = 16.dp, height = 2.dp).clip(CircleShape).background(fg))
                Box(Modifier.size(width = 10.dp, height = 2.dp).clip(CircleShape).background(fg))
            }
        }
    }
}

/**
 * Grouped pill action container (Claude top-right `[Search | Filter]` or `[History | New | More]`).
 */
@Composable
fun StudioPillCluster(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val studio = LocalStudioColors.current
    Surface(
        shape = CircleShape,
        color = studio.elevatedPill,
        border = BorderStroke(1.dp, studio.hairlineBorder),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Consistent Material Symbol placed inside a soft rounded tinted tile (low-opacity fill + hairline border).
 */
@Composable
fun TintedIconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 12.dp,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    val bg = if (filled) tint else tint.copy(alpha = 0.15f)
    val iconTint = if (filled) Color.White else tint
    val borderColor = if (filled) tint else tint.copy(alpha = 0.28f)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

enum class DocumentFormat(
    val code: String,
    val startColor: Color,
    val endColor: Color,
) {
    WORD("W", Color(0xFF2B7BF6), Color(0xFF1A56C4)),
    SHEET("S", Color(0xFF22B066), Color(0xFF128047)),
    SLIDE("P", Color(0xFFFF8638), Color(0xFFD95A12)),
    PDF("PDF", Color(0xFFE8424F), Color(0xFFB31B2A)),
    IMAGE("IMG", Color(0xFF9353FF), Color(0xFF6729D6)),
    PYTHON("PY", Color(0xFF4F6BFF), Color(0xFF3144B8)),
    SEQUENCE("SEQ", Color(0xFF12B5B0), Color(0xFF0A7A76)),
    VARIANT("VCF", Color(0xFFF5A623), Color(0xFFC47A08)),
    ARCHIVE("ZIP", Color(0xFF64748B), Color(0xFF475569)),
    GENERIC("DOC", Color(0xFF5B657A), Color(0xFF3E4658));

    companion object {
        fun fromFile(fileName: String, mimeType: String = ""): DocumentFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val mime = mimeType.lowercase()
            return when {
                ext in setOf("doc", "docx", "rtf", "odt", "md") || "word" in mime -> WORD
                ext in setOf("xls", "xlsx", "csv", "tsv", "ods") || "spreadsheet" in mime || "csv" in mime -> SHEET
                ext in setOf("ppt", "pptx", "odp") || "presentation" in mime -> SLIDE
                ext == "pdf" || mime == "application/pdf" -> PDF
                ext in setOf("png", "jpg", "jpeg", "webp", "gif", "svg") || mime.startsWith("image/") -> IMAGE
                ext in setOf("py", "ipynb") -> PYTHON
                ext in setOf("fa", "fasta", "fq", "fastq", "gb", "h5ad") -> SEQUENCE
                ext in setOf("vcf", "bed", "gff", "gtf") -> VARIANT
                ext in setOf("zip", "gz", "tar", "7z", "rar") -> ARCHIVE
                else -> GENERIC
            }
        }
    }
}

/**
 * Custom-drawn rounded gradient format badge with a subtle diagonal specular sheen and
 * unmistakable color/letter coding (W blue, S green, P orange, PDF crimson, IMG violet, PY indigo).
 */
@Composable
fun FormatBadge(
    format: DocumentFormat,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(format.startColor, format.endColor)))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val sheen = Path().apply {
                moveTo(0f, 0f)
                lineTo(this@Canvas.size.width * 0.78f, 0f)
                lineTo(0f, this@Canvas.size.height * 0.78f)
                close()
            }
            drawPath(
                path = sheen,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                    start = Offset.Zero,
                    end = Offset(this@Canvas.size.width * 0.6f, this@Canvas.size.height * 0.6f),
                ),
            )
        }
        Text(
            text = format.code,
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (format.code.length > 1) 11.sp else 17.sp,
            letterSpacing = if (format.code.length > 1) (-0.3).sp else 0.sp,
        )
    }
}

/**
 * Stepped studio card with hairline border and optional tactile spring press feedback.
 */
@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalStudioColors.current.elevatedCard,
    borderColor: Color = LocalStudioColors.current.hairlineBorder,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier.springPressScale(interactionSource),
            content = content,
        )
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier,
            content = content,
        )
    }
}

enum class StudioTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    AGENT("Agent", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_tab_agent"),
    FILES("Files", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_tab_files"),
    HUB("Hub", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_tab_hub"),
}

/**
 * Thumb-friendly 4-tab Studio bottom navigation bar fusing WPS Office speed with Claude's active pill.
 * Always respects WindowInsets.navigationBars to avoid overlap with gesture pill or 3-button nav.
 */
@Composable
fun StudioBottomNavBar(
    activeTab: StudioTab,
    onSelect: (StudioTab) -> Unit,
    modifier: Modifier = Modifier,
    applyNavigationBarPadding: Boolean = true,
) {
    val studio = LocalStudioColors.current
    Surface(
        color = studio.recessedBar,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = if (applyNavigationBarPadding) Modifier.navigationBarsPadding() else Modifier,
        ) {
            HorizontalDivider(thickness = 1.dp, color = studio.hairlineBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val activeColor = if (tab == StudioTab.AGENT) studio.aiPurple else studio.coralAccent
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = interaction,
                                indication = androidx.compose.material3.ripple(bounded = true),
                                role = Role.Tab,
                                onClick = { onSelect(tab) },
                            )
                            .padding(vertical = 4.dp)
                            .testTag(tab.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) activeColor.copy(alpha = 0.16f) else Color.Transparent)
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
