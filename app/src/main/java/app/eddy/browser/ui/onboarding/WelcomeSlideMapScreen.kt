package app.eddy.browser.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.eddy.browser.biotech.StarkStarburstIcon
import app.eddy.browser.biotech.LocalStarkPalette
import kotlinx.coroutines.launch

private data class SlideMapPage(
    val badge: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val chips: List<String>,
)

/**
 * Calm animated Entrance Slide Map introducing STARK BioGen's scientific capabilities
 * without exposing underlying scripts or technical complexity.
 */
@Composable
fun WelcomeSlideMapScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    val scope = rememberCoroutineScope()
    val slides = listOf(
        SlideMapPage(
            badge = "AUTO-ROUTING AI",
            title = "Drop Any File or Ask Anything",
            description = "No menus or scripts to hunt for. STARK BioGen classifies your dataset or question across 8 scientific domains automatically.",
            icon = Icons.Rounded.AutoAwesome,
            accent = palette.accentCoral,
            chips = listOf("Drug Discovery", "ADMET & PK", "Multi-Omics"),
        ),
        SlideMapPage(
            badge = "CLEAN BEFORE VISUALIZE",
            title = "Automatic Data Cleaning & 300-DPI Figures",
            description = "Every file is audited for missing values, duplicates, and outliers before generating interactive charts and publication-ready PNGs.",
            icon = Icons.Rounded.CleaningServices,
            accent = palette.accentGreen,
            chips = listOf("Quality Audit", "Boxplots & Radar", "300 DPI PNG"),
        ),
        SlideMapPage(
            badge = "ORGANIZED PROJECTS",
            title = "Work, Projects & One-Tap ZIP Vault",
            description = "Organize every Work into Projects, control your Manuscript sections, and bundle everything into a ZIP archived and emailed to you.",
            icon = Icons.Rounded.Timeline,
            accent = palette.accentBlue,
            chips = listOf("Projects", "Manuscript Studio", "Auto ZIP + Email"),
        ),
        SlideMapPage(
            badge = "AGENTIC BROWSING & LOCAL SHELL",
            title = "Paper Browser + Local Terminal",
            description = "Evaluate PubMed papers in one tap and run local Termux/shell commands guided by the built-in AI assistant.",
            icon = Icons.Rounded.Description,
            accent = palette.accentCoral,
            chips = listOf("Paper Browser", "Termux Local", "AI Assistant"),
        ),
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val floatAnim = rememberInfiniteTransition(label = "slideFloat")
    val yOffset by floatAnim.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "floatY",
    )

    Surface(modifier = modifier.fillMaxSize(), color = palette.bgOuter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StarkStarburstIcon(size = 22.dp)
                    Text("STARK BioGen", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                TextButton(onClick = onFinished, modifier = Modifier.testTag("skip_slide_map_button")) {
                    Text("Skip", color = palette.textSecondary)
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { pageIndex ->
                val slide = slides[pageIndex]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = palette.bgCard,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier
                            .size(92.dp)
                            .offset(y = yOffset.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = slide.icon,
                                contentDescription = null,
                                tint = slide.accent,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = slide.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = slide.accent,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = slide.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        slide.chips.forEach { chip ->
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                            ) {
                                Text(
                                    text = chip,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Pager dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                slides.indices.forEach { i ->
                    val selected = pagerState.currentPage == i
                    val width by animateDpAsState(if (selected) 22.dp else 7.dp, label = "dotW")
                    val color by animateColorAsState(
                        if (selected) palette.accentCoral else palette.borderSubtle,
                        label = "dotC",
                    )
                    Box(
                        modifier = Modifier
                            .height(7.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            val isLast = pagerState.currentPage == slides.lastIndex
            Button(
                onClick = {
                    if (isLast) {
                        onFinished()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.ctaPillBg,
                    contentColor = palette.ctaPillText,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("next_slide_button"),
            ) {
                Text(if (isLast) "Start Discovering" else "Next")
            }
        }
    }
}
