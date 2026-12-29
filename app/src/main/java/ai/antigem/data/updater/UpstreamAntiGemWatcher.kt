package ai.antigem.data.updater

import ai.antigem.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Read-only watcher for upstream AntiGem releases (https://github.com/antigem/antigem).
 * Never downloads or installs upstream APKs over AgentX — it only notifies and shows what
 * upstream AntiGem added/changed so you can review it alongside AgentX's own repo updater.
 */
object UpstreamAntiGemWatcher {
    private const val FEED_URL = "https://raw.githubusercontent.com/antigem/antigem/main/published.json"
    private const val RELEASES_URL = "https://github.com/antigem/antigem/releases"
    private const val PREFS = "upstream_antigem_watcher"
    private const val KEY_LAST_CODE = "last_seen_code"
    private const val KEY_LAST_JSON = "last_cached_json"
    private const val CHANNEL_ID = "agentx_upstream_updates"
    private const val NOTIF_ID = 4209

    data class ReleaseInfo(
        val channel: String,
        val versionCode: Int,
        val versionName: String,
        val publishedAt: String,
        val changelog: List<String>
    )

    data class State(
        val checking: Boolean = false,
        val stable: ReleaseInfo? = null,
        val beta: ReleaseInfo? = null,
        val hasNew: Boolean = false,
        val error: String? = null
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    fun loadCached(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LAST_JSON, null) ?: return
        runCatching { parse(raw, prefs.getInt(KEY_LAST_CODE, 0)) }.getOrNull()?.let { _state.value = it }
    }

    suspend fun check(context: Context, notify: Boolean = true): State = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(checking = true, error = null)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastCode = prefs.getInt(KEY_LAST_CODE, 0)
        try {
            val req = Request.Builder()
                .url(FEED_URL)
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "AgentX-UpstreamWatcher/1.0")
                .build()
            val body = client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                res.body?.string().orEmpty()
            }
            val parsed = parse(body, lastCode)
            prefs.edit().putString(KEY_LAST_JSON, body).apply()
            _state.value = parsed
            val newest = listOfNotNull(parsed.stable, parsed.beta).maxByOrNull { it.versionCode }
            if (notify && newest != null && newest.versionCode > lastCode) {
                if (lastCode > 0) postNotification(context, newest)
                prefs.edit().putInt(KEY_LAST_CODE, newest.versionCode).apply()
            }
            parsed
        } catch (e: Exception) {
            val failed = _state.value.copy(checking = false, error = e.message ?: "Check failed")
            _state.value = failed
            failed
        }
    }

    fun markSeen(context: Context) {
        val newest = listOfNotNull(_state.value.stable, _state.value.beta).maxByOrNull { it.versionCode } ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_LAST_CODE, newest.versionCode).apply()
        _state.value = _state.value.copy(hasNew = false)
    }

    private fun parse(raw: String, lastCode: Int): State {
        val root = JSONObject(raw)
        fun readBlock(obj: JSONObject, channel: String): ReleaseInfo {
            val arr = obj.optJSONArray("changelog")
            val notes = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            return ReleaseInfo(
                channel = channel,
                versionCode = obj.optInt("version_code", 0),
                versionName = obj.optString("version_name", ""),
                publishedAt = obj.optString("published_at", "").take(10),
                changelog = notes
            )
        }
        val stable = readBlock(root, "Stable")
        val beta = root.optJSONObject("beta")?.let { readBlock(it, "Beta") }
        val maxCode = maxOf(stable.versionCode, beta?.versionCode ?: 0)
        return State(
            checking = false,
            stable = stable,
            beta = beta,
            hasNew = lastCode > 0 && maxCode > lastCode,
            error = null
        )
    }

    private fun postNotification(context: Context, info: ReleaseInfo) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Upstream AntiGem updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Notifies when upstream AntiGem releases a new version so you can review what changed."
                }
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL))
        val pi = PendingIntent.getActivity(context, NOTIF_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val summary = info.changelog.firstOrNull() ?: "Tap to see what upstream AntiGem added."
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_antigem)
            .setContentTitle("Upstream AntiGem v${info.versionName} (${info.channel})")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(info.changelog.take(5).joinToString("\n• ", prefix = "• ")))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_ID, n) }
    }
}
