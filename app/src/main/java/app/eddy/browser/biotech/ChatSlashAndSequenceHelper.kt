package app.eddy.browser.biotech

import java.util.Locale

data class ChatSlashCommand(
    val command: String,
    val argsHint: String,
    val summary: String,
)

sealed class SlashCommandResult {
    data class Handled(
        val routeLabel: String,
        val markdown: String,
        val detectedSequence: String? = null,
    ) : SlashCommandResult()

    data object NotASlashCommand : SlashCommandResult()
}

object ChatSlashAndSequenceHelper {

    val SLASH_COMMANDS: List<ChatSlashCommand> = listOf(
        ChatSlashCommand("/inspect", "[attach CSV/TSV]", "Inspect table shape & plan"),
        ChatSlashCommand("/analyze", "[attach CSV/TSV]", "Guided local table analysis"),
        ChatSlashCommand("/orf", "<DNA or FASTA>", "6-frame ORF map"),
        ChatSlashCommand("/gc", "<DNA or RNA>", "GC% & melting temp"),
        ChatSlashCommand("/primer", "<fwd> [rev]", "Primer dimer check"),
        ChatSlashCommand("/translate", "<DNA or RNA>", "Transcribe & translate"),
        ChatSlashCommand("/help", "", "List commands"),
    )

    private val PROTEIN_ONLY = setOf('E', 'F', 'I', 'L', 'P', 'Q')
    private val VALID_PROTEIN = setOf(
        'A', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'K', 'L',
        'M', 'N', 'P', 'Q', 'R', 'S', 'T', 'V', 'W', 'Y', '*',
    )
    private val VALID_NUCLEIC = setOf('A', 'C', 'G', 'T', 'U', 'N')

    fun matchingCommands(draft: String): List<ChatSlashCommand> {
        val trimmed = draft.trimStart()
        if (!trimmed.startsWith("/")) return emptyList()
        if (trimmed.contains(' ') || trimmed.contains('\n')) return emptyList()
        val token = trimmed.lowercase(Locale.US)
        return SLASH_COMMANDS.filter { it.command.startsWith(token) }
    }

    /**
     * Extracts a probable DNA, RNA, or protein sequence (or FASTA record) from freeform chat text.
     */
    fun extractSequenceFromText(raw: String): String? {
        if (raw.isBlank()) return null

        // 1. Prefer fenced FASTA or plain FASTA blocks (>header\nSEQ...)
        val lines = raw.lines()
        val headerIdx = lines.indexOfFirst { it.trim().startsWith(">") && it.trim().length > 1 }
        if (headerIdx >= 0) {
            val header = lines[headerIdx].trim()
            val seqLines = lines.drop(headerIdx + 1)
                .takeWhile { line ->
                    val t = line.trim().removePrefix("`")
                    t.isNotEmpty() && !t.startsWith(">") && !t.startsWith("#") &&
                        t.all { it.isLetter() || it == '*' || it == '-' || it == ' ' }
                }
            val cleanedBody = seqLines.joinToString("") { it.filter { c -> c.isLetter() || c == '*' || c == '-' } }
            if (cleanedBody.length >= 12) {
                return "$header\n${cleanedBody.uppercase(Locale.US)}"
            }
        }

        // 2. Scan individual tokens (ignoring URLs and markdown punctuation)
        val tokens = raw.split(Regex("[\\s,;:|`\"'()\\[\\]{}]+"))
        var bestNucleic: String? = null
        var bestProtein: String? = null

        for (rawTok in tokens) {
            if (rawTok.contains("://") || rawTok.contains('/') || rawTok.contains('.')) continue
            val tok = rawTok.trim('*')
            if (tok.length < 16) continue

            val upper = tok.uppercase(Locale.US)
            val isMostlyUppercaseOrClean = tok.all { it.isUpperCase() || it == '*' } || tok.all { it.isLowerCase() || it == '*' }
            if (!isMostlyUppercaseOrClean) continue

            val nucCount = upper.count { it in VALID_NUCLEIC }
            if (nucCount.toDouble() / upper.length >= 0.95) {
                val distinct = upper.toSet().intersect(setOf('A', 'C', 'G', 'T', 'U')).size
                if (distinct >= 3 || upper.length >= 24) {
                    if (bestNucleic == null || upper.length > bestNucleic.length) {
                        bestNucleic = upper
                    }
                    continue
                }
            }

            // Protein detection requires uppercase letters and protein-only residues to avoid English word false positives
            if (tok.length >= 20 && tok.all { it.isUpperCase() || it == '*' } && upper.all { it in VALID_PROTEIN }) {
                val proteinOnlyCount = upper.count { it in PROTEIN_ONLY }
                val distinct = upper.toSet().size
                if (proteinOnlyCount >= 2 && distinct >= 6) {
                    if (bestProtein == null || upper.length > bestProtein.length) {
                        bestProtein = upper
                    }
                }
            }
        }

        return bestNucleic ?: bestProtein
    }

    fun executeSlashCommand(
        rawPrompt: String,
        lastSequenceInChat: String?,
    ): SlashCommandResult {
        val trimmed = rawPrompt.trim()
        if (!trimmed.startsWith("/")) return SlashCommandResult.NotASlashCommand

        val firstBreak = trimmed.indexOfFirst { it.isWhitespace() }
        val cmd = (if (firstBreak >= 0) trimmed.substring(0, firstBreak) else trimmed).lowercase(Locale.US)
        val args = if (firstBreak >= 0) trimmed.substring(firstBreak + 1).trim() else ""

        return when (cmd) {
            "/help" -> SlashCommandResult.Handled(
                routeLabel = "Commands",
                markdown = buildString {
                    appendLine("**Slash Commands**")
                    appendLine()
                    SLASH_COMMANDS.forEach {
                        val hint = if (it.argsHint.isNotBlank()) " `${it.argsHint}`" else ""
                        appendLine("- `${it.command}`$hint — ${it.summary}")
                    }
                }.trim(),
            )

            "/gc" -> {
                val seqInput = args.ifBlank { lastSequenceInChat.orEmpty() }
                val parsed = SequenceHighlighter.parseSequenceInput(seqInput)
                if (parsed.cleaned.length < 4 || parsed.detectedType == SequenceType.PROTEIN) {
                    return SlashCommandResult.Handled(
                        routeLabel = "/gc",
                        markdown = "Provide a DNA or RNA sequence: `/gc ATGCGATCGTAC...`",
                    )
                }
                val dna = if (parsed.detectedType == SequenceType.RNA) SequenceHighlighter.rnaToDna(parsed.cleaned) else parsed.cleaned
                val qc = BioComputation.analyzeDnaSequence(dna)
                val md = buildString {
                    appendLine("**Sequence QC**")
                    appendLine()
                    appendLine("| Metric | Value |")
                    appendLine("|---|---|")
                    appendLine("| Type | ${parsed.detectedType.name} |")
                    appendLine("| Length | ${qc.lengthBp} bp |")
                    appendLine("| GC Content | ${qc.gcPercent}% |")
                    appendLine("| Melting Temp (Tm) | ${qc.tmCelsius} °C |")
                    appendLine("| ORFs | ${qc.orfCount} (longest ${qc.longestOrfAa} aa) |")
                }.trim()
                SlashCommandResult.Handled(
                    routeLabel = "/gc",
                    markdown = md,
                    detectedSequence = seqInput,
                )
            }

            "/orf" -> {
                val seqInput = args.ifBlank { lastSequenceInChat.orEmpty() }
                val parsed = SequenceHighlighter.parseSequenceInput(seqInput)
                if (parsed.cleaned.length < 9 || parsed.detectedType == SequenceType.PROTEIN) {
                    return SlashCommandResult.Handled(
                        routeLabel = "/orf",
                        markdown = "Provide a DNA sequence (≥9 bp): `/orf ATGGATTTATCT...`",
                    )
                }
                val dna = if (parsed.detectedType == SequenceType.RNA) SequenceHighlighter.rnaToDna(parsed.cleaned) else parsed.cleaned
                val map = OrfAndPrimerEngine.scanSixFrames(dna)
                val topOrfs = map.orfs.take(6)
                val md = buildString {
                    appendLine("**6-Frame ORF Map** (${map.sequenceLengthBp} bp · ${map.orfs.size} ORF${if (map.orfs.size == 1) "" else "s"})")
                    appendLine()
                    if (topOrfs.isEmpty()) {
                        appendLine("No ATG-initiated ORFs (≥${map.minOrfAa} aa) found.")
                    } else {
                        appendLine("| Frame | Start–End | Length (aa) | Stop |")
                        appendLine("|---|---|---|---|")
                        topOrfs.forEach { orf ->
                            val status = if (!orf.isPartial) "Yes" else "Partial"
                            appendLine("| ${orf.frame} | ${orf.displayRange} | ${orf.lengthAa} aa | $status |")
                        }
                    }
                }.trim()
                SlashCommandResult.Handled(
                    routeLabel = "/orf",
                    markdown = md,
                    detectedSequence = seqInput,
                )
            }

            "/translate" -> {
                val seqInput = args.ifBlank { lastSequenceInChat.orEmpty() }
                val parsed = SequenceHighlighter.parseSequenceInput(seqInput)
                if (parsed.cleaned.length < 3 || parsed.detectedType == SequenceType.PROTEIN) {
                    return SlashCommandResult.Handled(
                        routeLabel = "/translate",
                        markdown = "Provide a DNA or RNA sequence: `/translate ATGGATTTATCT...`",
                    )
                }
                val dna = if (parsed.detectedType == SequenceType.RNA) SequenceHighlighter.rnaToDna(parsed.cleaned) else parsed.cleaned
                val rna = SequenceUtilities.transcribeCodingToRna(dna)
                val protein = SequenceUtilities.translateNucleic(dna, frameOffset = 0)
                val md = buildString {
                    appendLine("**Transcription & Translation (Frame +1)**")
                    appendLine()
                    appendLine("mRNA (5'→3'):")
                    appendLine("```rna")
                    appendLine(rna.take(240) + if (rna.length > 240) "…" else "")
                    appendLine("```")
                    appendLine("Protein:")
                    appendLine("```protein")
                    appendLine(protein.take(160) + if (protein.length > 160) "…" else "")
                    appendLine("```")
                }.trim()
                SlashCommandResult.Handled(
                    routeLabel = "/translate",
                    markdown = md,
                    detectedSequence = seqInput,
                )
            }

            "/primer" -> {
                val parts = args.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }
                val (fwd, rev, sourceSeq) = when {
                    parts.size >= 2 -> Triple(parts[0], parts[1], null)
                    parts.size == 1 && parts[0].length >= 36 -> {
                        val (f, r) = OrfAndPrimerEngine.suggestFlankingPrimers(parts[0], 20)
                        Triple(f, r, parts[0])
                    }
                    parts.size == 1 -> Triple(parts[0], parts[0], null)
                    !lastSequenceInChat.isNullOrBlank() && SequenceHighlighter.parseSequenceInput(lastSequenceInChat).cleaned.length >= 24 -> {
                        val (f, r) = OrfAndPrimerEngine.suggestFlankingPrimers(lastSequenceInChat, 20)
                        Triple(f, r, lastSequenceInChat)
                    }
                    else -> return SlashCommandResult.Handled(
                        routeLabel = "/primer",
                        markdown = "Provide two primers or a template sequence: `/primer <fwd> <rev>`",
                    )
                }
                val report = OrfAndPrimerEngine.evaluatePrimerPair(fwd, rev)
                val allChecks = listOfNotNull(
                    report.crossDimer,
                    report.fwdSelfDimer,
                    report.revSelfDimer,
                    report.fwdHairpin,
                    report.revHairpin,
                )
                val md = buildString {
                    appendLine("**Primer Dimer Check** · Risk: **${report.overallRisk.label}**")
                    appendLine()
                    appendLine("| Primer | Seq (5'→3') | Len | GC% | Tm (°C) |")
                    appendLine("|---|---|---|---|---|")
                    appendLine("| Forward | `${report.forward.sequence}` | ${report.forward.lengthNt} | ${report.forward.gcPercent}% | ${report.forward.tmSaltAdjustedCelsius} |")
                    appendLine("| Reverse | `${report.reverse.sequence}` | ${report.reverse.lengthNt} | ${report.reverse.gcPercent}% | ${report.reverse.tmSaltAdjustedCelsius} |")
                    appendLine()
                    append("ΔTm: **${report.tmDiffCelsius} °C**")
                    val worst = allChecks.minByOrNull { it.estimatedDeltaGKcal }
                    if (worst != null) {
                        append(" · Strongest: **${worst.label}** (${worst.estimatedDeltaGKcal} kcal/mol, ${worst.riskLevel.label})")
                    }
                }.trim()
                SlashCommandResult.Handled(
                    routeLabel = "/primer",
                    markdown = md,
                    detectedSequence = sourceSeq,
                )
            }

            else -> SlashCommandResult.NotASlashCommand
        }
    }
}
