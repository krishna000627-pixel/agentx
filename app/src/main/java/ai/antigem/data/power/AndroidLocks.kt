package ai.antigem.data.power

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One owner per instance. A setup, a call and a manual request can finish in any order. */
internal class CpuLock(private val tag: String) {
    private var lock: PowerManager.WakeLock? = null
    private var deadline: Long? = null
    val remainingMs get() = ((deadline ?: 0L) - SystemClock.elapsedRealtime()).coerceAtLeast(0L)

    val held: Boolean get() = lock?.isHeld == true && remainingMs > 0

    @Synchronized
    fun acquire(context: Context, durationMs: Long) {
        if (!held) until(context, SystemClock.elapsedRealtime() + durationMs)
    }

    @Synchronized
    fun until(context: Context, end: Long?) {
        if (end == null || end <= SystemClock.elapsedRealtime()) return release()
        if (end == deadline && held) return
        release()
        runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag).apply {
                setReferenceCounted(false)
                acquire((end - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
            }
            deadline = end
        }.onFailure { Log.w(tag, "Could not hold CPU wake lock", it) }
    }

    @Synchronized
    fun release() {
        runCatching { lock?.takeIf { it.isHeld }?.release() }
            .onFailure { Log.w(tag, "Could not release CPU wake lock", it) }
        lock = null
        deadline = null
    }
}

/**
 * Keeps Wi-Fi awake while work or a manual wake lock is active — including when the app is in the background
 * or the screen is off. Uses WIFI_MODE_FULL_HIGH_PERF because WIFI_MODE_FULL_LOW_LATENCY is suspended by Android
 * as soon as the app leaves the foreground.
 */
internal class WifiPerformanceLock(private val tag: String) {
    private var lock: WifiManager.WifiLock? = null
    val held: Boolean get() = lock?.isHeld == true

    @Suppress("DEPRECATION")
    fun set(context: Context, enabled: Boolean) {
        if (!enabled) {
            runCatching { lock?.takeIf { it.isHeld }?.release() }
                .onFailure { Log.w(tag, "Could not release Wi-Fi lock", it) }
            lock = null
        } else if (lock?.isHeld != true) {
            runCatching {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                lock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, tag).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.onFailure { Log.w(tag, "Could not hold Wi-Fi lock", it) }
        }
    }
}

/** Tracks live internet connectivity & keeps a validated internet network callback bound during wake locks. */
internal object NetworkKeepAlive {
    private var registered = false
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val _online = MutableStateFlow(true)
    val online = _online.asStateFlow()
    private val _transport = MutableStateFlow("Unknown")
    val transport = _transport.asStateFlow()

    @Synchronized
    fun set(context: Context, enabled: Boolean) {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        updateSnapshot(cm)
        if (!enabled) {
            if (registered && callback != null) {
                runCatching { cm.unregisterNetworkCallback(callback!!) }
            }
            callback = null
            registered = false
            return
        }
        if (registered) return
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateSnapshot(cm)
            override fun onLost(network: Network) = updateSnapshot(cm)
            override fun onCapabilitiesChanged(network: Network, nc: NetworkCapabilities) = updateSnapshot(cm)
        }
        runCatching {
            cm.registerNetworkCallback(req, cb)
            callback = cb
            registered = true
        }.onFailure { Log.w("NetworkKeepAlive", "Could not register network callback", it) }
    }

    private fun updateSnapshot(cm: ConnectivityManager) {
        val nc = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val hasNet = nc?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        _online.value = hasNet
        _transport.value = when {
            nc == null -> "Offline"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            hasNet -> "Connected"
            else -> "Offline"
        }
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
