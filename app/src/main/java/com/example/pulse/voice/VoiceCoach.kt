package com.example.pulse.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class TtsStatus { INITIALIZING, READY, MISSING_RU_DATA, FAILED }

class VoiceCoach(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val lock = Any()

    @Volatile
    private var ready = false
    private var tts: TextToSpeech? = null
    private data class Utterance(val text: String, val volume: Float)
    private val pending = ArrayDeque<Utterance>()
    private var activeUtterances = 0

    private val _status = MutableStateFlow(TtsStatus.INITIALIZING)
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener { }
        .build()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                // Речь должна идти как SPEECH, а не MEDIA: иначе медиа-эффекты устройства
                // (виртуализатор/эквалайзер) дают эхо и «задваивание» голоса.
                tts?.setAudioAttributes(speechAttributes)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) = utteranceFinished()

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = utteranceFinished()

                    override fun onError(utteranceId: String?, errorCode: Int) = utteranceFinished()
                })
                val result = tts?.setLanguage(Locale("ru"))
                synchronized(lock) {
                    ready = result != null &&
                        result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                    _status.value = when {
                        ready -> TtsStatus.READY
                        result == TextToSpeech.LANG_MISSING_DATA -> TtsStatus.MISSING_RU_DATA
                        else -> TtsStatus.FAILED
                    }
                    if (ready) {
                        while (pending.isNotEmpty()) enqueueLocked(pending.removeFirst())
                    } else {
                        pending.clear()
                    }
                }
            } else {
                _status.value = TtsStatus.FAILED
            }
        }
    }

    fun speak(text: String, volume: Float) {
        if (volume <= 0f) return
        val utterance = Utterance(text, volume.coerceIn(0f, 1f))
        synchronized(lock) {
            if (!ready) {
                if (pending.size >= MAX_PENDING) pending.removeFirst()
                pending.addLast(utterance)
                return
            }
            enqueueLocked(utterance)
        }
    }

    /** Сбрасывает очередь и текущую фразу — перед новыми анонсами после паузы/интервала. */
    fun clear() {
        synchronized(lock) {
            pending.clear()
            activeUtterances = 0
            abandonFocusLocked()
            tts?.stop()
        }
    }

    private fun enqueueLocked(utterance: Utterance) {
        if (activeUtterances == 0) {
            audioManager.requestAudioFocus(focusRequest)
        }
        activeUtterances++
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, utterance.volume)
        }
        tts?.speak(utterance.text, TextToSpeech.QUEUE_ADD, params, "pulse_${System.currentTimeMillis()}")
    }

    private fun utteranceFinished() {
        synchronized(lock) {
            if (activeUtterances > 0) activeUtterances--
            if (activeUtterances == 0) abandonFocusLocked()
        }
    }

    private fun abandonFocusLocked() {
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    fun shutdown() {
        clear()
        tts?.shutdown()
        tts = null
        ready = false
    }

    private companion object {
        const val MAX_PENDING = 8
    }
}