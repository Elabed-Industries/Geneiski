package app.eddy.browser.biotech

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class OrfStartMode(val label: String) {
    ATG_ONLY("ATG Only"),
    ALTERNATIVE("ATG·GTG·TTG"),
}

data class OrfEntry(
    val id: String,
    val frame: String,              // "+1", "+2", "+3", "-1", "-2", "-3"
    val strand: Char,               // '+' or '-'
    val fwdStartNt1Based: Int,      // Always forward-strand 1-based inclusive start (<= fwdEndNt1Based)
    val fwdEndNt1Based: Int,        // Always forward-strand 1-based inclusive end
    val lengthBp: Int,
    val lengthAa: Int,
    val startCodon: String,
    val stopCodon: String,
    val isPartial: Boolean,
    val nucleotideSeq: String,
    val proteinSeq: String,
) {
    val displayRange: String
        get() = if (strand == '+') "$fwdStartNt1Based → $fwdEndNt1Based" else "$fwdEndNt1Based ← $fwdStartNt1Based"
}

data class SixFrameOrfMap(
    val sequenceLengthBp: Int,
    val minOrfAa: Int,
    val startMode: OrfStartMode,
    val orfs: List<OrfEntry>,
    val stopPositionsByFrame: Map<String, List<Int>>, // 1-based forward-strand positions
) {
    val longestOrf: OrfEntry?
        get() = orfs.maxByOrNull { it.lengthAa }

    val frameCounts: Map<String, Int>
        get() = ALL_FRAMES.associateWith { f -> orfs.count { it.frame == f } }

    companion object {
        val ALL_FRAMES: List<String> = listOf("+1", "+2", "+3", "-1", "-2", "-3")
    }
}

enum class DimerRiskLevel(val label: String) {
    LOW("Low Risk"),
    MODERATE("Moderate"),
    HIGH("High Risk"),
}

data class DimerAlignment(
    val label: String,
    val seqTop: String,          // 5' -> 3'
    val matchLine: String,       // '|' = WC base pair, ' ' = mismatch/unpaired
    val seqBottom: String,       // 3' -> 5' (antiparallel)
    val maxConsecutiveMatches: Int,
    val totalMatches: Int,
    val involves3PrimeEnd: Boolean,
    val estimatedDeltaGKcal: Double,
    val riskLevel: DimerRiskLevel,
)

data class PrimerMetrics(
    val label: String,
    val sequence: String,
    val lengthNt: Int,
    val gcPercent: Double,
    val tmSaltAdjustedCelsius: Double,
    val strong3PrimeCount: Int,  // G/C bases within last 5 nt at 3' end
    val hasGcClamp3Prime: Boolean,
    val maxPolyXRun: Int,
    val warnings: List<String>,
)

data class PrimerPairCheckReport(
    val forward: PrimerMetrics,
    val reverse: PrimerMetrics,
    val tmDiffCelsius: Double,
    val fwdSelfDimer: DimerAlignment?,
    val revSelfDimer: DimerAlignment?,
    val crossDimer: DimerAlignment?,
    val fwdHairpin: DimerAlignment?,
    val revHairpin: DimerAlignment?,
    val overallRisk: DimerRiskLevel,
    val summaryNotes: List<String>,
    val naConcMm: Double,
)

/**
 * Pure-Kotlin 6-frame Open Reading Frame (ORF) scanner and PCR primer dimer / hairpin
 * thermodynamic analyzer (SantaLucia 1998 DNA/DNA nearest-neighbor ΔG°₃₇ values).
 */
object OrfAndPrimerEngine {

    private val STOP_CODONS = setOf("TAA", "TAG", "TGA")
    private val ALT_START_CODONS = setOf("ATG", "GTG", "TTG")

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

    // SantaLucia (1998) unified nearest-neighbor ΔG°₃₇ (kcal/mol) for DNA Watson-Crick stacks
    private val NN_DG37: Map<String, Double> = mapOf(
        "AA" to -1.00, "TT" to -1.00,
        "AT" to -0.88,
        "TA" to -0.58,
        "CA" to -1.45, "TG" to -1.45,
        "GT" to -1.44, "AC" to -1.44,
        "CT" to -1.28, "AG" to -1.28,
        "GA" to -1.30, "TC" to -1.30,
        "CG" to -2.17,
        "GC" to -2.24,
        "GG" to -1.84, "CC" to -1.84,
    )
    private const val DUPLEX_INIT_DG = 1.96
    private const val TERMINAL_AT_PENALTY = 0.05

    fun scanSixFrames(
        rawInput: String,
        minAa: Int = 10,
        startMode: OrfStartMode = OrfStartMode.ATG_ONLY,
    ): SixFrameOrfMap {
        val clean = SequenceUtilities.normalizeDna(rawInput)
        val len = clean.length
        if (len < 6) {
            return SixFrameOrfMap(
                sequenceLengthBp = len,
                minOrfAa = minAa,
                startMode = startMode,
                orfs = emptyList(),
                stopPositionsByFrame = SixFrameOrfMap.ALL_FRAMES.associateWith { emptyList() },
            )
        }
        val revComp = BioComputation.reverseComplement(clean)
        val validStarts = if (startMode == OrfStartMode.ATG_ONLY) setOf("ATG") else ALT_START_CODONS
        val found = mutableListOf<OrfEntry>()
        val stopsByFrame = linkedMapOf<String, List<Int>>()

        fun scanStrand(strandSeq: String, isForward: Boolean) {
            val strandChar = if (isForward) '+' else '-'
            for (offset in 0..2) {
                val frameName = if (isForward) "+${offset + 1}" else "-${offset + 1}"
                val stops = mutableListOf<Int>()
                var inOrfStart = -1
                var startCodon = ""
                var pos = offset

                while (pos + 3 <= strandSeq.length) {
                    val codon = strandSeq.substring(pos, pos + 3)
                    val isStop = codon in STOP_CODONS
                    if (isStop) {
                        val fwdStopPos1 = if (isForward) pos + 1 else len - (pos + 3) + 1
                        stops.add(fwdStopPos1)
                    }

                    if (inOrfStart < 0 && codon in validStarts) {
                        inOrfStart = pos
                        startCodon = codon
                    } else if (inOrfStart >= 0 && isStop) {
                        val aaLen = (pos - inOrfStart) / 3
                        if (aaLen >= minAa) {
                            val endExclusive = pos + 3
                            val nuc = strandSeq.substring(inOrfStart, endExclusive)
                            val prot = translateClean(nuc)
                            val (fwdStart1, fwdEnd1) = if (isForward) {
                                (inOrfStart + 1) to endExclusive
                            } else {
                                (len - endExclusive + 1) to (len - inOrfStart)
                            }
                            found.add(
                                OrfEntry(
                                    id = "orf_${frameName}_${fwdStart1}_${fwdEnd1}",
                                    frame = frameName,
                                    strand = strandChar,
                                    fwdStartNt1Based = fwdStart1,
                                    fwdEndNt1Based = fwdEnd1,
                                    lengthBp = endExclusive - inOrfStart,
                                    lengthAa = aaLen,
                                    startCodon = startCodon,
                                    stopCodon = codon,
                                    isPartial = false,
                                    nucleotideSeq = nuc,
                                    proteinSeq = prot,
                                ),
                            )
                        }
                        inOrfStart = -1
                        startCodon = ""
                    }
                    pos += 3
                }

                // Partial ORF extending cleanly to sequence boundary
                if (inOrfStart >= 0) {
                    val trailingEnd = inOrfStart + ((strandSeq.length - inOrfStart) / 3) * 3
                    val aaLen = (trailingEnd - inOrfStart) / 3
                    if (aaLen >= minAa) {
                        val nuc = strandSeq.substring(inOrfStart, trailingEnd)
                        val prot = translateClean(nuc)
                        val (fwdStart1, fwdEnd1) = if (isForward) {
                            (inOrfStart + 1) to trailingEnd
                        } else {
                            (len - trailingEnd + 1) to (len - inOrfStart)
                        }
                        found.add(
                            OrfEntry(
                                id = "orf_${frameName}_${fwdStart1}_${fwdEnd1}_p",
                                frame = frameName,
                                strand = strandChar,
                                fwdStartNt1Based = fwdStart1,
                                fwdEndNt1Based = fwdEnd1,
                                lengthBp = trailingEnd - inOrfStart,
                                lengthAa = aaLen,
                                startCodon = startCodon,
                                stopCodon = "—",
                                isPartial = true,
                                nucleotideSeq = nuc,
                                proteinSeq = prot,
                            ),
                        )
                    }
                }
                stopsByFrame[frameName] = if (isForward) stops else stops.sorted()
            }
        }

        scanStrand(clean, isForward = true)
        scanStrand(revComp, isForward = false)

        return SixFrameOrfMap(
            sequenceLengthBp = len,
            minOrfAa = minAa,
            startMode = startMode,
            orfs = found.sortedWith(compareByDescending<OrfEntry> { it.lengthAa }.thenBy { it.fwdStartNt1Based }),
            stopPositionsByFrame = stopsByFrame,
        )
    }

    /** Designs a quick default forward/reverse primer pair (18–22 nt) flanking a sequence or ORF. */
    fun suggestFlankingPrimers(rawDna: String, targetLength: Int = 20): Pair<String, String> {
        val clean = SequenceUtilities.normalizeDna(rawDna)
        if (clean.isEmpty()) return "" to ""
        val pLen = targetLength.coerceIn(12, 26).coerceAtMost(clean.length)
        val fwd = clean.take(pLen)
        val rev = BioComputation.reverseComplement(clean.takeLast(pLen))
        return fwd to rev
    }

    fun sanitizePrimer(raw: String): String =
        raw.uppercase(Locale.US).replace('U', 'T').filter { it in "ACGTN" }

    fun evaluatePrimerPair(
        rawForward: String,
        rawReverse: String,
        naConcMm: Double = 50.0,
    ): PrimerPairCheckReport {
        val fwdSeq = sanitizePrimer(rawForward)
        val revSeq = sanitizePrimer(rawReverse)

        val fwdMetrics = analyzeSinglePrimer("Forward (5'→3')", fwdSeq, naConcMm)
        val revMetrics = analyzeSinglePrimer("Reverse (5'→3')", revSeq, naConcMm)
        val tmDiff = if (fwdSeq.isNotEmpty() && revSeq.isNotEmpty()) {
            round1(abs(fwdMetrics.tmSaltAdjustedCelsius - revMetrics.tmSaltAdjustedCelsius))
        } else 0.0

        val fwdSelf = if (fwdSeq.length >= 6) findBestDimer(fwdSeq, fwdSeq, "Self-Dimer (Fwd)") else null
        val revSelf = if (revSeq.length >= 6) findBestDimer(revSeq, revSeq, "Self-Dimer (Rev)") else null
        val cross = if (fwdSeq.length >= 6 && revSeq.length >= 6) {
            findBestDimer(fwdSeq, revSeq, "Cross-Dimer (Fwd × Rev)")
        } else null
        val fwdHp = if (fwdSeq.length >= 9) findBestHairpin(fwdSeq, "Hairpin (Fwd)") else null
        val revHp = if (revSeq.length >= 9) findBestHairpin(revSeq, "Hairpin (Rev)") else null

        val allChecks = listOfNotNull(cross, fwdSelf, revSelf, fwdHp, revHp)
        val overallRisk = when {
            allChecks.any { it.riskLevel == DimerRiskLevel.HIGH } -> DimerRiskLevel.HIGH
            allChecks.any { it.riskLevel == DimerRiskLevel.MODERATE } || tmDiff > 5.0 -> DimerRiskLevel.MODERATE
            else -> DimerRiskLevel.LOW
        }

        val notes = buildList {
            if (fwdSeq.isNotEmpty() && revSeq.isNotEmpty()) {
                if (tmDiff > 5.0) {
                    add("ΔTm is ${tmDiff}°C (> 5°C). Adjust primer lengths so annealing temperatures match within 2–5°C.")
                } else {
                    add("Balanced annealing ΔTm (${tmDiff}°C). Target annealing temp ≈ ${round1(minOf(fwdMetrics.tmSaltAdjustedCelsius, revMetrics.tmSaltAdjustedCelsius) - 3.0)}°C.")
                }
            }
            if (cross != null && cross.involves3PrimeEnd && cross.maxConsecutiveMatches >= 3) {
                add("Cross-dimer engages the 3' end (${cross.maxConsecutiveMatches} bp run, ΔG ${cross.estimatedDeltaGKcal} kcal/mol). Polymerase extension may yield primer-dimer artifact.")
            }
            if (fwdSelf != null && fwdSelf.riskLevel != DimerRiskLevel.LOW) {
                add("Forward self-dimer risk (${fwdSelf.riskLevel.label}, ΔG ${fwdSelf.estimatedDeltaGKcal} kcal/mol). Consider shifting start by 1–3 nt.")
            }
            if (revSelf != null && revSelf.riskLevel != DimerRiskLevel.LOW) {
                add("Reverse self-dimer risk (${revSelf.riskLevel.label}, ΔG ${revSelf.estimatedDeltaGKcal} kcal/mol). Consider trimming/shifting the 3' end.")
            }
            if (fwdHp != null && fwdHp.riskLevel != DimerRiskLevel.LOW) {
                add("Forward hairpin potential (ΔG ${fwdHp.estimatedDeltaGKcal} kcal/mol) may compete with template annealing.")
            }
            if (revHp != null && revHp.riskLevel != DimerRiskLevel.LOW) {
                add("Reverse hairpin potential (ΔG ${revHp.estimatedDeltaGKcal} kcal/mol) may compete with template annealing.")
            }
            if (isEmpty() || (overallRisk == DimerRiskLevel.LOW && size == 1)) {
                add("No strong self-dimer, cross-dimer, or hairpin structures detected across the evaluated pair.")
            }
        }

        return PrimerPairCheckReport(
            forward = fwdMetrics,
            reverse = revMetrics,
            tmDiffCelsius = tmDiff,
            fwdSelfDimer = fwdSelf,
            revSelfDimer = revSelf,
            crossDimer = cross,
            fwdHairpin = fwdHp,
            revHairpin = revHp,
            overallRisk = overallRisk,
            summaryNotes = notes,
            naConcMm = naConcMm,
        )
    }

    private fun analyzeSinglePrimer(label: String, seq: String, naConcMm: Double): PrimerMetrics {
        if (seq.isEmpty()) {
            return PrimerMetrics(label, "", 0, 0.0, 0.0, 0, false, 0, emptyList())
        }
        val thermal = SequenceUtilities.calculateDnaThermalMetrics(seq, naConcMm)
        val tail5 = seq.takeLast(minOf(5, seq.length))
        val strong3 = tail5.count { it == 'G' || it == 'C' }
        val hasClamp = strong3 in 1..3
        val maxRun = longestHomopolymerRun(seq)

        val warnings = buildList {
            if (seq.length < 18) add("Short primer (${seq.length} nt); typical PCR range is 18–25 nt.")
            if (seq.length > 30) add("Long primer (${seq.length} nt); verify secondary structures.")
            if (thermal.gcPercent < 40.0) add("Low GC (${thermal.gcPercent}%); consider raising to 40–60%.")
            if (thermal.gcPercent > 65.0) add("High GC (${thermal.gcPercent}%); watch for mispriming/hairpins.")
            if (strong3 == 0) add("No 3' GC clamp in last 5 nt (weaker priming stability).")
            if (strong3 >= 4) add("Over-clamped 3' end ($strong3 G/C in last 5 nt) risks non-specific binding.")
            if (maxRun >= 4) add("Homopolymer run of $maxRun identical bases detected (slippage risk).")
        }

        return PrimerMetrics(
            label = label,
            sequence = seq,
            lengthNt = seq.length,
            gcPercent = thermal.gcPercent,
            tmSaltAdjustedCelsius = thermal.recommendedTmCelsius,
            strong3PrimeCount = strong3,
            hasGcClamp3Prime = hasClamp,
            maxPolyXRun = maxRun,
            warnings = warnings,
        )
    }

    /**
     * Slides [seqA] (5'->3') against [seqB].reversed() (3'->5') across all offsets and returns
     * the thermodynamically most stable (lowest ΔG°₃₇) antiparallel duplex alignment.
     */
    internal fun findBestDimer(seqA: String, seqB: String, label: String): DimerAlignment {
        val revB = seqB.reversed()
        val lenA = seqA.length
        val lenB = revB.length
        val minShift = -(lenB - 2)
        val maxShift = lenA - 2

        var bestScore = Double.POSITIVE_INFINITY
        var bestShift = 0
        var bestMaxRun = 0
        var bestTotal = 0
        var best3Prime = false
        var bestDeltaG = 0.0

        for (shift in minShift..maxShift) {
            val startA = maxOf(0, shift)
            val endA = minOf(lenA, shift + lenB)
            val overlapLen = endA - startA
            if (overlapLen < 2) continue

            var run = 0
            var maxRun = 0
            var total = 0
            var touches3Prime = false
            var bestStretchDg = 0.0
            var curRunStart = -1

            fun finalizeRun(endIdxExcl: Int) {
                if (run >= 2 && curRunStart >= 0) {
                    val runSeq = seqA.substring(curRunStart, endIdxExcl)
                    val dg = estimateDuplexDeltaG(runSeq)
                    if (dg < bestStretchDg) bestStretchDg = dg
                }
            }

            for (idxA in startA until endA) {
                val idxRevB = idxA - shift
                val baseA = seqA[idxA]
                val baseB = revB[idxRevB]
                val paired = isWatsonCrick(baseA, baseB)
                if (paired) {
                    if (run == 0) curRunStart = idxA
                    run++
                    total++
                    if (run > maxRun) maxRun = run
                    // 3' end of seqA is last 5 indices [lenA-5, lenA-1];
                    // 3' end of seqB corresponds to first 5 indices [0, 4] of revB
                    val near3A = idxA >= lenA - 5
                    val near3B = idxRevB < 5
                    if (near3A || near3B) touches3Prime = true
                } else {
                    finalizeRun(idxA)
                    run = 0
                    curRunStart = -1
                }
            }
            finalizeRun(endA)

            // Prioritize strongest negative ΔG, breaking ties with 3'-end involvement & maxRun
            val rankScore = bestStretchDg - (if (touches3Prime && maxRun >= 3) 1.5 else 0.0) - maxRun * 0.1
            if (rankScore < bestScore) {
                bestScore = rankScore
                bestShift = shift
                bestMaxRun = maxRun
                bestTotal = total
                best3Prime = touches3Prime && maxRun >= 2
                bestDeltaG = round1(bestStretchDg)
            }
        }

        // Format aligned monospace strings
        val minStart = minOf(0, bestShift)
        val maxEnd = maxOf(lenA, bestShift + lenB)
        val topSb = StringBuilder()
        val midSb = StringBuilder()
        val botSb = StringBuilder()

        for (pos in minStart until maxEnd) {
            val idxA = pos
            val idxRevB = pos - bestShift
            val chA = if (idxA in 0 until lenA) seqA[idxA] else ' '
            val chB = if (idxRevB in 0 until lenB) revB[idxRevB] else ' '
            topSb.append(chA)
            botSb.append(chB)
            midSb.append(if (chA != ' ' && chB != ' ' && isWatsonCrick(chA, chB)) '|' else ' ')
        }

        // Trim excessive leading/trailing single-sided overhang for mobile readability (keep context)
        val risk = classifyDimerRisk(bestDeltaG, bestMaxRun, best3Prime)
        return DimerAlignment(
            label = label,
            seqTop = topSb.toString(),
            matchLine = midSb.toString(),
            seqBottom = botSb.toString(),
            maxConsecutiveMatches = bestMaxRun,
            totalMatches = bestTotal,
            involves3PrimeEnd = best3Prime,
            estimatedDeltaGKcal = bestDeltaG,
            riskLevel = risk,
        )
    }

    /**
     * Checks intramolecular stem-loop hairpins inside a single primer (minimum loop size = 3 nt).
     */
    internal fun findBestHairpin(seq: String, label: String): DimerAlignment? {
        val len = seq.length
        if (len < 9) return null

        var bestDg = Double.POSITIVE_INFINITY
        var bestAlignment: DimerAlignment? = null

        for (loopStart in 3 until len - 5) {
            for (loopLen in 3..minOf(8, len - loopStart - 2)) {
                val left = seq.substring(0, loopStart)
                val right = seq.substring(loopStart + loopLen)
                val maxStem = minOf(left.length, right.length)
                var stemRun = 0
                var maxRun = 0
                var total = 0
                var touches3Prime = false
                var bestStemStartInRight = 0
                var bestStretchDg = 0.0
                var curRunStart = -1

                fun finalizeStem(endK: Int) {
                    if (stemRun >= 3 && curRunStart >= 0) {
                        val stemLeft5to3 = (curRunStart until endK)
                            .map { k -> left[left.length - 1 - k] }
                            .reversed()
                            .joinToString("")
                        val dg = estimateDuplexDeltaG(stemLeft5to3) + hairpinLoopPenalty(loopLen)
                        if (dg < bestStretchDg) {
                            bestStretchDg = dg
                            bestStemStartInRight = curRunStart
                        }
                    }
                }

                for (k in 0 until maxStem) {
                    val bL = left[left.length - 1 - k]
                    val bR = right[k]
                    if (isWatsonCrick(bL, bR)) {
                        if (stemRun == 0) curRunStart = k
                        stemRun++
                        total++
                        if (stemRun > maxRun) maxRun = stemRun
                        if (loopStart + loopLen + k >= len - 5) touches3Prime = true
                    } else {
                        finalizeStem(k)
                        stemRun = 0
                        curRunStart = -1
                    }
                }
                finalizeStem(maxStem)

                if (maxRun >= 3 && bestStretchDg < bestDg) {
                    bestDg = bestStretchDg
                    val leftDisplay = left.takeLast(minOf(left.length, maxStem))
                    val rightRevDisplay = right.take(minOf(right.length, maxStem)).reversed()
                    val padL = leftDisplay.padStart(maxOf(leftDisplay.length, rightRevDisplay.length))
                    val padR = rightRevDisplay.padStart(maxOf(leftDisplay.length, rightRevDisplay.length))
                    val mid = buildString {
                        for (i in padL.indices) {
                            append(if (padL[i] != ' ' && padR[i] != ' ' && isWatsonCrick(padL[i], padR[i])) '|' else ' ')
                        }
                    }
                    val roundedDg = round1(bestStretchDg)
                    val risk = when {
                        roundedDg <= -4.5 -> DimerRiskLevel.HIGH
                        roundedDg <= -2.0 -> DimerRiskLevel.MODERATE
                        else -> DimerRiskLevel.LOW
                    }
                    bestAlignment = DimerAlignment(
                        label = "$label (loop ${loopLen} nt)",
                        seqTop = "${padL}┐",
                        matchLine = "$mid│",
                        seqBottom = "${padR}┘",
                        maxConsecutiveMatches = maxRun,
                        totalMatches = total,
                        involves3PrimeEnd = touches3Prime && bestStemStartInRight <= 3,
                        estimatedDeltaGKcal = roundedDg,
                        riskLevel = risk,
                    )
                }
            }
        }
        return bestAlignment
    }

    private fun estimateDuplexDeltaG(matchedRun5to3: String): Double {
        if (matchedRun5to3.length < 2) return 0.0
        var dg = DUPLEX_INIT_DG
        for (i in 0 until matchedRun5to3.lastIndex) {
            val pair = matchedRun5to3.substring(i, i + 2)
            dg += NN_DG37[pair] ?: -1.0
        }
        val first = matchedRun5to3.first()
        val last = matchedRun5to3.last()
        if (first == 'A' || first == 'T') dg += TERMINAL_AT_PENALTY
        if (last == 'A' || last == 'T') dg += TERMINAL_AT_PENALTY
        return dg
    }

    private fun hairpinLoopPenalty(loopLen: Int): Double = when (loopLen) {
        3 -> 5.4
        4 -> 4.3
        5 -> 4.5
        6 -> 4.7
        else -> 5.1
    }

    private fun classifyDimerRisk(dg: Double, maxRun: Int, touches3Prime: Boolean): DimerRiskLevel = when {
        dg <= -9.0 -> DimerRiskLevel.HIGH
        touches3Prime && maxRun >= 4 -> DimerRiskLevel.HIGH
        touches3Prime && maxRun >= 3 && dg <= -4.5 -> DimerRiskLevel.HIGH
        dg <= -5.5 -> DimerRiskLevel.MODERATE
        maxRun >= 4 -> DimerRiskLevel.MODERATE
        touches3Prime && maxRun >= 3 -> DimerRiskLevel.MODERATE
        else -> DimerRiskLevel.LOW
    }

    private fun isWatsonCrick(a: Char, b: Char): Boolean =
        (a == 'A' && b == 'T') || (a == 'T' && b == 'A') ||
            (a == 'C' && b == 'G') || (a == 'G' && b == 'C')

    private fun longestHomopolymerRun(seq: String): Int {
        if (seq.isEmpty()) return 0
        var maxRun = 1
        var cur = 1
        for (i in 1 until seq.length) {
            if (seq[i] == seq[i - 1]) {
                cur++
                if (cur > maxRun) maxRun = cur
            } else {
                cur = 1
            }
        }
        return maxRun
    }

    private fun translateClean(nuc: String): String = buildString {
        var i = 0
        while (i + 3 <= nuc.length) {
            append(CODON_TABLE[nuc.substring(i, i + 3)] ?: 'X')
            i += 3
        }
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
