package app.eddy.browser.biotech

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.ResultReceiver
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/** Separate app process, not a security boundary for arbitrary code. Only the packaged function registry may run. */
class GeneiskiPythonService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val watchdog = Executors.newSingleThreadScheduledExecutor()
    private val running = AtomicBoolean(false)
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION")
        val receiver = intent?.getParcelableExtra<ResultReceiver>("receiver")
        val input = intent?.getStringExtra("request")
        if (receiver == null || input == null) { stopSelf(startId); return START_NOT_STICKY }
        if (!running.compareAndSet(false, true)) {
            receiver.send(1, Bundle().apply { putString("error", "Scientific worker is busy") })
            return START_NOT_STICKY
        }
        val timer = watchdog.schedule({
            receiver.send(1, Bundle().apply { putString("error", "Local worker exceeded its 40 second limit") })
            Process.killProcess(Process.myPid())
        }, 40, TimeUnit.SECONDS)
        worker.execute {
            try {
                val request = JSONObject(input)
                if (request.has("path")) {
                    val allowed = File(filesDir, "geneiski_inputs").canonicalFile
                    val file = File(request.getString("path")).canonicalFile
                    require(file.path.startsWith(allowed.path + File.separator) && file.isFile) { "Input not staged in workspace" }
                }
                if (!Python.isStarted()) Python.start(AndroidPlatform(this))
                val result = Python.getInstance().getModule("geneiski_science").callAttr("execute_json", input).toString()
                require(result.length <= 450_000) { "Scientific report exceeds IPC limit" }
                receiver.send(0, Bundle().apply { putString("result", result) })
            } catch (e: Exception) {
                receiver.send(1, Bundle().apply { putString("error", e.message?.take(500) ?: "CPython execution failed") })
            } finally {
                timer.cancel(false)
                running.set(false)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        // Cancellation ends the worker only, never the main UI process.
        worker.shutdownNow()
        watchdog.shutdownNow()
        if (running.get()) Process.killProcess(Process.myPid())
        super.onDestroy()
    }
}

object GeneiskiPythonRuntime {
    private val lock = Mutex()
    private val extensions = mapOf("csv" to "tabular_qc", "tsv" to "tabular_qc", "fa" to "fasta_qc", "fasta" to "fasta_qc", "fna" to "fasta_qc", "fastq" to "fastq_qc", "fq" to "fastq_qc", "pdb" to "pdb_qc")
    fun taskFor(name: String): String? = extensions[name.substringAfterLast('.', "").lowercase()]
    suspend fun execute(context: Context, request: JSONObject): JSONObject = lock.withLock {
        val app = context.applicationContext
        try {
            withTimeout(45_000L) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine { cont ->
                        val intent = Intent(app, GeneiskiPythonService::class.java)
                        val receiver = object : ResultReceiver(null) {
                            override fun onReceiveResult(code: Int, data: Bundle?) {
                                val result = if (code == 0) runCatching { JSONObject(data?.getString("result") ?: "") }.getOrElse { failure("Invalid worker result") }
                                else failure(data?.getString("error") ?: "Worker failed")
                                if (cont.isActive) cont.resume(result)
                            }
                        }
                        intent.putExtra("receiver", receiver).putExtra("request", request.toString())
                        cont.invokeOnCancellation { app.stopService(intent) }
                        try { app.startService(intent) } catch (e: Exception) {
                            if (cont.isActive) cont.resume(failure(e.message ?: "Cannot start scientific worker"))
                        }
                    }
                }
            }
        } catch (_: TimeoutCancellationException) { failure("Worker timed out; try a smaller input or laptop") }
    }
    fun failure(message: String) = JSONObject().put("runtime", "CPython").put("status", "failed").put("error", message)
}
