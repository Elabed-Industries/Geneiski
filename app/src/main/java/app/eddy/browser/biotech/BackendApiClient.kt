package app.eddy.browser.biotech

import app.eddy.browser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class WorkflowNodeState(
    val id: String,
    val stepNumber: Int,
    val title: String,
    val subtitle: String,
    val status: String, // pending | running | completed | skipped | failed
    val detail: String = "",
    val durationMs: Int = 0,
)

data class BackendChatResponse(
    val runId: String,
    val answer: String,
    val modelUsed: String,
    val routeLabel: String,
    val cleaningSummary: String?,
    val workflowSteps: List<WorkflowNodeState>,
)

data class GeneratedDocumentResult(
    val filename: String,
    val format: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val localFilePath: String = "",
    val source: String = "backend",
)

data class RamTelemetryDto(
    val systemTotalMb: Double,
    val systemAvailableMb: Double,
    val systemUsedPct: Double,
    val processRssMb: Double,
    val pressure: String,
    val cacheItems: Int = 0,
    val cacheUsedMb: Double = 0.0,
    val cacheBudgetMb: Double = 256.0,
)

data class RamOptimizeDto(
    val evictedCacheItems: Int,
    val removedSpillFiles: Int,
    val rssBeforeMb: Double,
    val rssAfterMb: Double,
    val rssFreedMb: Double,
    val telemetry: RamTelemetryDto,
)

/**
 * Connects the Android app to the Dockerized STARK BioGen FastAPI backend that
 * encapsulates all 745+ hidden scientific skills and analysis scripts.
 */
object BackendApiClient {

    @Volatile
    var baseUrl: String = BuildConfig.STARK_BACKEND_URL.trimEnd('/')

    suspend fun isHealthy(timeoutMs: Int = 1800): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$baseUrl/api/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
            }
            conn.responseCode == 200
        }.getOrDefault(false)
    }

    suspend fun runAutoWorkflow(
        prompt: String,
        attachments: List<AgentAttachment> = emptyList(),
        paperText: String = "",
        paperTitle: String = "",
        paperUrl: String = "",
    ): Result<BackendChatResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val boundary = "----StarkBioGen${UUID.randomUUID()}"
            val conn = (URL("$baseUrl/api/chat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8_000
                readTimeout = 45_000
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                if (BuildConfig.STARK_API_KEY.isNotBlank()) {
                    setRequestProperty("X-Stark-Api-Key", BuildConfig.STARK_API_KEY)
                }
            }

            DataOutputStream(conn.outputStream).use { out ->
                fun writeField(name: String, value: String) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    out.write(value.toByteArray(Charsets.UTF_8))
                    out.writeBytes("\r\n")
                }

                writeField("prompt", prompt)
                if (paperText.isNotBlank()) writeField("paper_text", paperText)
                if (paperTitle.isNotBlank()) writeField("paper_title", paperTitle)
                if (paperUrl.isNotBlank()) writeField("paper_url", paperUrl)

                attachments.forEach { att ->
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes(
                        "Content-Disposition: form-data; name=\"files\"; filename=\"${att.fileName}\"\r\n",
                    )
                    out.writeBytes("Content-Type: ${att.mimeType.ifBlank { "application/octet-stream" }}\r\n\r\n")
                    out.write(att.bytes)
                    out.writeBytes("\r\n")
                }
                out.writeBytes("--$boundary--\r\n")
                out.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                error("Backend HTTP $code: ${body.take(200)}")
            }

            val root = JSONObject(body)
            val routeObj = root.optJSONObject("route")
            val cleaningObj = root.optJSONObject("cleaning")
            val cleaningSummary = if (cleaningObj != null && cleaningObj.optBoolean("performed", false)) {
                "Quality ${cleaningObj.optDouble("quality_score", 100.0)}/100 · " +
                    "${cleaningObj.optInt("missing_values_before", 0)} missing fixed · " +
                    "${cleaningObj.optInt("duplicates_removed", 0)} dups removed"
            } else {
                null
            }

            val stepsArr = root.optJSONArray("workflow_steps") ?: JSONArray()
            val parsedSteps = (0 until stepsArr.length()).mapNotNull { idx ->
                val obj = stepsArr.optJSONObject(idx) ?: return@mapNotNull null
                WorkflowNodeState(
                    id = obj.optString("id"),
                    stepNumber = obj.optInt("step_number", idx + 1),
                    title = obj.optString("title"),
                    subtitle = obj.optString("subtitle"),
                    status = obj.optString("status", "completed"),
                    detail = obj.optString("detail"),
                    durationMs = obj.optInt("duration_ms", 0),
                )
            }

            BackendChatResponse(
                runId = root.optString("run_id"),
                answer = root.optString("answer"),
                modelUsed = root.optString("model_used", "STARK Docker API"),
                routeLabel = routeObj?.optString("category_label").orEmpty(),
                cleaningSummary = cleaningSummary,
                workflowSteps = parsedSteps,
            )
        }
    }

    suspend fun generateDocument(
        title: String,
        markdown: String,
        format: String = "docx",
        author: String = "STARK BioGen",
    ): GeneratedDocumentResult? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("${baseUrl.trimEnd('/')}/api/documents/generate")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (BuildConfig.STARK_API_KEY.isNotBlank()) {
                    setRequestProperty("X-Stark-Api-Key", BuildConfig.STARK_API_KEY)
                }
            }
            val payload = JSONObject()
                .put("title", title)
                .put("markdown", markdown)
                .put("format", format)
                .put("author", author)
                .toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return@runCatching null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            val dlPath = obj.optString("download_url")
            GeneratedDocumentResult(
                filename = obj.optString("filename"),
                format = obj.optString("format", format),
                sizeBytes = obj.optLong("size_bytes", 0L),
                downloadUrl = if (dlPath.startsWith("http")) dlPath else "${baseUrl.trimEnd('/')}$dlPath",
                source = "backend",
            )
        }.getOrNull()
    }

    suspend fun downloadDocumentBytes(downloadUrl: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 20_000
                if (BuildConfig.STARK_API_KEY.isNotBlank()) {
                    setRequestProperty("X-Stark-Api-Key", BuildConfig.STARK_API_KEY)
                }
            }
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.use { it.readBytes() }
        }.getOrNull()
    }

    suspend fun listDocuments(): List<GeneratedDocumentResult> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("${baseUrl.trimEnd('/')}/api/documents/list").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3_000
                readTimeout = 6_000
            }
            if (conn.responseCode !in 200..299) return@runCatching emptyList()
            val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val arr = obj.optJSONArray("documents") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val d = arr.optJSONObject(i) ?: return@mapNotNull null
                val dl = d.optString("download_url")
                GeneratedDocumentResult(
                    filename = d.optString("filename"),
                    format = d.optString("format"),
                    sizeBytes = d.optLong("size_bytes", 0L),
                    downloadUrl = if (dl.startsWith("http")) dl else "${baseUrl.trimEnd('/')}$dl",
                    source = "backend",
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getRamSnapshot(): RamTelemetryDto? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("${baseUrl.trimEnd('/')}/api/system/ram").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2_000
                readTimeout = 3_000
            }
            if (conn.responseCode !in 200..299) return@runCatching null
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val ram = root.optJSONObject("ram") ?: root
            val cache = root.optJSONObject("cache")
            RamTelemetryDto(
                systemTotalMb = ram.optDouble("system_total_mb", 0.0),
                systemAvailableMb = ram.optDouble("system_available_mb", 0.0),
                systemUsedPct = ram.optDouble("system_used_pct", 0.0),
                processRssMb = ram.optDouble("process_rss_mb", 0.0),
                pressure = ram.optString("pressure", "LOW"),
                cacheItems = cache?.optInt("items", 0) ?: 0,
                cacheUsedMb = cache?.optDouble("used_mb", 0.0) ?: 0.0,
                cacheBudgetMb = cache?.optDouble("budget_mb", 256.0) ?: 256.0,
            )
        }.getOrNull()
    }

    suspend fun optimizeRam(clearCache: Boolean = true): RamOptimizeDto? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("${baseUrl.trimEnd('/')}/api/system/ram/optimize?clear_cache=$clearCache").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3_000
                readTimeout = 8_000
                doOutput = true
            }
            conn.outputStream.use { it.write(ByteArray(0)) }
            if (conn.responseCode !in 200..299) return@runCatching null
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val ram = root.optJSONObject("ram_status") ?: JSONObject()
            val cache = root.optJSONObject("cache_status") ?: JSONObject()
            RamOptimizeDto(
                evictedCacheItems = root.optInt("evicted_cache_items", 0),
                removedSpillFiles = root.optInt("removed_spill_files", 0),
                rssBeforeMb = root.optDouble("rss_before_mb", 0.0),
                rssAfterMb = root.optDouble("rss_after_mb", 0.0),
                rssFreedMb = root.optDouble("rss_freed_mb", 0.0),
                telemetry = RamTelemetryDto(
                    systemTotalMb = ram.optDouble("system_total_mb", 0.0),
                    systemAvailableMb = ram.optDouble("system_available_mb", 0.0),
                    systemUsedPct = ram.optDouble("system_used_pct", 0.0),
                    processRssMb = ram.optDouble("process_rss_mb", 0.0),
                    pressure = ram.optString("pressure", "LOW"),
                    cacheItems = cache.optInt("items", 0),
                    cacheUsedMb = cache.optDouble("used_mb", 0.0),
                    cacheBudgetMb = cache.optDouble("budget_mb", 256.0),
                ),
            )
        }.getOrNull()
    }
}
