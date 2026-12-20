package com.example.pulse.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.content.pm.ApplicationInfo
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class TtsStatus { INITIALIZING, READY, MISSING_RU_DATA, FAILED }

class VoiceCoach(
    context: Context,
    initialLanguage: Locale = Locale("ru")
) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val lock = Any()

    @Volatile
    private var requestedLanguage: Locale = initialLanguage

    /** Сменить язык синтеза: применится сразу, если TTS уже готов, иначе — при инициализации. */
    fun setLanguage(locale: Locale) {
        requestedLanguage = locale
        synchronized(lock) {
            if (ready) tts?.setLanguage(locale)
        }
    }

    @Volatile
    private var ready = false
    private var tts: TextToSpeech? = null
    private data class Utterance(val text: String, val volume: Float, val duck: Boolean)
    private val pending = ArrayDeque<Utterance>()
    private var activeUtterances = 0
    private val duckingIds = mutableSetOf<String>()

    private val _status = MutableStateFlow(TtsStatus.INITIALIZING)
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    /** Идёт ли сейчас речь (для приглушения метронома). */
    private val _speechActive = MutableStateFlow(false)
    val speechActive: StateFlow<Boolean> = _speechActive.asStateFlow()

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

                    override fun onDone(utteranceId: String?) = utteranceFinished(utteranceId)

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = utteranceFinished(utteranceId)

                    override fun onError(utteranceId: String?, errorCode: Int) = utteranceFinished(utteranceId)
                })
                val result = tts?.setLanguage(requestedLanguage)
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

    fun speak(text: String, volume: Float, duck: Boolean = true) {
        if (volume <= 0f) return
        // Пустые/меточные фразы («.») TTS читает как «точка» или обрывает очередь.
        if (text.none { it.isLetterOrDigit() }) return
        // Диагностика в logcat: видно, какие фразы реально уходят в TTS (debug-сборки).
        if (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.i(TAG, "speak(${text.length}): $text")
        }
        val utterance = Utterance(text, volume.coerceIn(0f, 1f), duck)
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
            duckingIds.clear()
            _speechActive.value = false
            abandonFocusLocked()
            tts?.stop()
        }
    }

    private fun enqueueLocked(utterance: Utterance) {
        activeUtterances++
        _speechActive.value = true
        val id = "pulse_${System.currentTimeMillis()}_$activeUtterances"
        if (utterance.duck) {
            // чужая музыка приглушается только через аудиофокус; запрашивается при первом
            // активном «заглушающем» высказывании и отпускается после последнего
            if (duckingIds.isEmpty()) audioManager.requestAudioFocus(focusRequest)
            duckingIds.add(id)
        }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, utterance.volume)
        }
        val queued = tts?.speak(utterance.text, TextToSpeech.QUEUE_ADD, params, id)
            ?: TextToSpeech.ERROR
        if (queued != TextToSpeech.SUCCESS) {
            // Фраза не принята движком — колбэков onDone/onError не будет.
            // Откатываем учёт, иначе speechActive навсегда заглушит метроном.
            utteranceFinished(id)
        }
    }

    private fun utteranceFinished(utteranceId: String?) {
        synchronized(lock) {
            if (activeUtterances > 0) activeUtterances--
            if (utteranceId != null) duckingIds.remove(utteranceId)
            if (duckingIds.isEmpty()) abandonFocusLocked()
            if (activeUtterances == 0) {
                _speechActive.value = false
                duckingIds.clear()
                abandonFocusLocked()
            }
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
        const val TAG = "VoiceCoach"
    }
}