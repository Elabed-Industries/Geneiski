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

    private fun materialize(context: Context, att: AttachedDataset): File {
        att.localPath?.let { return File(it) }
        require(att.bytes.size <= SMALL_FILE_BYTES) { "Unstaged input too large" }
        val safe = att.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(100)
        return File(File(context.filesDir,"geneiski_inputs").apply { mkdirs() }, "${UUID.randomUUID()}_$safe").apply { writeBytes(att.bytes) }
    }

    suspend fun run(context: Context, prompt: String, attachments: List<AttachedDataset>, projectId: String?, paperText: String, paperTitle: String, paperUrl: String, localOnly: Boolean, memoryContext: String = "", onStageUpdate: suspend (String,Int)->Unit): ChatApiResult = withContext(Dispatchers.IO) {
        val run = UUID.randomUUID().toString()
        val steps = mutableListOf<WorkflowStepUi>()
        val artifacts = mutableListOf<String>()
        val reports = mutableListOf<JSONObject>()
        val connector = GeneiskiConnections(context)
        val catalogContext = runCatching { SkillCatalog { context.assets.open("biogen/skills-index.json").bufferedReader().use { it.readText() } }.context(prompt) }.getOrDefault("")
        var calculation = prompt.trim().let { when { it.startsWith("/python ") -> it.removePrefix("/python "); it.startsWith("/calc ") -> it.removePrefix("/calc "); else -> null } }
        if (calculation == null && attachments.isEmpty() && !localOnly && connector.enabled &&
            Regex("^\\s*(calculate|compute|evaluate)\\b", RegexOption.IGNORE_CASE).containsMatchIn(prompt)) {
            onStageUpdate("PLAN_NUMERIC_ACTION",8)
            calculation = try { connector.planCalculation(prompt) } catch(e: CancellationException) { throw e }
                catch(e: Exception) { return@withContext ChatApiResult(run,"The model could not produce a valid numeric expression. Use /calc with numbers and operators. No computation ran.","None","Needs input",null,emptyList(),emptyList(),completed=false) }
        }
        val eligible = attachments.filter { GeneiskiPythonRuntime.taskFor(it.fileName) != null }
        val inputRequired = attachments.isNotEmpty()
        val remoteInterpret = !localOnly && connector.enabled && (calculation == null) &&
            (eligible.isEmpty() || Regex("\\b(interpret|explain|discuss|summari[sz]e|manuscript)\\b",RegexOption.IGNORE_CASE).containsMatchIn(prompt))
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
                val advanced = !failed && attachments.size == 1 && eligible.size == 1 &&
                    eligible.first().bytes.isNotEmpty() && GeneiskiPythonRuntime.taskFor(eligible.first().fileName) == "tabular_qc" &&
                    Regex("\\b(welch|volcano|kaplan|survival|permanova|manhattan|stouffer|mofa|snf|deconvolution)\\b", RegexOption.IGNORE_CASE).containsMatchIn(prompt)
                val omics = if (advanced) runCatching {
                    UnifiedOmicsRouter.executeWithChart(prompt, eligible.first().bytes.toString(Charsets.UTF_8))
                } else null
                val needsExternal = Regex("\\b(docking|molecular dynamics|deseq2|alignment|assembly|fastqc|variant calling|single-cell|scanpy|gromacs|alphafold)\\b",RegexOption.IGNORE_CASE).containsMatchIn(prompt)
                val pendingNotice = if(needsExternal) "\n\nThe file-level QC above ran; the requested advanced workflow needs its actual tool/runtime (e.g. Galaxy or laptop). No advanced computation has been claimed." else ""
                val combined = summary + pendingNotice + (omics?.getOrNull()?.first?.let { "\n\n### Existing omics engine\n" + it.payload.take(6000) } ?: "")
                if (advanced) steps += WorkflowStepUi("omics",steps.size+1,"Omics analysis","Existing Kotlin engine",if(omics?.isSuccess==true) "completed" else "failed",omics?.exceptionOrNull()?.message.orEmpty())
                val answer = if (remoteInterpret && !failed) {
                    onStageUpdate("MODEL_SYNTHESIS",85)
                    try { val (a,m) = connector.synthesize(prompt,combined,catalogContext + "\n" + memoryContext.take(1200)); steps += WorkflowStepUi("model",steps.size+1,"Synthesis","Bounded report only","completed",m); a+"\n\n---\n"+combined }
                    catch(e: CancellationException) { throw e }
                    catch(e: Exception) { combined+"\n\nModel unavailable: ${e.message?.take(180)}" }
                } else combined
                return@withContext ChatApiResult(run,answer+limitations,"CPython", "Local deterministic execution",null,steps,listOfNotNull(omics?.getOrNull()?.second),generatedArtifactPaths=artifacts,completed=!failed && !needsExternal && remaining.isEmpty() && (!advanced || omics?.isSuccess==true))
            }
            val large = attachments.filter { it.bytes.isEmpty() }
            if(large.isNotEmpty()) return@withContext ChatApiResult(run,"These files were staged on disk, but no registered on-device parser is available: ${large.joinToString { it.fileName }}. Use an appropriate laptop or Galaxy workflow. No analysis was performed.","None","Needs runtime",null,steps,emptyList(),completed=false)
            if(localOnly && !inputRequired) return@withContext ChatApiResult(run,"No executable local task identified. Use /calc, /python with a numerical expression, attach CSV/TSV/FASTA/FASTQ/PDB, or query your local RAG.","None","Local only",null,steps,emptyList(),completed=false)
            StarkUnifiedHub.executeUnifiedWork(prompt, attachments, projectId, paperText, paperTitle, paperUrl, onStageUpdate, context, localOnly, catalogContext + "\n" + memoryContext.take(1200))
        } finally { memory.close() }
    }
}
