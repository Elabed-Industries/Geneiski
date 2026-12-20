package app.eddy.browser.biotech

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RestrictionCut(
    val enzyme: String,
    val site: String,
    val positions: List<Int>,
)

data class PrimerDesign(
    val direction: String,
    val sequence: String,
    val lengthBp: Int,
    val gcPercent: Double,
    val tmCelsius: Double,
)

data class DnaAnalysisResult(
    val header: String,
    val cleanedSequence: String,
    val lengthBp: Int,
    val gcPercent: Double,
    val atPercent: Double,
    val tmCelsius: Double,
    val reverseComplement: String,
    val frame1Translation: String,
    val restrictionCuts: List<RestrictionCut>,
    val forwardPrimer: PrimerDesign?,
    val reversePrimer: PrimerDesign?,
    val gcWindowProfile: List<Pair<Int, Double>> = emptyList(),
    val orfCount: Int = 0,
    val longestOrfAa: Int = 0,
)

data class AdmetProfile(
    val lipinskiViolations: Int,
    val lipinskiPass: Boolean,
    val veberPass: Boolean,
    val esolLogS: Double,
    val solubilityClass: String,
    val giAbsorption: String,
    val bbbPermeant: Boolean,
    val boiledEggSummary: String,
    val drugLikenessVerdict: String,
)

data class QsarResult(
    val sampleCount: Int,
    val featureCount: Int,
    val r2: Double,
    val looQ2: Double,
    val rmse: Double,
    val ridgeAlpha: Double,
    val featureNames: List<String>,
    val coefficients: List<Double>,
    val intercept: Double,
)

/**
 * Pure-Kotlin offline bioinformatics and chemoinformatics engine backing the Biotech Agent
 * and STARK BioGen calculators (zero Android runtime dependencies so every algorithm is JVM-tested).
 */
object BioComputation {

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

    private val RESTRICTION_ENZYMES: List<Pair<String, String>> = listOf(
        "EcoRI" to "GAATTC",
        "BamHI" to "GGATCC",
        "HindIII" to "AAGCTT",
        "XhoI" to "CTCGAG",
        "NotI" to "GCGGCCGC",
        "KpnI" to "GGTACC",
        "NheI" to "GCTAGC",
        "SalI" to "GTCGAC",
        "SpeI" to "ACTAGT",
        "PstI" to "CTGCAG",
        "BsaI" to "GGTCTC",
        "BbsI" to "GAAGAC",
    )

    fun reverseComplement(seq: String): String {
        val sb = StringBuilder(seq.length)
        for (i in seq.lastIndex downTo 0) {
            sb.append(
                when (seq[i].uppercaseChar()) {
                    'A' -> 'T'
                    'T', 'U' -> 'A'
                    'C' -> 'G'
                    'G' -> 'C'
                    else -> 'N'
                },
            )
        }
        return sb.toString()
    }

    fun calculateTm(seq: String): Double {
        val s = seq.uppercase()
        if (s.isEmpty()) return 0.0
        val a = s.count { it == 'A' }
        val t = s.count { it == 'T' || it == 'U' }
        val g = s.count { it == 'G' }
        val c = s.count { it == 'C' }
        val len = a + t + g + c
        if (len == 0) return 0.0
        val tm = if (len < 14) {
            2.0 * (a + t) + 4.0 * (g + c)
        } else {
            64.9 + 41.0 * (g + c - 16.4) / len.toDouble()
        }
        return (tm * 10.0).roundToInt() / 10.0
    }

    fun analyzeDnaSequence(rawInput: String): DnaAnalysisResult {
        val lines = rawInput.trim().lines()
        val header = lines.firstOrNull()?.takeIf { it.startsWith(">") }?.removePrefix(">")?.trim().orEmpty()
        val body = lines.filterNot { it.startsWith(">") }.joinToString("")
        val clean = body.uppercase().replace('U', 'T').filter { it in "ACGTN" }
        val len = clean.length
        val gcCount = clean.count { it == 'G' || it == 'C' }
        val atCount = clean.count { it == 'A' || it == 'T' }
        val gcPct = if (len == 0) 0.0 else (gcCount * 1000.0 / len).roundToInt() / 10.0
        val atPct = if (len == 0) 0.0 else (atCount * 1000.0 / len).roundToInt() / 10.0
        val tm = calculateTm(clean)
        val revComp = reverseComplement(clean)

        val protein = buildString {
            var i = 0
            while (i + 3 <= clean.length) {
                append(CODON_TABLE[clean.substring(i, i + 3)] ?: 'X')
                i += 3
            }
        }

        val cuts = RESTRICTION_ENZYMES.mapNotNull { (enzyme, site) ->
            val positions = mutableListOf<Int>()
            var idx = clean.indexOf(site)
            while (idx >= 0) {
                positions += idx + 1 // 1-indexed biological coordinates
                idx = clean.indexOf(site, idx + 1)
            }
            if (positions.isNotEmpty()) RestrictionCut(enzyme, site, positions) else null
        }

        val primerLen = minOf(20, len)
        val fwdPrimer = if (len >= 18) {
            val p = clean.take(primerLen)
            val pGc = (p.count { it == 'G' || it == 'C' } * 1000.0 / p.length).roundToInt() / 10.0
            PrimerDesign("Forward (5'->3')", p, p.length, pGc, calculateTm(p))
        } else null

        val revPrimer = if (len >= 18) {
            val p = reverseComplement(clean.takeLast(primerLen))
            val pGc = (p.count { it == 'G' || it == 'C' } * 1000.0 / p.length).roundToInt() / 10.0
            PrimerDesign("Reverse (5'->3')", p, p.length, pGc, calculateTm(p))
        } else null

        val windowSize = when {
            len >= 120 -> (len / 12).coerceIn(15, 120)
            len >= 24 -> 10
            else -> len.coerceAtLeast(1)
        }
        val step = (windowSize / 2).coerceAtLeast(1)
        val gcProfile = buildList {
            if (len > 0) {
                var start = 0
                while (start < len) {
                    val end = minOf(len, start + windowSize)
                    val slice = clean.substring(start, end)
                    val sliceGc = slice.count { it == 'G' || it == 'C' } * 100.0 / slice.length.coerceAtLeast(1)
                    add((start + 1) to ((sliceGc * 10.0).roundToInt() / 10.0))
                    if (end == len) break
                    start += step
                }
            }
        }

        // Scan 3 forward reading frames for ATG -> stop ORFs (>= 6 aa)
        var detectedOrfs = 0
        var maxOrfLen = 0
        for (frame in 0..2) {
            var pos = frame
            var inOrfStart = -1
            while (pos + 3 <= clean.length) {
                val codon = clean.substring(pos, pos + 3)
                val aa = CODON_TABLE[codon] ?: 'X'
                if (inOrfStart < 0 && codon == "ATG") {
                    inOrfStart = pos
                } else if (inOrfStart >= 0 && aa == '*') {
                    val aaLen = (pos - inOrfStart) / 3
                    if (aaLen >= 6) {
                        detectedOrfs++
                        if (aaLen > maxOrfLen) maxOrfLen = aaLen
                    }
                    inOrfStart = -1
                }
                pos += 3
            }
            if (inOrfStart >= 0) {
                val aaLen = (clean.length - inOrfStart) / 3
                if (aaLen >= 6) {
                    detectedOrfs++
                    if (aaLen > maxOrfLen) maxOrfLen = aaLen
                }
            }
        }

        return DnaAnalysisResult(
            header = header,
            cleanedSequence = clean,
            lengthBp = len,
            gcPercent = gcPct,
            atPercent = atPct,
            tmCelsius = tm,
            reverseComplement = revComp,
            frame1Translation = protein,
            restrictionCuts = cuts,
            forwardPrimer = fwdPrimer,
            reversePrimer = revPrimer,
            gcWindowProfile = gcProfile,
            orfCount = detectedOrfs,
            longestOrfAa = maxOrfLen,
        )
    }

    /**
     * Computes Lipinski Rule of 5, Veber oral bioavailability rules, Delaney ESOL solubility (logS),
     * and Daina & Zoete (2016) BOILED-Egg GI Absorption & BBB Permeability predictions.
     */
    fun computeAdmetProfile(
        mw: Double,
        xLogP: Double,
        tpsa: Double,
        hbd: Int,
        hba: Int,
        rotatableBonds: Int,
        smiles: String = "",
    ): AdmetProfile {
        var violations = 0
        if (mw > 500.0) violations++
        if (xLogP > 5.0) violations++
        if (hbd > 5) violations++
        if (hba > 10) violations++
        val lipinskiPass = violations <= 1
        val veberPass = tpsa <= 140.0 && rotatableBonds <= 10

        // Delaney ESOL approximation: logS = 0.16 - 0.63*cLogP - 0.0062*MW + 0.066*RB - 0.74*AP
        val aromaticAtoms = smiles.count { it in "cnosb" }
        val heavyApprox = smiles.count { it.isLetter() }.coerceAtLeast(1)
        val aromaticProp = (aromaticAtoms.toDouble() / heavyApprox.toDouble()).coerceIn(0.0, 1.0)
        val esol = 0.16 - 0.63 * xLogP - 0.0062 * mw + 0.066 * rotatableBonds - 0.74 * aromaticProp
        val roundedEsol = (esol * 100.0).roundToInt() / 100.0
        val solClass = when {
            roundedEsol >= -2.0 -> "Very soluble"
            roundedEsol >= -4.0 -> "Soluble"
            roundedEsol >= -6.0 -> "Moderately soluble"
            else -> "Poorly soluble"
        }

        // BOILED-Egg (Daina & Zoete, ChemMedChem 2016):
        // White (HIA / GI Absorption): TPSA <= 131.6 and -0.7 <= WLOGP <= 5.88 (elliptical approximation)
        val hiaNorm = ((tpsa - 71.051) / 65.8).pow(2) + ((xLogP - 2.292) / 3.25).pow(2)
        val highGi = hiaNorm <= 1.0 || (tpsa <= 131.6 && xLogP in -0.7..5.6)
        // Yolk (BBB Permeability): centered around TPSA ~38.1, WLOGP ~2.6
        val bbbNorm = ((tpsa - 38.117) / 41.0).pow(2) + ((xLogP - 2.60) / 2.25).pow(2)
        val bbb = bbbNorm <= 1.0 && tpsa <= 79.0 && xLogP in 0.4..5.2

        val boiledEggSummary = when {
            bbb -> "BOILED-Egg Yolk: High GI absorption + BBB permeant (CNS-active potential)"
            highGi -> "BOILED-Egg White: High GI absorption, low BBB penetration (peripheral target friendly)"
            else -> "Outside BOILED-Egg: Low passive GI absorption and non-BBB permeant"
        }

        val verdict = when {
            lipinskiPass && veberPass && highGi -> "Strong oral drug-like lead ($violations Lipinski violation(s), Veber pass)"
            lipinskiPass && highGi -> "Acceptable oral candidate ($violations Lipinski violation(s), check flexibility/TPSA)"
            else -> "Optimization needed ($violations Lipinski violation(s), TPSA=${tpsa.roundToInt()} Å²)"
        }

        return AdmetProfile(
            lipinskiViolations = violations,
            lipinskiPass = lipinskiPass,
            veberPass = veberPass,
            esolLogS = roundedEsol,
            solubilityClass = solClass,
            giAbsorption = if (highGi) "High" else "Low",
            bbbPermeant = bbb,
            boiledEggSummary = boiledEggSummary,
            drugLikenessVerdict = verdict,
        )
    }

    /**
     * Offline 2D QSAR Ridge regression + Leave-One-Out Cross-Validation (LOO-Q²) on SMILES CSV.
     * Expected CSV columns: smiles (or SMILES) and y / pIC50 / activity (or last numeric column).
     */
    fun fit2dQsar(csvText: String, ridgeAlpha: Double = 1.0): Result<QsarResult> = runCatching {
        val lines = csvText.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
        require(lines.size >= 5) { "At least 4 compounds plus a header row are required for 2D QSAR." }
        val header = lines.first().split(',').map { it.trim().lowercase() }
        val smilesIdx = header.indexOfFirst { "smiles" in it }.takeIf { it >= 0 } ?: 0
        val yIdx = header.indexOfFirst { it in setOf("y", "pic50", "activity", "ic50", "ki", "target", "value") }
            .takeIf { it >= 0 } ?: header.lastIndex

        val samples = mutableListOf<Pair<DoubleArray, Double>>()
        for (line in lines.drop(1)) {
            val cols = line.split(',').map { it.trim() }
            if (cols.size <= maxOf(smilesIdx, yIdx)) continue
            val smi = cols[smilesIdx]
            val y = cols[yIdx].toDoubleOrNull() ?: continue
            if (smi.isBlank()) continue
            samples += smilesDescriptors(smi) to y
        }
        require(samples.size >= 4) { "Need at least 4 valid (SMILES, activity) rows; found ${samples.size}." }

        val n = samples.size
        val featureNames = listOf("HeavyAtoms", "HeteroNO", "Halogens", "Aromatic", "Rings", "Branches", "UnsatBonds")
        val p = featureNames.size

        // Standardize features (z-score)
        val means = DoubleArray(p) { j -> samples.sumOf { it.first[j] } / n }
        val stds = DoubleArray(p) { j ->
            val v = samples.sumOf { (it.first[j] - means[j]).pow(2) } / n
            val s = sqrt(v)
            if (s < 1e-9) 1.0 else s
        }

        val xMat = Array(n) { i ->
            DoubleArray(p + 1) { j ->
                if (j == 0) 1.0 else (samples[i].first[j - 1] - means[j - 1]) / stds[j - 1]
            }
        }
        val yVec = DoubleArray(n) { samples[it].second }

        val beta = solveRidge(xMat, yVec, ridgeAlpha)
        val preds = DoubleArray(n) { i -> xMat[i].indices.sumOf { j -> xMat[i][j] * beta[j] } }
        val yMean = yVec.average()
        val sst = yVec.sumOf { (it - yMean).pow(2) }.coerceAtLeast(1e-12)
        val sse = yVec.indices.sumOf { (yVec[it] - preds[it]).pow(2) }
        val r2 = 1.0 - sse / sst
        val rmse = sqrt(sse / n)

        // Exact Leave-One-Out Cross-Validation (LOO-Q²)
        var press = 0.0
        for (hold in 0 until n) {
            val trainX = Array(n - 1) { r -> xMat[if (r < hold) r else r + 1] }
            val trainY = DoubleArray(n - 1) { r -> yVec[if (r < hold) r else r + 1] }
            val b = solveRidge(trainX, trainY, ridgeAlpha)
            val pred = xMat[hold].indices.sumOf { j -> xMat[hold][j] * b[j] }
            press += (yVec[hold] - pred).pow(2)
        }
        val looQ2 = 1.0 - press / sst

        QsarResult(
            sampleCount = n,
            featureCount = p,
            r2 = (r2 * 1000.0).roundToInt() / 1000.0,
            looQ2 = (looQ2 * 1000.0).roundToInt() / 1000.0,
            rmse = (rmse * 1000.0).roundToInt() / 1000.0,
            ridgeAlpha = ridgeAlpha,
            featureNames = featureNames,
            coefficients = beta.drop(1).map { (it * 1000.0).roundToInt() / 1000.0 },
            intercept = (beta[0] * 1000.0).roundToInt() / 1000.0,
        )
    }

    private fun smilesDescriptors(smi: String): DoubleArray {
        val heavy = smi.count { it.isLetter() }.toDouble()
        val heteroNO = smi.count { it in "NnOo" }.toDouble()
        val halogens = (Regex("Cl|Br").findAll(smi).count() + smi.count { it == 'F' || it == 'I' }).toDouble()
        val aromatic = smi.count { it in "cnosb" }.toDouble()
        val rings = smi.count { it.isDigit() } / 2.0
        val branches = smi.count { it == '(' }.toDouble()
        val unsat = smi.count { it == '=' || it == '#' }.toDouble()
        return doubleArrayOf(heavy, heteroNO, halogens, aromatic, rings, branches, unsat)
    }

    private fun solveRidge(x: Array<DoubleArray>, y: DoubleArray, alpha: Double): DoubleArray {
        val m = x[0].size
        val a = Array(m) { DoubleArray(m) }
        val b = DoubleArray(m)
        for (i in x.indices) {
            val xi = x[i]
            val yi = y[i]
            for (r in 0 until m) {
                b[r] += xi[r] * yi
                for (c in 0 until m) {
                    a[r][c] += xi[r] * xi[c]
                }
            }
        }
        // Do not penalize intercept (index 0)
        for (j in 1 until m) a[j][j] += alpha
        return gaussianElimination(a, b)
    }

    private fun gaussianElimination(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray {
        val n = rhs.size
        val a = Array(n) { matrix[it].copyOf() }
        val b = rhs.copyOf()
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) {
                if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
            }
            val tmpRow = a[col]; a[col] = a[pivot]; a[pivot] = tmpRow
            val tmpB = b[col]; b[col] = b[pivot]; b[pivot] = tmpB

            val diag = a[col][col]
            if (abs(diag) < 1e-12) continue
            for (row in col + 1 until n) {
                val factor = a[row][col] / diag
                b[row] -= factor * b[col]
                for (k in col until n) a[row][k] -= factor * a[col][k]
            }
        }
        val x = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var sum = b[row]
            for (k in row + 1 until n) sum -= a[row][k] * x[k]
            x[row] = if (abs(a[row][row]) < 1e-12) 0.0 else sum / a[row][row]
        }
        return x
    }
}
