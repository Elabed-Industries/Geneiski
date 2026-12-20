package app.eddy.browser.biotech

import app.eddy.browser.data.database.AiChatDao
import app.eddy.browser.data.database.AiChatMessageEntity
import app.eddy.browser.data.database.AiChatSessionEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Repository abstracting Room persistence for Biotech AI Agent chat sessions and messages.
 * Persists tool steps, reasoning traces, thinking durations, and citations with full backwards
 * compatibility for previously saved sessions.
 */
class AiChatRepository(private val dao: AiChatDao) {

    val sessions: Flow<List<AiChatSessionEntity>> = dao.observeSessions()

    suspend fun getSession(sessionId: String): AiChatSessionEntity? = dao.getSession(sessionId)

    suspend fun loadMessages(sessionId: String): List<AgentMessage> =
        dao.getMessages(sessionId).map { entity ->
            val meta = decodeMetadata(entity.stepsJson)
            AgentMessage(
                id = entity.id,
                isUser = entity.isUser,
                text = entity.text,
                reasoningText = meta.reasoningText,
                thinkingDurationMs = meta.thinkingDurationMs,
                modelLabel = meta.modelLabel,
                streamedTokenCount = estimateTokens(entity.text),
                steps = meta.steps,
                citations = decodeCitations(entity.citationsJson),
                isThinking = false,
                isStreaming = false,
                error = entity.error,
            )
        }

    suspend fun upsertSession(session: AiChatSessionEntity) {
        dao.upsertSession(session)
    }

    suspend fun saveMessage(sessionId: String, message: AgentMessage, createdAt: Long = System.currentTimeMillis()) {
        dao.upsertMessage(
            AiChatMessageEntity(
                id = message.id,
                sessionId = sessionId,
                isUser = message.isUser,
                text = message.text,
                stepsJson = encodeMetadata(
                    steps = message.steps,
                    reasoningText = message.reasoningText,
                    thinkingDurationMs = message.thinkingDurationMs,
                    modelLabel = message.modelLabel,
                ),
                citationsJson = encodeCitations(message.citations),
                error = message.error,
                createdAt = createdAt,
            ),
        )
    }

    suspend fun deleteSession(sessionId: String) {
        dao.deleteSession(sessionId)
    }

    suspend fun clearAll() {
        dao.clearAllSessions()
    }

    internal data class MessageMetadata(
        val steps: List<AgentToolStep> = emptyList(),
        val reasoningText: String = "",
        val thinkingDurationMs: Long = 0L,
        val modelLabel: String = "",
    )

    companion object {
        internal fun estimateTokens(text: String): Int {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return 0
            return ((trimmed.length + 3) / 4).coerceAtLeast(1)
        }

        internal fun encodeMetadata(
            steps: List<AgentToolStep>,
            reasoningText: String,
            thinkingDurationMs: Long,
            modelLabel: String,
        ): String {
            val stepsArr = JSONArray()
            steps.forEach { s ->
                stepsArr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("tool", s.toolName)
                        .put("title", s.displayTitle)
                        .put("args", s.argumentSummary)
                        .put("status", s.status.name)
                        .put("summary", s.resultSummary),
                )
            }
            return JSONObject()
                .put("steps", stepsArr)
                .put("reasoning", reasoningText)
                .put("thinkingMs", thinkingDurationMs)
                .put("model", modelLabel)
                .toString()
        }

        internal fun decodeMetadata(raw: String): MessageMetadata = runCatching {
            val trimmed = raw.trim()
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                MessageMetadata(
                    steps = parseStepsArray(obj.optJSONArray("steps")),
                    reasoningText = obj.optString("reasoning", ""),
                    thinkingDurationMs = obj.optLong("thinkingMs", 0L),
                    modelLabel = obj.optString("model", ""),
                )
            } else {
                MessageMetadata(steps = parseStepsArray(JSONArray(trimmed)))
            }
        }.getOrDefault(MessageMetadata())

        private fun parseStepsArray(arr: JSONArray?): List<AgentToolStep> {
            if (arr == null) return emptyList()
            return List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val status = runCatching { ToolStepStatus.valueOf(o.optString("status")) }
                    .getOrDefault(ToolStepStatus.DONE)
                AgentToolStep(
                    id = o.optString("id"),
                    toolName = o.optString("tool"),
                    displayTitle = o.optString("title"),
                    argumentSummary = o.optString("args"),
                    status = status,
                    resultSummary = o.optString("summary"),
                )
            }
        }

        internal fun encodeCitations(citations: List<VerifiedCitation>): String {
            val arr = JSONArray()
            citations.forEach { c ->
                arr.put(
                    JSONObject()
                        .put("title", c.title)
                        .put("subtitle", c.subtitle)
                        .put("url", c.url)
                        .put("badge", c.badge),
                )
            }
            return arr.toString()
        }

        internal fun decodeCitations(raw: String): List<VerifiedCitation> = runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                VerifiedCitation(
                    title = o.optString("title"),
                    subtitle = o.optString("subtitle"),
                    url = o.optString("url"),
                    badge = o.optString("badge"),
                )
            }
        }.getOrDefault(emptyList())
    }
}
