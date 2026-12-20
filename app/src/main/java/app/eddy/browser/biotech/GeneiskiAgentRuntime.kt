package app.eddy.browser.biotech

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Observed performance telemetry, not neural fine tuning. No raw prompts or results are stored here. */
private class RouteMemory(context: Context): SQLiteOpenHelper(context, "geneiski_routes.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE route_stats(signature TEXT NOT NULL, route TEXT NOT NULL, successes INTEGER NOT NULL DEFAULT 0, failures INTEGER NOT NULL DEFAULT 0, total_ms INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(signature,route))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    private fun signature(prompt: String): String {
        val s = prompt.lowercase().replace(Regex("\\d+"), "#").replace(Regex("\\s+"), " ").trim()
        return MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    fun record(prompt: String, route: String, success: Boolean, ms: Long) {
        val id = signature(prompt)
        writableDatabase.beginTransaction()
        try {
            writableDatabase.insertWithOnConflict("route_stats", null, ContentValues().apply { put("signature",id); put("route",route) }, SQLiteDatabase.CONFLICT_IGNORE)
            writableDatabase.execSQL("UPDATE route_stats SET successes=successes+?,failures=failures+?,total_ms=total_ms+? WHERE signature=? AND route=?", arrayOf<Any>(if(success) 1 else 0,if(success) 0 else 1,ms,id,route))
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
    }
    fun estimateMs(prompt: String, route: String): Long = readableDatabase.rawQuery("SELECT total_ms,successes+failures FROM route_stats WHERE signature=? AND route=?",arrayOf(signature(prompt),route)).use { if(it.moveToFirst() && it.getLong(1)>0) it.getLong(0)/it.getLong(1) else Long.MAX_VALUE }
    fun failures(prompt: String, route: String): Int = readableDatabase.rawQuery("SELECT failures FROM route_stats WHERE signature=? AND route=?",arrayOf(signature(prompt), route)).use { if(it.moveToFirst()) it.getInt(0) else 0 }
}

object GeneiskiAgentRuntime {
    const val MAX_FILE_BYTES = 256L * 1024 * 1024
    const val SMALL_FILE_BYTES = 2 * 1024 * 1024
    const val MAX_ATTACHMENTS = 4

    /** Safe streaming import: private run-specific paths, free disk reserve, no raw upload. */
    fun stage(context: Context, uri: android.net.Uri, name: String, mime: String): AttachedDataset {
        val root = File(context.filesDir, "geneiski_inputs").apply { mkdirs() }
        val safe = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(100).ifBlank { "dataset" }
        val file = File(root, "${UUID.randomUUID()}_$safe")
        val used = root.listFiles()?.sumOf { if(it.isFile) it.length() else 0L } ?: 0L
        val maxSize = minOf(MAX_FILE_BYTES, (root.usableSpace - 64L*1024*1024).coerceAtLeast(0), (512L*1024*1024-used).coerceAtLeast(0))
        try {
            var count = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64*1024)
                    while (true) { val n = input.read(buffer); if (n < 0) break; count += n; require(count <= maxSize) { "Input exceeds 256 MiB file / 512 MiB workspace or free-disk limit" }; out.write(buffer,0,n) }
                }
            } ?: error("Cannot open file")
            require(count > 0) { "Empty input" }
            val ram = OnDeviceRamAndDataManager.chooseLoadingStrategy(count,context)
            val bytes = if (count <= SMALL_FILE_BYTES && ram.strategy == "in_memory_optimized") file.readBytes() else ByteArray(0)
            return AttachedDataset(fileName=name, mimeType=mime, bytes=bytes, localPath=file.absolutePath)
        } catch (e: Exception) { file.delete(); throw e }
    }

    internal fun materialize(context: Context, att: AttachedDataset): File {
        att.localPath?.let { return File(it) }
        require(att.bytes.size <= SMALL_FILE_BYTES) { "Unstaged input too large" }
        val safe = att.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(100)
        return File(File(context.filesDir,"geneiski_inputs").apply { mkdirs() }, "${UUID.randomUUID()}_$safe").apply { writeBytes(att.bytes) }
    }

    // External explanations receive aggregate numeric fields, not raw files, names, or memory.
    private fun numericReport(reports: List<JSONObject>): String {
        val allowed = setOf("rows","column_count","n_numeric","missing","non_numeric","mean","sample_sd","minimum","maximum",
            "records","total_bases","total_nucleotides","bases","reads","mean_phred","q30_pct","gc_pct","gc_pct_canonical",
            "ambiguous_bases","min_length","max_length","min_len","max_len","atom_records","heteroatom_records","models","unique_chain_residue_ids")
        fun safe(src: JSONObject): JSONObject = JSONObject().apply {
            allowed.forEach { key -> val v = src.opt(key); if (v is Number && v.toDouble().isFinite()) put(key,v) }
        }
        val dst = org.json.JSONArray()
        reports.take(4).forEach { r ->
            val obs = r.optJSONObject("observations") ?: JSONObject()
            val aggregates = safe(obs)
            obs.optJSONArray("columns")?.let { src ->
                val cols = org.json.JSONArray()
                for (i in 0 until minOf(src.length(),12)) {
                    val row = src.optJSONObject(i) ?: continue
                    cols.put(safe(row).put("column_index", i+1))
                }
                aggregates.put("columns",cols)
            }
            dst.put(JSONObject().put("task",r.optString("task")).put("observations",aggregates))
        }
        return dst.toString()
    }

    suspend fun run(context: Context, prompt: String, attachments: List<AttachedDataset>, projectId: String?, paperText: String, paperTitle: String, paperUrl: String, localOnly: Boolean, memoryContext: String = "", onStageUpdate: suspend (String,Int)->Unit): ChatApiResult = withContext(Dispatchers.IO) {
        val run = UUID.randomUUID().toString()
        val steps = mutableListOf<WorkflowStepUi>()
        val artifacts = mutableListOf<String>()
        val reports = mutableListOf<JSONObject>()
        val connector = GeneiskiConnections(context)
        val canModel = !localOnly && connector.enabled
        var decision = LocalFirstRouting.choose(prompt, attachments.map { it.fileName }, canModel)
        if (prompt.trim().lowercase() in setOf("/skills","/tools","/registry")) {
            val counts = runCatching {
                val idx = context.assets.open("biogen/skills-index.json").bufferedReader().use { JSONObject(it.readText()) }
                val toolRegistry = context.assets.open("biogen/local-tool-registry.json").bufferedReader().use { JSONObject(it.readText()) }
                val arr=toolRegistry.getJSONArray("tools")
                val names=(0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
                "Local executable tools: " + names.joinToString(", ") + ". Catalog entries: " + idx.getJSONArray("skills").length() + " (metadata, not all runnable)."
            }.getOrDefault("Tool inventory unavailable.")
            return@withContext ChatApiResult(run,counts,"None","Local registry",null,emptyList(),emptyList(),completed=true)
        }
        if (decision.reason == "ambiguous_attachment_request" && canModel && attachments.size == 1) {
            val name=attachments.single().fileName
            val expected=GeneiskiPythonRuntime.taskFor(name)
            if (expected != null) {
                val registry = context.assets.open("biogen/local-tool-registry.json").bufferedReader().use { JSONObject(it.readText()) }
                val choices=registry.getJSONArray("tools")
                val compatible=(0 until choices.length()).map { choices.getJSONObject(it) }.filter {
                    it.optString("id")==expected && it.optString("execution")=="local"
                }.associate { it.getString("id") to it.getString("description") }
                if (compatible.isNotEmpty()) {
                    onStageUpdate("SELECT_REGISTERED_TOOL",9)
                    val selected = try { connector.chooseRegisteredTool(prompt,compatible) }
                        catch(e: CancellationException) { throw e }
                        catch(_ : Exception) { null }
                    if (selected == expected) decision = LocalFirstRouting.Decision("local","model_selected_registered_tool")
                }
            }
        }
        fun blocked(message: String) = ChatApiResult(run,message,"None","Routing",null,emptyList(),emptyList(),completed=false)
        when (decision.mode) {
            "needs_input" -> return@withContext blocked("No task was run: " + decision.reason + ". Select a registered tool or attach a matching file.")
            "needs_runtime" -> return@withContext blocked("Requested workflow is not a registered local QC task. No analysis or external request was run.")
            "guided" -> return@withContext blocked("Use the Inspect & plan button above the composer to review the table structure and study design before running.")
            "memory" -> return@withContext if (memoryContext.isBlank()) blocked("No relevant local project memory found.")
                else ChatApiResult(run,memoryContext.take(1600),"SQLite","Local result retrieval",null,emptyList(),emptyList(),completed=true)
            "cloud" -> {
                onStageUpdate("MODEL_SYNTHESIS",85)
                return@withContext try {
                    val (answer,model) = connector.synthesize(prompt,"","")
                    ChatApiResult(run,answer,model,"External model",null,emptyList(),emptyList(),completed=true)
                } catch(e: CancellationException) { throw e }
                catch(_ : Exception) { blocked("External model unavailable. No local analysis was performed.") }
            }
        }
        val calculation = decision.expression
        val eligible = if (calculation == null) attachments.filter { GeneiskiPythonRuntime.taskFor(it.fileName) != null } else emptyList()
        if (calculation == null && eligible.size != attachments.size)
            return@withContext blocked("This format is not registered for on-device analysis.")
        val remoteInterpret = decision.mode == "hybrid"
        onStageUpdate("ROUTING", 12)
        steps += WorkflowStepUi("route",1,"Route and inspect","Local registry + skill retrieval","completed",
            "${eligible.size} executable file(s); ${attachments.size-eligible.size} non-CPython file(s). Reference matches are advisory.")
        val memory = RouteMemory(context)
        try {
            val requests = mutableListOf<Pair<String,JSONObject>>()
            if (calculation != null) requests += "calculate" to JSONObject().put("task","calculate").put("expression",calculation)
            for (att in eligible) {
                val task = GeneiskiPythonRuntime.taskFor(att.fileName)!!
                val f = materialize(context,att)
                requests += task to JSONObject().put("task",task).put("path",f.absolutePath).put("name",att.fileName)
            }
            for ((i, item) in requests.sortedBy { memory.estimateMs(prompt,it.first) }.withIndex()) {
                val (route,request) = item
                onStageUpdate("PYTHON · $route", 20 + (55*i/requests.size.coerceAtLeast(1)))
                val prior = memory.failures(prompt,route)
                val start = System.currentTimeMillis()
                // Repeated failures do not trigger blind retries. Still allow a new explicitly submitted request.
                val ram = OnDeviceRamAndDataManager.getRamSnapshot(context)
                val res = if (ram.pressure == "CRITICAL" || (ram.systemAvailableMb in 0.01..96.0)) GeneiskiPythonRuntime.failure("Insufficient free RAM; close other apps or use laptop/Galaxy") else GeneiskiPythonRuntime.execute(context,request)
                val success = res.optString("status") == "completed"
                memory.record(prompt,route,success,System.currentTimeMillis()-start)
                reports += res
                val out = File(File(context.filesDir,"stark_artifacts").apply { mkdirs() },"${run}_${i}_${route}.json")
                out.writeText(res.toString(2)); artifacts += out.absolutePath
                steps += WorkflowStepUi("py_$i", steps.size+1, route.replace('_',' '), "Real on-device CPython",
                    if(success) "completed" else "failed", if(success) "Verified runtime report; previous failures: $prior" else res.optString("error"), res.optInt("duration_ms"))
            }
            if (reports.isNotEmpty()) {
                val summary = reports.joinToString("\n\n") { r ->
                    val obs = r.optJSONObject("observations")
                    val compact = obs?.let { JSONObject(it.toString()).apply {
                        val cols=optJSONArray("columns"); if(cols!=null && cols.length()>12) { val a=org.json.JSONArray(); for(i in 0 until 12) a.put(cols.get(i)); put("columns",a); put("column_excerpt","Full columns are in JSON artifact") }
                    }}?.toString(2)
                    "### ${r.optString("task")} — ${r.optString("status")}\nRuntime: ${r.optString("runtime")} ${r.optString("python")}\nInput: ${r.optString("input_name","expression")}\n" +
                        (compact?.let { "```json\n$it\n```" } ?: r.optString("error"))
                }
                val failed = reports.any { it.optString("status") != "completed" }
                val remaining = attachments.filterNot { it in eligible }
                val limitations = if(remaining.isNotEmpty()) "\n\nNot analyzed by CPython: ${remaining.joinToString { it.fileName }}. Use an eligible registered workflow or laptop/Galaxy." else ""
                val combined = summary
                val answer = if (remoteInterpret && !failed) {
                    onStageUpdate("MODEL_SYNTHESIS",85)
                    try { val (a,m) = connector.synthesize(prompt,numericReport(reports),""); steps += WorkflowStepUi("model",steps.size+1,"Synthesis","Bounded report only","completed",m); a+"\n\n---\n"+combined }
                    catch(e: CancellationException) { throw e }
                    catch(e: Exception) { combined+"\n\nModel unavailable: ${e.message?.take(180)}" }
                } else combined
                return@withContext ChatApiResult(run,answer+limitations,"CPython", "Local deterministic execution",null,steps,emptyList(),generatedArtifactPaths=artifacts,completed=!failed && remaining.isEmpty())
            }
            blocked("No registered local task completed.")
        } finally { memory.close() }
    }
}
