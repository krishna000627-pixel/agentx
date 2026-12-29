package ai.antigem.ui.components.pet

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight synthesized whip-crack sound effect (zero bundled audio assets, keeps pet-engine pure Kotlin).
 */
object PetWhipSound {
    private const val PREFS = "agentx_pet_sound"
    private const val KEY_ENABLED = "whip_sound_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun playIfEnabled(context: Context, intensity: Int = 2) {
        if (!isEnabled(context)) return
        Thread {
            runCatching {
                val sampleRate = 22050
                val samples = (sampleRate * 0.14).toInt()
                val pcm = ShortArray(samples)
                val level = intensity.coerceIn(1, 3) / 3.0
                for (i in 0 until samples) {
                    val t = i.toDouble() / sampleRate
                    val env = if (t < 0.015) t / 0.015 else exp(-(t - 0.015) * 38.0)
                    val whoosh = sin(2.0 * PI * (350.0 + t * 2400.0) * t) * 0.35
                    val crack = (Random.nextDouble() * 2.0 - 1.0) * (if (t in 0.01..0.045) 1.0 else 0.25)
                    val sample = ((whoosh + crack) * env * level * 22000.0).toInt().coerceIn(-32767, 32767)
                    pcm[i] = sample.toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(200L)
                track.release()
            }
        }.start()
    }
}
