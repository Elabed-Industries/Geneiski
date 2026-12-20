package app.eddy.browser.biotech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.eddy.browser.R
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.DocumentFormat
import app.eddy.browser.ui.theme.FormatBadge
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.ui.theme.TintedIconTile
import app.eddy.browser.util.str
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Unified On-Device Multi-Omics & 45-Script Low-Hardware Omics Workbench:
 * - Tab 0: Hybrid Edge-to-LLM Pipeline (Variance + Targeted Panel Filter, Pre-computed PCA, Pruned GBDT, INT8 Autoencoder)
 * - Tab 1: On-Device Omics Lab (Native execution + Compose Canvas scientific plots for Scripts 01–45)
 * - Tab 2: 45-Script Suite Catalog (Searchable Python code inspector, CLI guide & 1-tap On-Device / Gemini launcher)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdgeMultiOmicsScreen(vm: BrowserViewModel) {
    var activeTab by remember(vm.edgeOmicsInitialTab) { mutableIntStateOf(vm.edgeOmicsInitialTab) }
    var selectedLabMode by remember { mutableStateOf(OmicsLabMode.BULK_DE_VOLCANO) }
    var labInputText by remember(selectedLabMode) { mutableStateOf("") }
    var labError by remember(selectedLabMode) { mutableStateOf<String?>(null) }
    var labReport by remember(selectedLabMode) {
        mutableStateOf<OmicsLabReport?>(null)
    }
    var inspectedScript by remember { mutableStateOf<OmicsScriptSpec?>(null) }

    val studio = LocalStudioColors.current
    Surface(Modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(studio.recessedBar)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { vm.screen = Screen.BROWSER },
                    modifier = Modifier.size(48.dp).testTag("edge_omics_back"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back))
                }
                Row(
                    Modifier.weight(1f).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TintedIconTile(
                        icon = Icons.Rounded.Memory,
                        tint = studio.coralAccent,
                        size = 34.dp,
                        iconSize = 18.dp,
                        cornerRadius = 10.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            str(R.string.edge_omics_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            str(R.string.edge_omics_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            PrimaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = studio.recessedBar,
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Edge PCA/INT8", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("omics_tab_edge"),
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Omics Lab", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("omics_tab_lab"),
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Catalog (47)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("omics_tab_scripts"),
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    0 -> EdgePcaInt8Pane(vm)
                    1 -> OnDeviceOmicsLabPane(
                        vm = vm,
                        selectedMode = selectedLabMode,
                        onSelectMode = { mode ->
                            selectedLabMode = mode
                            labInputText = ""
                            labReport = null
                            labError = null
                        },
                        inputText = labInputText,
                        inputError = labError,
                        onInputChange = { labInputText = it; labReport = null; labError = null },
                        report = labReport,
                        onRun = {
                            val result = OmicsSuiteEngine.runLab(selectedLabMode, labInputText)
                            labReport = result.getOrNull()
                            labError = result.exceptionOrNull()?.message
                        },
                    )
                    2 -> OmicsScriptCatalogPane(
                        onRunLab = { mode ->
                            selectedLabMode = mode
                            labInputText = ""
                            labReport = null
                            labError = null
                            activeTab = 1
                        },
                        onInspectCode = { inspectedScript = it },
                        onAskGemini = { script ->
                            vm.screen = Screen.BIOTECH_AGENT
                            vm.biotechAgent.send(
                                userPrompt = "Explain the method and limitations without claiming results for reference script ${script.fileName} (${script.title}). CLI: ${script.cliUsage}. Key methods: ${script.keyMethods}.",
                                omicsModalityTag = script.linkedLabMode.id.uppercase(),
                                customTitle = script.title,
                            )
                        },
                    )
                }
            }
        }
    }

    inspectedScript?.let { script ->
        ModalBottomSheet(
            onDismissRequest = { inspectedScript = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.gutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(script.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            script.fileName,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FilledTonalButton(
                        onClick = { vm.copyText(script.pythonCode, str(R.string.copied)) },
                        modifier = Modifier.testTag("copy_omics_script_code"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Python")
                    }
                }
                Text(script.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        script.cliUsage,
                        Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                SelectionContainer {
                    Text(
                        script.pythonCode,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(12.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun EdgePcaInt8Pane(vm: BrowserViewModel) {
    var modality by remember { mutableStateOf(OmicsModality.TRANSCRIPTOMICS) }
    var useTargetedPanel by remember { mutableStateOf(true) }
    var csvText by remember(modality) { mutableStateOf("") }
    var trace by remember(modality) {
        mutableStateOf<EdgeMultiOmicsTrace?>(null)
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showRawJson by remember { mutableStateOf(false) }

    fun executeLocalPipeline() {
        val result = EdgeMultiOmicsEngine.runEdgePipeline(
            csvText = csvText,
            modality = modality,
            useTargetedPanelFilter = useTargetedPanel,
        )
        trace = result.getOrNull()
        errorText = result.exceptionOrNull()?.localizedMessage
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.gutter, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(str(R.string.edge_omics_select_modality), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OmicsModality.entries.forEach { m ->
                FilterChip(
                    selected = modality == m,
                    onClick = { modality = m },
                    label = {
                        Text(
                            when (m) {
                                OmicsModality.TRANSCRIPTOMICS -> "RNA-seq"
                                OmicsModality.PROTEOMICS -> "Proteomics"
                                OmicsModality.METABOLOMICS -> "Metabolomics"
                            },
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("edge_modality_${m.name.lowercase()}"),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(str(R.string.edge_omics_targeted_filter), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(modality.defaultPanelDescription, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = useTargetedPanel,
                        onCheckedChange = {
                            useTargetedPanel = it
                            executeLocalPipeline()
                        },
                        modifier = Modifier.testTag("edge_targeted_panel_switch"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            csvText = EdgeMultiOmicsEngine.sampleCsvFor(modality, anomalousCohort = true)
                            executeLocalPipeline()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("edge_load_anomalous"),
                    ) { Text(str(R.string.edge_omics_sample_anomalous), style = MaterialTheme.typography.labelMedium) }
                    OutlinedButton(
                        onClick = {
                            csvText = EdgeMultiOmicsEngine.sampleCsvFor(modality, anomalousCohort = false)
                            executeLocalPipeline()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("edge_load_baseline"),
                    ) { Text(str(R.string.edge_omics_sample_baseline), style = MaterialTheme.typography.labelMedium) }
                }

                Text(
                    "Teaching model · illustrative scoring, not a validated classifier",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val isSimulatedEdge = csvText == EdgeMultiOmicsEngine.sampleCsvFor(modality, true) ||
                    csvText == EdgeMultiOmicsEngine.sampleCsvFor(modality, false)
                if (isSimulatedEdge) {
                    Text(
                        str(R.string.omics_simulated_teaching_warning),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedTextField(
                    value = csvText,
                    onValueChange = { csvText = it; trace = null; errorText = null },
                    label = { Text("feature,value,cohort_variance") },
                    minLines = 3,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("edge_csv_input"),
                )

                Button(
                    onClick = ::executeLocalPipeline,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edge_run_pipeline"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.edge_omics_run_button))
                }
            }
        }

        errorText?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        trace?.let { t ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    title = "Pre-Filter & PCA",
                    value = "${t.filteredReductionPct}% cut",
                    detail = "${t.rawFeatureCount} → ${t.retainedFeatureCount} → ${t.pcaDimensions} PCs (${t.runtimeMs} ms)",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    title = "Pruned GBDT",
                    value = "${(t.gbdtAnomalyScore * 100).toInt()}%",
                    detail = "Risk tier: ${t.riskTier}",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    title = "INT8 Autoencoder",
                    value = "RMSE ${t.aeReconstructionError}",
                    detail = "${t.int8ModelBytes} B INT8 vs ${t.fp32EquivalentBytes} B FP32 (4× smaller)",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    title = "LLM Token Budget",
                    value = "~${t.estimatedTokens} tok",
                    detail = "${t.bandwidthSavingsPct}% payload reduction vs raw",
                    modifier = Modifier.weight(1f),
                )
            }

            val escalate = t.decisionGate == TriageDecision.ESCALATE_TO_CLOUD_HPC
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (escalate) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Rounded.Science,
                            null,
                            tint = if (escalate) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            "Decision Gate: ${t.decisionGate.label}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (escalate) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        "PC Projection Z=(X−μ)Wₖ: [${t.pcScores.joinToString(", ")}]",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (escalate) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    val isSimulatedEdge = csvText == EdgeMultiOmicsEngine.sampleCsvFor(modality, true) ||
                        csvText == EdgeMultiOmicsEngine.sampleCsvFor(modality, false)
                    Button(
                        onClick = {
                            vm.screen = Screen.BIOTECH_AGENT
                            vm.biotechAgent.sendEdgeTrace(t)
                        },
                        enabled = !isSimulatedEdge,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edge_route_to_gemini"),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(str(R.string.edge_omics_route_gemini))
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Top Extracted Markers (${t.topFeatures.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton(
                                onClick = { showRawJson = !showRawJson },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("edge_toggle_json"),
                            ) {
                                Icon(Icons.Rounded.Tune, null, Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showRawJson) "Markers" else "JSON Trace", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = { vm.copyText(t.compactTraceJson, str(R.string.copied)) },
                                modifier = Modifier.size(48.dp).testTag("edge_copy_json"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, str(R.string.copy), Modifier.size(18.dp))
                            }
                        }
                    }

                    if (showRawJson) {
                        SelectionContainer {
                            Text(
                                t.compactTraceJson,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(10.dp),
                            )
                        }
                    } else {
                        t.topFeatures.take(10).forEach { f ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(f.feature, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Text(f.pathway, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (f.zScore >= 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Text(
                                        "${if (f.value >= 0) "+" else ""}${f.value} (z=${f.zScore})",
                                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun OnDeviceOmicsLabPane(
    vm: BrowserViewModel,
    selectedMode: OmicsLabMode,
    onSelectMode: (OmicsLabMode) -> Unit,
    inputText: String,
    inputError: String?,
    onInputChange: (String) -> Unit,
    report: OmicsLabReport?,
    onRun: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.gutter, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(OmicsLabMode.entries, key = { it.id }) { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.title) },
                    modifier = Modifier.testTag("lab_mode_${mode.id}"),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(selectedMode.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(selectedMode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            selectedMode.scriptRefs,
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                val example = OmicsSuiteEngine.defaultInputFor(selectedMode)
                OutlinedButton(
                    onClick = { onInputChange(example) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("omics_lab_load_example"),
                ) {
                    Text(str(R.string.omics_load_simulated_example))
                }
                if (inputText == example) {
                    Text(
                        str(R.string.omics_simulated_teaching_warning),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (selectedMode == OmicsLabMode.BULK_DE_VOLCANO) {
                    Text(
                        WelchTable.HEADER,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (inputError != null) {
                    Text(
                        inputError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    label = { Text("Input Matrix / Table (CSV)") },
                    minLines = 3,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("omics_lab_csv_input"),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRun,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("omics_lab_run"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Analysis")
                    }
                    if (report != null && inputText != example) {
                        FilledTonalButton(
                            onClick = {
                                vm.screen = Screen.BIOTECH_AGENT
                                vm.biotechAgent.sendOmicsLabReport(report)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("omics_lab_route_gemini"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ask Gemini")
                        }
                    }
                }
            }
        }

        report?.let { rep ->
            // Headline metrics banner
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(rep.headlineMetric, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(rep.secondaryMetric, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
                    Text(rep.summaryInterpretation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }

            // Native Jetpack Compose Scientific Plot Canvas
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rep.chartTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OmicsScientificChartCanvas(
                        report = rep,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                            .testTag("omics_lab_chart_canvas"),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("X: ${rep.xAxisLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Y: ${rep.yAxisLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Detailed Results Table
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Statistical Output (${rep.tableRows.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    rep.tableRows.forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(row.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(row.secondary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (row.isSignificant) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    row.badge,
                                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun OmicsScientificChartCanvas(
    report: OmicsLabReport,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val pts = report.chartPoints

    Canvas(modifier = modifier.padding(14.dp)) {
        if (pts.isEmpty() || size.width <= 0f || size.height <= 0f) return@Canvas
        val w = size.width
        val h = size.height
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

        when (report.chartKind) {
            ChartKind.VOLCANO, ChartKind.PCOA_SCATTER, ChartKind.MANHATTAN, ChartKind.POWER_CURVE -> {
                val minX = pts.minOf { it.x }.let { if (report.chartKind == ChartKind.VOLCANO) min(it, -3.5) else it - 0.5 }
                val maxX = pts.maxOf { it.x }.let { if (report.chartKind == ChartKind.VOLCANO) max(it, 3.5) else it + 0.5 }
                val minY = if (report.chartKind == ChartKind.PCOA_SCATTER) pts.minOf { it.y } - 0.5 else 0.0
                val maxY = (pts.maxOf { it.y } * 1.12).coerceAtLeast(2.0)

                fun mapX(x: Double): Float = (((x - minX) / (maxX - minX).coerceAtLeast(1e-6)) * w).toFloat().coerceIn(0f, w)
                fun mapY(y: Double): Float = (h - ((y - minY) / (maxY - minY).coerceAtLeast(1e-6)) * h).toFloat().coerceIn(0f, h)

                if (report.chartKind == ChartKind.VOLCANO) {
                    val yThresh = mapY(1.301) // -log10(0.05)
                    drawLine(outlineColor, Offset(0f, yThresh), Offset(w, yThresh), strokeWidth = 2f, pathEffect = dash)
                    val xLeft = mapX(-1.0)
                    val xRight = mapX(1.0)
                    drawLine(outlineColor, Offset(xLeft, 0f), Offset(xLeft, h), strokeWidth = 2f, pathEffect = dash)
                    drawLine(outlineColor, Offset(xRight, 0f), Offset(xRight, h), strokeWidth = 2f, pathEffect = dash)
                } else if (report.chartKind == ChartKind.MANHATTAN) {
                    val yGwas = mapY(7.301) // -log10(5e-8)
                    drawLine(errorColor, Offset(0f, yGwas), Offset(w, yGwas), strokeWidth = 2.5f, pathEffect = dash)
                }

                if (report.chartKind == ChartKind.POWER_CURVE && pts.size >= 2) {
                    for (i in 0 until pts.lastIndex) {
                        drawLine(
                            color = primaryColor,
                            start = Offset(mapX(pts[i].x), mapY(pts[i].y)),
                            end = Offset(mapX(pts[i + 1].x), mapY(pts[i + 1].y)),
                            strokeWidth = 5f,
                        )
                    }
                }

                pts.forEach { p ->
                    val c = when {
                        p.group == "UP" || (report.chartKind == ChartKind.MANHATTAN && p.highlighted) -> errorColor
                        p.group == "DOWN" -> primaryColor
                        p.highlighted -> primaryColor
                        else -> outlineColor
                    }
                    drawCircle(color = c, radius = if (p.highlighted) 10f else 6.5f, center = Offset(mapX(p.x), mapY(p.y)))
                }
            }

            ChartKind.VARIANCE_BARS, ChartKind.DECONV_STACK -> {
                val barCount = pts.size.coerceAtLeast(1)
                val rowH = (h / barCount).coerceAtMost(54f)
                pts.forEachIndexed { idx, p ->
                    val top = idx * rowH + 6f
                    val barH = (rowH - 12f).coerceAtLeast(12f)
                    if (report.chartKind == ChartKind.VARIANCE_BARS) {
                        val f1W = ((p.x / 100.0).coerceIn(0.0, 1.0) * w).toFloat()
                        val f2W = ((p.y / 100.0).coerceIn(0.0, 1.0 - p.x / 100.0) * w).toFloat()
                        drawRect(primaryColor, Offset(0f, top), Size(f1W, barH))
                        drawRect(tertiaryColor, Offset(f1W, top), Size(f2W, barH))
                    } else {
                        val w1 = ((p.x / 100.0).coerceIn(0.0, 1.0) * w).toFloat()
                        val w2 = ((p.y / 100.0).coerceIn(0.0, 1.0) * w).toFloat()
                        val w3 = (w - w1 - w2).coerceAtLeast(0f)
                        drawRect(primaryColor, Offset(0f, top), Size(w1, barH))
                        drawRect(tertiaryColor, Offset(w1, top), Size(w2, barH))
                        drawRect(errorColor.copy(alpha = 0.75f), Offset(w1 + w2, top), Size(w3, barH))
                    }
                }
            }

            ChartKind.FOREST -> {
                val minX = min(-3.5, pts.minOf { it.xLow } - 0.3)
                val maxX = max(3.5, pts.maxOf { it.xHigh } + 0.3)
                fun mapX(x: Double): Float = (((x - minX) / (maxX - minX).coerceAtLeast(1e-6)) * w).toFloat().coerceIn(0f, w)
                val xZero = mapX(0.0)
                drawLine(outlineColor, Offset(xZero, 0f), Offset(xZero, h), strokeWidth = 2f, pathEffect = dash)
                val stepY = h / (pts.size + 1).coerceAtLeast(2)
                pts.forEachIndexed { idx, p ->
                    val y = (idx + 1) * stepY
                    val c = if (p.highlighted) (if (p.x >= 0) errorColor else primaryColor) else outlineColor
                    drawLine(c, Offset(mapX(p.xLow), y), Offset(mapX(p.xHigh), y), strokeWidth = 4f)
                    drawCircle(c, radius = 8f, center = Offset(mapX(p.x), y))
                }
            }

            ChartKind.KAPLAN_MEIER -> {
                val maxT = pts.maxOf { it.x }.coerceAtLeast(1.0)
                fun mapX(t: Double): Float = ((t / maxT) * w).toFloat().coerceIn(0f, w)
                fun mapY(s: Double): Float = (h - s.coerceIn(0.0, 1.0) * h).toFloat()
                val groups = pts.groupBy { it.group }
                groups.entries.forEachIndexed { gIdx, (_, gPts) ->
                    val c = if (gIdx == 0) errorColor else primaryColor
                    for (i in 0 until gPts.lastIndex) {
                        val x1 = mapX(gPts[i].x)
                        val y1 = mapY(gPts[i].y)
                        val x2 = mapX(gPts[i + 1].x)
                        val y2 = mapY(gPts[i + 1].y)
                        // Step function: horizontal to x2, then vertical drop to y2
                        drawLine(c, Offset(x1, y1), Offset(x2, y1), strokeWidth = 5f)
                        drawLine(c, Offset(x2, y1), Offset(x2, y2), strokeWidth = 5f)
                    }
                }
            }
        }
    }
}

@Composable
private fun OmicsScriptCatalogPane(
    onRunLab: (OmicsLabMode) -> Unit,
    onInspectCode: (OmicsScriptSpec) -> Unit,
    onAskGemini: (OmicsScriptSpec) -> Unit,
) {
    var selectedCategory by remember { mutableStateOf(OmicsScriptCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(selectedCategory, searchQuery) {
        OmicsScriptCatalog.filterScripts(selectedCategory, searchQuery)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = Dimens.gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search 47 references (e.g. MOFA, SNF, DESeq2, WGCNA, survival)…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().testTag("omics_script_search"),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(OmicsScriptCategory.entries, key = { it.name }) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label) },
                    modifier = Modifier.testTag("omics_cat_${cat.name.lowercase()}"),
                )
            }
        }

        val studio = LocalStudioColors.current
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(filtered, key = { it.fileName }) { script ->
                StudioCard(
                    containerColor = studio.elevatedCard,
                    borderColor = studio.hairlineBorder,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().testTag("script_card_${script.fileName}"),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FormatBadge(format = DocumentFormat.PYTHON, size = 36.dp)
                            Column(Modifier.weight(1f)) {
                                Text(script.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    script.fileName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = studio.aiPurple,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = studio.elevatedPill,
                                border = BorderStroke(1.dp, studio.hairlineBorder),
                            ) {
                                Text(
                                    script.category.label,
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(script.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Methods: ${script.keyMethods}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onRunLab(script.linkedLabMode) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("run_script_${script.number}"),
                            ) {
                                Icon(Icons.Rounded.Biotech, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Lab", style = MaterialTheme.typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = { onInspectCode(script) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("code_script_${script.number}"),
                            ) {
                                Icon(Icons.Rounded.Code, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Python", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onAskGemini(script) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("ask_script_${script.number}"),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, str(R.string.biotech_agent_title), Modifier.size(16.dp), tint = studio.aiPurple)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val studio = LocalStudioColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = studio.elevatedCard,
        border = BorderStroke(1.dp, studio.hairlineBorder),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold, color = studio.coralAccent)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
