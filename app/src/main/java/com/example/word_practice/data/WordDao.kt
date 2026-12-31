package com.example.word_practice.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {

    @Query("SELECT * FROM words ORDER BY addedAt ASC")
    fun observeAll(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<WordEntity>

    @Query("SELECT * FROM words WHERE term = :term LIMIT 1")
    suspend fun findByTerm(term: String): WordEntity?

    @Query("SELECT COUNT(*) FROM words WHERE stage = 0")
    fun observeNewCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM words WHERE stage > 0 AND dueDate IS NOT NULL AND dueDate <= :today")
    fun observeDueCount(today: String): Flow<Int>

    @Query("SELECT * FROM words WHERE stage = 0 ORDER BY addedAt ASC")
    suspend fun getNewWords(): List<WordEntity>

    @Query("SELECT * FROM words WHERE stage = 0 ORDER BY RANDOM()")
    suspend fun getNewWordsShuffled(): List<WordEntity>

    @Query("SELECT * FROM words WHERE stage > 0 AND dueDate IS NOT NULL AND dueDate <= :today ORDER BY dueDate ASC")
    suspend fun getDueWords(today: String): List<WordEntity>

    @Query("SELECT COUNT(*) FROM words")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM words WHERE stage > 0")
    suspend fun learnedCount(): Int

    @Query("SELECT COUNT(*) FROM words")
    suspend fun totalCount(): Int

    @Query("SELECT term FROM words")
    suspend fun allTerms(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(words: List<WordEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(word: WordEntity): Long

    @Update
    suspend fun update(word: WordEntity)

    @Query("UPDATE words SET stage = :stage, dueDate = :dueDate, seen = seen + 1, lastAt = :today WHERE id IN (:ids)")
    suspend fun applyPassed(ids: List<Long>, stage: Int, dueDate: String?, today: String)

    @Query("UPDATE words SET wrongCount = wrongCount + 1 WHERE id IN (:ids)")
    suspend fun bumpWrong(ids: List<Long>)

    @Query("UPDATE words SET stage = 0, dueDate = NULL WHERE id = :id")
    suspend fun resetToNew(id: Long)

    @Query("DELETE FROM words WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM words")
    suspend fun clearAll()
}
