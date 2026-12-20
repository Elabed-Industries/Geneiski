package app.eddy.browser.biotech

import org.apache.commons.math3.distribution.TDistribution
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** Independent observations on an already normalized log2 scale. */
object WelchTable {
    const val HEADER = "gene,ctrl_mean,case_mean,ctrl_sd,case_sd,ctrl_n,case_n"
    data class Estimate(
        val gene: String,
        val effect: Double,
        val t: Double,
        val df: Double,
        val p: Double,
        val low: Double,
        val high: Double,
        val nA: Int,
        val nB: Int,
    ) {
        fun describe(q: Double) = String.format(
            Locale.US, "Δlog2 %.4g · 95%% CI [%.4g, %.4g] · n %d/%d · t %.4g · df %.4g · p %.4g · BH %.4g",
            effect, low, high, nA, nB, t, df, p, q,
        )
    }

    fun compute(csv: String): List<Estimate> {
        val lines = csv.removePrefix("\uFEFF").trim().lines()
        require(lines.size in 2..10001 && lines.first().trim() == HEADER) {
            "Expected 1–10,000 rows with header $HEADER. Use sample SD and independent n."
        }
        val ids = mutableSetOf<String>()
        val identifier = Regex("[A-Za-z0-9_][A-Za-z0-9_.:/+ -]{0,99}")
        return lines.drop(1).mapIndexed { i, line ->
            val row = line.split(',').map(String::trim)
            val issue = "Invalid row " + (i + 2)
            require(row.size == 7 && identifier.matches(row[0]) && ids.add(row[0])) {
                "$issue. Check column count and unique identifiers."
            }
            fun number(k: Int) = row[k].toDoubleOrNull()?.takeIf { it.isFinite() && abs(it) <= 10000 }
                ?: error("$issue. Check normalized values and SD.")
            fun size(k: Int) = row[k].toIntOrNull()?.takeIf { it >= 2 }
                ?: error("$issue. Each group needs at least two independent observations.")
            val nA = size(5)
            val nB = size(6)
            val effect = number(2) - number(1)
            val sdA = number(3)
            val sdB = number(4)
            require(sdA >= 0 && sdB >= 0 && (sdA > 0 || sdB > 0)) { "$issue. Check group variances." }
            val a = sdA * sdA / nA
            val b = sdB * sdB / nB
            val se = sqrt(a + b)
            val df = (a + b) * (a + b) / (a * a / (nA - 1) + b * b / (nB - 1))
            val t = effect / se
            require(t.isFinite() && df.isFinite() && df > 0) { "$issue. Cannot estimate uncertainty." }
            val distribution = TDistribution(df)
            val margin = distribution.inverseCumulativeProbability(0.975) * se
            val p = 2.0 * distribution.cumulativeProbability(-abs(t))
            Estimate(row.first(), effect, t, df, p, effect - margin, effect + margin, nA, nB)
        }
    }
}
