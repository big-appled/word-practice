package com.example.word_practice

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * 单词发音（TTS）。
 * 卓易通等兼容环境下系统默认 TTS 引擎可能指向不存在的包导致 bind 失败，
 * 这里枚举设备上所有引擎逐个尝试，并加超时检测 + 指数退避重试。
 */
class Speaker(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var initialized = false
    private var pending: String? = null
    private var accent: String = "us"
    private var initStartedAt = 0L
    private var retryCount = 0
    private val maxRetries = 5

    // 所有可用引擎，初始化后逐个尝试
    private val engines: List<String> = run {
        val list = try {
            context.packageManager.queryIntentServices(
                Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),
                0,
            ).map { it.serviceInfo.packageName }
        } catch (e: Exception) {
            AppLog.e("Speaker", "queryIntentServices failed: ${e.message}")
            emptyList()
        }
        AppLog.d("Speaker", "Available TTS engines: $list")
        list
    }

    init {
        if (engines.isEmpty()) {
            AppLog.e("Speaker", "No TTS engines installed on this device")
        } else {
            startTts()
            scheduleRetryCheck(3000)
        }
    }

    private fun scheduleRetryCheck(delayMs: Long) {
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!initialized && retryCount < maxRetries) {
                val elapsed = System.currentTimeMillis() - initStartedAt
                retryCount++
                AppLog.w("Speaker", "TTS init timeout after ${elapsed}ms (attempt $retryCount/$maxRetries)")
                shutdown()
                startTts()
                scheduleRetryCheck(delayMs * 2) // 指数退避：3s, 6s, 12s, 24s, 48s
            } else if (!initialized) {
                AppLog.e("Speaker", "TTS init gave up after $maxRetries retries. " +
                    "This environment has no working TTS engine.")
            }
        }, delayMs)
    }

    private fun startTts() {
        initStartedAt = System.currentTimeMillis()
        // 依次轮换引擎：第 N 次尝试用 engines[N % engines.size]
        val engine = engines[retryCount % engines.size]
        try {
            tts = TextToSpeech(context.applicationContext, this, engine)
            AppLog.d("Speaker", "TextToSpeech created with engine=$engine (attempt ${retryCount + 1})")
        } catch (e: Exception) {
            AppLog.e("Speaker", "TextToSpeech creation failed with engine=$engine: ${e.message}")
        }
    }

    fun setAccent(accent: String) {
        this.accent = accent
    }

    override fun onInit(status: Int) {
        val elapsed = System.currentTimeMillis() - initStartedAt
        initialized = status == TextToSpeech.SUCCESS
        if (!initialized) {
            AppLog.w("Speaker", "TTS init failed after ${elapsed}ms, status=$status")
            return
        }
        AppLog.d("Speaker", "TTS init OK after ${elapsed}ms")
        tts?.setSpeechRate(0.85f)
        applyLocale()
        pending?.let { speakInternal(it) }
        pending = null
    }

    private fun applyLocale() {
        val t = tts ?: return
        val locale = if (accent == "uk") Locale.UK else Locale.US
        val result = t.setLanguage(locale)
        AppLog.d("Speaker", "setLanguage(${locale.displayName}) result=$result " +
            "(0=OK, -1=missing data, -2=not supported)")
        try {
            val voices: Set<Voice>? = t.voices
            // 语言码前缀匹配：en_US 应匹配 locale=en 或 en_US 的语音
            // 讯飞等引擎返回的 locale 标注可能不准确，用语音名二次校验
            val candidates = voices?.filter {
                !it.isNetworkConnectionRequired &&
                    it.locale?.language == locale.language
            }
            // 语音名含中文字符或 zh/yue 标记的，说明 locale 标注有误，排除
            val wanted = candidates?.filter { voice ->
                val name = voice.name.lowercase()
                !name.contains("chinese") && !name.contains("zh") && !name.contains("yue") &&
                    !name.contains("中文") && !name.contains("汉语") && !name.contains("粤语") &&
                    !name.contains("mandarin") && !name.contains("cantonese")
            }
            if (!wanted.isNullOrEmpty()) {
                t.voice = wanted.first()
                AppLog.d("Speaker", "Using voice: ${wanted.first().name}")
            } else if (!candidates.isNullOrEmpty()) {
                // 过滤后为空，说明讯飞标注有误，直接用讯飞默认语音（先不设 voice）
                AppLog.w("Speaker", "All $locale candidates look like Chinese voices, " +
                    "using engine default. candidates=${candidates.map { it.name }}")
            } else {
                AppLog.w("Speaker", "No local voice found for $locale, " +
                    "available=${voices?.map { it.locale?.toString() ?: "?" }}")
            }
        } catch (e: Exception) {
            AppLog.w("Speaker", "getVoices failed: ${e.message}")
        }
    }

    fun speak(text: String) {
        if (!initialized) {
            val elapsed = System.currentTimeMillis() - initStartedAt
            AppLog.w("Speaker", "TTS not ready after ${elapsed}ms, queueing: $text")
            pending = text
            return
        }
        applyLocale()
        speakInternal(text)
    }

    private fun speakInternal(text: String) {
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "word_" + text.hashCode())
        AppLog.d("Speaker", "speak($text) result=$result")
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        initialized = false
    }
}
