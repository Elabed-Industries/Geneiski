package app.eddy.browser.biotech

import android.app.ActivityManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.round

data class RamSnapshot(
    val systemTotalMb: Double,
    val systemAvailableMb: Double,
    val systemUsedPct: Double,
    val processRssMb: Double,
    val jvmHeapUsedMb: Double,
    val jvmHeapMaxMb: Double,
    val pressure: String, // LOW | MODERATE | HIGH | CRITICAL
    val cacheItems: Int,
    val cacheUsedMb: Double,
    val cacheBudgetMb: Double,
    val source: String = "android_device",
)

data class LoadingPlan(
    val strategy: String, // in_memory_optimized | chunked_streaming | sqlite_disk_spill
    val fileSizeMb: Double,
    val recommendedChunkSize: Int,
    val reason: String,
    val ramPressure: String,
)

data class SmartIngestReport(
    val fileName: String,
    val plan: LoadingPlan,
    val rows: Int,
    val columns: Int,
    val beforeMemoryMb: Double,
    val afterMemoryMb: Double,
    val savedMemoryMb: Double,
    val reductionPct: Double,
    val compressedColumnTypes: Map<String, String>,
    val spillDbPath: String? = null,
    val ramAfter: RamSnapshot,
) {
    val summaryLine: String
        get() = "${plan.strategy} · $rows×$columns · ${reductionPct}% RAM saved (${beforeMemoryMb}MB → ${afterMemoryMb}MB)"
}

data class RamOptimizationResult(
    val evictedCacheItems: Int,
    val removedSpillFiles: Int,
    val rssBeforeMb: Double,
    val rssAfterMb: Double,
    val rssFreedMb: Double,
    val heapFreedMb: Double,
    val ramStatus: RamSnapshot,
)

/**
 * Pure-Android port of STARK BioGen's RAM Optimizer & Intelligent Data-Handling Manager:
 * - Reads Android ActivityManager + JVM Heap + `/proc/self/status` VmRSS telemetry.
 * - Evaluates numeric bit-width compaction (Int8/Int16/Int32/Float32) and categorical
 *   dictionary encoding to quantify RAM reduction on CSV datasets.
 * - Routes oversized datasets or CRITICAL RAM pressure to chunked streaming or SQLite WAL spill.
 * - Maintains a byte-bounded, TTL-aware LRU cache for cleaned tabular payloads.
 */
object OnDeviceRamAndDataManager {

    private const val CACHE_BUDGET_BYTES = 32L * 1024L * 1024L // 32 MB mobile budget
    private const val CACHE_TTL_MS = 30L * 60L * 1000L

    private data class CacheEntry(
        val value: String,
        val sizeBytes: Long,
        val timestampMs: Long,
    )

    private val lock = Any()
    private val cache = LinkedHashMap<String, CacheEntry>(16, 0.75f, true)
    private var currentCacheBytes: Long = 0L

    fun getRamSnapshot(context: Context? = null): RamSnapshot {
        val rt = Runtime.getRuntime()
        val heapMaxMb = rt.maxMemory() / (1024.0 * 1024.0)
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L) / (1024.0 * 1024.0)

        var sysTotalMb = 0.0
        var sysAvailMb = 0.0
        var lowMemoryFlag = false

        if (context != null) {
            runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (am != null) {
                    val mi = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(mi)
                    sysTotalMb = mi.totalMem / (1024.0 * 1024.0)
                    sysAvailMb = mi.availMem / (1024.0 * 1024.0)
                    lowMemoryFlag = mi.lowMemory
                }
            }
        }
        if (sysTotalMb <= 0.0) {
            val memInfo = readProcMemInfoMb()
            sysTotalMb = memInfo.first
            sysAvailMb = memInfo.second
        }
        val processRssMb = readProcessRssMb().let { if (it > 0.0) it else heapUsedMb }

        val usedPct = if (sysTotalMb > 0.0) {
            round1(((sysTotalMb - sysAvailMb) / sysTotalMb) * 100.0).coerceIn(0.0, 100.0)
        } else {
            round1((heapUsedMb / max(1.0, heapMaxMb)) * 100.0)
        }

        val heapRatio = heapUsedMb / max(1.0, heapMaxMb)
        val pressure = when {
            lowMemoryFlag || usedPct >= 88.0 || heapRatio >= 0.88 || (sysAvailMb in 1.0..384.0) -> "CRITICAL"
            usedPct >= 75.0 || heapRatio >= 0.72 || (sysAvailMb in 1.0..768.0) -> "HIGH"
            usedPct >= 60.0 || heapRatio >= 0.55 -> "MODERATE"
            else -> "LOW"
        }

        val (cItems, cBytes) = synchronized(lock) {
            evictExpiredLocked(System.currentTimeMillis())
            cache.size to currentCacheBytes
        }

        return RamSnapshot(
            systemTotalMb = round1(sysTotalMb),
            systemAvailableMb = round1(sysAvailMb),
            systemUsedPct = usedPct,
            processRssMb = round2(processRssMb),
            jvmHeapUsedMb = round2(heapUsedMb),
            jvmHeapMaxMb = round1(heapMaxMb),
            pressure = pressure,
            cacheItems = cItems,
            cacheUsedMb = round3(cBytes / (1024.0 * 1024.0)),
            cacheBudgetMb = round1(CACHE_BUDGET_BYTES / (1024.0 * 1024.0)),
            source = if (context != null) "android_device" else "jvm_runtime",
        )
    }

    fun chooseLoadingStrategy(fileSizeBytes: Long, context: Context? = null): LoadingPlan {
        val ram = getRamSnapshot(context)
        return chooseLoadingStrategyForSnapshot(fileSizeBytes, ram)
    }

    fun chooseLoadingStrategyForSnapshot(fileSizeBytes: Long, ram: RamSnapshot): LoadingPlan {
        val sizeMb = round3(fileSizeBytes / (1024.0 * 1024.0))
        val availMb = if (ram.systemAvailableMb > 0.0) ram.systemAvailableMb else 1024.0
        val estExpandedMb = sizeMb * 3.5

        return when {
            ram.pressure == "CRITICAL" || sizeMb >= 64.0 || estExpandedMb > (availMb * 0.35) -> LoadingPlan(
                strategy = "sqlite_disk_spill",
                fileSizeMb = sizeMb,
                recommendedChunkSize = 2_500,
                reason = "Large payload (${sizeMb} MB) or ${ram.pressure} RAM pressure; spilling to SQLite WAL on disk for constant RAM.",
                ramPressure = ram.pressure,
            )
            ram.pressure in setOf("HIGH", "MODERATE") || sizeMb >= 8.0 -> {
                val chunk = if (ram.pressure == "HIGH") 2_000 else 5_000
                LoadingPlan(
                    strategy = "chunked_streaming",
                    fileSizeMb = sizeMb,
                    recommendedChunkSize = chunk,
                    reason = "Medium payload (${sizeMb} MB, ${ram.pressure} pressure); streaming in $chunk-row compacted batches.",
                    ramPressure = ram.pressure,
                )
            }
            else -> LoadingPlan(
                strategy = "in_memory_optimized",
                fileSizeMb = sizeMb,
                recommendedChunkSize = 0,
                reason = "Compact payload (${sizeMb} MB, ${ram.pressure} pressure); in-memory with dtype downcasting & categorical compression.",
                ramPressure = ram.pressure,
            )
        }
    }

    fun smartInspectCsv(
        rawText: String,
        fileName: String = "dataset.csv",
        context: Context? = null,
    ): SmartIngestReport {
        val rawBytes = rawText.toByteArray(Charsets.UTF_8)
        val plan = chooseLoadingStrategy(rawBytes.size.toLong(), context)

        val nonBlank = rawText.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
        if (nonBlank.isEmpty()) {
            return SmartIngestReport(
                fileName = fileName,
                plan = plan,
                rows = 0,
                columns = 0,
                beforeMemoryMb = 0.0,
                afterMemoryMb = 0.0,
                savedMemoryMb = 0.0,
                reductionPct = 0.0,
                compressedColumnTypes = emptyMap(),
                ramAfter = getRamSnapshot(context),
            )
        }

        val delimiter = if (nonBlank.first().count { it == '\t' } > nonBlank.first().count { it == ',' }) '\t' else ','
        val headers = nonBlank.first().split(delimiter).mapIndexed { i, h -> h.trim().ifBlank { "col_${i + 1}" } }
        val dataLines = nonBlank.drop(1)
        val nRows = dataLines.size
        val nCols = headers.size

        // Estimate naive uncompacted memory footprint (64-bit numeric or UTF-16 String object overhead)
        // vs compacted columnar types (int8/int16/int32/float32/category dictionary)
        var beforeBytes = 0L
        var afterBytes = 0L
        val colTypes = linkedMapOf<String, String>()

        val colValues = Array(nCols) { ArrayList<String>(minOf(nRows, 25_000)) }
        for (line in dataLines) {
            val cells = line.split(delimiter)
            for (c in 0 until nCols) {
                colValues[c].add(cells.getOrElse(c) { "" }.trim())
            }
        }

        for (c in 0 until nCols) {
            val vals = colValues[c]
            val nonMissing = vals.filter { it.isNotBlank() && it.lowercase(Locale.US) !in setOf("na", "n/a", "null", "nan") }
            val avgStrLen = if (nonMissing.isEmpty()) 4.0 else nonMissing.sumOf { it.length } / nonMissing.size.toDouble()
            val intVals = nonMissing.mapNotNull { it.toLongOrNull() }
            val floatVals = nonMissing.mapNotNull { it.toDoubleOrNull() }

            when {
                nonMissing.isNotEmpty() && intVals.size == nonMissing.size -> {
                    beforeBytes += nRows * 8L // int64 baseline
                    val minV = intVals.minOrNull() ?: 0L
                    val maxV = intVals.maxOrNull() ?: 0L
                    val (typeName, width) = when {
                        minV in Byte.MIN_VALUE..Byte.MAX_VALUE -> "int8" to 1L
                        minV in Short.MIN_VALUE..Short.MAX_VALUE -> "int16" to 2L
                        minV in Int.MIN_VALUE..Int.MAX_VALUE -> "int32" to 4L
                        else -> "int64" to 8L
                    }
                    afterBytes += nRows * width
                    colTypes[headers[c]] = typeName
                }
                nonMissing.isNotEmpty() && floatVals.size.toDouble() / nonMissing.size >= 0.85 -> {
                    beforeBytes += nRows * 8L // float64 baseline
                    afterBytes += nRows * 4L // float32 downcast
                    colTypes[headers[c]] = "float32"
                }
                else -> {
                    // Naive JVM object string footprint (~40 bytes header + 2 * chars)
                    beforeBytes += (nRows * (40.0 + avgStrLen * 2.0)).toLong()
                    val uniq = nonMissing.toHashSet()
                    if (nRows > 0 && uniq.isNotEmpty() && uniq.size.toDouble() / nRows <= 0.5) {
                        val codeWidth = if (uniq.size <= 250) 1L else 2L
                        val dictCost = uniq.sumOf { 40L + it.length * 2L }
                        afterBytes += nRows * codeWidth + dictCost
                        colTypes[headers[c]] = "category(${uniq.size})"
                    } else {
                        afterBytes += (nRows * (40.0 + avgStrLen * 2.0)).toLong()
                        colTypes[headers[c]] = "string"
                    }
                }
            }
        }

        val savedBytes = max(0L, beforeBytes - afterBytes)
        val reductionPct = if (beforeBytes > 0) round1((savedBytes.toDouble() / beforeBytes) * 100.0) else 0.0

        var spillPath: String? = null
        if (plan.strategy == "sqlite_disk_spill" && context != null) {
            spillPath = runCatching {
                spillCsvToSqliteWal(context, fileName, headers, dataLines, delimiter)
            }.getOrNull()
        } else if (plan.strategy == "in_memory_optimized") {
            putCache(fileName, rawText.take(262_144))
        }

        return SmartIngestReport(
            fileName = fileName,
            plan = plan,
            rows = nRows,
            columns = nCols,
            beforeMemoryMb = round4(beforeBytes / (1024.0 * 1024.0)),
            afterMemoryMb = round4(afterBytes / (1024.0 * 1024.0)),
            savedMemoryMb = round4(savedBytes / (1024.0 * 1024.0)),
            reductionPct = reductionPct,
            compressedColumnTypes = colTypes,
            spillDbPath = spillPath,
            ramAfter = getRamSnapshot(context),
        )
    }

    private fun spillCsvToSqliteWal(
        context: Context,
        fileName: String,
        headers: List<String>,
        dataLines: List<String>,
        delimiter: Char,
    ): String {
        val spillDir = File(context.cacheDir, "stark_biogen_spill").apply { mkdirs() }
        val dbFile = File(spillDir, "spill_${System.currentTimeMillis()}.db")
        val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            db.enableWriteAheadLogging()
            val safeCols = headers.mapIndexed { idx, h ->
                val clean = h.replace(Regex("[^A-Za-z0-9_]"), "_").trim('_').ifBlank { "col_$idx" }
                "\"$clean\" TEXT"
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS dataset (${safeCols.joinToString(", ")})")
            val placeholders = headers.joinToString(",") { "?" }
            val stmt = db.compileStatement("INSERT INTO dataset VALUES ($placeholders)")
            db.beginTransaction()
            try {
                for (line in dataLines) {
                    val cells = line.split(delimiter)
                    stmt.clearBindings()
                    for (c in headers.indices) {
                        stmt.bindString(c + 1, cells.getOrElse(c) { "" }.trim())
                    }
                    stmt.executeInsert()
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.close()
        }
        return dbFile.absolutePath
    }

    fun putCache(key: String, value: String) {
        val bytes = value.length.toLong() * 2L
        val now = System.currentTimeMillis()
        synchronized(lock) {
            cache.remove(key)?.let { old -> currentCacheBytes -= old.sizeBytes }
            evictExpiredLocked(now)
            while (cache.isNotEmpty() && currentCacheBytes + bytes > CACHE_BUDGET_BYTES) {
                val eldestKey = cache.entries.first().key
                val removed = cache.remove(eldestKey)
                if (removed != null) currentCacheBytes -= removed.sizeBytes
            }
            if (bytes <= CACHE_BUDGET_BYTES) {
                cache[key] = CacheEntry(value, bytes, now)
                currentCacheBytes += bytes
            }
        }
    }

    fun getCache(key: String): String? {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val entry = cache[key] ?: return null
            if (now - entry.timestampMs > CACHE_TTL_MS) {
                cache.remove(key)
                currentCacheBytes -= entry.sizeBytes
                return null
            }
            return entry.value
        }
    }

    fun optimizeRamNow(context: Context? = null, clearCache: Boolean = true): RamOptimizationResult {
        val before = getRamSnapshot(context)
        val evicted = if (clearCache) {
            synchronized(lock) {
                val count = cache.size
                cache.clear()
                currentCacheBytes = 0L
                count
            }
        } else 0

        var removedSpill = 0
        if (context != null) {
            val spillDir = File(context.cacheDir, "stark_biogen_spill")
            if (spillDir.exists()) {
                spillDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("spill_") && runCatching { f.delete() }.getOrDefault(false)) {
                        removedSpill++
                    }
                }
            }
        }

        System.gc()
        System.runFinalization()
        val after = getRamSnapshot(context)
        return RamOptimizationResult(
            evictedCacheItems = evicted,
            removedSpillFiles = removedSpill,
            rssBeforeMb = before.processRssMb,
            rssAfterMb = after.processRssMb,
            rssFreedMb = round2(max(0.0, before.processRssMb - after.processRssMb)),
            heapFreedMb = round2(max(0.0, before.jvmHeapUsedMb - after.jvmHeapUsedMb)),
            ramStatus = after,
        )
    }

    private fun evictExpiredLocked(nowMs: Long) {
        val it = cache.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowMs - entry.value.timestampMs > CACHE_TTL_MS) {
                currentCacheBytes -= entry.value.sizeBytes
                it.remove()
            }
        }
    }

    private fun readProcMemInfoMb(): Pair<Double, Double> {
        var totalKb = 0L
        var availKb = 0L
        var freeKb = 0L
        runCatching {
            val f = File("/proc/meminfo")
            if (!f.exists()) return 0.0 to 0.0
            f.forEachLine { line ->
                when {
                    line.startsWith("MemTotal:") -> totalKb = line.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() ?: 0L
                    line.startsWith("MemAvailable:") -> availKb = line.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() ?: 0L
                    line.startsWith("MemFree:") -> freeKb = line.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() ?: 0L
                }
            }
        }
        val effectiveAvail = if (availKb > 0L) availKb else freeKb
        return (totalKb / 1024.0) to (effectiveAvail / 1024.0)
    }

    private fun readProcessRssMb(): Double {
        return runCatching {
            val f = File("/proc/self/status")
            if (!f.exists()) return 0.0
            var rssKb = 0L
            f.forEachLine { line ->
                if (line.startsWith("VmRSS:")) {
                    rssKb = line.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() ?: 0L
                }
            }
            rssKb / 1024.0
        }.getOrDefault(0.0)
    }

    private fun round1(v: Double): Double = round(v * 10.0) / 10.0
    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    private fun round3(v: Double): Double = round(v * 1000.0) / 1000.0
    private fun round4(v: Double): Double = round(v * 10000.0) / 10000.0
}
