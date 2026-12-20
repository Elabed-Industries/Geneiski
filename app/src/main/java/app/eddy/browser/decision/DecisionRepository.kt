package app.eddy.browser.decision

import app.eddy.browser.data.database.AnalyzedDocumentEntity
import app.eddy.browser.data.database.DecisionCandidateEntity
import app.eddy.browser.data.database.DecisionMatrixEntity
import app.eddy.browser.data.database.EddyDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

data class DecisionCriterion(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val weight: Int = 5,
    val higherIsBetter: Boolean = true,
)

enum class DecisionSortMode(val label: String) {
    SCORE_DESC("Top Score"),
    SCORE_ASC("Lowest Score"),
    NAME_ASC("Name A–Z"),
    CRITERION_DESC("By Criterion"),
}

data class SqlTableSummary(
    val name: String,
    val rowCount: Int,
)

data class SqlQueryResult(
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val rowCount: Int = 0,
    val error: String? = null,
)

/**
 * Pure Kotlin weighted scoring, normalization, and sorting engine for multi-criteria decisions.
 */
object DecisionScoreEngine {

    private val OBJECT_REGEX = Regex("\\{([^{}]*)\\}")
    private val STRING_FIELD_REGEX = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val INT_FIELD_REGEX = Regex("\"weight\"\\s*:\\s*(-?\\d+)")
    private val BOOL_FIELD_REGEX = Regex("\"higherIsBetter\"\\s*:\\s*(true|false)")
    private val SCORE_ENTRY_REGEX = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun unescapeJson(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> append('\\')
                    '"' -> append('"')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(value[i + 1])
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }

    fun decodeCriteria(json: String): List<DecisionCriterion> = runCatching {
        OBJECT_REGEX.findAll(json).mapIndexed { index, match ->
            val body = match.groupValues[1]
            val strFields = STRING_FIELD_REGEX.findAll(body).associate {
                unescapeJson(it.groupValues[1]) to unescapeJson(it.groupValues[2])
            }
            val weight = INT_FIELD_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 5
            val higherIsBetter = BOOL_FIELD_REGEX.find(body)?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: true
            DecisionCriterion(
                id = strFields["id"]?.takeIf { it.isNotBlank() } ?: "c_$index",
                name = strFields["name"]?.takeIf { it.isNotBlank() } ?: "Criterion ${index + 1}",
                weight = weight.coerceIn(1, 10),
                higherIsBetter = higherIsBetter,
            )
        }.toList()
    }.getOrDefault(emptyList())

    fun encodeCriteria(criteria: List<DecisionCriterion>): String = buildString {
        append('[')
        criteria.forEachIndexed { idx, c ->
            if (idx > 0) append(',')
            append("{\"id\":\"").append(escapeJson(c.id))
            append("\",\"name\":\"").append(escapeJson(c.name))
            append("\",\"weight\":").append(c.weight.coerceIn(1, 10))
            append(",\"higherIsBetter\":").append(c.higherIsBetter)
            append('}')
        }
        append(']')
    }

    fun decodeScores(json: String): Map<String, Double> = runCatching {
        buildMap {
            SCORE_ENTRY_REGEX.findAll(json).forEach { match ->
                val key = unescapeJson(match.groupValues[1])
                val score = match.groupValues[2].toDoubleOrNull() ?: 5.0
                put(key, score.coerceIn(0.0, 10.0))
            }
        }
    }.getOrDefault(emptyMap())

    fun encodeScores(scores: Map<String, Double>): String = buildString {
        append('{')
        var first = true
        scores.forEach { (k, v) ->
            if (!first) append(',')
            first = false
            append('"').append(escapeJson(k)).append("\":").append(v.coerceIn(0.0, 10.0))
        }
        append('}')
    }

    /**
     * Computes a normalized 0..100 weighted score across all [criteria].
     * When [DecisionCriterion.higherIsBetter] is false (e.g. toxicity or cost), scores are inverted (10 - x).
     */
    fun computeWeightedScore(
        criteria: List<DecisionCriterion>,
        scores: Map<String, Double>,
    ): Double {
        if (criteria.isEmpty()) return 0.0
        var weightedSum = 0.0
        var totalWeight = 0
        criteria.forEach { c ->
            val w = c.weight.coerceIn(1, 10)
            val raw = (scores[c.id] ?: 5.0).coerceIn(0.0, 10.0)
            val effective = if (c.higherIsBetter) raw else (10.0 - raw)
            weightedSum += effective * w
            totalWeight += w
        }
        if (totalWeight <= 0) return 0.0
        val pct = (weightedSum / totalWeight) * 10.0
        return (pct * 10.0).roundToInt() / 10.0
    }

    fun sortCandidates(
        candidates: List<DecisionCandidateEntity>,
        sortMode: DecisionSortMode,
        sortCriterionId: String? = null,
    ): List<DecisionCandidateEntity> = when (sortMode) {
        DecisionSortMode.SCORE_DESC -> candidates.sortedWith(
            compareByDescending<DecisionCandidateEntity> { it.weightedScore }.thenBy { it.name.lowercase() },
        )
        DecisionSortMode.SCORE_ASC -> candidates.sortedWith(
            compareBy<DecisionCandidateEntity> { it.weightedScore }.thenBy { it.name.lowercase() },
        )
        DecisionSortMode.NAME_ASC -> candidates.sortedBy { it.name.lowercase() }
        DecisionSortMode.CRITERION_DESC -> {
            val cid = sortCriterionId.orEmpty()
            candidates.sortedWith(
                compareByDescending<DecisionCandidateEntity> {
                    decodeScores(it.scoresJson)[cid] ?: 0.0
                }.thenByDescending { it.weightedScore },
            )
        }
    }
}

/**
 * Room-backed SQLite repository for weighted Decision Matrices, Candidate ranking,
 * Gemini Analyzed Document records, and read-only SQL database inspection.
 */
class DecisionRepository(private val db: EddyDatabase) {
    private val decisionDao = db.decisions()
    private val docsDao = db.analyzedDocs()

    val matrices: Flow<List<DecisionMatrixEntity>> = decisionDao.observeMatrices()
    val analyzedDocs: Flow<List<AnalyzedDocumentEntity>> = docsDao.observeRecent()

    fun observeCandidates(matrixId: String): Flow<List<DecisionCandidateEntity>> =
        decisionDao.observeCandidates(matrixId)

    suspend fun getMatrix(matrixId: String): DecisionMatrixEntity? = decisionDao.getMatrix(matrixId)

    suspend fun getCandidates(matrixId: String): List<DecisionCandidateEntity> = decisionDao.getCandidates(matrixId)

    suspend fun upsertMatrix(matrix: DecisionMatrixEntity) {
        decisionDao.upsertMatrix(matrix)
        recalculateMatrixScores(matrix)
    }

    suspend fun deleteMatrix(matrixId: String) {
        decisionDao.deleteMatrix(matrixId)
    }

    suspend fun upsertCandidate(candidate: DecisionCandidateEntity, criteria: List<DecisionCriterion>) {
        val scores = DecisionScoreEngine.decodeScores(candidate.scoresJson)
        val computed = DecisionScoreEngine.computeWeightedScore(criteria, scores)
        val updated = candidate.copy(
            weightedScore = computed,
            updatedAt = System.currentTimeMillis(),
        )
        decisionDao.upsertCandidate(updated)
    }

    suspend fun deleteCandidate(candidateId: String) {
        decisionDao.deleteCandidate(candidateId)
    }

    suspend fun recalculateMatrixScores(matrix: DecisionMatrixEntity) {
        val criteria = DecisionScoreEngine.decodeCriteria(matrix.criteriaJson)
        val candidates = decisionDao.getCandidates(matrix.id)
        candidates.forEach { c ->
            val scores = DecisionScoreEngine.decodeScores(c.scoresJson)
            val newScore = DecisionScoreEngine.computeWeightedScore(criteria, scores)
            if (newScore != c.weightedScore) {
                decisionDao.upsertCandidate(c.copy(weightedScore = newScore))
            }
        }
    }

    suspend fun loadBiotechTemplate(): String {
        val now = System.currentTimeMillis()
        val matrixId = UUID.randomUUID().toString()
        val c1 = DecisionCriterion(id = "potency", name = "Target Potency (pIC50)", weight = 9, higherIsBetter = true)
        val c2 = DecisionCriterion(id = "admet", name = "ADMET & Oral Bioavail.", weight = 8, higherIsBetter = true)
        val c3 = DecisionCriterion(id = "tox", name = "Off-Target Toxicity", weight = 8, higherIsBetter = false)
        val c4 = DecisionCriterion(id = "cost", name = "Synthesis Complexity", weight = 5, higherIsBetter = false)
        val criteria = listOf(c1, c2, c3, c4)

        val matrix = DecisionMatrixEntity(
            id = matrixId,
            title = "EGFR Inhibitor Lead Selection",
            description = "Multi-criteria scoring across potency, ADMET, toxicity & synthesis cost",
            criteriaJson = DecisionScoreEngine.encodeCriteria(criteria),
            sortMode = DecisionSortMode.SCORE_DESC.name,
            createdAt = now,
            updatedAt = now,
        )
        decisionDao.upsertMatrix(matrix)

        val starterCandidates = listOf(
            Triple("Osimertinib (3rd-Gen)", "FDA approved; strong T790M selectivity, clean BBB profile", mapOf("potency" to 9.2, "admet" to 8.4, "tox" to 3.0, "cost" to 5.5)),
            Triple("Compound SK-402", "Novel covalent scaffold; high potency but moderate hERG signal", mapOf("potency" to 9.5, "admet" to 7.1, "tox" to 5.2, "cost" to 6.8)),
            Triple("Gefitinib (1st-Gen)", "Well characterized, low synthesis cost, T790M resistance", mapOf("potency" to 6.8, "admet" to 7.9, "tox" to 3.4, "cost" to 2.5)),
        )
        starterCandidates.forEach { (name, notes, scoreMap) ->
            decisionDao.upsertCandidate(
                DecisionCandidateEntity(
                    id = UUID.randomUUID().toString(),
                    matrixId = matrixId,
                    name = name,
                    notes = notes,
                    scoresJson = DecisionScoreEngine.encodeScores(scoreMap),
                    weightedScore = DecisionScoreEngine.computeWeightedScore(criteria, scoreMap),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
        return matrixId
    }

    suspend fun recordAnalyzedDocument(
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        summary: String,
        sessionId: String,
    ) {
        docsDao.upsert(
            AnalyzedDocumentEntity(
                id = UUID.randomUUID().toString(),
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                summary = summary.take(320),
                sessionId = sessionId,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun listSqlTables(): List<SqlTableSummary> = withContext(Dispatchers.IO) {
        val sqlite = db.openHelper.readableDatabase
        val tables = mutableListOf<String>()
        sqlite.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' AND name NOT LIKE 'android_%' ORDER BY name",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tables += cursor.getString(0)
            }
        }
        tables.map { name ->
            val count = runCatching {
                sqlite.query("SELECT COUNT(*) FROM \"$name\"").use { c ->
                    if (c.moveToFirst()) c.getInt(0) else 0
                }
            }.getOrDefault(0)
            SqlTableSummary(name = name, rowCount = count)
        }
    }

    suspend fun runReadOnlySql(rawSql: String): SqlQueryResult = withContext(Dispatchers.IO) {
        val trimmed = rawSql.trim().trimEnd(';').trim()
        if (trimmed.isEmpty()) {
            return@withContext SqlQueryResult(error = "Enter a SELECT or PRAGMA SQL query.")
        }
        val lower = trimmed.lowercase()
        val allowedStart = lower.startsWith("select") || lower.startsWith("pragma") || lower.startsWith("with")
        if (!allowedStart) {
            return@withContext SqlQueryResult(error = "Read-only inspector allows SELECT, WITH, or PRAGMA queries only.")
        }
        if (';' in trimmed) {
            return@withContext SqlQueryResult(error = "Single SQL statement only (no semicolons).")
        }
        val forbidden = listOf("insert ", "update ", "delete ", "drop ", "alter ", "attach ", "detach ", "create ", "replace ", "vacuum")
        if (forbidden.any { lower.contains(it) }) {
            return@withContext SqlQueryResult(error = "Write or DDL keywords are blocked in SQL Inspector.")
        }

        runCatching {
            val sqlite = db.openHelper.readableDatabase
            sqlite.query(trimmed).use { cursor ->
                val cols = cursor.columnNames.toList()
                val rows = mutableListOf<List<String>>()
                val maxRows = 100
                while (cursor.moveToNext() && rows.size < maxRows) {
                    val row = List(cols.size) { colIdx ->
                        if (cursor.isNull(colIdx)) {
                            "NULL"
                        } else {
                            when (cursor.getType(colIdx)) {
                                android.database.Cursor.FIELD_TYPE_BLOB -> "<BLOB ${cursor.getBlob(colIdx).size}B>"
                                else -> cursor.getString(colIdx).orEmpty().take(120)
                            }
                        }
                    }
                    rows += row
                }
                SqlQueryResult(columns = cols, rows = rows, rowCount = cursor.count)
            }
        }.getOrElse { err ->
            SqlQueryResult(error = err.localizedMessage ?: "SQL query error")
        }
    }
}
