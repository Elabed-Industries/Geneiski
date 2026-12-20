package app.eddy.browser.biotech

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlin.math.min

enum class ArtifactViewMode(val label: String) {
    CHART("Chart"),
    TABLE("Table"),
    MARKDOWN("Markdown"),
    ZIP("ZIP"),
}

private data class ZipEntryPreview(
    val name: String,
    val sizeBytes: Long,
    val compressedBytes: Long,
)

private data class LoadedArtifactContent(
    val textContent: String = "",
    val bitmap: Bitmap? = null,
    val zipEntries: List<ZipEntryPreview> = emptyList(),
    val zipTotalBytes: Long = 0L,
    val fileSizeBytes: Long = 0L,
)

@Composable
fun ArtifactViewerPane(
    item: ArtifactItem,
    isEmbeddedPane: Boolean,
    onBack: () -> Unit,
    onShare: (ArtifactItem) -> Unit,
    onExportChartPng: (ChartArtifact) -> Unit,
    onDelete: (ArtifactItem) -> Unit,
    onNotify: (String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current

    var loaded by remember(item.id, item.localFilePath) { mutableStateOf(LoadedArtifactContent()) }

    LaunchedEffect(item.id, item.localFilePath, item.previewMarkdown) {
        loaded = withContext(Dispatchers.IO) {
            val file = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
            val ext = (file?.extension ?: item.title.substringAfterLast('.', "")).lowercase(Locale.US)
            val isZip = ext == "zip" || item.category.contains("ZIP", ignoreCase = true)
            val isPng = ext in setOf("png", "jpg", "jpeg", "webp")
            val text = when {
                isZip || isPng -> ""
                item.previewMarkdown.isNotBlank() -> formatArtifactPreview(item.title, item.previewMarkdown)
                file != null && file.length() <= 512_000L -> formatArtifactPreview(
                    item.title,
                    runCatching { file.readText() }.getOrDefault(""),
                )
                else -> ""
            }
            val bmp = if (isPng && file != null) {
                runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            } else null
            val zipInfo = if (isZip && file != null) {
                runCatching {
                    ZipFile(file).use { zf ->
                        val list = zf.entries().asSequence()
                            .filterNot { it.isDirectory }
                            .map { e ->
                                ZipEntryPreview(
                                    name = e.name,
                                    sizeBytes = e.size.coerceAtLeast(0L),
                                    compressedBytes = e.compressedSize.coerceAtLeast(0L),
                                )
                            }
                            .toList()
                        list to file.length()
                    }
                }.getOrDefault(emptyList<ZipEntryPreview>() to file.length())
            } else emptyList<ZipEntryPreview>() to (file?.length() ?: 0L)
            LoadedArtifactContent(
                textContent = text,
                bitmap = bmp,
                zipEntries = zipInfo.first,
                zipTotalBytes = zipInfo.second,
                fileSizeBytes = file?.length() ?: text.length.toLong(),
            )
        }
    }

    val defaultMode = remember(item.id, item.category, item.title) {
        when {
            item.category.contains("ZIP", true) || item.title.endsWith(".zip", true) -> ArtifactViewMode.ZIP
            item.category.contains("Figure", true) || item.chartRef != null || item.title.endsWith(".png", true) -> ArtifactViewMode.CHART
            item.category.contains("Data", true) || item.title.endsWith(".csv", true) || item.title.endsWith(".tsv", true) -> ArtifactViewMode.TABLE
            else -> ArtifactViewMode.MARKDOWN
        }
    }
    var activeMode by remember(item.id) { mutableStateOf(defaultMode) }

    val availableModes = remember(item.id, item.category, item.chartRef, loaded.textContent, loaded.zipEntries) {
        buildList {
            if (item.chartRef != null || loaded.bitmap != null || item.title.endsWith(".png", true)) add(ArtifactViewMode.CHART)
            val isCodeOrNotebook = item.title.endsWith(".ipynb", true) || item.title.endsWith(".py", true) || item.title.endsWith(".json", true)
            if (!isCodeOrNotebook && (loaded.textContent.contains(",") || loaded.textContent.contains("\t") || item.title.endsWith(".csv", true) || item.title.endsWith(".tsv", true))) {
                add(ArtifactViewMode.TABLE)
            }
            if (loaded.textContent.isNotBlank() || item.category.contains("Manuscript", true) || isCodeOrNotebook) add(ArtifactViewMode.MARKDOWN)
            if (item.category.contains("ZIP", true) || item.title.endsWith(".zip", true) || loaded.zipEntries.isNotEmpty()) add(ArtifactViewMode.ZIP)
            if (isEmpty()) add(defaultMode)
        }.distinct()
    }

    Surface(
        color = if (isEmbeddedPane) palette.bgSheet else palette.bgOuter,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isEmbeddedPane) Modifier else Modifier.statusBarsPadding())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isEmbeddedPane) {
                    CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close viewer", onBack, modifier = Modifier.testTag("artifact_viewer_back"))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${item.category} · ${item.subtitle}" + if (loaded.fileSizeBytes > 0) " · ${formatBytes(loaded.fileSizeBytes)}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.chartRef != null) {
                    CircleIconButton(
                        Icons.Rounded.Download,
                        "Export 300-DPI PNG",
                        onClick = { onExportChartPng(item.chartRef) },
                        modifier = Modifier.testTag("artifact_viewer_export_png"),
                    )
                }
                CircleIconButton(
                    Icons.Rounded.Share,
                    "Share artifact",
                    onClick = { onShare(item) },
                    modifier = Modifier.testTag("artifact_viewer_share"),
                )
                IconButton(
                    onClick = { onDelete(item) },
                    modifier = Modifier.testTag("artifact_viewer_delete"),
                ) {
                    Icon(Icons.Outlined.Delete, "Delete artifact", tint = palette.textMuted, modifier = Modifier.size(20.dp))
                }
            }

            // Mode Tabs
            if (availableModes.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableModes) { mode ->
                        val selected = mode == activeMode
                        val icon = when (mode) {
                            ArtifactViewMode.CHART -> Icons.Rounded.BarChart
                            ArtifactViewMode.TABLE -> Icons.Outlined.TableChart
                            ArtifactViewMode.MARKDOWN -> Icons.Outlined.Description
                            ArtifactViewMode.ZIP -> Icons.Outlined.FolderZip
                        }
                        Surface(
                            onClick = { activeMode = mode },
                            shape = RoundedCornerShape(99.dp),
                            color = if (selected) palette.ctaPillBg else palette.bgCard,
                            border = BorderStroke(1.dp, if (selected) palette.ctaPillBg else palette.borderSubtle),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("artifact_mode_${mode.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(icon, null, tint = if (selected) palette.ctaPillText else palette.textSecondary, modifier = Modifier.size(16.dp))
                                Text(mode.label, style = MaterialTheme.typography.labelMedium, color = if (selected) palette.ctaPillText else palette.textPrimary)
                            }
                        }
                    }
                }
            }

            // Content Body
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.bgCard,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when (activeMode) {
                    ArtifactViewMode.CHART -> ChartViewerContent(
                        chart = item.chartRef,
                        bitmap = loaded.bitmap,
                        onExportPng = { item.chartRef?.let(onExportChartPng) },
                    )
                    ArtifactViewMode.TABLE -> TableViewerContent(
                        csvText = loaded.textContent,
                        emptyHint = "No tabular CSV/TSV content is stored for this artifact yet.",
                    )
                    ArtifactViewMode.MARKDOWN -> MarkdownViewerContent(
                        markdown = loaded.textContent,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(item.title, loaded.textContent))
                            onNotify("Copied text to clipboard")
                        },
                    )
                    ArtifactViewMode.ZIP -> ZipViewerContent(
                        entries = loaded.zipEntries,
                        totalBytes = loaded.zipTotalBytes,
                        hasFile = item.localFilePath?.let { File(it).exists() } == true,
                        onShare = { onShare(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartViewerContent(
    chart: ChartArtifact?,
    bitmap: Bitmap?,
    onExportPng: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val plotSpec = remember(chart?.plotlyJson) { InteractiveScientificCharts.parsePlotSpec(chart) }
    var visibleTraces by remember(plotSpec) {
        mutableStateOf(plotSpec?.traces?.map { it.name }?.toSet().orEmpty())
    }
    var selectedPlotPoint by remember(plotSpec) {
        val firstTrace = plotSpec?.traces?.firstOrNull()
        val firstPt = firstTrace?.points?.firstOrNull()
        mutableStateOf(
            if (firstTrace != null && firstPt != null) SelectedPlotPoint(firstTrace.name, firstTrace.colorRole, firstPt) else null,
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(chart?.title ?: "Publication Figure", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    chart?.summaryMetric?.ifBlank { "Pinch to zoom · Tap any point to inspect" } ?: "Pinch to zoom & pan",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentCoral,
                )
            }
            if (scale > 1.02f || offset != Offset.Zero) {
                Surface(
                    onClick = { scale = 1f; offset = Offset.Zero },
                    shape = RoundedCornerShape(99.dp),
                    color = palette.bgElevated,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Refresh, "Reset zoom", tint = palette.textPrimary, modifier = Modifier.size(14.dp))
                        Text("Reset", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                    }
                }
            }
        }

        if (bitmap == null && plotSpec != null && plotSpec.traces.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                plotSpec.traces.forEach { trace ->
                    val enabled = trace.name in visibleTraces
                    val chipColor = when (trace.colorRole) {
                        "green" -> palette.accentGreen
                        "blue" -> palette.accentBlue
                        "muted" -> palette.textMuted
                        else -> palette.accentCoral
                    }
                    Surface(
                        onClick = {
                            val next = if (enabled && visibleTraces.size > 1) visibleTraces - trace.name else visibleTraces + trace.name
                            visibleTraces = next
                        },
                        shape = RoundedCornerShape(99.dp),
                        color = if (enabled) chipColor.copy(alpha = 0.16f) else palette.bgSheet,
                        border = BorderStroke(1.dp, if (enabled) chipColor else palette.borderSubtle),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            trace.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (enabled) palette.textPrimary else palette.textMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bgSheet)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (scale * zoom).coerceIn(1f, 4f)
                        scale = next
                        offset = if (next > 1f) {
                            Offset(
                                x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                y = (offset.y + pan.y).coerceIn(-400f, 400f),
                            )
                        } else Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = chart?.title ?: "Figure PNG",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .padding(10.dp),
                )
            } else if (plotSpec != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .padding(16.dp),
                ) {
                    InteractiveScientificPlotCanvas(
                        spec = plotSpec,
                        visibleTraceNames = visibleTraces,
                        selectedPoint = selectedPlotPoint,
                        onSelectPoint = { selectedPlotPoint = it },
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Image, null, tint = palette.textMuted, modifier = Modifier.size(36.dp))
                    Text("Tap Export to render 1800×1200 300-DPI PNG", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            }
        }

        if (bitmap == null && plotSpec != null && selectedPlotPoint != null) {
            val sel = selectedPlotPoint!!
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.bgSheet,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sel.point.label, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${sel.traceName} · ${sel.point.xLabel}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    }
                    Text(
                        InteractiveScientificCharts.formatCompact(sel.point.yNum),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accentGreen,
                    )
                }
            }
        }

        if (chart != null && bitmap == null) {
            Surface(
                onClick = onExportPng,
                shape = RoundedCornerShape(99.dp),
                color = palette.ctaPillBg,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Download, null, tint = palette.ctaPillText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Render & Save 300-DPI PNG", style = MaterialTheme.typography.labelMedium, color = palette.ctaPillText)
                }
            }
        }
    }
}

@Composable
private fun TableViewerContent(csvText: String, emptyHint: String) {
    val palette = LocalStarkPalette.current
    var filterQuery by remember(csvText) { mutableStateOf("") }

    val parsed = remember(csvText) {
        val lines = csvText.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) emptyList<String>() to emptyList<List<String>>()
        else {
            val delim = if (lines.first().count { it == '\t' } > lines.first().count { it == ',' }) '\t' else ','
            val headers = splitCsvRow(lines.first(), delim)
            val rows = lines.drop(1).map { row ->
                val cells = splitCsvRow(row, delim)
                List(headers.size) { idx -> cells.getOrElse(idx) { "" } }
            }
            headers to rows
        }
    }
    val headers = parsed.first
    val allRows = parsed.second
    val filteredRows = remember(allRows, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) allRows else allRows.filter { row -> row.any { it.lowercase(Locale.US).contains(q) } }
    }

    if (headers.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(emptyHint, style = MaterialTheme.typography.bodyMedium, color = palette.textMuted)
        }
        return
    }

    val hScroll = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter ${allRows.size} rows × ${headers.size} cols...") },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.textMuted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            Surface(shape = RoundedCornerShape(12.dp), color = palette.bgElevated) {
                Text("${filteredRows.size} rows", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.bgSheet)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                .horizontalScroll(hScroll),
        ) {
            // Sticky Header Row
            Row(modifier = Modifier.background(palette.bgElevated).padding(vertical = 10.dp, horizontal = 8.dp)) {
                headers.forEach { header ->
                    Text(
                        text = header,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentCoral,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(124.dp).padding(horizontal = 6.dp),
                    )
                }
            }
            HorizontalDivider(color = palette.borderSubtle)
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(filteredRows.take(250)) { idx, row ->
                    Row(
                        modifier = Modifier
                            .background(if (idx % 2 == 0) Color.Transparent else palette.bgCard.copy(alpha = 0.55f))
                            .padding(vertical = 9.dp, horizontal = 8.dp),
                    ) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(124.dp).padding(horizontal = 6.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
private fun MarkdownViewerContent(markdown: String, onCopy: () -> Unit) {
    val palette = LocalStarkPalette.current
    if (markdown.isBlank()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No text or Markdown preview available for this artifact.", style = MaterialTheme.typography.bodyMedium, color = palette.textMuted)
        }
        return
    }
    val lines = remember(markdown) { markdown.lines() }
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${lines.size} lines · ${markdown.split(Regex("\\s+")).count { it.isNotBlank() }} words", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Surface(
                onClick = onCopy,
                shape = RoundedCornerShape(99.dp),
                color = palette.bgElevated,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Outlined.ContentCopy, "Copy Markdown", tint = palette.textPrimary, modifier = Modifier.size(14.dp))
                    Text("Copy", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.bgSheet).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                RichAiMarkdownView(
                    markdown = markdown,
                    showExportBar = false,
                )
            }
        }
    }
}

@Composable
private fun ZipViewerContent(
    entries: List<ZipEntryPreview>,
    totalBytes: Long,
    hasFile: Boolean,
    onShare: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("${entries.size} archived file(s)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text("Archive size: ${formatBytes(totalBytes)}", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen)
            }
            if (hasFile) {
                Surface(
                    onClick = onShare,
                    shape = RoundedCornerShape(99.dp),
                    color = palette.ctaPillBg,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Share, null, tint = palette.ctaPillText, modifier = Modifier.size(15.dp))
                        Text("Share ZIP", style = MaterialTheme.typography.labelMedium, color = palette.ctaPillText)
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("ZIP archive has no readable entries or has not been built yet.", style = MaterialTheme.typography.bodyMedium, color = palette.textMuted)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries, key = { it.name }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.bgSheet,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name.substringAfterLast('/'), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(entry.name, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(formatBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                        }
                    }
                }
            }
        }
    }
}

private fun parseInteractiveSeries(plotlyJson: String): List<Pair<String, Double>> {
    if (plotlyJson.isBlank()) return emptyList()
    return runCatching {
        val obj = JSONObject(plotlyJson)
        val dataArr = obj.optJSONArray("data") ?: JSONArray()
        if (dataArr.length() == 0) return emptyList()
        val trace = dataArr.getJSONObject(0)
        val xArr = trace.optJSONArray("x") ?: trace.optJSONArray("theta") ?: return emptyList()
        val yArr = trace.optJSONArray("y") ?: trace.optJSONArray("r") ?: return emptyList()
        (0 until min(xArr.length(), yArr.length())).take(12).mapNotNull { i ->
            val v = yArr.optDouble(i, Double.NaN)
            if (!v.isNaN()) xArr.optString(i) to v else null
        }
    }.getOrDefault(emptyList())
}

private fun splitCsvRow(line: String, delimiter: Char): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    for (ch in line) {
        when {
            ch == '"' -> inQuotes = !inQuotes
            ch == delimiter && !inQuotes -> {
                result += cur.toString().trim()
                cur.setLength(0)
            }
            else -> cur.append(ch)
        }
    }
    result += cur.toString().trim()
    return result
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatArtifactPreview(fileName: String, raw: String): String {
    if (raw.isBlank()) return raw
    val lower = fileName.lowercase(Locale.US)
    if (lower.endsWith(".ipynb")) {
        return runCatching {
            val root = JSONObject(raw)
            val cells = root.optJSONArray("cells") ?: return raw
            buildString {
                for (i in 0 until cells.length()) {
                    val cell = cells.optJSONObject(i) ?: continue
                    val type = cell.optString("cell_type")
                    val srcArr = cell.optJSONArray("source")
                    val src = if (srcArr != null) {
                        (0 until srcArr.length()).joinToString("") { srcArr.optString(it) }
                    } else {
                        cell.optString("source")
                    }
                    if (type == "markdown") {
                        appendLine(src.trimEnd())
                        appendLine()
                    } else if (type == "code") {
                        appendLine("```python")
                        appendLine(src.trimEnd())
                        appendLine("```")
                        appendLine()
                    }
                }
            }.trimEnd()
        }.getOrDefault(raw)
    }
    if (lower.endsWith(".py") && !raw.trimStart().startsWith("```")) {
        return "```python\n${raw.trimEnd()}\n```"
    }
    if (lower.endsWith(".json") && !raw.trimStart().startsWith("```")) {
        return "```json\n${raw.trimEnd()}\n```"
    }
    if ((lower.endsWith(".yml") || lower.endsWith(".yaml")) && !raw.trimStart().startsWith("```")) {
        return "```yaml\n${raw.trimEnd()}\n```"
    }
    return raw
}
