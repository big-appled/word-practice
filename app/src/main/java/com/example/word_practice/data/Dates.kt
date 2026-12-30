package com.example.word_practice.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Dates {
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)

    fun today(): String = fmt.format(Date())

    fun addDays(n: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, n)
        return fmt.format(cal.time)
    }
}

/** 艾宾浩斯复习间隔：第 1..6 阶段分别间隔的天数 */
val STAGE_DAYS = listOf(1, 3, 7, 15, 30, 60)
