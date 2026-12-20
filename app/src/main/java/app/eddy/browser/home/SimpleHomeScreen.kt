package app.eddy.browser.home

import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.eddy.browser.R
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.data.models.Settings
import app.eddy.browser.ui.onboarding.WelcomeSlideMapScreen
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.util.str

private const val TOUR_PREFS = "stark_biogen_onboarding"
private const val TOUR_SEEN_KEY = "slide_map_seen_v4"

/**
 * Simple Gemini/Claude-style Chat-first landing page.
 * All underlying skills and analysis scripts remain hidden behind the unified API & auto-router.
 */
@Composable
fun SimpleHomeScreen(vm: BrowserViewModel, settings: Settings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(TOUR_PREFS, Context.MODE_PRIVATE) }
    var showTour by remember { mutableStateOf(!prefs.getBoolean(TOUR_SEEN_KEY, false)) }

    if (showTour) {
        WelcomeSlideMapScreen(
            onFinished = {
                prefs.edit().putBoolean(TOUR_SEEN_KEY, true).apply()
                showTour = false
            },
            modifier = modifier,
        )
        return
    }

    val studio = LocalStudioColors.current
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.studioDrawerOpen = true }, modifier = Modifier.testTag("home_open_drawer")) {
                    Icon(Icons.Rounded.Menu, str(R.string.studio_open_drawer))
                }
                Text("STARK BioGen", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = { showTour = true }) {
                    Text("Guide")
                }
                IconButton(onClick = { vm.menuVisible = true }, modifier = Modifier.testTag("home_menu_btn")) {
                    Icon(Icons.Rounded.Tune, str(R.string.menu))
                }
            }

            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().testTag("home_simple"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studio.aiPurpleSoft,
                            border = BorderStroke(1.dp, studio.aiPurpleBorder),
                        ) {
                            Text(
                                "Auto-Routing Scientific AI",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = studio.aiPurple,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "What would you like to explore?",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Drop a dataset, browse a paper, or ask anything. Cleaning, analysis, and charts run automatically step by step.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    // Primary Simple Chat Bar (Gemini / Claude style)
                    item {
                        Surface(
                            onClick = { vm.screen = Screen.BIOTECH_AGENT },
                            shape = RoundedCornerShape(22.dp),
                            color = studio.elevatedCard,
                            border = BorderStroke(1.2.dp, studio.aiPurpleBorder),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag("home_biotech_agent_card"),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = studio.aiPurple, modifier = Modifier.size(24.dp))
                                Text(
                                    "Ask STARK BioGen or attach project files…",
                                    Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = studio.aiPurple)
                            }
                        }
                    }

                    // Soft Eye-Friendly Sector Cards (Auto-Routing)
                    item {
                        SectorCard(
                            title = "Analyze & Clean a Dataset",
                            description = "Attach CSV, Excel, or TSV — auto-cleaned before charts & statistics.",
                            icon = Icons.Rounded.Assessment,
                            container = studio.heroIce,
                            foreground = studio.onHeroIce,
                            border = studio.heroIceBorder,
                            tag = "home_sector_dataset",
                            onClick = { vm.screen = Screen.BIOTECH_AGENT },
                        )
                    }
                    item {
                        SectorCard(
                            title = "Browse & Evaluate a Research Paper",
                            description = "Open PubMed, bioRxiv, or any paper link and tap Analyze Paper.",
                            icon = Icons.Rounded.Public,
                            container = studio.heroLavender,
                            foreground = studio.onHeroLavender,
                            border = studio.heroLavenderBorder,
                            tag = "home_sector_browser",
                            onClick = vm::startEditing,
                        )
                    }
                    item {
                        SectorCard(
                            title = "Genomics & Sequences",
                            description = "RNA-seq, FASTA/FASTQ quality checks, and biological pathways.",
                            icon = Icons.Rounded.Biotech,
                            container = studio.elevatedCard,
                            foreground = ink,
                            border = studio.hairlineBorder,
                            tag = "home_sector_genomics",
                            onClick = { vm.screen = Screen.BIOTECH_AGENT },
                        )
                    }
                    item {
                        SectorCard(
                            title = "Plan a Study or Interpret Results",
                            description = "Get clear statistical guidance, controls, and structured summaries.",
                            icon = Icons.Rounded.Science,
                            container = studio.elevatedCard,
                            foreground = ink,
                            border = studio.hairlineBorder,
                            tag = "home_sector_study",
                            onClick = { vm.screen = Screen.BIOTECH_AGENT },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectorCard(
    title: String,
    description: String,
    icon: ImageVector,
    container: Color,
    foreground: Color,
    border: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = foreground,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth().heightIn(min = 78.dp).testTag(tag),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Icon(icon, null, Modifier.size(26.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = foreground.copy(alpha = 0.82f))
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp))
        }
    }
}
