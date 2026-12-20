package app.eddy.browser.biotech

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun GuidedAnalysisCard(
    state: GuidedAnalysisState,
    mistralEnabled: Boolean,
    onDismiss: () -> Unit,
    onToggleDetails: () -> Unit,
    onAskMistralPlan: () -> Unit,
    onUpdateConfig: (GuidedAnalysisState.() -> GuidedAnalysisState) -> Unit,
    onRunLocal: () -> Unit,
    onShareZip: () -> Unit,
    onShareEml: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    val profile = state.profile
    val plan = state.plan
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.textPrimary,
        unfocusedBorderColor = palette.borderSubtle,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        cursorColor = palette.textPrimary,
        focusedContainerColor = palette.bgSheet,
        unfocusedContainerColor = palette.bgSheet,
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.bgCard,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = modifier.fillMaxWidth().testTag("guided_analysis_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Outlined.TableChart,
                        contentDescription = null,
                        tint = palette.accentCoral,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            "Guided Table Analysis",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            state.attachment?.fileName.orEmpty().ifBlank { "Local CSV / TSV" },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("guided_dismiss_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close guided analysis", tint = palette.textMuted)
                }
            }

            if (state.isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp)),
                    color = palette.accentCoral,
                )
                Text(
                    state.busyLabel.ifBlank { "Inspecting locally…" },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
            }

            state.error?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentCoral.copy(alpha = 0.1f))
                        .border(0.8.dp, palette.accentCoral.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                ) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                }
            }

            if (profile != null) {
                // Step 1: Inspection Summary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shapeLabel = when (profile.kind) {
                        "integer_matrix_candidate" -> "Integer matrix candidate"
                        "continuous_matrix_candidate" -> "Continuous matrix candidate"
                        "two_group_table_candidate" -> "Two-group table candidate"
                        else -> "Unclassified table"
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(palette.accentBlue.copy(alpha = 0.1f))
                            .border(0.8.dp, palette.accentBlue.copy(alpha = 0.45f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            shapeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentBlue,
                        )
                    }
                    val missingTotal = profile.columns.sumOf { it.nMissing }
                    Text(
                        "${profile.rows} rows · ${profile.columns.size} cols · $missingTotal missing",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }

                Text(
                    profile.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary,
                )

                if (profile.questions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgSheet)
                            .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            profile.questions.forEach { q ->
                                Text(q, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                    }
                }

                // Expandable column profile
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onToggleDetails() }
                        .padding(vertical = 2.dp)
                        .testTag("guided_toggle_columns"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Column profile (${profile.columns.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                    Icon(
                        if (state.showProfileDetails) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (state.showProfileDetails) "Hide column profile" else "Show column profile",
                        tint = palette.textMuted,
                    )
                }
                AnimatedVisibility(visible = state.showProfileDetails) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgSheet)
                            .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        profile.columns.take(24).forEach { col ->
                            val typeTag = when {
                                col.allNonnegativeIntegers && col.fullyNumeric -> "int≥0"
                                col.fullyNumeric -> "num"
                                col.nNumeric > 0 -> "mixed"
                                else -> "text(${col.nLevels})"
                            }
                            Text(
                                "${col.name} · $typeTag · ${col.nMissing} missing",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }

                // Step 2: Plan & optional Mistral advisor (redacted fingerprint only)
                if (plan != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgSheet)
                            .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "Recommended · ${plan.source}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accentGreen,
                            )
                            Text(plan.rationale, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                            plan.advisorStatus?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                        }
                    }
                }

                OutlinedButton(
                    enabled = !state.isBusy && mistralEnabled,
                    onClick = onAskMistralPlan,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("guided_ask_mistral_button"),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (mistralEnabled) "Ask Mistral for a plan (redacted summary)" else "Enable Mistral in Settings for optional planning",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (mistralEnabled) palette.textPrimary else palette.textMuted,
                    )
                }

                // Editable design selector
                val matrixAllowed = profile.localActions.contains("matrix_qc")
                val designs = buildList {
                    add("describe" to "Descriptive")
                    if (matrixAllowed) add("matrix_qc" to "Matrix QC")
                    add("independent" to "Independent (Welch)")
                    add("paired" to "Paired t-test")
                }
                Text("Study design", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    designs.forEach { (id, label) ->
                        FilterChip(
                            selected = state.design == id,
                            onClick = { onUpdateConfig { copy(design = id, error = null) } },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.ctaPillBg,
                                selectedLabelColor = palette.ctaPillText,
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("guided_design_$id"),
                        )
                    }
                }

                if (state.design == "independent" || state.design == "paired") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = state.outcome,
                            onValueChange = { v -> onUpdateConfig { copy(outcome = v) } },
                            label = { Text("Outcome column") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("guided_outcome_input"),
                        )
                        OutlinedTextField(
                            value = state.group,
                            onValueChange = { v -> onUpdateConfig { copy(group = v) } },
                            label = { Text("Group column") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("guided_group_input"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = state.groupA,
                            onValueChange = { v -> onUpdateConfig { copy(groupA = v) } },
                            label = { Text("Group A") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("guided_group_a_input"),
                        )
                        OutlinedTextField(
                            value = state.groupB,
                            onValueChange = { v -> onUpdateConfig { copy(groupB = v) } },
                            label = { Text("Group B") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("guided_group_b_input"),
                        )
                    }
                    if (state.design == "paired") {
                        OutlinedTextField(
                            value = state.pairId,
                            onValueChange = { v -> onUpdateConfig { copy(pairId = v) } },
                            label = { Text("Pair ID column") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("guided_pair_id_input"),
                        )
                    }
                }

                // Consent-gated discussion draft option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onUpdateConfig { copy(allowMistralDraft = !allowMistralDraft) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.allowMistralDraft,
                        onCheckedChange = { checked -> onUpdateConfig { copy(allowMistralDraft = checked) } },
                        enabled = mistralEnabled,
                        modifier = Modifier.testTag("guided_allow_draft_checkbox"),
                    )
                    Text(
                        "Send anonymized numeric aggregates to Mistral for a discussion draft",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mistralEnabled) palette.textSecondary else palette.textMuted,
                    )
                }

                Button(
                    enabled = !state.isBusy,
                    onClick = onRunLocal,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("guided_run_local_button"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Approve & Run Locally")
                }

                if (state.lastZipPath != null || state.lastEmlPath != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.lastZipPath != null) {
                            OutlinedButton(
                                onClick = onShareZip,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("guided_share_zip_button"),
                            ) {
                                Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("Share ZIP", color = palette.textPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (state.lastEmlPath != null) {
                            OutlinedButton(
                                onClick = onShareEml,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("guided_share_eml_button"),
                            ) {
                                Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("Email draft", color = palette.textPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            } else if (!state.isBusy && state.error != null) {
                TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Text("Dismiss", color = palette.textPrimary)
                }
            }
        }
    }
}
