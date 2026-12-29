package dev.agentx.data.local

import android.content.Context
import android.os.Environment
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Rotating auto-backup worker + 1-tap logins/tokens-only backup into `Download/AgentX/Backups/`.
 */
class AutoBackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val keepCount = prefs.getInt(KEY_KEEP_COUNT, DEFAULT_KEEP).coerceIn(1, 20)
        return runCatching {
            createLoginsBackup(applicationContext, keepCount)
            prefs.edit().putLong(KEY_LAST_RUN_MS, System.currentTimeMillis()).apply()
            Result.success()
        }.getOrElse {
            Log.w(TAG, "Auto-backup failed: ${it.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "AutoBackupWorker"
        private const val WORK_NAME = "agentx_rotating_auto_backup"
        const val PREFS = "agentx_auto_backup"
        const val KEY_ENABLED = "enabled"
        const val KEY_KEEP_COUNT = "keep_count"
        const val KEY_LAST_RUN_MS = "last_run_ms"
        const val DEFAULT_KEEP = 5

        fun backupDir(): File {
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            return File(dl, "AgentX/Backups").apply { mkdirs() }
        }

        fun setScheduled(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply()
            if (enabled) {
                val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS).build()
                wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
        }

        /** Backs up lightweight CLI logins/tokens/settings into a zip and rotates older archives. */
        fun createLoginsBackup(context: Context, keepCount: Int = DEFAULT_KEEP): File {
            val home = LocalEnvironmentManager.getHomeDir(context)
            val dir = backupDir()
            val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val outZip = File(dir, "agentx-logins-$ts.zip")
            val candidates = listOf(
                ".gemini/antigravity-cli/antigravity-oauth-token",
                ".gemini/settings.json",
                ".claude.json",
                ".claude/settings.json",
                ".codex/auth.json",
                ".codex/config.toml",
                ".config/opencode/opencode.json",
                ".agentx_bridge/csrf_token.txt",
                ".agentx_bridge/agy_web.json",
                ".agentx/plans/index.json",
                ".agentx/apphub/apps.json"
            )
            ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                for (rel in candidates) {
                    val f = File(home, rel)
                    if (f.isFile && f.length() < 10 * 1024 * 1024L) {
                        zos.putNextEntry(ZipEntry(rel))
                        f.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                val meta = org.json.JSONObject()
                    .put("activeMode", dev.agentx.data.modes.AgentXModes.active.value.id)
                    .put("bridgePort", dev.agentx.BuildConfig.BRIDGE_PORT)
                    .put("hubPort", dev.agentx.BuildConfig.HUB_PORT)
                    .put("browserMcpPort", dev.agentx.BuildConfig.BROWSER_MCP_PORT)
                    .toString(2)
                zos.putNextEntry(ZipEntry("agentx-meta.json"))
                zos.write(meta.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            // Rotate old logins backups beyond keepCount.
            val archives = dir.listFiles { f -> f.isFile && f.name.startsWith("agentx-logins-") && f.name.endsWith(".zip") }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            archives.drop(keepCount).forEach { runCatching { it.delete() } }
            return outZip
        }
    }
}
