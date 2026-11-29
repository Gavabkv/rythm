package com.example.pulse.workout

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.exp
import kotlin.math.sin

class CadenceMetronome(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val soundPool: SoundPool
    private val soundId: Int
    private var job: Job? = null

    @Volatile
    private var periodMs = 0L

    @Volatile
    private var playbackVolume = 1f

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    private val metronomeAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focusRequest = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(metronomeAttrs)
        .setOnAudioFocusChangeListener { }
        .build()

    /** Приглушать фоновую музыку во время щелчков; по умолчанию выключено. */
    @Volatile
    private var duckOthers = false

    /** Пока звучит речь помощника — щелчки приглушены и не требуют фокуса. */
    @Volatile
    private var suppressed = false

    @Volatile
    private var hasFocus = false

    init {
        soundPool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(metronomeAttrs).build()
        soundId = soundPool.load(clickFile(context).absolutePath, 1)
    }

    fun setDuckOthers(enabled: Boolean) {
        duckOthers = enabled
        updateFocus()
    }

    /** Приглушать щелчки на время речи помощника. */
    fun setSuppressed(muted: Boolean) {
        if (suppressed == muted) return
        suppressed = muted
        updateFocus()
    }

    private fun updateFocus() {
        val want = duckOthers && job != null && !suppressed
        if (want && !hasFocus) {
            audioManager.requestAudioFocus(focusRequest)
            hasFocus = true
        } else if (!want && hasFocus) {
            audioManager.abandonAudioFocusRequest(focusRequest)
            hasFocus = false
        }
    }

    fun update(bpm: Int?, volume: Float = 1f) {
        playbackVolume = volume.coerceIn(0f, 1f)
        if (bpm == null || bpm <= 0 || playbackVolume == 0f) {
            if (job != null) Log.d(TAG, "off")
            stopPlayback()
            return
        }
        val period = 60_000L / bpm
        if (period != periodMs) Log.d(TAG, "rate=$bpm")
        periodMs = period
        if (job == null) {
            job = scope.launch {
                var next = SystemClock.elapsedRealtime()
                while (isActive) {
                    val volume = playbackVolume
                    // по умолчанию щелчки подмешиваются и не глушат музыку; на время речи приглушаются
                    if (volume > 0f && !suppressed) soundPool.play(soundId, volume, volume, 1, 0, 1f)
                    next += periodMs
                    val wait = next - SystemClock.elapsedRealtime()
                    if (wait > 0) delay(wait) else next = SystemClock.elapsedRealtime()
                }
            }
        }
        updateFocus()
    }

    private fun stopPlayback() {
        job?.cancel()
        job = null
        periodMs = 0L
        updateFocus()
    }

    fun shutdown() {
        stopPlayback()
        scope.cancel()
        if (hasFocus) {
            audioManager.abandonAudioFocusRequest(focusRequest)
            hasFocus = false
        }
        soundPool.release()
    }

    private fun clickFile(context: Context): File {
        val file = File(context.cacheDir, "metronome_click.wav")
        if (!file.exists()) file.writeBytes(buildClickWav())
        return file
    }

    private fun buildClickWav(): ByteArray {
        val rate = 44100
        val n = (rate * 0.06).toInt()
        val pcm = ByteArrayOutputStream()
        for (i in 0 until n) {
            val t = i.toDouble() / rate
            val v = (sin(2 * Math.PI * 1800 * t) * exp(-t * 70) * 0.9 * Short.MAX_VALUE).toInt()
            pcm.write(v and 0xff)
            pcm.write((v shr 8) and 0xff)
        }
        val data = pcm.toByteArray()
        val out = ByteArrayOutputStream()
        fun le16(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
        }
        fun le32(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
            out.write((v shr 16) and 0xff)
            out.write((v shr 24) and 0xff)
        }
        out.write("RIFF".toByteArray())
        le32(36 + data.size)
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        le32(16)
        le16(1)
        le16(1)
        le32(rate)
        le32(rate * 2)
        le16(2)
        le16(16)
        out.write("data".toByteArray())
        le32(data.size)
        out.write(data)
        return out.toByteArray()
    }

    companion object {
        private const val TAG = "CadenceMetronome"
    }
}