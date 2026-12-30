package dev.agentx.data.local

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Rotating auto-backup worker backed by [AgentXBackupManager] (`.agentxbackup`).
 */
class AutoBackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val keepCount = prefs.getInt(KEY_KEEP_COUNT, DEFAULT_KEEP).coerceIn(1, 20)
        val sections = getAutoSections(applicationContext)
        val customDir = applicationContext.getSharedPreferences("backups", Context.MODE_PRIVATE)
            .getString("env_backup_dir", null)
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?: AgentXBackupManager.defaultDir()
        return runCatching {
            AgentXBackupManager.createBackup(
                context = applicationContext,
                sections = sections,
                outputDir = customDir,
                keepCount = keepCount,
                passphrase = null,
                isAuto = true
            )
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
        const val KEY_SECTIONS = "auto_sections"
        const val KEY_LAST_RUN_MS = "last_run_ms"
        const val DEFAULT_KEEP = 5

        fun backupDir(): File = AgentXBackupManager.defaultDir()

        fun getKeepCount(context: Context): Int =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_KEEP_COUNT, DEFAULT_KEEP)
                .coerceIn(1, 20)

        fun setKeepCount(context: Context, keep: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_KEEP_COUNT, keep.coerceIn(1, 20)).apply()
        }

        fun getAutoSections(context: Context): Set<AgentXBackupManager.Section> {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_SECTIONS, null)
            return if (raw.isNullOrEmpty()) AgentXBackupManager.Section.defaultAutoSet()
            else AgentXBackupManager.Section.fromIds(raw).ifEmpty { AgentXBackupManager.Section.defaultAutoSet() }
        }

        fun setAutoSections(context: Context, sections: Set<AgentXBackupManager.Section>) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_SECTIONS, sections.map { it.id }.toSet()).apply()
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

        /** Quick logins/settings/memories snapshot (keeps compatibility with existing callers). */
        fun createLoginsBackup(context: Context, keepCount: Int = DEFAULT_KEEP): File =
            AgentXBackupManager.createBackup(
                context = context,
                sections = setOf(AgentXBackupManager.Section.LOGINS),
                outputDir = backupDir(),
                keepCount = keepCount,
                passphrase = null,
                isAuto = true
            )
    }
}
