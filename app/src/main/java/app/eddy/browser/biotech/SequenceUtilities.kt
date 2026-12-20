package app.eddy.browser.biotech

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

data class DnaThermalMetrics(
    val lengthBp: Int,
    val gcCount: Int,
    val atCount: Int,
    val nCount: Int,
    val gcPercent: Double,
    val atPercent: Double,
    val tmWallaceCelsius: Double,
    val tmBasicCelsius: Double,
    val tmSaltAdjustedCelsius: Double,
    val recommendedTmCelsius: Double,
    val recommendedFormulaLabel: String,
    val naConcMm: Double,
)

/**
 * Pure-Kotlin sequence utilities for GC%/Tm thermodynamics, DNA->RNA transcription,
 * 3-frame nucleic-to-protein translation, and standards-compliant FASTA formatting.
 */
object SequenceUtilities {

    private val THREE_LETTER_MAP: Map<Char, String> = mapOf(
        'A' to "Ala", 'R' to "Arg", 'N' to "Asn", 'D' to "Asp", 'C' to "Cys",
        'Q' to "Gln", 'E' to "Glu", 'G' to "Gly", 'H' to "His", 'I' to "Ile",
        'L' to "Leu", 'K' to "Lys", 'M' to "Met", 'F' to "Phe", 'P' to "Pro",
        'S' to "Ser", 'T' to "Thr", 'W' to "Trp", 'Y' to "Tyr", 'V' to "Val",
        '*' to "Stop", 'X' to "Xaa",
    )

    private val CODON_TABLE: Map<String, Char> = mapOf(
        "TTT" to 'F', "TTC" to 'F', "TTA" to 'L', "TTG" to 'L',
        "CTT" to 'L', "CTC" to 'L', "CTA" to 'L', "CTG" to 'L',
        "ATT" to 'I', "ATC" to 'I', "ATA" to 'I', "ATG" to 'M',
        "GTT" to 'V', "GTC" to 'V', "GTA" to 'V', "GTG" to 'V',
        "TCT" to 'S', "TCC" to 'S', "TCA" to 'S', "TCG" to 'S',
        "CCT" to 'P', "CCC" to 'P', "CCA" to 'P', "CCG" to 'P',
        "ACT" to 'T', "ACC" to 'T', "ACA" to 'T', "ACG" to 'T',
        "GCT" to 'A', "GCC" to 'A', "GCA" to 'A', "GCG" to 'A',
        "TAT" to 'Y', "TAC" to 'Y', "TAA" to '*', "TAG" to '*',
        "CAT" to 'H', "CAC" to 'H', "CAA" to 'Q', "CAG" to 'Q',
        "AAT" to 'N', "AAC" to 'N', "AAA" to 'K', "AAG" to 'K',
        "GAT" to 'D', "GAC" to 'D', "GAA" to 'E', "GAG" to 'E',
        "TGT" to 'C', "TGC" to 'C', "TGA" to '*', "TGG" to 'W',
        "CGT" to 'R', "CGC" to 'R', "CGA" to 'R', "CGG" to 'R',
        "AGT" to 'S', "AGC" to 'S', "AGA" to 'R', "AGG" to 'R',
        "GGT" to 'G', "GGC" to 'G', "GGA" to 'G', "GGG" to 'G',
    )

    fun normalizeDna(rawInput: String): String {
        val parsed = SequenceHighlighter.parseSequenceInput(rawInput)
        return parsed.cleaned.uppercase(Locale.US).replace('U', 'T').filter { it in "ACGTN" }
    }

    fun calculateDnaThermalMetrics(rawInput: String, naConcMm: Double = 50.0): DnaThermalMetrics {
        val clean = normalizeDna(rawInput)
        val safeNa = naConcMm.coerceIn(1.0, 1000.0)
        val len = clean.length
        if (len == 0) {
            return DnaThermalMetrics(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "N/A", safeNa)
        }
        val a = clean.count { it == 'A' }
        val t = clean.count { it == 'T' }
        val g = clean.count { it == 'G' }
        val c = clean.count { it == 'C' }
        val nCount = clean.count { it == 'N' }
        val gcCount = g + c
        val atCount = a + t
        val exactLen = (gcCount + atCount).coerceAtLeast(1)

        val gcPct = (gcCount * 1000.0 / len).roundToInt() / 10.0
        val atPct = (atCount * 1000.0 / len).roundToInt() / 10.0

        // Wallace rule (best for short oligos < 14 nt)
        val tmWallace = round1(2.0 * atCount + 4.0 * gcCount)
        // Standard salt-free nearest approximation
        val tmBasic = round1(64.9 + 41.0 * (gcCount - 16.4) / exactLen.toDouble())
        // Salt-adjusted Tm: 81.5 + 16.6*log10([Na+] M) + 0.41*%GC - 675/N
        val tmSalt = round1(81.5 + 16.6 * log10(safeNa / 1000.0) + 0.41 * gcPct - 675.0 / exactLen.toDouble())

        val useWallace = exactLen < 14
        val recommendedTm = if (useWallace) tmWallace else tmSalt
        val formulaLabel = if (useWallace) "Wallace (<14 nt)" else "Salt-Adjusted (${safeNa.roundToInt()} mM Na⁺)"

        return DnaThermalMetrics(
            lengthBp = len,
            gcCount = gcCount,
            atCount = atCount,
            nCount = nCount,
            gcPercent = gcPct,
            atPercent = atPct,
            tmWallaceCelsius = tmWallace,
            tmBasicCelsius = tmBasic,
            tmSaltAdjustedCelsius = tmSalt,
            recommendedTmCelsius = recommendedTm,
            recommendedFormulaLabel = formulaLabel,
            naConcMm = safeNa,
        )
    }

    /** Transcribes coding (sense) DNA strand 5'->3' directly to mRNA (`T -> U`). */
    fun transcribeCodingToRna(rawInput: String): String =
        normalizeDna(rawInput).replace('T', 'U')

    /** Transcribes template (antisense) DNA strand to complementary 5'->3' mRNA. */
    fun transcribeTemplateToMrna(rawInput: String): String {
        val dna = normalizeDna(rawInput)
        return BioComputation.reverseComplement(dna).replace('T', 'U')
    }

    /** Translates DNA or RNA in reading frame offset 0, 1, or 2 (+1/+2/+3). */
    fun translateNucleic(rawInput: String, frameOffset: Int = 0): String {
        val dna = normalizeDna(rawInput)
        val safeOffset = frameOffset.coerceIn(0, 2)
        if (dna.length < safeOffset + 3) return ""
        return buildString {
            var i = safeOffset
            while (i + 3 <= dna.length) {
                append(CODON_TABLE[dna.substring(i, i + 3)] ?: 'X')
                i += 3
            }
        }
    }

    fun toThreeLetterProtein(oneLetterSeq: String): String {
        if (oneLetterSeq.isBlank()) return ""
        return oneLetterSeq.uppercase(Locale.US)
            .filter { it.isLetter() || it == '*' }
            .map { ch -> THREE_LETTER_MAP[ch] ?: "Xaa" }
            .joinToString("-")
    }

    /** Formats a sequence into standard FASTA wrapped at [lineWidth] characters (default 60). */
    fun formatAsFasta(
        header: String,
        sequence: String,
        lineWidth: Int = 60,
        metadata: String = "",
    ): String {
        val safeHeader = header.trim().removePrefix(">").ifBlank { "STARK_BioGen_Sequence" }
        val metaPart = metadata.trim().takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
        val cleanSeq = sequence.trim().uppercase(Locale.US).filter { !it.isWhitespace() }
        val width = lineWidth.coerceIn(20, 120)
        return buildString {
            append('>').append(safeHeader).append(metaPart).append('\n')
            var i = 0
            while (i < cleanSeq.length) {
                val end = minOf(cleanSeq.length, i + width)
                append(cleanSeq.substring(i, end)).append('\n')
                i = end
            }
        }.trimEnd('\n')
    }

    fun sanitizeFastaFilename(header: String, type: SequenceType): String {
        val base = header
            .trim()
            .removePrefix(">")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "stark_${type.name.lowercase(Locale.US)}_seq" }
        return if (base.endsWith(".fasta", true) || base.endsWith(".fa", true)) base else "$base.fasta"
    }

    /**
     * Parses single-record or multi-record FASTA text into individual [ParsedSequence] entries.
     * Headerless raw sequences return a single entry if non-empty.
     */
    fun parseMultiFastaRecords(rawInput: String): List<ParsedSequence> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyList()
        val lines = trimmed.lines()
        val hasHeader = lines.any { it.trimStart().startsWith(">") }
        if (!hasHeader) {
            val single = SequenceHighlighter.parseSequenceInput(trimmed)
            return if (single.cleaned.isNotEmpty()) listOf(single) else emptyList()
        }
        val records = mutableListOf<ParsedSequence>()
        var currentHeader: String? = null
        val bodyBuilder = StringBuilder()

        fun flush() {
            val body = bodyBuilder.toString()
            if (body.isNotBlank() || !currentHeader.isNullOrBlank()) {
                val combined = if (!currentHeader.isNullOrBlank()) ">${currentHeader}\n$body" else body
                val parsed = SequenceHighlighter.parseSequenceInput(combined)
                if (parsed.cleaned.isNotEmpty()) {
                    records.add(parsed)
                }
            }
            bodyBuilder.setLength(0)
        }

        for (line in lines) {
            val t = line.trim()
            if (t.startsWith(">")) {
                if (currentHeader != null || bodyBuilder.isNotEmpty()) {
                    flush()
                }
                currentHeader = t.removePrefix(">").trim().ifBlank { "Record_${records.size + 1}" }
            } else if (t.isNotEmpty()) {
                bodyBuilder.append(t).append('\n')
            }
        }
        flush()
        return records
    }

    fun toFastaBlock(record: ParsedSequence): String {
        val header = record.header.ifBlank { "Sequence" }
        return ">$header\n${record.cleaned}"
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}

/**
 * Zero-permission FASTA exporter targeting MediaStore.Downloads (API 29+), SAF URIs, and Clipboard.
 */
object SequenceFastaExporter {

    fun copyFastaToClipboard(context: Context, label: String, fastaText: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, fastaText))
    }

    fun saveToDownloads(context: Context, filename: String, fastaText: String): Result<String> = runCatching {
        val safeName = if (filename.endsWith(".fasta", true) || filename.endsWith(".fa", true)) filename else "$filename.fasta"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/STARK_BioGen")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create file in Downloads/STARK_BioGen.")
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(fastaText.toByteArray(Charsets.UTF_8))
        } ?: error("Could not open output stream for $safeName.")
        "Downloads/STARK_BioGen/$safeName"
    }

    fun writeToUri(context: Context, uri: Uri, fastaText: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(fastaText.toByteArray(Charsets.UTF_8))
        } ?: error("Could not write to selected location.")
    }
}

@Composable
fun DnaThermalCalculatorPanel(
    metrics: DnaThermalMetrics,
    selectedNaMm: Double,
    onSelectNaMm: (Double) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val gcWeight = (metrics.gcPercent / 100.0).toFloat().coerceIn(0.02f, 0.98f)
    val atWeight = (1f - gcWeight).coerceIn(0.02f, 0.98f)

    Surface(
        color = palette.bgSheet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth().testTag("dna_thermal_panel"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Thermostat, contentDescription = null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                Text("GC Content & Melting Temp (Tm)", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThermalMetricBox("GC%", "${metrics.gcPercent}%", "${metrics.gcCount} G/C", palette.accentGreen, Modifier.weight(1f))
                ThermalMetricBox("AT%", "${metrics.atPercent}%", "${metrics.atCount} A/T", palette.accentCoral, Modifier.weight(1f))
                ThermalMetricBox("Tm", "${metrics.recommendedTmCelsius}°C", metrics.recommendedFormulaLabel, palette.accentBlue, Modifier.weight(1.3f))
            }

            // Dual GC/AT composition bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(palette.bgElevated),
            ) {
                Box(modifier = Modifier.weight(gcWeight).height(8.dp).background(palette.accentGreen))
                Box(modifier = Modifier.weight(atWeight).height(8.dp).background(palette.accentCoral))
            }

            // Salt concentration chips for salt-adjusted Tm
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("[Na⁺]:", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                listOf(25.0, 50.0, 100.0, 150.0).forEach { conc ->
                    val sel = selectedNaMm == conc
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (sel) palette.accentBlue.copy(alpha = 0.22f) else palette.bgCard)
                            .border(1.dp, if (sel) palette.accentBlue else palette.borderSubtle, RoundedCornerShape(99.dp))
                            .clickable { onSelectNaMm(conc) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("tm_na_${conc.roundToInt()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${conc.roundToInt()} mM", style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accentBlue else palette.textSecondary)
                    }
                }
            }

            Text(
                "Wallace: ${metrics.tmWallaceCelsius}°C · Basic: ${metrics.tmBasicCelsius}°C · Salt-Adj: ${metrics.tmSaltAdjustedCelsius}°C" +
                    if (metrics.nCount > 0) " · ${metrics.nCount} N" else "",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
            )
        }
    }
}

@Composable
private fun ThermalMetricBox(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgCard)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 9.5.sp)
    }
}

@Composable
fun TranscribeTranslatePanel(
    rawSequence: String,
    selectedFrame: Int,
    onSelectFrame: (Int) -> Unit,
    useTemplateStrand: Boolean,
    onSelectTemplateStrand: (Boolean) -> Unit,
    showThreeLetter: Boolean,
    onToggleThreeLetter: () -> Unit,
    onViewTrack: (SequenceDisplayTrack) -> Unit,
    onCopyConverted: (label: String, text: String) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val mono = MaterialTheme.typography.labelSmall.fontFamily ?: FontFamily.Monospace

    val rnaOutput = remember(rawSequence, useTemplateStrand) {
        if (useTemplateStrand) SequenceUtilities.transcribeTemplateToMrna(rawSequence)
        else SequenceUtilities.transcribeCodingToRna(rawSequence)
    }
    val protein1 = remember(rawSequence, selectedFrame) {
        SequenceUtilities.translateNucleic(rawSequence, selectedFrame)
    }
    val proteinDisplay = remember(protein1, showThreeLetter) {
        if (showThreeLetter) SequenceUtilities.toThreeLetterProtein(protein1) else protein1
    }

    Surface(
        color = palette.bgSheet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.fillMaxWidth().testTag("transcribe_translate_panel"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Transform, contentDescription = null, tint = palette.accentBlue, modifier = Modifier.size(16.dp))
                Text("Transcription & Translation Tools", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
            }

            // Transcription: DNA -> RNA
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("DNA → RNA Transcript", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactModeChip("Coding", !useTemplateStrand, "transcribe_coding") { onSelectTemplateStrand(false) }
                        CompactModeChip("Template", useTemplateStrand, "transcribe_template") { onSelectTemplateStrand(true) }
                    }
                }
                Text(
                    rnaOutput.take(96) + if (rnaOutput.length > 96) "…" else "",
                    fontFamily = mono,
                    fontSize = 11.5.sp,
                    color = palette.accentGreen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.bgCard)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onCopyConverted("RNA Transcript", rnaOutput) },
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_rna_transcript_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = palette.accentBlue, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy RNA", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { onViewTrack(SequenceDisplayTrack.RNA) },
                        border = BorderStroke(1.dp, palette.accentGreen.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("highlight_rna_track_button"),
                    ) {
                        Text("Highlight RNA", style = MaterialTheme.typography.labelSmall, color = palette.accentGreen)
                    }
                }
            }

            HorizontalDivider(color = palette.borderSubtle)

            // Translation: DNA/RNA -> Amino Acids
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Translate:", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    listOf(0, 1, 2).forEach { frame ->
                        CompactModeChip("+${frame + 1}", selectedFrame == frame, "translate_frame_${frame + 1}") {
                            onSelectFrame(frame)
                        }
                    }
                    CompactModeChip(if (showThreeLetter) "3-Letter" else "1-Letter", showThreeLetter, "translate_code_format") {
                        onToggleThreeLetter()
                    }
                }
                Text(
                    if (proteinDisplay.isBlank()) "Need at least 3 bases in frame +${selectedFrame + 1}."
                    else proteinDisplay.take(120) + if (proteinDisplay.length > 120) "…" else "",
                    fontFamily = mono,
                    fontSize = 11.5.sp,
                    color = palette.accentCoral,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.bgCard)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onCopyConverted("Protein (Frame +${selectedFrame + 1})", proteinDisplay) },
                        enabled = proteinDisplay.isNotBlank(),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_protein_translation_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = palette.accentCoral, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Amino Acids", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { onViewTrack(SequenceDisplayTrack.PROTEIN) },
                        border = BorderStroke(1.dp, palette.accentCoral.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("highlight_protein_track_button"),
                    ) {
                        Text("Highlight Protein", style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                    }
                }
            }
        }
    }
}

@Composable
fun FastaExportBar(
    filename: String,
    onCopyFasta: () -> Unit,
    onSaveDownloads: () -> Unit,
    onSaveAs: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            "Export Highlighted Sequence ($filename)",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onSaveDownloads,
                colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("export_fasta_downloads_button"),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Save FASTA", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onSaveAs,
                border = BorderStroke(1.dp, palette.borderSubtle),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("export_fasta_save_as_button"),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.accentBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Save As…", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
            }
            OutlinedButton(
                onClick = onCopyFasta,
                border = BorderStroke(1.dp, palette.accentCoral.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("export_fasta_copy_button"),
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = palette.accentCoral, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Copy FASTA", style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
            }
        }
    }
}

@Composable
private fun CompactModeChip(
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
            .background(if (selected) palette.accentCoral.copy(alpha = 0.22f) else palette.bgCard)
            .border(1.dp, if (selected) palette.accentCoral else palette.borderSubtle, RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accentCoral else palette.textSecondary,
            maxLines = 1,
        )
    }
}
