package com.example.word_practice.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "words",
    indices = [Index(value = ["term"], unique = true)]
)
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val meaning: String,
    val note: String = "",
    /** 0 = 新词未学；1..6 = 艾宾浩斯复习阶段 */
    val stage: Int = 0,
    /** 下次复习日期 yyyy-MM-dd；null 表示新词 */
    val dueDate: String? = null,
    val seen: Int = 0,
    val wrongCount: Int = 0,
    val lastAt: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
)
