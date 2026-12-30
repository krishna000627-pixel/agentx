package dev.agentx.data.local

import android.content.Context
import android.system.Os
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One-time safe migration from legacy AntiGem (`dev.agentx`, `~/.antigem`, `~/.antigem_bridge`)
 * to standalone AgentX (`dev.agentx`, `~/.agentx`, `~/.agentx_bridge`).
 *
 * - Dotfiles: moves `~/.antigem` → `~/.agentx` and `~/.antigem_bridge` → `~/.agentx_bridge`
 *   (merging safely if destination already exists) and creates compatibility symlinks so old
 *   scripts/tools continue working transparently.
 * - Conversations: backs up `~/.gemini/antigravity-cli/conversation_summaries.db` and
 *   `conversations/<id>.db` before performing exact 10-byte-to-10-byte replacements of
 *   `/data/user/0/ai.antigem/` and `/data/data/ai.antigem/` → `dev.agentx`.
 *   (Both package IDs are strictly 10 ASCII bytes, so SQLite pages and protobuf varints stay valid.)
 * - Text configs under `~/.claude`, `~/.codex`, and `~/.local/share/dsh` are updated safely.
 */
object LegacyMigration {
    private const val TAG = "LegacyMigration"
    private const val LEGACY_PKG = "ai.antigem"
    private const val MARKER_FILE = ".migration_v1_done"

    private val LEGACY_USER_BYTES = "/data/user/0/$LEGACY_PKG/".toByteArray(Charsets.US_ASCII)
    private val LEGACY_DATA_BYTES = "/data/data/$LEGACY_PKG/".toByteArray(Charsets.US_ASCII)

    @Volatile
    private var ranInProcess = false

    data class MigrationStatus(
        val completed: Boolean,
        val legacyDirsFound: List<String>,
        val markerDetails: String?
    )

    fun inspectStatus(context: Context): MigrationStatus {
        val home = LocalEnvironmentManager.getHomeDir(context)
        val found = mutableListOf<String>()
        for (name in listOf(".antigem", ".antigem_bridge")) {
            val dir = File(home, name)
            if (dir.exists() && !isSymlink(dir)) found.add("~/$name")
        }
        val marker = File(home, ".agentx/$MARKER_FILE")
        val details = if (marker.isFile) runCatching { marker.readText().trim() }.getOrNull() else null
        return MigrationStatus(
            completed = marker.exists(),
            legacyDirsFound = found,
            markerDetails = details
        )
    }

    /** Manually triggers the AntiGem -> AgentX migration from Settings and returns a readable status message. */
    fun runManualMigration(context: Context): String {
        val home = LocalEnvironmentManager.getHomeDir(context)
        val marker = File(home, ".agentx/$MARKER_FILE")
        runCatching { if (marker.exists()) marker.delete() }
        ranInProcess = false
        migrateAllBeforeHub(context)
        val st = inspectStatus(context)
        return when {
            st.completed && st.legacyDirsFound.isEmpty() -> "Migration complete — all folders and chats updated for AgentX."
            st.completed -> "Migration finished. Compatibility entries kept: ${st.legacyDirsFound.joinToString()}"
            else -> "No legacy AntiGem data needed migration."
        }
    }

    fun migrateDotfilesIfNeeded(context: Context) {
        val home = LocalEnvironmentManager.getHomeDir(context)
        if (!home.isDirectory) return
        migrateDotDir(home, ".antigem", ".agentx")
        migrateDotDir(home, ".antigem_bridge", ".agentx_bridge")
    }

    fun migrateAllBeforeHub(context: Context) {
        if (ranInProcess) return
        synchronized(this) {
            if (ranInProcess) return
            ranInProcess = true
            try {
                val pkg = context.packageName
                val home = LocalEnvironmentManager.getHomeDir(context)
                if (!home.isDirectory) return

                migrateDotDir(home, ".antigem", ".agentx")
                migrateDotDir(home, ".antigem_bridge", ".agentx_bridge")

                if (pkg == LEGACY_PKG || pkg.length != LEGACY_PKG.length) return

                val agentxDir = File(home, ".agentx").apply { mkdirs() }
                val marker = File(agentxDir, MARKER_FILE)
                if (marker.exists()) return

                val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                val backupRoot = File(agentxDir, "migration-backup-$ts")
                val targetUserBytes = "/data/user/0/$pkg/".toByteArray(Charsets.US_ASCII)
                val targetDataBytes = "/data/data/$pkg/".toByteArray(Charsets.US_ASCII)

                var patchedDbs = 0
                val agyCliDir = File(home, ".gemini/antigravity-cli")
                if (agyCliDir.isDirectory) {
                    val summariesDb = File(agyCliDir, "conversation_summaries.db")
                    if (summariesDb.isFile) {
                        if (patchBinaryInPlaceWithBackup(summariesDb, backupRoot, targetUserBytes, targetDataBytes)) {
                            patchedDbs++
                        }
                        File(summariesDb.path + "-wal").takeIf { it.isFile }?.let { wal ->
                            patchBinaryInPlaceWithBackup(wal, backupRoot, targetUserBytes, targetDataBytes)
                        }
                    }
                    val convDir = File(agyCliDir, "conversations")
                    convDir.listFiles { f -> f.isFile && (f.name.endsWith(".db") || f.name.endsWith(".db-wal")) }?.forEach { db ->
                        if (patchBinaryInPlaceWithBackup(db, backupRoot, targetUserBytes, targetDataBytes)) {
                            patchedDbs++
                        }
                    }
                }

                // Patch plain text session/config files for other CLI agents.
                var patchedConfigs = 0
                val textDirs = listOf(
                    File(home, ".claude"),
                    File(home, ".codex"),
                    File(home, ".local/share/dsh")
                )
                for (dir in textDirs) {
                    patchedConfigs += patchTextTree(dir, pkg)
                }

                marker.writeText(
                    "migrated_at=$ts\npkg=$pkg\npatched_dbs=$patchedDbs\npatched_configs=$patchedConfigs\n"
                )
                Log.i(TAG, "Legacy migration complete: patched_dbs=$patchedDbs patched_configs=$patchedConfigs backup=${backupRoot.absolutePath}")
            } catch (e: Throwable) {
                Log.w(TAG, "Legacy migration failed (non-fatal): ${e.message}", e)
            }
        }
    }

    private fun migrateDotDir(home: File, oldName: String, newName: String) {
        val oldDir = File(home, oldName)
        val newDir = File(home, newName)
        try {
            val oldIsLink = isSymlink(oldDir)
            if (oldIsLink) return
            when {
                oldDir.exists() && !newDir.exists() -> {
                    if (oldDir.renameTo(newDir)) {
                        runCatching { Os.symlink(newDir.absolutePath, oldDir.absolutePath) }
                        Log.i(TAG, "Migrated ~/$oldName -> ~/$newName with compat symlink")
                    }
                }
                oldDir.isDirectory && newDir.isDirectory -> {
                    // Merge any files present only in oldDir into newDir, never overwriting newer data.
                    oldDir.walkTopDown().forEach { src ->
                        if (src == oldDir) return@forEach
                        val rel = src.relativeTo(oldDir).path
                        val dst = File(newDir, rel)
                        if (src.isDirectory) {
                            dst.mkdirs()
                        } else if (!dst.exists()) {
                            dst.parentFile?.mkdirs()
                            runCatching { src.copyTo(dst, overwrite = false) }
                        }
                    }
                    Log.i(TAG, "Merged missing entries from ~/$oldName into ~/$newName")
                }
                !oldDir.exists() -> {
                    newDir.mkdirs()
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not migrate ~/$oldName -> ~/$newName: ${e.message}")
        }
    }

    private fun isSymlink(file: File): Boolean = try {
        val mode = Os.lstat(file.absolutePath).st_mode
        (mode and 0xF000) == 0xA000 // S_IFLNK
    } catch (_: Exception) {
        false
    }

    private fun patchBinaryInPlaceWithBackup(
        file: File,
        backupRoot: File,
        targetUser: ByteArray,
        targetData: ByteArray
    ): Boolean {
        if (!file.isFile || !file.canRead() || !file.canWrite()) return false
        val offsetsUser = findOffsets(file, LEGACY_USER_BYTES)
        val offsetsData = findOffsets(file, LEGACY_DATA_BYTES)
        if (offsetsUser.isEmpty() && offsetsData.isEmpty()) return false

        // Backup original file before modifying.
        val backupFile = File(backupRoot, file.name)
        backupRoot.mkdirs()
        if (!backupFile.exists()) {
            file.copyTo(backupFile, overwrite = false)
        }

        RandomAccessFile(file, "rw").use { raf ->
            for (off in offsetsUser) {
                raf.seek(off)
                raf.write(targetUser)
            }
            for (off in offsetsData) {
                raf.seek(off)
                raf.write(targetData)
            }
        }
        return true
    }

    private fun findOffsets(file: File, pattern: ByteArray): List<Long> {
        val result = ArrayList<Long>()
        val n = pattern.size
        val chunkSize = 256 * 1024
        val buf = ByteArray(chunkSize + n)
        RandomAccessFile(file, "r").use { raf ->
            var base = 0L
            var carry = 0
            while (true) {
                val read = raf.read(buf, carry, chunkSize)
                if (read <= 0) break
                val total = carry + read
                var i = 0
                val limit = total - n
                while (i <= limit) {
                    if (matchesAt(buf, i, pattern)) {
                        result.add(base + i)
                        i += n
                    } else {
                        i++
                    }
                }
                carry = (total - i).coerceAtLeast(0).coerceAtMost(n - 1)
                if (carry > 0) System.arraycopy(buf, total - carry, buf, 0, carry)
                base += total - carry
            }
        }
        return result
    }

    private fun matchesAt(buf: ByteArray, at: Int, pat: ByteArray): Boolean {
        for (i in pat.indices) if (buf[at + i] != pat[i]) return false
        return true
    }

    private fun patchTextTree(root: File, pkg: String): Int {
        if (!root.isDirectory) return 0
        var count = 0
        val oldUser = "/data/user/0/$LEGACY_PKG/"
        val oldData = "/data/data/$LEGACY_PKG/"
        val newUser = "/data/user/0/$pkg/"
        val newData = "/data/data/$pkg/"
        val exts = setOf("json", "jsonl", "yml", "yaml", "toml", "conf", "md", "txt")
        root.walkTopDown().maxDepth(4).forEach { f ->
            if (!f.isFile || f.length() > 4 * 1024 * 1024L) return@forEach
            if (f.extension.lowercase() !in exts) return@forEach
            runCatching {
                val text = f.readText()
                if (text.contains(oldUser) || text.contains(oldData)) {
                    f.writeText(text.replace(oldUser, newUser).replace(oldData, newData))
                    count++
                }
            }
        }
        return count
    }
}
