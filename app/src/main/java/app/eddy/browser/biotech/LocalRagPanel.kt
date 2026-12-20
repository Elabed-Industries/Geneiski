package app.eddy.browser.biotech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalRagPanel(
    chunks: List<RagChunkItem>,
    cacheEntries: List<RagCacheItem>,
    ragOnlyMode: Boolean,
    lastRagAnswer: RagAnswer?,
    isQuerying: Boolean,
    onToggleRagOnlyMode: (Boolean) -> Unit,
    onAskRag: (query: String, sourceFilter: String) -> Unit,
    onAddCustomNote: (title: String, body: String, sourceType: String) -> Unit,
    onReindexWorkspace: () -> Unit,
    onClearCache: () -> Unit,
    onDeleteDoc: (docId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("all") }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var noteType by remember { mutableStateOf("manual") }
    var showAddNote by remember { mutableStateOf(false) }

    val stats = remember(chunks) { LocalTfIdfVectorIndex.computeStats(chunks) }
    val totalHits = remember(cacheEntries) { cacheEntries.sumOf { it.hitCount } }
    val totalTokensSaved = remember(cacheEntries) { cacheEntries.sumOf { it.tokensSavedEstimate } }

    val filteredChunks = remember(chunks, activeFilter) {
        when (activeFilter) {
            "all" -> chunks
            "transcript" -> chunks.filter { it.sourceType == "transcript" || it.sourceType == "work_memory" }
            else -> chunks.filter { it.sourceType == activeFilter }
        }
    }
    val groupedDocs = remember(filteredChunks) {
        filteredChunks.groupBy { it.docId }.values.mapNotNull { docChunks ->
            val first = docChunks.firstOrNull() ?: return@mapNotNull null
            Triple(first.docId, first.docTitle to first.sourceType, docChunks.size)
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Telemetry & Index Stats Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.bgCard,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.LibraryBooks, null, tint = palette.accentGreen, modifier = Modifier.size(20.dp))
                        Text("TF-IDF + Vector RAG", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Surface(shape = RoundedCornerShape(99.dp), color = palette.bgElevated) {
                        Text(
                            "~$totalTokensSaved saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accentGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    "${stats.totalChunks} chunks · ${stats.vocabSize} TF-IDF terms · ${stats.vectorDims}-d vectors · ${stats.manualChunks} manual / ${stats.transcriptChunks} transcript · $totalHits cache hit(s).",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Strict 0-Token Mode in Work", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Text("Answer Work prompts strictly from local TF-IDF + Vector index.", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    }
                    Switch(
                        checked = ragOnlyMode,
                        onCheckedChange = onToggleRagOnlyMode,
                        modifier = Modifier.testTag("rag_only_mode_switch"),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onReindexWorkspace,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("rag_reindex_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = palette.accentBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Re-index Manuals & Transcripts", color = palette.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { showAddNote = !showAddNote },
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("rag_add_note_toggle"),
                    ) {
                        Icon(Icons.Outlined.NoteAdd, null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (showAddNote) "Close Form" else "Add Manual / Note", color = palette.textPrimary)
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("rag_clear_cache_button"),
                    ) {
                        Icon(Icons.Outlined.AutoDelete, null, tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Clear Cache", color = palette.textSecondary)
                    }
                }
            }
        }

        // Optional Add Manual / Transcript / Note Card
        if (showAddNote) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bgCard,
                border = BorderStroke(1.dp, palette.accentCoral),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Index Manual, Transcript, or Note (0 Tokens)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("manual" to "Manual", "transcript" to "Transcript", "custom_doc" to "Note").forEach { (key, label) ->
                            val sel = noteType == key
                            Surface(
                                onClick = { noteType = key },
                                shape = RoundedCornerShape(99.dp),
                                color = if (sel) palette.ctaPillBg else palette.bgSheet,
                                border = BorderStroke(1.dp, if (sel) palette.ctaPillBg else palette.borderSubtle),
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.ctaPillText else palette.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title (e.g., Assay SOP v3)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("rag_note_title_input"),
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Paste manual text, transcript, CSV snippet, or findings...") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("rag_note_body_input"),
                    )
                    Button(
                        onClick = {
                            if (noteTitle.isNotBlank() && noteBody.isNotBlank()) {
                                onAddCustomNote(noteTitle.trim(), noteBody.trim(), noteType)
                                noteTitle = ""
                                noteBody = ""
                                showAddNote = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                        modifier = Modifier.testTag("rag_save_note_button"),
                    ) {
                        Text("Embed & Index Locally")
                    }
                }
            }
        }

        // Source Filter Chips + Search Box
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.bgCard,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Offline Search Over Manuals & Transcripts", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        listOf(
                            "all" to "All",
                            "manual" to "Manuals",
                            "transcript" to "Transcripts",
                            "sample_dataset" to "Datasets",
                            "artifact" to "Artifacts",
                            "custom_doc" to "Notes",
                        ),
                    ) { (key, label) ->
                        val selected = activeFilter == key
                        Surface(
                            onClick = { activeFilter = key },
                            shape = RoundedCornerShape(99.dp),
                            color = if (selected) palette.accentCoral else palette.bgSheet,
                            border = BorderStroke(1.dp, if (selected) palette.accentCoral else palette.borderSubtle),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("rag_filter_$key"),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) palette.ctaPillText else palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("e.g., oral bioavailability, Welch t-test, Volcano FDR...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("rag_query_input"),
                    )
                    Button(
                        onClick = { if (query.isNotBlank() && !isQuerying) onAskRag(query.trim(), activeFilter) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                        modifier = Modifier.height(52.dp).testTag("rag_query_button"),
                    ) {
                        Icon(Icons.Rounded.Search, "Query Local RAG", modifier = Modifier.size(18.dp))
                    }
                }
                if (lastRagAnswer != null) {
                    if (lastRagAnswer.hits.isNotEmpty()) {
                        val top = lastRagAnswer.hits.first()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ScorePill("TF-IDF", top.tfidfScore, palette.accentBlue)
                            ScorePill("Vector", top.vectorScore, palette.accentGreen)
                            ScorePill("BM25", top.bm25Score, palette.accentCoral)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.bgSheet, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        RichAiMarkdownView(
                            markdown = lastRagAnswer.answerMarkdown,
                            showExportBar = false,
                        )
                    }
                }
            }
        }

        // Indexed Sources List
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.bgCard,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Indexed Sources (${groupedDocs.size})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(2.dp))
                groupedDocs.forEachIndexed { idx, (docId, meta, count) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(meta.first, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${meta.second} · $count chunk(s) · 128-d vec", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                        IconButton(onClick = { onDeleteDoc(docId) }) {
                            Icon(Icons.Outlined.DeleteOutline, "Remove from RAG", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < groupedDocs.lastIndex) HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun ScorePill(label: String, value: Double, color: androidx.compose.ui.graphics.Color) {
    val palette = LocalStarkPalette.current
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = palette.bgElevated,
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            "$label ${String.format(java.util.Locale.US, "%.2f", value)}",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}
