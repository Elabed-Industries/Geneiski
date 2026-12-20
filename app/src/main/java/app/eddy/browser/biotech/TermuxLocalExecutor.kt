package app.eddy.browser.biotech

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local Execution Bridge for Android (Termux RUN_COMMAND + Embedded Sandbox Shell).
 *
 * Inspired by termux-app's RUN_COMMAND intent protocol and NanoClaw's isolated
 * execution model: runs scripts locally on the device via Termux when installed,
 * or falls back seamlessly to the app's private ProcessBuilder shell.
 */
object TermuxLocalExecutor {

    private const val TERMUX_PACKAGE = "com.termux"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
    private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
    private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
    private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
    private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"

    data class ExecResult(
        val command: String,
        val stdout: String,
        val stderr: String,
        val exitCode: Int,
        val mode: String,
    )

    fun isTermuxInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Dispatches a command directly to Termux's RunCommandService on-device.
     */
    fun dispatchToTermux(
        context: Context,
        executablePath: String = "/data/data/com.termux/files/usr/bin/bash",
        args: Array<String>,
        workdir: String = "/data/data/com.termux/files/home",
        background: Boolean = false,
    ): Boolean {
        if (!isTermuxInstalled(context)) return false
        return try {
            val intent = Intent(ACTION_RUN_COMMAND).apply {
                setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
                putExtra(EXTRA_COMMAND_PATH, executablePath)
                putExtra(EXTRA_ARGUMENTS, args)
                putExtra(EXTRA_WORKDIR, workdir)
                putExtra(EXTRA_BACKGROUND, background)
            }
            context.startService(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Executes a shell command locally inside the app's private workspace directory
     * without requiring root or external cloud servers.
     */
    suspend fun executeLocalShell(context: Context, command: String): ExecResult =
        withContext(Dispatchers.IO) {
            val workDir = File(context.filesDir, "stark_local_workspace").apply { mkdirs() }
            try {
                val proc = ProcessBuilder("/system/bin/sh", "-c", command)
                    .directory(workDir)
                    .redirectErrorStream(false)
                    .start()
                val out = proc.inputStream.bufferedReader().readText().take(10000)
                val err = proc.errorStream.bufferedReader().readText().take(4000)
                val code = proc.waitFor()
                ExecResult(
                    command = command,
                    stdout = out,
                    stderr = err,
                    exitCode = code,
                    mode = if (isTermuxInstalled(context)) "termux_ready_local_shell" else "android_local_shell",
                )
            } catch (e: Throwable) {
                ExecResult(
                    command = command,
                    stdout = "",
                    stderr = e.message ?: "Local execution error",
                    exitCode = 1,
                    mode = "android_local_shell",
                )
            }
        }
}
