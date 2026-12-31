package com.example.word_practice.data

import android.content.Context

/** 本地设置（SharedPreferences），对应参考项目的 db.settings */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("word_practice_settings", Context.MODE_PRIVATE)

    var groupSize: Int
        get() = prefs.getInt(KEY_GROUP_SIZE, 5)
        set(v) = prefs.edit().putInt(KEY_GROUP_SIZE, v).apply()

    var newPerSession: Int
        get() = prefs.getInt(KEY_NEW_PER_SESSION, 10)
        set(v) = prefs.edit().putInt(KEY_NEW_PER_SESSION, v).apply()

    /** 看词自测倒计时秒数，0 = 关闭 */
    var timeoutSec: Int
        get() = prefs.getInt(KEY_TIMEOUT, 5)
        set(v) = prefs.edit().putInt(KEY_TIMEOUT, v).apply()

    /** "us" = 美音，"uk" = 英音 */
    var accent: String
        get() = prefs.getString(KEY_ACCENT, "us") ?: "us"
        set(v) = prefs.edit().putString(KEY_ACCENT, v).apply()

    /** 加入词库时默认是否乱序（false = 按词表顺序） */
    var addShuffle: Boolean
        get() = prefs.getBoolean(KEY_ADD_SHUFFLE, false)
        set(v) = prefs.edit().putBoolean(KEY_ADD_SHUFFLE, v).apply()

    /** 背诵新词时是否从所有未学词中随机抽取（对存量词也生效） */
    var shuffleNewWords: Boolean
        get() = prefs.getBoolean(KEY_SHUFFLE_NEW, false)
        set(v) = prefs.edit().putBoolean(KEY_SHUFFLE_NEW, v).apply()

    companion object {
        private const val KEY_GROUP_SIZE = "groupSize"
        private const val KEY_NEW_PER_SESSION = "newPerSession"
        private const val KEY_TIMEOUT = "timeoutSec"
        private const val KEY_ACCENT = "accent"
        private const val KEY_ADD_SHUFFLE = "addShuffle"
        private const val KEY_SHUFFLE_NEW = "shuffleNewWords"
    }
}
