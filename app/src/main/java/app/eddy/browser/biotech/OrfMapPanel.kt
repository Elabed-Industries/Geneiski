package app.eddy.browser.biotech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Interactive 6-frame Open Reading Frame (ORF) genomic track map with stop-codon ticks,
 * tap-to-inspect ORF bars, start-codon & length filters, jump-to-viewer, and primer handoff.
 */
@Composable
fun SixFrameOrfMapPanel(
    rawSequence: String,
    onJumpToCoordinate: (index0Based: Int) -> Unit,
    onDesignPrimersForOrf: (fwd: String, rev: String, label: String) -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val mono = MaterialTheme.typography.labelSmall.fontFamily ?: FontFamily.Monospace

    var minAa by remember { mutableIntStateOf(10) }
    var startMode by remember { mutableStateOf(OrfStartMode.ATG_ONLY) }

    val orfMap = remember(rawSequence, minAa, startMode) {
        OrfAndPrimerEngine.scanSixFrames(rawSequence, minAa = minAa, startMode = startMode)
    }

    var selectedOrfId by remember(orfMap) {
        mutableStateOf(orfMap.longestOrf?.id)
    }
    val selectedIdx = remember(orfMap, selectedOrfId) {
        orfMap.orfs.indexOfFirst { it.id == selectedOrfId }.takeIf { it >= 0 } ?: 0
    }
    val selectedOrf = orfMap.orfs.getOrNull(selectedIdx)

    Surface(
        color = palette.bgSheet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth().testTag("six_frame_orf_panel"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.ViewStream, contentDescription = null, tint = palette.accentBlue, modifier = Modifier.size(16.dp))
                    Text("6-Frame ORF Map", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (orfMap.orfs.isNotEmpty()) palette.accentGreen.copy(alpha = 0.16f) else palette.bgCard,
                    border = BorderStroke(1.dp, if (orfMap.orfs.isNotEmpty()) palette.accentGreen.copy(alpha = 0.5f) else palette.borderSubtle),
                ) {
                    Text(
                        "${orfMap.orfs.size} ORFs · ${orfMap.sequenceLengthBp} bp",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (orfMap.orfs.isNotEmpty()) palette.accentGreen else palette.textMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Filter controls
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Min aa:", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                listOf(10, 20, 30, 50).forEach { threshold ->
                    OrfFilterChip(
                        label = "$threshold+",
                        selected = minAa == threshold,
                        testTag = "orf_min_aa_$threshold",
                        onClick = { minAa = threshold },
                    )
                }
                Spacer(Modifier.width(4.dp))
                OrfStartMode.entries.forEach { mode ->
                    OrfFilterChip(
                        label = mode.label,
                        selected = startMode == mode,
                        testTag = "orf_start_${mode.name.lowercase()}",
                        onClick = { startMode = mode },
                    )
                }
            }

            // Interactive 6-track Canvas map
            if (orfMap.sequenceLengthBp >= 6) {
                val trackFrames = SixFrameOrfMap.ALL_FRAMES
                val fwdColor = palette.accentBlue
                val revColor = palette.accentCoral
                val selectedHighlight = palette.accentGreen
                val stopTickColor = palette.textMuted.copy(alpha = 0.55f)
                val axisColor = palette.borderSubtle

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    // Frame labels gutter
                    Column(
                        modifier = Modifier.width(26.dp).height(168.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        trackFrames.forEachIndexed { idx, frame ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(bottom = if (idx == 2) 6.dp else 0.dp, top = if (idx == 3) 6.dp else 0.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    frame,
                                    fontFamily = mono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (frame.startsWith('+')) fwdColor else revColor,
                                )
                            }
                        }
                    }

                    // Canvas tracks
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.bgCard)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp)),
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("orf_map_canvas")
                                .pointerInput(orfMap) {
                                    detectTapGestures { tap ->
                                        val totalBp = orfMap.sequenceLengthBp.coerceAtLeast(1)
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val midGap = 12f
                                        val trackH = (h - midGap) / 6f

                                        val adjustedY = if (tap.y < h / 2f) tap.y else (tap.y - midGap)
                                        val rowIdx = (adjustedY / trackH).toInt().coerceIn(0, 5)
                                        val tappedFrame = trackFrames[rowIdx]
                                        val tappedBp = (tap.x / w) * totalBp

                                        val hit = orfMap.orfs
                                            .filter { it.frame == tappedFrame }
                                            .minByOrNull { orf ->
                                                val s = orf.fwdStartNt1Based.toFloat()
                                                val e = orf.fwdEndNt1Based.toFloat()
                                                when {
                                                    tappedBp in s..e -> 0f
                                                    else -> minOf(abs(tappedBp - s), abs(tappedBp - e))
                                                }
                                            }
                                        if (hit != null) {
                                            selectedOrfId = hit.id
                                        }
                                    }
                                },
                        ) {
                            val totalBp = orfMap.sequenceLengthBp.toFloat().coerceAtLeast(1f)
                            val w = size.width
                            val h = size.height
                            val midY = h / 2f
                            val midGap = 12.dp.toPx()
                            val trackH = (h - midGap) / 6f

                            // Center genomic coordinate axis
                            drawLine(
                                color = axisColor,
                                start = Offset(0f, midY),
                                end = Offset(w, midY),
                                strokeWidth = 1.5.dp.toPx(),
                            )

                            trackFrames.forEachIndexed { idx, frame ->
                                val isFwd = idx < 3
                                val topY = if (isFwd) idx * trackH else (idx * trackH + midGap)
                                val centerY = topY + trackH / 2f
                                val barH = trackH * 0.62f
                                val barTop = centerY - barH / 2f

                                // Subtle track baseline
                                drawLine(
                                    color = axisColor.copy(alpha = 0.45f),
                                    start = Offset(0f, centerY),
                                    end = Offset(w, centerY),
                                    strokeWidth = 1.dp.toPx(),
                                )

                                // Stop codon ticks
                                orfMap.stopPositionsByFrame[frame].orEmpty().forEach { stopPos ->
                                    val sx = ((stopPos - 1) / totalBp * w).coerceIn(0f, w)
                                    drawLine(
                                        color = stopTickColor,
                                        start = Offset(sx, barTop),
                                        end = Offset(sx, barTop + barH),
                                        strokeWidth = 1.2.dp.toPx(),
                                    )
                                }

                                // ORF directional chevron bars
                                orfMap.orfs.filter { it.frame == frame }.forEach { orf ->
                                    val x1 = ((orf.fwdStartNt1Based - 1) / totalBp * w).coerceIn(0f, w)
                                    val x2 = (orf.fwdEndNt1Based / totalBp * w).coerceIn(x1 + 4f, w)
                                    val isSel = orf.id == selectedOrf?.id
                                    val fillCol = if (isSel) selectedHighlight else if (isFwd) fwdColor else revColor
                                    val tip = minOf(6.dp.toPx(), (x2 - x1) * 0.35f)

                                    val path = Path().apply {
                                        if (isFwd) {
                                            moveTo(x1, barTop)
                                            lineTo(x2 - tip, barTop)
                                            lineTo(x2, centerY)
                                            lineTo(x2 - tip, barTop + barH)
                                            lineTo(x1, barTop + barH)
                                            close()
                                        } else {
                                            moveTo(x2, barTop)
                                            lineTo(x1 + tip, barTop)
                                            lineTo(x1, centerY)
                                            lineTo(x1 + tip, barTop + barH)
                                            lineTo(x2, barTop + barH)
                                            close()
                                        }
                                    }
                                    drawPath(path, color = fillCol.copy(alpha = if (isSel) 0.92f else 0.72f))
                                    if (isSel) {
                                        drawPath(path, color = Color.White, style = Stroke(width = 1.5.dp.toPx()))
                                    }
                                }
                            }
                        }
                    }
                }

                // Coordinate scale footer
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 30.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("1 bp", fontFamily = mono, fontSize = 9.5.sp, color = palette.textMuted)
                    Text("${orfMap.sequenceLengthBp / 2} bp", fontFamily = mono, fontSize = 9.5.sp, color = palette.textMuted)
                    Text("${orfMap.sequenceLengthBp} bp", fontFamily = mono, fontSize = 9.5.sp, color = palette.textMuted)
                }

                // Legend
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot("Forward (+1/+2/+3)", fwdColor)
                    LegendDot("Reverse (-1/-2/-3)", revColor)
                    LegendDot("Selected", selectedHighlight)
                    LegendDot("Stop tick", stopTickColor)
                }
            }

            if (orfMap.orfs.isEmpty()) {
                Text(
                    "No ORFs ≥ $minAa aa found with ${startMode.label}. Lower the minimum length or switch to ATG·GTG·TTG.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            } else {
                // Quick ORF selector chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    orfMap.orfs.take(12).forEach { orf ->
                        val isSel = orf.id == selectedOrf?.id
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (isSel) palette.accentGreen.copy(alpha = 0.2f) else palette.bgCard)
                                .border(1.dp, if (isSel) palette.accentGreen else palette.borderSubtle, RoundedCornerShape(99.dp))
                                .clickable { selectedOrfId = orf.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("orf_chip_${orf.frame}_${orf.fwdStartNt1Based}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${orf.frame} · ${orf.lengthAa}aa",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) palette.accentGreen else palette.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Selected ORF Inspector
                if (selectedOrf != null) {
                    HorizontalDivider(color = palette.borderSubtle)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgCard)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    val prev = (selectedIdx - 1 + orfMap.orfs.size) % orfMap.orfs.size
                                    selectedOrfId = orfMap.orfs[prev].id
                                },
                                enabled = orfMap.orfs.size > 1,
                                modifier = Modifier.testTag("orf_prev_button"),
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, "Previous ORF", tint = palette.textPrimary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(
                                    "Frame ${selectedOrf.frame} (${selectedOrf.displayRange} bp)" +
                                        if (selectedOrf.isPartial) " · Partial" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${selectedOrf.lengthAa} aa (${selectedOrf.lengthBp} bp) · Start ${selectedOrf.startCodon} · Stop ${selectedOrf.stopCodon}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = (selectedIdx + 1) % orfMap.orfs.size
                                    selectedOrfId = orfMap.orfs[next].id
                                },
                                enabled = orfMap.orfs.size > 1,
                                modifier = Modifier.testTag("orf_next_button"),
                            ) {
                                Icon(Icons.Rounded.ChevronRight, "Next ORF", tint = palette.textPrimary)
                            }
                        }

                        Text(
                            selectedOrf.proteinSeq.take(120) + if (selectedOrf.proteinSeq.length > 120) "…" else "",
                            fontFamily = mono,
                            fontSize = 11.sp,
                            color = palette.accentGreen,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.bgSheet)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onJumpToCoordinate((selectedOrf.fwdStartNt1Based - 1).coerceAtLeast(0)) },
                                border = BorderStroke(1.dp, palette.accentBlue.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("orf_jump_button"),
                            ) {
                                Icon(Icons.Rounded.MyLocation, null, tint = palette.accentBlue, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Jump", style = MaterialTheme.typography.labelSmall, color = palette.accentBlue)
                            }
                            OutlinedButton(
                                onClick = {
                                    val (fwd, rev) = OrfAndPrimerEngine.suggestFlankingPrimers(selectedOrf.nucleotideSeq)
                                    onDesignPrimersForOrf(fwd, rev, "ORF ${selectedOrf.frame} (${selectedOrf.lengthAa}aa)")
                                },
                                border = BorderStroke(1.dp, palette.accentCoral.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("orf_design_primers_button"),
                            ) {
                                Icon(Icons.Rounded.Science, null, tint = palette.accentCoral, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Check Primers", style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                            }
                            OutlinedButton(
                                onClick = { onCopyText("ORF ${selectedOrf.frame} Protein", selectedOrf.proteinSeq) },
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("orf_copy_protein_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy AA", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            }
                            OutlinedButton(
                                onClick = { onCopyText("ORF ${selectedOrf.frame} DNA", selectedOrf.nucleotideSeq) },
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("orf_copy_dna_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy DNA", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrfFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(99.dp))
            .background(if (selected) palette.accentBlue.copy(alpha = 0.2f) else palette.bgCard)
            .border(1.dp, if (selected) palette.accentBlue else palette.borderSubtle, RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accentBlue else palette.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val palette = LocalStarkPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.5.sp, color = palette.textMuted)
    }
}
