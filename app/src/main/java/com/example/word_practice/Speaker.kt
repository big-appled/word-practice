package com.example.word_practice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/** 单词发音（TTS），参考项目网页版用有道音频，原生端直接用系统 TTS 朗读英文。 */
class Speaker(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var initialized = false
    private var pending: String? = null
    private var accent: String = "us"

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    fun setAccent(accent: String) {
        this.accent = accent
    }

    override fun onInit(status: Int) {
        initialized = status == TextToSpeech.SUCCESS
        if (!initialized) return
        tts?.setSpeechRate(0.85f)
        applyLocale()
        pending?.let { speakInternal(it) }
        pending = null
    }

    private fun applyLocale() {
        val t = tts ?: return
        val locale = if (accent == "uk") Locale.UK else Locale.US
        t.setLanguage(locale)
        try {
            val voices: Set<Voice>? = t.voices
            val wanted = voices?.filter { it.locale == locale && !it.isNetworkConnectionRequired }
            if (!wanted.isNullOrEmpty()) t.voice = wanted.first()
        } catch (_: Exception) {
        }
    }

    fun speak(text: String) {
        if (!initialized) {
            pending = text
            return
        }
        applyLocale()
        speakInternal(text)
    }

    private fun speakInternal(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "word_" + text.hashCode())
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
    }
}
