package app.eddy.browser.biotech

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.ViewStream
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import java.util.Locale
import kotlin.math.roundToInt

enum class SequenceType(val label: String, val unit: String) {
    DNA("DNA", "bp"),
    RNA("RNA", "nt"),
    PROTEIN("Protein", "aa"),
}

enum class SequenceDisplayTrack(val label: String) {
    RAW("Input"),
    DNA("DNA"),
    RNA("RNA"),
    REVCOMP("RevComp"),
    PROTEIN("Protein"),
}

data class ParsedSequence(
    val header: String,
    val cleaned: String,
    val detectedType: SequenceType,
)

data class SequenceLine(
    val startIndex1Based: Int,
    val startIndex0Based: Int,
    val displayText: String,
    val charOffsetToSeqIndex: List<Int>,
)

data class AminoAcidInfo(
    val code: Char,
    val name: String,
    val groupLabel: String,
    val chargeHint: String,
)

data class SequenceStats(
    val length: Int,
    val gcPercent: Double?,
    val molecularWeightKda: Double?,
    val stopCount: Int,
    val ambiguousCount: Int,
)

/**
 * Pure-Kotlin sequence parser, type detector, motif finder, and physicochemical annotator.
 * Zero Android dependencies so every algorithm is directly JVM unit-tested.
 */
object SequenceHighlighter {

    private val PROTEIN_ONLY_CHARS = setOf('E', 'F', 'I', 'L', 'P', 'Q', 'D', 'K', 'R', 'H', 'W', 'Y', 'M', 'V', 'S', '*')
    private val HYDROPHOBIC = setOf('A', 'V', 'I', 'L', 'M', 'F', 'W', 'P')
    private val POLAR_UNCHARGED = setOf('S', 'T', 'N', 'Q', 'Y', 'C')
    private val BASIC = setOf('K', 'R', 'H')
    private val ACIDIC = setOf('D', 'E')

    private val AA_TABLE: Map<Char, AminoAcidInfo> = mapOf(
        'A' to AminoAcidInfo('A', "Alanine (Ala)", "Hydrophobic", "Neutral"),
        'R' to AminoAcidInfo('R', "Arginine (Arg)", "Basic", "Positive (+)"),
        'N' to AminoAcidInfo('N', "Asparagine (Asn)", "Polar", "Neutral"),
        'D' to AminoAcidInfo('D', "Aspartate (Asp)", "Acidic", "Negative (-)"),
        'C' to AminoAcidInfo('C', "Cysteine (Cys)", "Polar", "Neutral / Disulfide"),
        'Q' to AminoAcidInfo('Q', "Glutamine (Gln)", "Polar", "Neutral"),
        'E' to AminoAcidInfo('E', "Glutamate (Glu)", "Acidic", "Negative (-)"),
        'G' to AminoAcidInfo('G', "Glycine (Gly)", "Special", "Flexible"),
        'H' to AminoAcidInfo('H', "Histidine (His)", "Basic", "Positive / Aromatic"),
        'I' to AminoAcidInfo('I', "Isoleucine (Ile)", "Hydrophobic", "Neutral"),
        'L' to AminoAcidInfo('L', "Leucine (Leu)", "Hydrophobic", "Neutral"),
        'K' to AminoAcidInfo('K', "Lysine (Lys)", "Basic", "Positive (+)"),
        'M' to AminoAcidInfo('M', "Methionine (Met)", "Hydrophobic", "Start / Sulfur"),
        'F' to AminoAcidInfo('F', "Phenylalanine (Phe)", "Hydrophobic", "Aromatic"),
        'P' to AminoAcidInfo('P', "Proline (Pro)", "Hydrophobic", "Cyclic / Turn"),
        'S' to AminoAcidInfo('S', "Serine (Ser)", "Polar", "Neutral"),
        'T' to AminoAcidInfo('T', "Threonine (Thr)", "Polar", "Neutral"),
        'W' to AminoAcidInfo('W', "Tryptophan (Trp)", "Hydrophobic", "Aromatic"),
        'Y' to AminoAcidInfo('Y', "Tyrosine (Tyr)", "Polar", "Aromatic"),
        'V' to AminoAcidInfo('V', "Valine (Val)", "Hydrophobic", "Neutral"),
        '*' to AminoAcidInfo('*', "Stop Codon", "Stop", "Termination"),
        'X' to AminoAcidInfo('X', "Unknown (Xaa)", "Ambiguous", "Unspecified"),
    )

    private val AA_MASS_DA: Map<Char, Double> = mapOf(
        'A' to 71.08, 'R' to 156.19, 'N' to 114.10, 'D' to 115.09, 'C' to 103.14,
        'Q' to 128.13, 'E' to 129.12, 'G' to 57.05, 'H' to 137.14, 'I' to 113.16,
        'L' to 113.16, 'K' to 128.17, 'M' to 131.19, 'F' to 147.18, 'P' to 97.12,
        'S' to 87.08, 'T' to 101.11, 'W' to 186.21, 'Y' to 163.18, 'V' to 99.13,
    )

    fun parseSequenceInput(raw: String): ParsedSequence {
        val lines = raw.trim().lines()
        val header = lines.firstOrNull()
            ?.takeIf { it.startsWith(">") }
            ?.removePrefix(">")
            ?.trim()
            .orEmpty()
        val body = lines
            .filterNot { it.startsWith(">") }
            .joinToString("")
            .uppercase(Locale.US)
            .filter { it.isLetter() || it == '*' || it == '-' }
        val detected = detectType(body)
        return ParsedSequence(header = header, cleaned = body, detectedType = detected)
    }

    fun detectType(cleaned: String): SequenceType {
        if (cleaned.isEmpty()) return SequenceType.DNA
        val letters = cleaned.filter { it.isLetter() || it == '*' }
        if (letters.isEmpty()) return SequenceType.DNA
        if (letters.any { it in PROTEIN_ONLY_CHARS }) return SequenceType.PROTEIN
        val hasU = 'U' in letters
        val hasT = 'T' in letters
        val hasX = 'X' in letters
        if (hasX && !hasU && !hasT) return SequenceType.PROTEIN
        if (hasU && !hasT) return SequenceType.RNA
        return SequenceType.DNA
    }

    fun dnaToRna(dna: String): String = dna.uppercase(Locale.US).replace('T', 'U')

    fun rnaToDna(rna: String): String = rna.uppercase(Locale.US).replace('U', 'T')

    fun isHydrophobic(ch: Char): Boolean = ch.uppercaseChar() in HYDROPHOBIC
    fun isPolar(ch: Char): Boolean = ch.uppercaseChar() in POLAR_UNCHARGED
    fun isBasic(ch: Char): Boolean = ch.uppercaseChar() in BASIC
    fun isAcidic(ch: Char): Boolean = ch.uppercaseChar() in ACIDIC

    fun computeStats(cleaned: String, type: SequenceType): SequenceStats {
        val seq = cleaned.uppercase(Locale.US)
        if (seq.isEmpty()) return SequenceStats(0, null, null, 0, 0)
        return when (type) {
            SequenceType.DNA, SequenceType.RNA -> {
                val gc = seq.count { it == 'G' || it == 'C' }
                val gcPct = (gc * 1000.0 / seq.length).roundToInt() / 10.0
                val amb = seq.count { it !in "ACGTU" }
                val stopSet = if (type == SequenceType.RNA) setOf("UAA", "UAG", "UGA") else setOf("TAA", "TAG", "TGA")
                var stops = 0
                var i = 0
                while (i + 3 <= seq.length) {
                    if (seq.substring(i, i + 3) in stopSet) stops++
                    i += 3
                }
                SequenceStats(seq.length, gcPct, null, stops, amb)
            }
            SequenceType.PROTEIN -> {
                val stops = seq.count { it == '*' }
                val amb = seq.count { it == 'X' || it == '-' || it == 'B' || it == 'Z' }
                val massDa = seq.sumOf { AA_MASS_DA[it] ?: 0.0 } + if (seq.any { it in AA_MASS_DA }) 18.02 else 0.0
                val mwKda = ((massDa / 1000.0) * 100.0).roundToInt() / 100.0
                SequenceStats(seq.length, null, mwKda, stops, amb)
            }
        }
    }

    /**
     * Groups a sequence into lines of [charsPerLine] split into space-separated blocks of [blockSize]
     * and records an exact mapping from every rendered character offset back to its 0-based sequence index
     * (`-1` for visual block separator spaces).
     */
    fun buildChunkedLines(
        sequence: String,
        charsPerLine: Int = 30,
        blockSize: Int = 10,
    ): List<SequenceLine> {
        if (sequence.isEmpty()) return emptyList()
        val safeLineLen = charsPerLine.coerceAtLeast(10)
        val safeBlock = blockSize.coerceAtLeast(3)
        val out = mutableListOf<SequenceLine>()
        var idx = 0
        while (idx < sequence.length) {
            val end = minOf(sequence.length, idx + safeLineLen)
            val sb = StringBuilder()
            val map = mutableListOf<Int>()
            var pos = idx
            var inBlock = 0
            while (pos < end) {
                if (inBlock == safeBlock) {
                    sb.append(' ')
                    map += -1
                    inBlock = 0
                }
                sb.append(sequence[pos])
                map += pos
                pos++
                inBlock++
            }
            out += SequenceLine(
                startIndex1Based = idx + 1,
                startIndex0Based = idx,
                displayText = sb.toString(),
                charOffsetToSeqIndex = map,
            )
            idx = end
        }
        return out
    }

    fun findMatches(sequence: String, rawQuery: String): List<IntRange> {
        val q = rawQuery.trim().uppercase(Locale.US).filter { it.isLetter() || it == '*' }
        if (q.isEmpty() || sequence.isEmpty()) return emptyList()
        val haystack = sequence.uppercase(Locale.US)
        val ranges = mutableListOf<IntRange>()
        var start = haystack.indexOf(q, 0)
        while (start >= 0) {
            ranges += start until (start + q.length)
            start = haystack.indexOf(q, start + 1)
        }
        return ranges
    }

    fun findStartStopIndices(sequence: String, type: SequenceType): Pair<Set<Int>, Set<Int>> {
        val seq = sequence.uppercase(Locale.US)
        val starts = mutableSetOf<Int>()
        val stops = mutableSetOf<Int>()
        when (type) {
            SequenceType.PROTEIN -> {
                seq.forEachIndexed { idx, c ->
                    if (c == 'M' && idx == 0) starts += idx
                    if (c == '*') stops += idx
                }
            }
            SequenceType.DNA, SequenceType.RNA -> {
                val startCodon = if (type == SequenceType.RNA) "AUG" else "ATG"
                val stopCodons = if (type == SequenceType.RNA) setOf("UAA", "UAG", "UGA") else setOf("TAA", "TAG", "TGA")
                var i = 0
                while (i + 3 <= seq.length) {
                    val codon = seq.substring(i, i + 3)
                    if (codon == startCodon) {
                        starts += i; starts += i + 1; starts += i + 2
                    } else if (codon in stopCodons) {
                        stops += i; stops += i + 1; stops += i + 2
                    }
                    i += 3
                }
            }
        }
        return starts to stops
    }

    fun findRestrictionSiteIndices(dnaAnalysis: DnaAnalysisResult?): Map<Int, String> {
        if (dnaAnalysis == null) return emptyMap()
        val out = mutableMapOf<Int, String>()
        dnaAnalysis.restrictionCuts.forEach { cut ->
            val siteLen = cut.site.length
            cut.positions.forEach { pos1 ->
                val start0 = pos1 - 1
                for (offset in 0 until siteLen) {
                    out[start0 + offset] = cut.enzyme
                }
            }
        }
        return out
    }

    fun aminoAcidInfo(code: Char): AminoAcidInfo =
        AA_TABLE[code.uppercaseChar()] ?: AminoAcidInfo(code.uppercaseChar(), "Residue $code", "Other", "Unspecified")

    fun describeResidue(sequence: String, index0Based: Int, type: SequenceType, cutSiteMap: Map<Int, String> = emptyMap()): String {
        if (sequence.isEmpty() || index0Based !in sequence.indices) return ""
        val ch = sequence[index0Based].uppercaseChar()
        val pos1 = index0Based + 1
        return when (type) {
            SequenceType.PROTEIN -> {
                val info = aminoAcidInfo(ch)
                "Pos $pos1 · ${info.name} · ${info.groupLabel} (${info.chargeHint})"
            }
            SequenceType.DNA, SequenceType.RNA -> {
                val baseName = when (ch) {
                    'A' -> "Adenine (purine)"
                    'T' -> "Thymine (pyrimidine)"
                    'U' -> "Uracil (pyrimidine)"
                    'G' -> "Guanine (purine)"
                    'C' -> "Cytosine (pyrimidine)"
                    else -> "Ambiguous base"
                }
                val codonStart = (index0Based / 3) * 3
                val codonStr = if (codonStart + 3 <= sequence.length) {
                    val c = sequence.substring(codonStart, codonStart + 3).uppercase(Locale.US)
                    val dnaEquiv = c.replace('U', 'T')
                    val aa = BioComputation.analyzeDnaSequence(dnaEquiv).frame1Translation.firstOrNull() ?: 'X'
                    " · Codon $c (${aminoAcidInfo(aa).name.substringBefore(' ')})"
                } else ""
                val cutNote = cutSiteMap[index0Based]?.let { " · Cut: $it" }.orEmpty()
                "Pos $pos1 · $ch ($baseName)$codonStr$cutNote"
            }
        }
    }
}

private class SequenceSyntaxPalette(private val palette: StarkPalette) {
    private val amber = lerp(palette.accentCoral, palette.accentGreen, 0.42f)
    private val cyan = lerp(palette.accentBlue, palette.accentGreen, 0.45f)
    private val violet = lerp(palette.accentBlue, palette.accentCoral, 0.48f)

    fun colorFor(ch: Char, type: SequenceType): Color = when (type) {
        SequenceType.DNA -> when (ch.uppercaseChar()) {
            'A' -> palette.accentGreen
            'T' -> palette.accentCoral
            'G' -> amber
            'C' -> palette.accentBlue
            else -> palette.textMuted
        }
        SequenceType.RNA -> when (ch.uppercaseChar()) {
            'A' -> palette.accentGreen
            'U' -> violet
            'G' -> amber
            'C' -> palette.accentBlue
            else -> palette.textMuted
        }
        SequenceType.PROTEIN -> when {
            ch == '*' -> palette.accentCoral
            SequenceHighlighter.isBasic(ch) -> palette.accentGreen
            SequenceHighlighter.isAcidic(ch) -> violet
            SequenceHighlighter.isPolar(ch) -> cyan
            SequenceHighlighter.isHydrophobic(ch) -> amber
            ch.uppercaseChar() == 'G' -> palette.textPrimary
            else -> palette.textMuted
        }
    }

    fun legendFor(type: SequenceType): List<Pair<String, Color>> = when (type) {
        SequenceType.DNA -> listOf(
            "A" to palette.accentGreen,
            "T" to palette.accentCoral,
            "G" to amber,
            "C" to palette.accentBlue,
            "N" to palette.textMuted,
        )
        SequenceType.RNA -> listOf(
            "A" to palette.accentGreen,
            "U" to violet,
            "G" to amber,
            "C" to palette.accentBlue,
            "N" to palette.textMuted,
        )
        SequenceType.PROTEIN -> listOf(
            "Hydrophobic" to amber,
            "Polar" to cyan,
            "Basic (+)" to palette.accentGreen,
            "Acidic (−)" to violet,
            "Gly" to palette.textPrimary,
            "Stop *" to palette.accentCoral,
        )
    }

    val startBg: Color get() = palette.accentGreen.copy(alpha = 0.22f)
    val stopBg: Color get() = palette.accentCoral.copy(alpha = 0.26f)
    val cutSiteBg: Color get() = palette.accentBlue.copy(alpha = 0.22f)
    val matchBg: Color get() = amber.copy(alpha = 0.42f)
    val selectedBg: Color get() = palette.ctaPillBg
    val selectedText: Color get() = palette.ctaPillText
}

/**
 * Dedicated interactive sequence viewer card with syntax highlighting for DNA, RNA, and Protein
 * sequences, coordinate gutters, motif search, start/stop/restriction site highlights,
 * wrap vs horizontal scrolling, residue tap-to-inspect, and live track switching.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SequenceViewerCard(
    rawSequence: String,
    dnaAnalysis: DnaAnalysisResult? = null,
    titleOverride: String? = null,
    allowTrackSwitching: Boolean = true,
    onCopySequence: ((label: String, sequence: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current
    val syntax = remember(palette) { SequenceSyntaxPalette(palette) }
    val monoFamily = MaterialTheme.typography.labelSmall.fontFamily ?: FontFamily.Monospace

    val parsed = remember(rawSequence) { SequenceHighlighter.parseSequenceInput(rawSequence) }
    if (parsed.cleaned.isEmpty()) return

    var selectedTrack by remember(parsed.cleaned, parsed.detectedType) {
        mutableStateOf(SequenceDisplayTrack.RAW)
    }
    var overrideType by remember(parsed.cleaned) { mutableStateOf<SequenceType?>(null) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var wrapLines by remember { mutableStateOf(true) }
    var highlightMotifs by remember { mutableStateOf(true) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSeqIdx by remember(parsed.cleaned, selectedTrack) { mutableIntStateOf(0) }
    var showThermalPanel by remember { mutableStateOf(true) }
    var showConvertPanel by remember { mutableStateOf(false) }
    var showOrfMapPanel by remember { mutableStateOf(false) }
    var showPrimerDimerPanel by remember { mutableStateOf(false) }
    var pendingJumpIdx by remember { mutableStateOf<Int?>(null) }
    var selectedNaMm by remember { mutableDoubleStateOf(50.0) }
    var selectedFrame by remember { mutableIntStateOf(0) }
    var useTemplateStrand by remember { mutableStateOf(false) }
    var showThreeLetter by remember { mutableStateOf(false) }

    val activeNucleicSource = remember(parsed, dnaAnalysis) {
        when {
            dnaAnalysis != null && dnaAnalysis.cleanedSequence.isNotEmpty() -> dnaAnalysis.cleanedSequence
            parsed.detectedType != SequenceType.PROTEIN -> parsed.cleaned.replace('U', 'T')
            else -> ""
        }
    }

    val initialPrimers = remember(activeNucleicSource) {
        OrfAndPrimerEngine.suggestFlankingPrimers(activeNucleicSource)
    }
    var primerFwdDraft by remember(activeNucleicSource) { mutableStateOf(initialPrimers.first) }
    var primerRevDraft by remember(activeNucleicSource) { mutableStateOf(initialPrimers.second) }
    var primerHandoffLabel by remember(activeNucleicSource) { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTrack, pendingJumpIdx) {
        val jumpTarget = pendingJumpIdx ?: return@LaunchedEffect
        selectedSeqIdx = jumpTarget.coerceIn(0, (activeNucleicSource.length - 1).coerceAtLeast(0))
        pendingJumpIdx = null
    }

    val (activeSequence, activeType) = remember(
        parsed, dnaAnalysis, selectedTrack, overrideType, activeNucleicSource, useTemplateStrand, selectedFrame,
    ) {
        when (selectedTrack) {
            SequenceDisplayTrack.RAW -> parsed.cleaned to (overrideType ?: parsed.detectedType)
            SequenceDisplayTrack.DNA -> (if (activeNucleicSource.isNotEmpty()) activeNucleicSource else parsed.cleaned) to SequenceType.DNA
            SequenceDisplayTrack.RNA -> {
                val rna = when {
                    activeNucleicSource.isNotEmpty() && useTemplateStrand -> SequenceUtilities.transcribeTemplateToMrna(activeNucleicSource)
                    activeNucleicSource.isNotEmpty() -> SequenceUtilities.transcribeCodingToRna(activeNucleicSource)
                    else -> SequenceHighlighter.dnaToRna(parsed.cleaned)
                }
                rna to SequenceType.RNA
            }
            SequenceDisplayTrack.REVCOMP -> (if (activeNucleicSource.isNotEmpty()) BioComputation.reverseComplement(activeNucleicSource) else parsed.cleaned) to SequenceType.DNA
            SequenceDisplayTrack.PROTEIN -> {
                val prot = when {
                    activeNucleicSource.isNotEmpty() -> SequenceUtilities.translateNucleic(activeNucleicSource, selectedFrame)
                    dnaAnalysis != null && dnaAnalysis.frame1Translation.isNotEmpty() -> dnaAnalysis.frame1Translation
                    else -> parsed.cleaned
                }
                prot to SequenceType.PROTEIN
            }
        }
    }

    val thermalMetrics = remember(activeNucleicSource, selectedNaMm) {
        if (activeNucleicSource.isNotEmpty()) SequenceUtilities.calculateDnaThermalMetrics(activeNucleicSource, selectedNaMm)
        else null
    }
    val fastaHeaderLabel = remember(titleOverride, parsed.header, activeType, selectedTrack, selectedFrame, useTemplateStrand) {
        val base = titleOverride?.takeIf { it.isNotBlank() } ?: parsed.header.takeIf { it.isNotBlank() } ?: "STARK_BioGen_Seq"
        when (selectedTrack) {
            SequenceDisplayTrack.RNA -> if (useTemplateStrand) "${base}_mRNA_template" else "${base}_RNA"
            SequenceDisplayTrack.REVCOMP -> "${base}_revcomp"
            SequenceDisplayTrack.PROTEIN -> "${base}_frame+${selectedFrame + 1}_aa"
            else -> base
        }
    }
    val fastaMeta = remember(activeType, activeSequence, thermalMetrics, searchQuery) {
        buildString {
            append("${activeType.label} len=${activeSequence.length}${activeType.unit}")
            if (thermalMetrics != null && activeType != SequenceType.PROTEIN) {
                append(" GC=${thermalMetrics.gcPercent}% Tm=${thermalMetrics.recommendedTmCelsius}C")
            }
            if (searchQuery.isNotBlank()) append(" motif=${searchQuery.trim().uppercase(Locale.US)}")
        }
    }
    val fastaContent = remember(fastaHeaderLabel, activeSequence, fastaMeta) {
        SequenceUtilities.formatAsFasta(fastaHeaderLabel, activeSequence, lineWidth = 60, metadata = fastaMeta)
    }
    val fastaFilename = remember(fastaHeaderLabel, activeType) {
        SequenceUtilities.sanitizeFastaFilename(fastaHeaderLabel, activeType)
    }
    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            SequenceFastaExporter.writeToUri(context, uri, fastaContent)
                .onSuccess { Toast.makeText(context, "Exported FASTA file", Toast.LENGTH_SHORT).show() }
                .onFailure { err -> Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_SHORT).show() }
        }
    }

    val stats = remember(activeSequence, activeType) { SequenceHighlighter.computeStats(activeSequence, activeType) }
    val matchRanges = remember(activeSequence, searchQuery) { SequenceHighlighter.findMatches(activeSequence, searchQuery) }
    val matchIndexSet = remember(matchRanges) {
        buildSet {
            matchRanges.forEach { range -> range.forEach { add(it) } }
        }
    }
    val (startIndices, stopIndices) = remember(activeSequence, activeType, highlightMotifs) {
        if (highlightMotifs) SequenceHighlighter.findStartStopIndices(activeSequence, activeType)
        else emptySet<Int>() to emptySet()
    }
    val restrictionMap = remember(dnaAnalysis, activeType, selectedTrack, highlightMotifs) {
        if (highlightMotifs && activeType == SequenceType.DNA && (selectedTrack == SequenceDisplayTrack.RAW || selectedTrack == SequenceDisplayTrack.DNA)) {
            SequenceHighlighter.findRestrictionSiteIndices(dnaAnalysis)
        } else emptyMap()
    }

    val safeSelectedIdx = selectedSeqIdx.coerceIn(0, (activeSequence.length - 1).coerceAtLeast(0))
    val charsPerLine = if (wrapLines) 30 else activeSequence.length.coerceAtLeast(30)
    val lines = remember(activeSequence, charsPerLine) {
        SequenceHighlighter.buildChunkedLines(activeSequence, charsPerLine = charsPerLine, blockSize = 10)
    }

    val availableTracks = remember(parsed.detectedType, activeNucleicSource) {
        if (parsed.detectedType == SequenceType.PROTEIN && activeNucleicSource.isEmpty()) {
            listOf(SequenceDisplayTrack.RAW)
        } else {
            listOf(
                SequenceDisplayTrack.DNA,
                SequenceDisplayTrack.RNA,
                SequenceDisplayTrack.REVCOMP,
                SequenceDisplayTrack.PROTEIN,
            )
        }
    }

    val cardTitle = titleOverride?.takeIf { it.isNotBlank() }
        ?: parsed.header.takeIf { it.isNotBlank() }
        ?: "${activeType.label} Sequence Viewer"

    Surface(
        color = palette.bgCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = modifier.fillMaxWidth().testTag("sequence_viewer_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header row + Copy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        cardTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val statLine = buildString {
                        append("${activeType.label} · ${stats.length} ${activeType.unit}")
                        stats.gcPercent?.let { append(" · GC $it%") }
                        stats.molecularWeightKda?.let { append(" · ~$it kDa") }
                        if (stats.stopCount > 0) append(" · ${stats.stopCount} stop")
                    }
                    Text(statLine, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { searchExpanded = !searchExpanded },
                        modifier = Modifier.testTag("seq_viewer_search_toggle"),
                    ) {
                        Icon(
                            if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search motif",
                            tint = if (searchExpanded || searchQuery.isNotBlank()) palette.accentCoral else palette.textSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            if (onCopySequence != null) {
                                onCopySequence(activeType.label, activeSequence)
                            } else {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("${activeType.label} Sequence", activeSequence))
                                Toast.makeText(context, "${activeType.label} sequence copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("seq_viewer_copy_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, "Copy sequence", tint = palette.accentBlue, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Track switcher & Syntax type selector
            if (allowTrackSwitching) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (availableTracks.size > 1) {
                        availableTracks.forEach { track ->
                            val isActive = selectedTrack == track || (selectedTrack == SequenceDisplayTrack.RAW && (
                                (track == SequenceDisplayTrack.DNA && parsed.detectedType == SequenceType.DNA) ||
                                    (track == SequenceDisplayTrack.RNA && parsed.detectedType == SequenceType.RNA)
                                ))
                            ViewerPillChip(
                                label = track.label,
                                selected = isActive,
                                testTag = "seq_track_${track.name.lowercase(Locale.US)}",
                                onClick = {
                                    selectedTrack = track
                                    overrideType = null
                                },
                            )
                        }
                    } else {
                        SequenceType.entries.forEach { typeOption ->
                            val isActive = activeType == typeOption
                            ViewerPillChip(
                                label = typeOption.label,
                                selected = isActive,
                                testTag = "seq_type_${typeOption.name.lowercase(Locale.US)}",
                                onClick = {
                                    selectedTrack = SequenceDisplayTrack.RAW
                                    overrideType = typeOption
                                },
                            )
                        }
                    }
                }
            }

            // Toolbar toggles
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewerToggleChip(
                    label = "Ruler",
                    icon = Icons.Rounded.FormatListNumbered,
                    checked = showLineNumbers,
                    testTag = "seq_toggle_ruler",
                    onClick = { showLineNumbers = !showLineNumbers },
                )
                ViewerToggleChip(
                    label = "Motifs",
                    icon = Icons.Rounded.AutoFixHigh,
                    checked = highlightMotifs,
                    testTag = "seq_toggle_motifs",
                    onClick = { highlightMotifs = !highlightMotifs },
                )
                ViewerToggleChip(
                    label = if (wrapLines) "Wrapped" else "Single Line",
                    icon = Icons.AutoMirrored.Rounded.WrapText,
                    checked = wrapLines,
                    testTag = "seq_toggle_wrap",
                    onClick = { wrapLines = !wrapLines },
                )
                if (thermalMetrics != null) {
                    ViewerToggleChip(
                        label = "GC & Tm",
                        icon = Icons.Rounded.Thermostat,
                        checked = showThermalPanel,
                        testTag = "seq_toggle_thermal",
                        onClick = { showThermalPanel = !showThermalPanel },
                    )
                    ViewerToggleChip(
                        label = "Transcribe",
                        icon = Icons.Rounded.Transform,
                        checked = showConvertPanel,
                        testTag = "seq_toggle_convert",
                        onClick = { showConvertPanel = !showConvertPanel },
                    )
                    ViewerToggleChip(
                        label = "6-Frame ORFs",
                        icon = Icons.Rounded.ViewStream,
                        checked = showOrfMapPanel,
                        testTag = "seq_toggle_orf_map",
                        onClick = { showOrfMapPanel = !showOrfMapPanel },
                    )
                    ViewerToggleChip(
                        label = "Primer Dimer",
                        icon = Icons.Rounded.CompareArrows,
                        checked = showPrimerDimerPanel,
                        testTag = "seq_toggle_primer_dimer",
                        onClick = { showPrimerDimerPanel = !showPrimerDimerPanel },
                    )
                }
            }

            if (thermalMetrics != null) {
                AnimatedVisibility(visible = showThermalPanel) {
                    DnaThermalCalculatorPanel(
                        metrics = thermalMetrics,
                        selectedNaMm = selectedNaMm,
                        onSelectNaMm = { selectedNaMm = it },
                    )
                }
                AnimatedVisibility(visible = showConvertPanel) {
                    TranscribeTranslatePanel(
                        rawSequence = activeNucleicSource,
                        selectedFrame = selectedFrame,
                        onSelectFrame = { selectedFrame = it },
                        useTemplateStrand = useTemplateStrand,
                        onSelectTemplateStrand = { useTemplateStrand = it },
                        showThreeLetter = showThreeLetter,
                        onToggleThreeLetter = { showThreeLetter = !showThreeLetter },
                        onViewTrack = { track ->
                            selectedTrack = track
                            overrideType = null
                        },
                        onCopyConverted = { label, text ->
                            if (onCopySequence != null) {
                                onCopySequence(label, text)
                            } else {
                                SequenceFastaExporter.copyFastaToClipboard(context, label, text)
                                Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                AnimatedVisibility(visible = showOrfMapPanel) {
                    SixFrameOrfMapPanel(
                        rawSequence = activeNucleicSource,
                        onJumpToCoordinate = { idx0 ->
                            selectedTrack = SequenceDisplayTrack.DNA
                            overrideType = null
                            pendingJumpIdx = idx0
                        },
                        onDesignPrimersForOrf = { fwd, rev, label ->
                            primerFwdDraft = fwd
                            primerRevDraft = rev
                            primerHandoffLabel = label
                            showPrimerDimerPanel = true
                        },
                        onCopyText = { label, text ->
                            if (onCopySequence != null) {
                                onCopySequence(label, text)
                            } else {
                                SequenceFastaExporter.copyFastaToClipboard(context, label, text)
                                Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                AnimatedVisibility(visible = showPrimerDimerPanel) {
                    PrimerDimerCheckerPanel(
                        forwardPrimer = primerFwdDraft,
                        reversePrimer = primerRevDraft,
                        onForwardChange = {
                            primerFwdDraft = it
                            primerHandoffLabel = null
                        },
                        onReverseChange = {
                            primerRevDraft = it
                            primerHandoffLabel = null
                        },
                        activeNucleicSequence = activeNucleicSource,
                        naConcMm = selectedNaMm,
                        onSelectNaMm = { selectedNaMm = it },
                        handoffLabel = primerHandoffLabel,
                        onCopyText = { label, text ->
                            if (onCopySequence != null) {
                                onCopySequence(label, text)
                            } else {
                                SequenceFastaExporter.copyFastaToClipboard(context, label, text)
                                Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }

            // Expandable motif search bar
            AnimatedVisibility(visible = searchExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Highlight motif (e.g. ATG, GAATTC, CYS)…") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accentCoral,
                            unfocusedBorderColor = palette.borderSubtle,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            cursorColor = palette.accentCoral,
                            focusedContainerColor = palette.bgSheet,
                            unfocusedContainerColor = palette.bgSheet,
                        ),
                        modifier = Modifier.weight(1f).testTag("seq_viewer_search_input"),
                    )
                    if (searchQuery.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (matchRanges.isNotEmpty()) palette.accentGreen.copy(alpha = 0.18f) else palette.accentCoral.copy(alpha = 0.18f),
                        ) {
                            Text(
                                "${matchRanges.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (matchRanges.isNotEmpty()) palette.accentGreen else palette.accentCoral,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }

            // Highlighted monospace sequence surface
            val horizontalScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.bgSheet)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                    .then(if (!wrapLines) Modifier.horizontalScroll(horizontalScroll) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (showLineNumbers) {
                    val gutterPad = if (wrapLines) 48.dp else 44.dp
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(gutterPad))
                        val rulerStr = buildString {
                            val totalCols = if (wrapLines) minOf(30, activeSequence.length) else minOf(activeSequence.length, 240)
                            var c = 1
                            var block = 0
                            while (c <= totalCols) {
                                if (block == 10) {
                                    append(' ')
                                    block = 0
                                }
                                append(if (c == 1 || c % 10 == 0) (c % 10).toString() else '·')
                                c++
                                block++
                            }
                        }
                        Text(
                            rulerStr,
                            fontFamily = monoFamily,
                            fontSize = 11.sp,
                            letterSpacing = 0.6.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }

                lines.forEach { line ->
                    val annotated = remember(
                        line, activeType, syntax, matchIndexSet, startIndices, stopIndices, restrictionMap, safeSelectedIdx,
                    ) {
                        buildAnnotatedString {
                            append(line.displayText)
                            line.charOffsetToSeqIndex.forEachIndexed { charOffset, seqIdx ->
                                if (seqIdx < 0) return@forEachIndexed
                                val ch = line.displayText[charOffset]
                                val isSel = seqIdx == safeSelectedIdx
                                val isMatch = seqIdx in matchIndexSet
                                val isStart = seqIdx in startIndices
                                val isStop = seqIdx in stopIndices
                                val isCut = seqIdx in restrictionMap
                                val fg = if (isSel) syntax.selectedText else syntax.colorFor(ch, activeType)
                                val bg = when {
                                    isSel -> syntax.selectedBg
                                    isMatch -> syntax.matchBg
                                    isStop -> syntax.stopBg
                                    isStart -> syntax.startBg
                                    isCut -> syntax.cutSiteBg
                                    else -> Color.Transparent
                                }
                                addStyle(
                                    SpanStyle(
                                        color = fg,
                                        background = bg,
                                        fontWeight = if (isSel || isMatch || isStart || isStop || isCut) FontWeight.Bold else FontWeight.Medium,
                                        textDecoration = if (isCut && !isSel) TextDecoration.Underline else TextDecoration.None,
                                    ),
                                    start = charOffset,
                                    end = charOffset + 1,
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (showLineNumbers) {
                            Text(
                                text = String.format(Locale.US, "%4d", line.startIndex1Based),
                                fontFamily = monoFamily,
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                                modifier = Modifier.width(42.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                        Text(
                            text = annotated,
                            fontFamily = monoFamily,
                            fontSize = 12.5.sp,
                            letterSpacing = 0.6.sp,
                            lineHeight = 19.sp,
                            maxLines = 1,
                            softWrap = false,
                            onTextLayout = { layoutResult = it },
                            modifier = Modifier.pointerInput(line) {
                                detectTapGestures { offset ->
                                    val lr = layoutResult ?: return@detectTapGestures
                                    val charOff = lr.getOffsetForPosition(offset).coerceIn(0, (line.charOffsetToSeqIndex.size - 1).coerceAtLeast(0))
                                    val seqIdx = line.charOffsetToSeqIndex.getOrNull(charOff) ?: -1
                                    if (seqIdx >= 0) {
                                        selectedSeqIdx = seqIdx
                                    }
                                }
                            },
                        )
                    }
                }
            }

            // Coordinate & residue inspector bar with step buttons
            if (activeSequence.isNotEmpty()) {
                val infoText = remember(activeSequence, safeSelectedIdx, activeType, restrictionMap) {
                    SequenceHighlighter.describeResidue(activeSequence, safeSelectedIdx, activeType, restrictionMap)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgSheet)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { if (safeSelectedIdx > 0) selectedSeqIdx = safeSelectedIdx - 1 },
                        enabled = safeSelectedIdx > 0,
                        modifier = Modifier.testTag("seq_step_prev"),
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, "Previous position", tint = if (safeSelectedIdx > 0) palette.textPrimary else palette.textMuted)
                    }
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    )
                    IconButton(
                        onClick = { if (safeSelectedIdx < activeSequence.lastIndex) selectedSeqIdx = safeSelectedIdx + 1 },
                        enabled = safeSelectedIdx < activeSequence.lastIndex,
                        modifier = Modifier.testTag("seq_step_next"),
                    ) {
                        Icon(Icons.Rounded.ChevronRight, "Next position", tint = if (safeSelectedIdx < activeSequence.lastIndex) palette.textPrimary else palette.textMuted)
                    }
                }
            }

            // Syntax Legend
            HorizontalDivider(color = palette.borderSubtle)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                syntax.legendFor(activeType).forEach { (label, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                }
                if (highlightMotifs) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(syntax.startBg))
                        Text("Start", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(syntax.stopBg))
                        Text("Stop", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    if (restrictionMap.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(syntax.cutSiteBg))
                            Text("Cut Site", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                    }
                }
            }

            // FASTA Export to device storage (Downloads / SAF Save As) or Clipboard
            HorizontalDivider(color = palette.borderSubtle)
            FastaExportBar(
                filename = fastaFilename,
                onCopyFasta = {
                    SequenceFastaExporter.copyFastaToClipboard(context, "FASTA $fastaHeaderLabel", fastaContent)
                    Toast.makeText(context, "Copied FASTA to clipboard", Toast.LENGTH_SHORT).show()
                },
                onSaveDownloads = {
                    SequenceFastaExporter.saveToDownloads(context, fastaFilename, fastaContent)
                        .onSuccess { path -> Toast.makeText(context, "Saved to $path", Toast.LENGTH_LONG).show() }
                        .onFailure { err -> Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_SHORT).show() }
                },
                onSaveAs = {
                    saveAsLauncher.launch(fastaFilename)
                },
            )
        }
    }
}

@Composable
private fun ViewerPillChip(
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
            .background(if (selected) palette.ctaPillBg else palette.bgSheet)
            .border(1.dp, if (selected) palette.ctaPillBg else palette.borderSubtle, RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) palette.ctaPillText else palette.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ViewerToggleChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (checked) palette.accentCoral.copy(alpha = 0.16f) else palette.bgSheet)
            .border(1.dp, if (checked) palette.accentCoral else palette.borderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = if (checked) palette.accentCoral else palette.textSecondary, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (checked) palette.accentCoral else palette.textSecondary, maxLines = 1)
    }
}
