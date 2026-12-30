package dev.agentx.data.local

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import dev.agentx.BuildConfig
import dev.agentx.data.modes.AgentXModes
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Unified AgentX Backup System (`.agentxbackup`).
 *
 * Features:
 * 1. Single ZIP bundle with `manifest.json` (format, version, timestamp, checksum, sections).
 * 2. Selective backup/restore across 6 sections (Chats, Logins, Settings, Memories, Pets, Projects).
 * 3. Rotating backups (keeps latest N archives per folder).
 * 4. Inspect/preview manifest before restoring + automatic pre-restore rollback snapshot.
 * 5. Optional AES-256-GCM passphrase encryption (PBKDF2-HMAC-SHA256, 100k rounds, built-in JDK crypto).
 * 6. Share Intent via AgentX FileProvider + custom folder support.
 */
object AgentXBackupManager {
    const val EXT = ".agentxbackup"
    const val FORMAT = "agentx-backup-v1"
    const val ROLLBACK_NAME = "agentx-rollback-pre-restore.agentxbackup"
    private const val MANIFEST_ENTRY = "manifest.json"
    private val ENC_MAGIC = byteArrayOf('A'.code.toByte(), 'G'.code.toByte(), 'X'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val PBKDF2_ITERS = 100_000
    private const val MAX_SINGLE_FILE_BYTES = 128L * 1024 * 1024
    private const val MAX_ESTIMATE_FILES = 1500
    private const val PREFS_DIR_PREFIX = "__shared_prefs__/"

    enum class Section(
        val id: String,
        val label: String,
        val description: String,
        val defaultAuto: Boolean
    ) {
        CHATS("chats", "Chats", "Conversations, summaries, and annotations", defaultAuto = false),
        LOGINS("logins", "Logins & tokens", "OAuth tokens and CLI auth configs", defaultAuto = true),
        SETTINGS("settings", "Settings & modes", "App preferences, themes, and active mode", defaultAuto = true),
        MEMORIES("memories", "Agent memories", "Saved memories and inline plan notes", defaultAuto = true),
        PETS("pets", "Custom pets", "Installed pet packs and assets", defaultAuto = false),
        PROJECTS("projects", "Projects", "Files inside ~/projects (capped per file)", defaultAuto = false);

        companion object {
            fun fromIds(ids: Set<String>): Set<Section> =
                entries.filter { it.id in ids }.toSet()

            fun defaultAutoSet(): Set<Section> =
                entries.filter { it.defaultAuto }.toSet()
        }
    }

    data class Manifest(
        val versionName: String,
        val versionCode: Int,
        val createdAtMs: Long,
        val sections: Set<Section>,
        val fileCount: Int,
        val payloadBytes: Long,
        val activeMode: String,
        val encrypted: Boolean,
        val sha256: String
    )

    data class RestoreResult(
        val restoredFiles: Int,
        val skippedFiles: Int,
        val rollbackFile: File?
    )

    fun defaultDir(): File {
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(dl, "AgentX/Backups").apply { mkdirs() }
    }

    fun rollbackDir(context: Context): File =
        File(LocalEnvironmentManager.getHomeDir(context), ".agentx/backups").apply { mkdirs() }

    fun rollbackFile(context: Context): File = File(rollbackDir(context), ROLLBACK_NAME)

    private fun loginCandidates(): List<String> = listOf(
        ".gemini/antigravity-cli/antigravity-oauth-token",
        ".gemini/settings.json",
        ".claude.json",
        ".claude/settings.json",
        ".codex/auth.json",
        ".codex/config.toml",
        ".config/opencode/opencode.json",
        ".agentx_bridge/csrf_token.txt",
        ".agentx_bridge/agy_web.json"
    )

    private fun chatCandidates(): List<String> = listOf(
        ".gemini/antigravity-cli/conversations",
        ".gemini/antigravity-cli/conversation_summaries.db",
        ".gemini/antigravity-cli/conversation_summaries.db-wal",
        ".gemini/antigravity-cli/annotations",
        ".gemini/antigravity-cli/agyhub_summaries_proto.pb",
        ".claude/projects",
        ".codex/sessions",
        ".local/share/dsh"
    )

    private fun memoryCandidates(): List<String> = listOf(
        ".agentx/memory",
        ".agentx/plans"
    )

    private fun petRoots(context: Context): List<File> = listOf(
        File(context.filesDir, "pets"),
        File(LocalEnvironmentManager.getHomeDir(context), ".agentx/pets")
    )

    private fun sharedPrefsDir(context: Context): File =
        File(context.applicationInfo.dataDir, "shared_prefs")

    private fun collectEntries(context: Context, section: Section): List<Pair<String, File>> {
        val home = LocalEnvironmentManager.getHomeDir(context)
        val out = ArrayList<Pair<String, File>>()

        fun addTarget(rel: String, root: File = home, skipDirs: Set<String> = emptySet()) {
            val target = File(root, rel)
            if (!target.exists()) return
            if (target.isFile) {
                if (target.length() <= MAX_SINGLE_FILE_BYTES) out.add(rel to target)
            } else if (target.isDirectory) {
                var count = 0
                target.walkTopDown()
                    .onEnter { dir -> dir.name !in skipDirs }
                    .forEach { f ->
                        if (count >= MAX_ESTIMATE_FILES) return@forEach
                        if (f.isFile && f.length() <= MAX_SINGLE_FILE_BYTES) {
                            val itemRel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                            out.add(itemRel to f)
                            count++
                        }
                    }
            }
        }

        when (section) {
            Section.CHATS -> chatCandidates().forEach { addTarget(it) }
            Section.LOGINS -> loginCandidates().forEach { addTarget(it) }
            Section.MEMORIES -> memoryCandidates().forEach { addTarget(it) }
            Section.PROJECTS -> addTarget(
                "projects",
                skipDirs = setOf(".git", "node_modules", "build", ".gradle", "dist", "out")
            )
            Section.PETS -> {
                for (root in petRoots(context)) {
                    if (!root.isDirectory) continue
                    val prefix = if (root == context.filesDir || root.parentFile == context.filesDir) {
                        "__files_pets__/"
                    } else {
                        ".agentx/pets/"
                    }
                    root.walkTopDown().forEach { f ->
                        if (f.isFile && f.length() <= MAX_SINGLE_FILE_BYTES) {
                            val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                            out.add((prefix + rel) to f)
                        }
                    }
                }
            }
            Section.SETTINGS -> {
                val prefsDir = sharedPrefsDir(context)
                if (prefsDir.isDirectory) {
                    prefsDir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }?.forEach { f ->
                        out.add((PREFS_DIR_PREFIX + f.name) to f)
                    }
                }
            }
        }
        return out
    }

    /** Fast bounded size estimate for UI checkboxes. */
    fun estimateSizes(context: Context): Map<Section, Long> =
        Section.entries.associateWith { section ->
            runCatching { collectEntries(context, section).sumOf { it.second.length() } }.getOrDefault(0L)
        }

    fun isEncryptedFile(file: File): Boolean = runCatching {
        if (!file.isFile || file.length() < ENC_MAGIC.size) return@runCatching false
        val head = ByteArray(ENC_MAGIC.size)
        FileInputStream(file).use { it.read(head) == ENC_MAGIC.size && head.contentEquals(ENC_MAGIC) }
    }.getOrDefault(false)

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERS, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    /** Writes a `.agentxbackup` file (optionally encrypted with AES-256-GCM) and rotates older backups. */
    fun createBackup(
        context: Context,
        sections: Set<Section>,
        outputDir: File = defaultDir(),
        keepCount: Int = 5,
        passphrase: String? = null,
        isAuto: Boolean = false,
        fixedFileName: String? = null
    ): File {
        require(sections.isNotEmpty()) { "Select at least one backup section" }
        outputDir.mkdirs()
        val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val prefix = if (isAuto) "agentx-auto-" else "agentx-backup-"
        val encrypted = !passphrase.isNullOrBlank()
        val name = fixedFileName ?: ("$prefix$ts" + if (encrypted) ".enc$EXT" else EXT)
        val outFile = File(outputDir, name)
        val tempZip = File(context.cacheDir, "tmp-backup-${System.nanoTime()}.zip")

        try {
            val md = MessageDigest.getInstance("SHA-256")
            var fileCount = 0
            var payloadBytes = 0L

            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zos ->
                for (section in sections) {
                    val items = collectEntries(context, section)
                    for ((rel, file) in items) {
                        val entryName = "data/${section.id}/$rel"
                        zos.putNextEntry(ZipEntry(entryName))
                        file.inputStream().use { input ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                zos.write(buf, 0, r)
                                md.update(buf, 0, r)
                                payloadBytes += r
                            }
                        }
                        zos.closeEntry()
                        fileCount++
                    }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                val manifestJson = JSONObject()
                    .put("format", FORMAT)
                    .put("versionName", BuildConfig.VERSION_NAME)
                    .put("versionCode", BuildConfig.VERSION_CODE)
                    .put("createdAtMs", System.currentTimeMillis())
                    .put("activeMode", AgentXModes.active.value.id)
                    .put("sections", JSONArray(sections.map { it.id }))
                    .put("fileCount", fileCount)
                    .put("payloadBytes", payloadBytes)
                    .put("encrypted", encrypted)
                    .put("sha256", sha)
                    .toString(2)
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(manifestJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            if (encrypted) {
                val rng = SecureRandom()
                val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
                val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.ENCRYPT_MODE, deriveKey(passphrase!!, salt), GCMParameterSpec(128, iv))
                }
                FileOutputStream(outFile).use { fos ->
                    fos.write(ENC_MAGIC)
                    fos.write(salt)
                    fos.write(iv)
                    CipherOutputStream(BufferedOutputStream(fos), cipher).use { cos ->
                        tempZip.inputStream().use { it.copyTo(cos) }
                    }
                }
            } else {
                tempZip.copyTo(outFile, overwrite = true)
            }
        } finally {
            runCatching { tempZip.delete() }
        }

        if (fixedFileName == null && keepCount > 0) {
            rotateBackups(outputDir, prefix, keepCount)
        }
        return outFile
    }

    private fun rotateBackups(dir: File, prefix: String, keepCount: Int) {
        val list = dir.listFiles { f ->
            f.isFile && f.name.startsWith(prefix) && f.name.endsWith(EXT)
        }?.sortedByDescending { it.lastModified() }.orEmpty()
        list.drop(keepCount).forEach { runCatching { it.delete() } }
    }

    private fun openPlainZip(context: Context, file: File, passphrase: String?): Pair<File, Boolean> {
        if (!isEncryptedFile(file)) return file to false
        require(!passphrase.isNullOrBlank()) { "This backup is encrypted. Enter its passphrase." }
        val tempZip = File(context.cacheDir, "tmp-restore-${System.nanoTime()}.zip")
        try {
            FileInputStream(file).use { fis ->
                val magic = ByteArray(ENC_MAGIC.size)
                check(fis.read(magic) == ENC_MAGIC.size && magic.contentEquals(ENC_MAGIC)) {
                    "Invalid encrypted backup header"
                }
                val salt = ByteArray(SALT_BYTES)
                val iv = ByteArray(IV_BYTES)
                check(fis.read(salt) == SALT_BYTES && fis.read(iv) == IV_BYTES) {
                    "Corrupted encrypted backup header"
                }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, iv))
                }
                CipherInputStream(BufferedInputStream(fis), cipher).use { cis ->
                    BufferedOutputStream(FileOutputStream(tempZip)).use { out ->
                        cis.copyTo(out)
                    }
                }
            }
            return tempZip to true
        } catch (e: Exception) {
            runCatching { tempZip.delete() }
            throw IllegalArgumentException("Could not decrypt backup (wrong passphrase or damaged file)")
        }
    }

    /** Reads the manifest without modifying any files on disk. */
    fun inspectBackup(context: Context, file: File, passphrase: String? = null): Manifest {
        val (zipFileObj, isTemp) = openPlainZip(context, file, passphrase)
        try {
            ZipFile(zipFileObj).use { zip ->
                val entry = zip.getEntry(MANIFEST_ENTRY)
                    ?: throw IllegalArgumentException("Missing manifest.json in backup archive")
                val text = zip.getInputStream(entry).use { readLimited(it, 256 * 1024) }
                val json = JSONObject(text)
                val arr = json.optJSONArray("sections") ?: JSONArray()
                val ids = (0 until arr.length()).mapTo(LinkedHashSet()) { arr.optString(it) }
                return Manifest(
                    versionName = json.optString("versionName", "unknown"),
                    versionCode = json.optInt("versionCode", 0),
                    createdAtMs = json.optLong("createdAtMs", file.lastModified()),
                    sections = Section.fromIds(ids),
                    fileCount = json.optInt("fileCount", 0),
                    payloadBytes = json.optLong("payloadBytes", file.length()),
                    activeMode = json.optString("activeMode", "builder"),
                    encrypted = isEncryptedFile(file),
                    sha256 = json.optString("sha256", "")
                )
            }
        } finally {
            if (isTemp) runCatching { zipFileObj.delete() }
        }
    }

    /** Restores selected sections after saving an automatic rollback snapshot. */
    fun restoreBackup(
        context: Context,
        file: File,
        selectedSections: Set<Section>,
        passphrase: String? = null,
        saveRollback: Boolean = true
    ): RestoreResult {
        require(selectedSections.isNotEmpty()) { "Select at least one section to restore" }
        val (zipFileObj, isTemp) = openPlainZip(context, file, passphrase)
        var rollback: File? = null
        try {
            if (saveRollback && file.absolutePath != rollbackFile(context).absolutePath) {
                rollback = runCatching {
                    createBackup(
                        context = context,
                        sections = selectedSections,
                        outputDir = rollbackDir(context),
                        keepCount = 1,
                        passphrase = null,
                        fixedFileName = ROLLBACK_NAME
                    )
                }.getOrNull()
            }

            val home = LocalEnvironmentManager.getHomeDir(context)
            val prefsRoot = sharedPrefsDir(context)
            val filesPetsRoot = File(context.filesDir, "pets")
            var restored = 0
            var skipped = 0

            ZipFile(zipFileObj).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory || !entry.name.startsWith("data/")) continue
                    val parts = entry.name.split('/', limit = 3)
                    if (parts.size < 3) continue
                    val secId = parts[1]
                    val section = Section.entries.firstOrNull { it.id == secId } ?: continue
                    if (section !in selectedSections) continue
                    val rel = parts[2]
                    if (rel.isBlank() || rel.contains("..")) {
                        skipped++
                        continue
                    }

                    val (baseDir, targetRel) = when {
                        section == Section.SETTINGS && rel.startsWith(PREFS_DIR_PREFIX) ->
                            prefsRoot to rel.removePrefix(PREFS_DIR_PREFIX)
                        section == Section.PETS && rel.startsWith("__files_pets__/") ->
                            filesPetsRoot to rel.removePrefix("__files_pets__/")
                        else -> home to rel
                    }
                    val dest = File(baseDir, targetRel)
                    val baseCanon = baseDir.canonicalPath
                    val destCanon = dest.canonicalPath
                    if (!destCanon.startsWith(baseCanon + File.separator)) {
                        skipped++
                        continue
                    }
                    dest.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        BufferedOutputStream(FileOutputStream(dest)).use { out ->
                            input.copyTo(out)
                        }
                    }
                    restored++
                }
            }
            return RestoreResult(restored, skipped, rollback)
        } finally {
            if (isTemp) runCatching { zipFileObj.delete() }
        }
    }

    fun listBackups(dir: File): List<File> {
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f ->
            f.isFile && (f.name.endsWith(EXT) || (f.name.startsWith("agentx-logins-") && f.name.endsWith(".zip")))
        }?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    fun shareBackupIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val r = input.read(buf)
            if (r <= 0) break
            total += r
            check(total <= maxBytes) { "Manifest exceeds maximum size" }
            out.write(buf, 0, r)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
