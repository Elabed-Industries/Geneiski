package app.eddy.browser.biotech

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private const val DEMO_CLEAN_FWD = "ATGACCTGGAAGAGCTTCAG"
private const val DEMO_CLEAN_REV = "CTGAATCCTGCTCCACATGC"
private const val DEMO_DIMER_FWD = "ATGGATTTATCTGCTCTTCGGATCC"
private const val DEMO_DIMER_REV = "CAGTACGTTTGACGAATTGGGATCC"

/**
 * Integrated PCR Primer Dimer & Hairpin Checker with SantaLucia nearest-neighbor ΔG°₃₇
 * duplex alignment visualization, 3'-end extension risk highlighting, GC clamp & ΔTm analysis.
 */
@Composable
fun PrimerDimerCheckerPanel(
    forwardPrimer: String,
    reversePrimer: String,
    onForwardChange: (String) -> Unit,
    onReverseChange: (String) -> Unit,
    activeNucleicSequence: String,
    naConcMm: Double,
    onSelectNaMm: (Double) -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
    handoffLabel: String? = null,
) {
    val palette = LocalStarkPalette.current
    val mono = MaterialTheme.typography.labelSmall.fontFamily ?: FontFamily.Monospace

    val report = remember(forwardPrimer, reversePrimer, naConcMm) {
        OrfAndPrimerEngine.evaluatePrimerPair(forwardPrimer, reversePrimer, naConcMm)
    }

    val riskColor = when (report.overallRisk) {
        DimerRiskLevel.LOW -> palette.accentGreen
        DimerRiskLevel.MODERATE -> palette.accentBlue
        DimerRiskLevel.HIGH -> palette.accentCoral
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accentCoral,
        unfocusedBorderColor = palette.borderSubtle,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedLabelColor = palette.accentCoral,
        unfocusedLabelColor = palette.textSecondary,
        cursorColor = palette.accentCoral,
        focusedContainerColor = palette.bgCard,
        unfocusedContainerColor = palette.bgCard,
    )

    Surface(
        color = palette.bgSheet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth().testTag("primer_dimer_panel"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header + overall risk pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.CompareArrows, contentDescription = null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                    Text("Primer Dimer Checker", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = riskColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, riskColor.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("primer_overall_risk_badge"),
                ) {
                    Text(
                        report.overallRisk.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = riskColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (!handoffLabel.isNullOrBlank()) {
                Text(
                    "Loaded flanking primers from $handoffLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accentGreen,
                )
            }

            // Quick presets & auto-fill
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PrimerPresetPill("Auto from Seq", Icons.Rounded.AutoFixHigh, "primer_preset_auto") {
                    val (f, r) = OrfAndPrimerEngine.suggestFlankingPrimers(activeNucleicSequence)
                    onForwardChange(f)
                    onReverseChange(r)
                }
                PrimerPresetPill("Clean Pair", null, "primer_preset_clean") {
                    onForwardChange(DEMO_CLEAN_FWD)
                    onReverseChange(DEMO_CLEAN_REV)
                }
                PrimerPresetPill("3' Dimer Demo", Icons.Rounded.WarningAmber, "primer_preset_dimer") {
                    onForwardChange(DEMO_DIMER_FWD)
                    onReverseChange(DEMO_DIMER_REV)
                }
            }

            // Primer input fields
            OutlinedTextField(
                value = forwardPrimer,
                onValueChange = onForwardChange,
                label = { Text("Forward Primer (5'→3')") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                colors = fieldColors,
                trailingIcon = {
                    if (report.forward.sequence.isNotEmpty()) {
                        IconButton(onClick = { onCopyText("Forward Primer", report.forward.sequence) }) {
                            Icon(Icons.Rounded.ContentCopy, "Copy forward primer", tint = palette.accentBlue, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("primer_fwd_input"),
            )
            OutlinedTextField(
                value = reversePrimer,
                onValueChange = onReverseChange,
                label = { Text("Reverse Primer (5'→3')") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                colors = fieldColors,
                trailingIcon = {
                    if (report.reverse.sequence.isNotEmpty()) {
                        IconButton(onClick = { onCopyText("Reverse Primer", report.reverse.sequence) }) {
                            Icon(Icons.Rounded.ContentCopy, "Copy reverse primer", tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("primer_rev_input"),
            )

            // Salt concentration chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("[Na⁺]:", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                listOf(25.0, 50.0, 100.0, 150.0).forEach { conc ->
                    val sel = naConcMm == conc
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (sel) palette.accentBlue.copy(alpha = 0.22f) else palette.bgCard)
                            .border(1.dp, if (sel) palette.accentBlue else palette.borderSubtle, RoundedCornerShape(99.dp))
                            .clickable { onSelectNaMm(conc) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("primer_na_${conc.roundToInt()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${conc.roundToInt()} mM", style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accentBlue else palette.textSecondary)
                    }
                }
            }

            // Side-by-side primer stats + ΔTm
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SinglePrimerMetricCard("FWD", report.forward, palette.accentBlue, Modifier.weight(1f))
                SinglePrimerMetricCard("REV", report.reverse, palette.accentCoral, Modifier.weight(1f))
            }

            if (report.forward.lengthNt > 0 && report.reverse.lengthNt > 0) {
                val tmColor = if (report.tmDiffCelsius <= 5.0) palette.accentGreen else palette.accentCoral
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.bgCard)
                        .border(1.dp, tmColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ΔTm = ${report.tmDiffCelsius}°C",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tmColor,
                    )
                    Text(
                        "Rec. Ta ≈ ${((minOf(report.forward.tmSaltAdjustedCelsius, report.reverse.tmSaltAdjustedCelsius) - 3.0) * 10.0).roundToInt() / 10.0}°C",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
            }

            // Dimer & Hairpin Alignments
            val alignments = listOfNotNull(
                report.crossDimer,
                report.fwdSelfDimer,
                report.revSelfDimer,
                report.fwdHairpin,
                report.revHairpin,
            )
            if (alignments.isNotEmpty()) {
                HorizontalDivider(color = palette.borderSubtle)
                Text("Thermodynamic Duplex Alignments (ΔG°₃₇)", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                alignments.forEach { aln ->
                    DimerAlignmentCard(alignment = aln, mono = mono)
                }
            }

            // Design Notes & Warnings
            val allNotes = (report.summaryNotes + report.forward.warnings.map { "Fwd: $it" } + report.reverse.warnings.map { "Rev: $it" }).distinct()
            if (allNotes.isNotEmpty()) {
                HorizontalDivider(color = palette.borderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("PCR Design Assessment", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                    allNotes.take(6).forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SinglePrimerMetricCard(
    tag: String,
    metrics: PrimerMetrics,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgCard)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("$tag · ${metrics.lengthNt} nt", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent)
        Text(
            if (metrics.lengthNt == 0) "—" else "Tm ${metrics.tmSaltAdjustedCelsius}°C",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
        Text(
            if (metrics.lengthNt == 0) "Enter sequence" else "GC ${metrics.gcPercent}% · 3'GC ${metrics.strong3PrimeCount}/5",
            style = MaterialTheme.typography.labelSmall,
            color = if (metrics.hasGcClamp3Prime) palette.accentGreen else palette.textMuted,
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DimerAlignmentCard(alignment: DimerAlignment, mono: FontFamily) {
    val palette = LocalStarkPalette.current
    val riskCol = when (alignment.riskLevel) {
        DimerRiskLevel.LOW -> palette.accentGreen
        DimerRiskLevel.MODERATE -> palette.accentBlue
        DimerRiskLevel.HIGH -> palette.accentCoral
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgCard)
            .border(1.dp, riskCol.copy(alpha = if (alignment.riskLevel == DimerRiskLevel.HIGH) 0.7f else 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                alignment.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "ΔG ${alignment.estimatedDeltaGKcal} kcal/mol",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = riskCol,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.bgSheet)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Text("5' ${alignment.seqTop} 3'", fontFamily = mono, fontSize = 10.5.sp, color = palette.textPrimary, maxLines = 1, softWrap = false)
            Text("   ${alignment.matchLine}   ", fontFamily = mono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = riskCol, maxLines = 1, softWrap = false)
            Text("3' ${alignment.seqBottom} 5'", fontFamily = mono, fontSize = 10.5.sp, color = palette.textSecondary, maxLines = 1, softWrap = false)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Max run: ${alignment.maxConsecutiveMatches} bp · Matches: ${alignment.totalMatches}",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.5.sp,
                color = palette.textMuted,
            )
            if (alignment.involves3PrimeEnd) {
                Text(
                    "3'-End Risk",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accentCoral,
                )
            }
        }
    }
}

@Composable
private fun PrimerPresetPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(99.dp))
            .background(palette.bgCard)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = palette.accentCoral, modifier = Modifier.size(13.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, maxLines = 1)
    }
}
