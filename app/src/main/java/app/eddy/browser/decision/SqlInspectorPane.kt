package app.eddy.browser.decision

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.R
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.DocumentFormat
import app.eddy.browser.ui.theme.FormatBadge
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.util.str
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private data class SqlPreset(val label: String, val query: String)

private val SQL_PRESETS = listOf(
    SqlPreset("Ranked Options", "SELECT name, weightedScore, notes FROM decision_candidates ORDER BY weightedScore DESC LIMIT 25"),
    SqlPreset("Matrices", "SELECT title, sortMode, updatedAt FROM decision_matrices ORDER BY updatedAt DESC LIMIT 20"),
    SqlPreset("Analyzed Docs", "SELECT fileName, mimeType, sizeBytes, summary FROM analyzed_documents ORDER BY createdAt DESC LIMIT 20"),
    SqlPreset("AI Sessions", "SELECT title, omicsModality, messageCount FROM ai_chat_sessions ORDER BY updatedAt DESC LIMIT 20"),
    SqlPreset("Downloads", "SELECT fileName, mimeType, status, totalBytes FROM downloads ORDER BY id DESC LIMIT 20"),
)

@Composable
fun SqlInspectorPane(vm: BrowserViewModel) {
    val studio = LocalStudioColors.current
    val scope = rememberCoroutineScope()
    val repo = vm.decisions
    val analyzedDocs by repo.analyzedDocs.collectAsStateWithLifecycle(emptyList())

    var tables by remember { mutableStateOf<List<SqlTableSummary>>(emptyList()) }
    var selectedTable by remember { mutableStateOf("decision_candidates") }
    var sqlText by remember { mutableStateOf(SQL_PRESETS.first().query) }
    var queryResult by remember { mutableStateOf<SqlQueryResult?>(null) }

    fun refreshTablesAndRun(query: String = sqlText) {
        scope.launch {
            tables = repo.listSqlTables()
            queryResult = repo.runReadOnlySql(query)
        }
    }

    LaunchedEffect(Unit) {
        refreshTablesAndRun(sqlText)
    }

    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Dimens.gutter, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Storage, null, tint = studio.aiPurple, modifier = Modifier.size(18.dp))
                    Text(
                        str(R.string.sql_tables_header),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = { refreshTablesAndRun() },
                    modifier = Modifier.testTag("sql_refresh_tables"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = str(R.string.sql_refresh))
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tables, key = { it.name }) { table ->
                    FilterChip(
                        selected = selectedTable == table.name,
                        onClick = {
                            selectedTable = table.name
                            val q = "SELECT * FROM \"${table.name}\" LIMIT 25"
                            sqlText = q
                            refreshTablesAndRun(q)
                        },
                        label = {
                            Text(
                                "${table.name} (${table.rowCount})",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = studio.aiPurpleSoft,
                            selectedLabelColor = studio.aiPurple,
                        ),
                        modifier = Modifier.testTag("sql_table_${table.name}"),
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SQL_PRESETS, key = { it.label }) { preset ->
                    AssistChip(
                        onClick = {
                            sqlText = preset.query
                            refreshTablesAndRun(preset.query)
                        },
                        label = { Text(preset.label) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = studio.elevatedCard),
                        modifier = Modifier.testTag("sql_preset_${preset.label.lowercase().replace(' ', '_')}"),
                    )
                }
            }
        }

        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sqlText,
                        onValueChange = { sqlText = it },
                        label = { Text(str(R.string.sql_query_label)) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("sql_query_input"),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            str(R.string.sql_readonly_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { refreshTablesAndRun(sqlText) },
                            modifier = Modifier.testTag("sql_run_button"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(str(R.string.sql_run_query))
                        }
                    }
                }
            }
        }

        queryResult?.let { result ->
            if (result.error != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().testTag("sql_error_banner"),
                    ) {
                        Text(
                            result.error,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            } else {
                item {
                    StudioCard(modifier = Modifier.fillMaxWidth().testTag("sql_result_card")) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "${result.rows.size} shown · ${result.rowCount} total row(s)",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = studio.aiPurple,
                                fontWeight = FontWeight.Bold,
                            )
                            if (result.columns.isEmpty()) {
                                Text(
                                    str(R.string.sql_no_columns),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(Modifier.horizontalScroll(rememberScrollState())) {
                                    Row(
                                        Modifier
                                            .background(studio.elevatedPill, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        result.columns.forEach { col ->
                                            Text(
                                                col,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = studio.aiPurple,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(min = 90.dp, max = 180.dp),
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = studio.hairlineBorder)
                                    if (result.rows.isEmpty()) {
                                        Text(
                                            str(R.string.sql_empty_rows),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                        )
                                    } else {
                                        result.rows.forEachIndexed { idx, row ->
                                            Row(
                                                Modifier
                                                    .background(
                                                        if (idx % 2 == 1) studio.recessedBar.copy(alpha = 0.55f)
                                                        else studio.elevatedCard,
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                row.forEach { cell ->
                                                    Text(
                                                        cell.ifBlank { "—" },
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.widthIn(min = 90.dp, max = 180.dp),
                                                    )
                                                }
                                            }
                                            if (idx < result.rows.lastIndex) {
                                                HorizontalDivider(color = studio.hairlineBorder.copy(alpha = 0.5f))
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

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                str(R.string.sql_analyzed_docs_header, analyzedDocs.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (analyzedDocs.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        str(R.string.sql_analyzed_docs_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(analyzedDocs, key = { it.id }) { doc ->
                StudioCard(
                    onClick = {
                        if (doc.sessionId.isNotBlank()) {
                            vm.biotechAgent.openSession(doc.sessionId)
                            vm.screen = Screen.BIOTECH_AGENT
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("analyzed_doc_${doc.id}"),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FormatBadge(
                            format = DocumentFormat.fromFile(doc.fileName, doc.mimeType),
                            size = 38.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                doc.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                doc.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${(doc.sizeBytes / 1024L).coerceAtLeast(1L)} KB · ${dateFormat.format(Date(doc.createdAt))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = studio.aiPurpleSoft,
                            border = BorderStroke(1.dp, studio.aiPurpleBorder),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = str(R.string.biotech_agent_title),
                                tint = studio.aiPurple,
                                modifier = Modifier.padding(7.dp).size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
