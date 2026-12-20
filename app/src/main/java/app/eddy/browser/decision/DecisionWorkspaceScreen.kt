package app.eddy.browser.decision

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.eddy.browser.data.database.DecisionCandidateEntity
import app.eddy.browser.data.database.DecisionMatrixEntity
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioBottomNavBar
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.ui.theme.StudioDrawerButton
import app.eddy.browser.ui.theme.StudioTab
import app.eddy.browser.ui.theme.TintedIconTile
import app.eddy.browser.util.str
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Multi-criteria Sort, Score & Decide workspace + Live Room SQLite Inspector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecisionWorkspaceScreen(vm: BrowserViewModel) {
    val studio = LocalStudioColors.current
    val scope = rememberCoroutineScope()
    val repo = vm.decisions
    val matrices by repo.matrices.collectAsStateWithLifecycle(emptyList())

    var activeTab by remember { mutableIntStateOf(0) }
    var selectedMatrixId by remember { mutableStateOf<String?>(null) }
    var showNewMatrixDialog by remember { mutableStateOf(false) }

    LaunchedEffect(matrices) {
        if (matrices.isNotEmpty() && matrices.none { it.id == selectedMatrixId }) {
            selectedMatrixId = matrices.first().id
        }
    }

    val activeMatrix = matrices.firstOrNull { it.id == selectedMatrixId }

    Surface(Modifier.fillMaxSize(), color = studio.obsidianBackground) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(studio.recessedBar)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioDrawerButton(
                    contentDescription = str(R.string.studio_open_drawer),
                    onClick = { vm.studioDrawerOpen = true },
                    modifier = Modifier.testTag("decision_drawer_button"),
                )
                Row(
                    Modifier.weight(1f).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TintedIconTile(
                        icon = Icons.Rounded.TableChart,
                        tint = studio.aiPurple,
                        size = 34.dp,
                        iconSize = 18.dp,
                        cornerRadius = 10.dp,
                    )
                    Column {
                        Text(
                            str(R.string.decision_lab_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            str(R.string.decision_lab_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = { showNewMatrixDialog = true },
                    modifier = Modifier.testTag("decision_new_matrix_btn"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = str(R.string.decision_new_matrix))
                }
                IconButton(
                    onClick = { vm.screen = Screen.BROWSER },
                    modifier = Modifier.testTag("decision_back_btn"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back))
                }
            }

            PrimaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = studio.recessedBar,
                contentColor = studio.aiPurple,
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text(str(R.string.decision_tab_sort_decide)) },
                    modifier = Modifier.testTag("decision_tab_sort"),
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text(str(R.string.decision_tab_sql)) },
                    modifier = Modifier.testTag("decision_tab_sql"),
                )
            }

            Column(Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    0 -> SortScoreDecidePane(
                        vm = vm,
                        matrices = matrices,
                        activeMatrix = activeMatrix,
                        onSelectMatrix = { selectedMatrixId = it },
                        onNewMatrix = { showNewMatrixDialog = true },
                    )
                    1 -> SqlInspectorPane(vm)
                }
            }

            StudioBottomNavBar(
                activeTab = StudioTab.HUB,
                onSelect = vm::openStudioTab,
            )
        }
    }

    if (showNewMatrixDialog) {
        NewMatrixDialog(
            onDismiss = { showNewMatrixDialog = false },
            onCreate = { title, description ->
                showNewMatrixDialog = false
                scope.launch {
                    val now = System.currentTimeMillis()
                    val id = UUID.randomUUID().toString()
                    val defaults = listOf(
                        DecisionCriterion(id = "impact", name = "Impact / Efficacy", weight = 8, higherIsBetter = true),
                        DecisionCriterion(id = "feasibility", name = "Feasibility", weight = 7, higherIsBetter = true),
                        DecisionCriterion(id = "risk", name = "Risk / Cost", weight = 6, higherIsBetter = false),
                    )
                    repo.upsertMatrix(
                        DecisionMatrixEntity(
                            id = id,
                            title = title.ifBlank { "Decision Matrix" },
                            description = description,
                            criteriaJson = DecisionScoreEngine.encodeCriteria(defaults),
                            sortMode = DecisionSortMode.SCORE_DESC.name,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    selectedMatrixId = id
                }
            },
        )
    }
}

@Composable
private fun SortScoreDecidePane(
    vm: BrowserViewModel,
    matrices: List<DecisionMatrixEntity>,
    activeMatrix: DecisionMatrixEntity?,
    onSelectMatrix: (String) -> Unit,
    onNewMatrix: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val scope = rememberCoroutineScope()
    val repo = vm.decisions

    val rawCandidates by (
        activeMatrix?.let { repo.observeCandidates(it.id) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
        ).collectAsStateWithLifecycle(emptyList())

    val criteria = remember(activeMatrix?.criteriaJson) {
        activeMatrix?.let { DecisionScoreEngine.decodeCriteria(it.criteriaJson) }.orEmpty()
    }
    val sortMode = remember(activeMatrix?.sortMode) {
        runCatching { DecisionSortMode.valueOf(activeMatrix?.sortMode.orEmpty()) }
            .getOrDefault(DecisionSortMode.SCORE_DESC)
    }
    var sortCriterionId by remember(activeMatrix?.id, criteria) {
        mutableStateOf(criteria.firstOrNull()?.id)
    }
    val sortedCandidates = remember(rawCandidates, sortMode, sortCriterionId) {
        DecisionScoreEngine.sortCandidates(rawCandidates, sortMode, sortCriterionId)
    }

    var showAddCandidateDialog by remember { mutableStateOf(false) }
    var showAddCriterionDialog by remember { mutableStateOf(false) }
    var isScoringWithAi by remember { mutableStateOf(false) }
    var showCriteriaEditor by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Dimens.gutter, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (matrices.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            str(R.string.decision_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            str(R.string.decision_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val id = repo.loadBiotechTemplate()
                                        onSelectMatrix(id)
                                    }
                                },
                                modifier = Modifier.testTag("decision_load_template_empty"),
                            ) {
                                Icon(Icons.Rounded.Science, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(str(R.string.decision_load_template))
                            }
                            OutlinedButton(
                                onClick = onNewMatrix,
                                modifier = Modifier.testTag("decision_create_empty"),
                            ) {
                                Text(str(R.string.decision_new_matrix))
                            }
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // Matrix switcher chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(matrices, key = { it.id }) { matrix ->
                    FilterChip(
                        selected = matrix.id == activeMatrix?.id,
                        onClick = { onSelectMatrix(matrix.id) },
                        label = { Text(matrix.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = studio.aiPurpleSoft,
                            selectedLabelColor = studio.aiPurple,
                        ),
                        modifier = Modifier.testTag("decision_matrix_chip_${matrix.id}"),
                    )
                }
            }
        }

        if (activeMatrix == null) return@LazyColumn

        // Matrix Header + Gemini Verdict Action
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                activeMatrix.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (activeMatrix.description.isNotBlank()) {
                                Text(
                                    activeMatrix.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                scope.launch { repo.deleteMatrix(activeMatrix.id) }
                            },
                            modifier = Modifier.testTag("decision_delete_matrix"),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = str(R.string.delete, activeMatrix.title))
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            enabled = !isScoringWithAi && sortedCandidates.isNotEmpty(),
                            onClick = {
                                isScoringWithAi = true
                                scope.launch {
                                    val prompt = buildDecisionVerdictPrompt(activeMatrix, criteria, sortedCandidates)
                                    val res = vm.biotechAgent.generateDecisionVerdict(prompt)
                                    isScoringWithAi = false
                                    res.onSuccess { summary ->
                                        repo.upsertMatrix(
                                            activeMatrix.copy(
                                                aiSummary = summary,
                                                updatedAt = System.currentTimeMillis(),
                                            ),
                                        )
                                    }.onFailure { err ->
                                        vm.snackbar(err.localizedMessage ?: "Gemini decision analysis failed.")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("decision_ai_verdict_btn"),
                        ) {
                            if (isScoringWithAi) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isScoringWithAi) str(R.string.decision_ai_running)
                                else str(R.string.decision_ai_verdict),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val deepPrompt = buildDecisionVerdictPrompt(activeMatrix, criteria, sortedCandidates)
                                vm.screen = Screen.BIOTECH_AGENT
                                vm.biotechAgent.send(
                                    userPrompt = deepPrompt,
                                    omicsModalityTag = "DECISION",
                                    customTitle = "Decide · ${activeMatrix.title}",
                                )
                            },
                            modifier = Modifier.testTag("decision_send_to_agent_btn"),
                        ) {
                            Text(str(R.string.decision_discuss_agent))
                        }
                    }

                    if (activeMatrix.aiSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = studio.aiPurpleSoft,
                            border = BorderStroke(1.dp, studio.aiPurpleBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    str(R.string.decision_ai_summary_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = studio.aiPurple,
                                )
                                Text(
                                    activeMatrix.aiSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Criteria Weights Editor
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            str(R.string.decision_criteria_header, criteria.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { showAddCriterionDialog = true }) {
                                Text(str(R.string.decision_add_criterion))
                            }
                            TextButton(onClick = { showCriteriaEditor = !showCriteriaEditor }) {
                                Text(if (showCriteriaEditor) str(R.string.studio_see_less) else str(R.string.studio_see_more))
                            }
                        }
                    }
                    if (showCriteriaEditor) {
                        criteria.forEach { criterion ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${criterion.name} (w=${criterion.weight})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Slider(
                                        value = criterion.weight.toFloat(),
                                        onValueChange = { newW ->
                                            val updatedCriteria = criteria.map {
                                                if (it.id == criterion.id) it.copy(weight = newW.roundToInt().coerceIn(1, 10))
                                                else it
                                            }
                                            scope.launch {
                                                repo.upsertMatrix(
                                                    activeMatrix.copy(
                                                        criteriaJson = DecisionScoreEngine.encodeCriteria(updatedCriteria),
                                                        updatedAt = System.currentTimeMillis(),
                                                    ),
                                                )
                                            }
                                        },
                                        valueRange = 1f..10f,
                                        steps = 8,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val updatedCriteria = criteria.map {
                                            if (it.id == criterion.id) it.copy(higherIsBetter = !it.higherIsBetter)
                                            else it
                                        }
                                        scope.launch {
                                            repo.upsertMatrix(
                                                activeMatrix.copy(
                                                    criteriaJson = DecisionScoreEngine.encodeCriteria(updatedCriteria),
                                                    updatedAt = System.currentTimeMillis(),
                                                ),
                                            )
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (criterion.higherIsBetter) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                        contentDescription = if (criterion.higherIsBetter) "Higher is better" else "Lower is better",
                                        tint = if (criterion.higherIsBetter) studio.aiPurple else studio.coralAccent,
                                    )
                                }
                                if (criteria.size > 1) {
                                    IconButton(
                                        onClick = {
                                            val updatedCriteria = criteria.filterNot { it.id == criterion.id }
                                            scope.launch {
                                                repo.upsertMatrix(
                                                    activeMatrix.copy(
                                                        criteriaJson = DecisionScoreEngine.encodeCriteria(updatedCriteria),
                                                        updatedAt = System.currentTimeMillis(),
                                                    ),
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = str(R.string.delete, criterion.name))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sort Controls + Add Candidate Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Sort, null, tint = studio.aiPurple, modifier = Modifier.size(18.dp))
                        Text(
                            str(R.string.decision_ranked_options, sortedCandidates.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val id = repo.loadBiotechTemplate()
                                    onSelectMatrix(id)
                                }
                            },
                            modifier = Modifier.testTag("decision_load_template_btn"),
                        ) {
                            Text(str(R.string.decision_template_short))
                        }
                        FilledTonalButton(
                            onClick = { showAddCandidateDialog = true },
                            modifier = Modifier.testTag("decision_add_option_btn"),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(str(R.string.decision_add_option))
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DecisionSortMode.entries, key = { it.name }) { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = {
                                if (mode == DecisionSortMode.CRITERION_DESC && sortMode == DecisionSortMode.CRITERION_DESC && criteria.size > 1) {
                                    val curIdx = criteria.indexOfFirst { it.id == sortCriterionId }
                                    sortCriterionId = criteria[(curIdx + 1) % criteria.size].id
                                } else {
                                    scope.launch {
                                        repo.upsertMatrix(
                                            activeMatrix.copy(
                                                sortMode = mode.name,
                                                updatedAt = System.currentTimeMillis(),
                                            ),
                                        )
                                    }
                                }
                            },
                            label = {
                                val label = if (mode == DecisionSortMode.CRITERION_DESC) {
                                    val critName = criteria.firstOrNull { it.id == sortCriterionId }?.name ?: mode.label
                                    "Criterion: ${critName.take(14)}"
                                } else mode.label
                                Text(label)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = studio.aiPurpleSoft,
                                selectedLabelColor = studio.aiPurple,
                            ),
                            modifier = Modifier.testTag("decision_sort_${mode.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        if (sortedCandidates.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        str(R.string.decision_no_options),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            itemsIndexed(sortedCandidates, key = { _, item -> item.id }) { index, candidate ->
                CandidateScoreCard(
                    rank = index + 1,
                    candidate = candidate,
                    criteria = criteria,
                    onUpdateScore = { criterionId, value ->
                        val curScores = DecisionScoreEngine.decodeScores(candidate.scoresJson).toMutableMap()
                        curScores[criterionId] = value
                        val updated = candidate.copy(scoresJson = DecisionScoreEngine.encodeScores(curScores))
                        scope.launch { repo.upsertCandidate(updated, criteria) }
                    },
                    onDelete = {
                        scope.launch { repo.deleteCandidate(candidate.id) }
                    },
                )
            }
        }
    }

    if (showAddCandidateDialog && activeMatrix != null) {
        AddCandidateDialog(
            onDismiss = { showAddCandidateDialog = false },
            onAdd = { name, notes ->
                showAddCandidateDialog = false
                scope.launch {
                    val defaults = criteria.associate { it.id to 5.0 }
                    repo.upsertCandidate(
                        DecisionCandidateEntity(
                            id = UUID.randomUUID().toString(),
                            matrixId = activeMatrix.id,
                            name = name.ifBlank { "Option ${sortedCandidates.size + 1}" },
                            notes = notes,
                            scoresJson = DecisionScoreEngine.encodeScores(defaults),
                            weightedScore = 50.0,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                        ),
                        criteria,
                    )
                }
            },
        )
    }

    if (showAddCriterionDialog && activeMatrix != null) {
        AddCriterionDialog(
            onDismiss = { showAddCriterionDialog = false },
            onAdd = { name, weight, higherIsBetter ->
                showAddCriterionDialog = false
                val updatedCriteria = criteria + DecisionCriterion(
                    name = name.ifBlank { "Criterion ${criteria.size + 1}" },
                    weight = weight,
                    higherIsBetter = higherIsBetter,
                )
                scope.launch {
                    repo.upsertMatrix(
                        activeMatrix.copy(
                            criteriaJson = DecisionScoreEngine.encodeCriteria(updatedCriteria),
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun CandidateScoreCard(
    rank: Int,
    candidate: DecisionCandidateEntity,
    criteria: List<DecisionCriterion>,
    onUpdateScore: (String, Double) -> Unit,
    onDelete: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val scores = remember(candidate.scoresJson) { DecisionScoreEngine.decodeScores(candidate.scoresJson) }
    val isWinner = rank == 1

    StudioCard(
        borderColor = if (isWinner) studio.aiPurpleBorder else studio.hairlineBorder,
        modifier = Modifier.fillMaxWidth().testTag("decision_candidate_${candidate.id}"),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isWinner) studio.aiPurple else studio.elevatedPill,
                    contentColor = if (isWinner) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        "#$rank",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        candidate.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (candidate.notes.isNotBlank()) {
                        Text(
                            candidate.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    "${candidate.weightedScore}/100",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (isWinner) studio.aiPurple else MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = str(R.string.delete, candidate.name))
                }
            }

            LinearProgressIndicator(
                progress = { (candidate.weightedScore / 100.0).toFloat().coerceIn(0f, 1f) },
                color = if (isWinner) studio.aiPurple else studio.coralAccent,
                trackColor = studio.elevatedPill,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(color = studio.hairlineBorder.copy(alpha = 0.5f))

            criteria.forEach { criterion ->
                val raw = scores[criterion.id] ?: 5.0
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${criterion.name} (${if (criterion.higherIsBetter) "↑" else "↓"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.45f),
                    )
                    Slider(
                        value = raw.toFloat(),
                        onValueChange = { v ->
                            val snapped = (v * 2f).roundToInt() / 2.0
                            onUpdateScore(criterion.id, snapped)
                        },
                        valueRange = 0f..10f,
                        steps = 19,
                        modifier = Modifier.weight(0.43f),
                    )
                    Text(
                        "%.1f".format(raw),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(0.12f),
                    )
                }
            }
        }
    }
}

private fun buildDecisionVerdictPrompt(
    matrix: DecisionMatrixEntity,
    criteria: List<DecisionCriterion>,
    candidates: List<DecisionCandidateEntity>,
): String = buildString {
    append("Evaluate this weighted multi-criteria decision matrix and recommend the strongest choice with clear trade-offs:\n")
    append("Matrix: ${matrix.title}\n")
    if (matrix.description.isNotBlank()) append("Goal: ${matrix.description}\n")
    append("\nCriteria:\n")
    criteria.forEach { c ->
        append("- ${c.name}: weight=${c.weight}/10 (${if (c.higherIsBetter) "higher is better" else "lower is better"})\n")
    }
    append("\nRanked Candidates:\n")
    candidates.forEachIndexed { idx, cand ->
        val scores = DecisionScoreEngine.decodeScores(cand.scoresJson)
        val breakdown = criteria.joinToString(", ") { c -> "${c.name}=${scores[c.id] ?: 5.0}" }
        append("${idx + 1}. ${cand.name} -> Weighted Score ${cand.weightedScore}/100 ($breakdown). Notes: ${cand.notes}\n")
    }
    append("\nProvide a concise executive verdict, top sensitivity risk, and next validation step.")
}

@Composable
private fun NewMatrixDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.decision_new_matrix)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(str(R.string.decision_matrix_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_matrix_title_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(str(R.string.decision_matrix_desc_label)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(title, description) }, modifier = Modifier.testTag("new_matrix_confirm")) {
                Text(str(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) }
        },
    )
}

@Composable
private fun AddCandidateDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.decision_add_option)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(str(R.string.decision_option_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_candidate_name_input"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(str(R.string.decision_option_notes_label)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name, notes) }, modifier = Modifier.testTag("new_candidate_confirm")) {
                Text(str(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) }
        },
    )
}

@Composable
private fun AddCriterionDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Int, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var weight by remember { mutableIntStateOf(5) }
    var higherIsBetter by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.decision_add_criterion)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(str(R.string.decision_criterion_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Weight: $weight / 10", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = weight.toFloat(),
                    onValueChange = { weight = it.roundToInt().coerceIn(1, 10) },
                    valueRange = 1f..10f,
                    steps = 8,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(str(R.string.decision_higher_is_better), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = higherIsBetter, onCheckedChange = { higherIsBetter = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name, weight, higherIsBetter) }) {
                Text(str(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) }
        },
    )
}
