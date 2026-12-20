package app.eddy.browser.biotech

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LlmUsageSummary(
    val requests: Int = 0,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val estimatedUsd: Double = 0.0,
)

/** Pure-Kotlin Mistral response extraction and strict schema validators (unit-testable on JVM). */
internal object LlmResponseValidators {
    const val MISTRAL_DEFAULT_ENDPOINT = "https://api.mistral.ai/v1/chat/completions"
    const val MISTRAL_DEFAULT_MODEL = "mistral-5-0-nano"
    const val MISTRAL_INPUT_USD_PER_M = 0.105
    const val MISTRAL_OUTPUT_USD_PER_M = 0.30

    private val FORBIDDEN_DISCUSSION_PATTERN = Regex("""[\d<>{}]|https?://|doi:|et al\.""", RegexOption.IGNORE_CASE)

    fun estimateMistralUsd(model: String, inputTokens: Long, outputTokens: Long): Double {
        if (!model.contains("mistral", ignoreCase = true)) return 0.0
        val inUsd = (inputTokens.coerceAtLeast(0L) / 1_000_000.0) * MISTRAL_INPUT_USD_PER_M
        val outUsd = (outputTokens.coerceAtLeast(0L) / 1_000_000.0) * MISTRAL_OUTPUT_USD_PER_M
        return inUsd + outUsd
    }

    /** Extracts only visible text from an OpenAI/Mistral message object (dropping thinking chunks). */
    fun extractVisibleText(message: JSONObject?): String {
        if (message == null) return ""
        val raw = message.opt("content") ?: return ""
        return when (raw) {
            is String -> raw
            is JSONArray -> buildString {
                for (i in 0 until raw.length()) {
                    val part = raw.optJSONObject(i) ?: continue
                    if (part.optString("type") == "text") {
                        val txt = part.opt("text")
                        if (txt is String) append(txt)
                    }
                }
            }
            else -> ""
        }
    }

    fun extractTokenUsage(response: JSONObject): Pair<Long, Long> {
        val usage = response.optJSONObject("usage") ?: return 0L to 0L
        val prompt = usage.optLong("prompt_tokens", 0L).coerceAtLeast(0L)
        val completion = usage.optLong("completion_tokens", 0L).coerceAtLeast(0L)
        return prompt to completion
    }

    /** Validates `{action, rationale}` strictly against allowed actions with no extra keys. */
    fun validateTablePlanJson(rawContent: String, allowedActions: Set<String>): Pair<String, String> {
        val cleaned = rawContent.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        val obj = JSONObject(cleaned)
        require(obj.length() == 2 && obj.has("action") && obj.has("rationale")) {
            "Invalid plan structure."
        }
        val action = obj.opt("action")
        val rationale = obj.opt("rationale")
        require(action is String && action in allowedActions) {
            "Suggested action is unavailable or not compatible."
        }
        require(rationale is String && rationale.isNotBlank() && rationale.length <= 500) {
            "Invalid plan rationale."
        }
        return action to rationale.trim()
    }

    /** Validates `{discussion, limitations}` strictly rejecting digits, links, citations, or newlines. */
    fun validateDiscussionNotesJson(rawContent: String): Pair<String, String> {
        val cleaned = rawContent.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        val obj = JSONObject(cleaned)
        require(obj.length() == 2 && obj.has("discussion") && obj.has("limitations")) {
            "Unexpected model response."
        }
        val discussion = obj.opt("discussion")
        val limitations = obj.opt("limitations")
        require(discussion is String && isSafeProse(discussion)) {
            "Model discussion contains unsupported numbers, links, or formatting."
        }
        require(limitations is String && isSafeProse(limitations)) {
            "Model limitations contain unsupported numbers, links, or formatting."
        }
        return discussion.trim() to limitations.trim()
    }

    private fun isSafeProse(text: String): Boolean {
        if (text.isBlank() || text.length > 1200) return false
        if (text.contains('\n') || text.contains('\r')) return false
        if (FORBIDDEN_DISCUSSION_PATTERN.containsMatchIn(text)) return false
        return true
    }
}

/** Lightweight local SQLite log of remote LLM token usage & estimated cost. Stores zero prompt/data text. */
class LlmUsageTracker(context: Context) : SQLiteOpenHelper(context, "geneiski_llm_usage.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS llm_usage(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                model TEXT NOT NULL,
                purpose TEXT NOT NULL,
                input_tokens INTEGER NOT NULL DEFAULT 0,
                output_tokens INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                estimated_usd REAL NOT NULL DEFAULT 0.0,
                status TEXT NOT NULL,
                created_at TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun record(
        model: String,
        purpose: String,
        inputTokens: Long,
        outputTokens: Long,
        durationMs: Long,
        status: String,
    ) {
        val monthStamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
        val usd = LlmResponseValidators.estimateMistralUsd(model, inputTokens, outputTokens)
        runCatching {
            writableDatabase.insert(
                "llm_usage",
                null,
                ContentValues().apply {
                    put("model", model.take(120))
                    put("purpose", purpose.take(64))
                    put("input_tokens", inputTokens.coerceAtLeast(0L))
                    put("output_tokens", outputTokens.coerceAtLeast(0L))
                    put("duration_ms", durationMs.coerceAtLeast(0L))
                    put("estimated_usd", usd)
                    put("status", status.take(32))
                    put("created_at", monthStamp)
                },
            )
        }
    }

    fun totals(monthPrefix: String? = null, modelFilter: String? = null): LlmUsageSummary {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!monthPrefix.isNullOrBlank()) {
            clauses += "created_at LIKE ?"
            args += "$monthPrefix%"
        }
        if (!modelFilter.isNullOrBlank()) {
            clauses += "model = ?"
            args += modelFilter
        }
        val where = if (clauses.isEmpty()) "" else " WHERE " + clauses.joinToString(" AND ")
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(input_tokens),0), COALESCE(SUM(output_tokens),0), COALESCE(SUM(estimated_usd),0.0) FROM llm_usage$where",
                args.toTypedArray(),
            ).use { c ->
                if (c.moveToFirst()) {
                    LlmUsageSummary(
                        requests = c.getInt(0),
                        inputTokens = c.getLong(1),
                        outputTokens = c.getLong(2),
                        estimatedUsd = c.getDouble(3),
                    )
                } else LlmUsageSummary()
            }
        }.getOrDefault(LlmUsageSummary())
    }

    fun clear() {
        runCatching { writableDatabase.delete("llm_usage", null, null) }
    }
}
