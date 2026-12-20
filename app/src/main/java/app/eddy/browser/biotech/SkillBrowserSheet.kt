package app.eddy.browser.biotech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SampleDatasetStrip(
    onSelectPreset: (SampleDatasetPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "One-Tap Sample Datasets",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textMuted,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(SampleDatasets.presets, key = { it.id }) { preset ->
                Surface(
                    onClick = { onSelectPreset(preset) },
                    shape = RoundedCornerShape(16.dp),
                    color = palette.bgCard,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.width(236.dp).minimumInteractiveComponentSize().testTag("sample_preset_${preset.id}"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.TableChart, null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                            Text(preset.domain, style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                        }
                        Text(preset.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(preset.subtitle, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun SkillBrowserDialog(
    forTerminal: Boolean,
    onDismiss: () -> Unit,
    onSelectForWork: (skillId: String, draftPrompt: String) -> Unit,
    onSelectForTerminal: (skillId: String, command: String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedRoute by remember { mutableStateOf<String?>(null) }

    val catalog by produceState<SkillCatalog?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.assets.open("biogen/skills-index.json").bufferedReader().use { it.readText() }
                SkillCatalog { raw }.also { it.allSkills() }
            }.getOrNull()
        }
    }

    val totalCount = remember(catalog) { catalog?.allSkills()?.size ?: 0 }
    val routes = remember(catalog) { catalog?.routes().orEmpty() }
    val matches = remember(catalog, query, selectedRoute) {
        catalog?.search(query = query, routeFilter = selectedRoute, limit = 80).orEmpty()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.bgOuter,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 760.dp)
                .fillMaxHeight(0.88f),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Scientific Skill Browser",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            if (totalCount > 0) "$totalCount indexed skills · Tap to ${if (forTerminal) "insert CLI template" else "draft into Work"}"
                            else "Loading bundled skill catalog...",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_skill_browser")) {
                        Icon(Icons.Rounded.Close, "Close skill browser", tint = palette.textPrimary)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search DESeq2, survival, ATAC-seq, PubChem, CRISPR...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.textMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("skill_search_input"),
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        RouteFilterChip(
                            label = "All",
                            selected = selectedRoute == null,
                            onClick = { selectedRoute = null },
                        )
                    }
                    items(routes) { route ->
                        RouteFilterChip(
                            label = route.replaceFirstChar { it.uppercase() },
                            selected = selectedRoute == route,
                            onClick = { selectedRoute = if (selectedRoute == route) null else route },
                        )
                    }
                }

                if (catalog == null) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accentCoral)
                    }
                } else if (matches.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("No skills matched \"$query\".", style = MaterialTheme.typography.bodyMedium, color = palette.textMuted)
                    }
                } else {
                    Text(
                        "Showing ${matches.size} match(es)",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                    )
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(matches, key = { it.id }) { skill ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bgCard,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Outlined.Science, null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                                            Text(skill.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Surface(shape = RoundedCornerShape(99.dp), color = palette.bgElevated) {
                                            Text(
                                                skill.route,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (skill.route) {
                                                    "statistics", "qc", "integrated" -> palette.accentGreen
                                                    "studio", "lab" -> palette.accentBlue
                                                    else -> palette.accentCoral
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                    Text("${skill.id} · tool: ${skill.tool}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(skill.scope.ifBlank { skill.description }, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        Surface(
                                            onClick = {
                                                if (forTerminal) {
                                                    val suggestedCmd = "echo \"Skill ${skill.id} | tool: ${skill.tool} | route: ${skill.route}\""
                                                    onSelectForTerminal(skill.id, suggestedCmd)
                                                } else {
                                                    val draft = catalog!!.draft(skill)
                                                    onSelectForWork(skill.id, draft)
                                                }
                                            },
                                            shape = RoundedCornerShape(99.dp),
                                            color = palette.ctaPillBg,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Icon(
                                                    if (forTerminal) Icons.Rounded.Terminal else Icons.Rounded.AutoAwesome,
                                                    null,
                                                    tint = palette.ctaPillText,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    if (forTerminal) "Inspect in Terminal" else "Draft in Work",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = palette.ctaPillText,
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
        }
    }
}

@Composable
private fun RouteFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        color = if (selected) palette.ctaPillBg else palette.bgCard,
        border = BorderStroke(1.dp, if (selected) palette.ctaPillBg else palette.borderSubtle),
        modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) palette.ctaPillText else palette.textSecondary,
            )
        }
    }
}
