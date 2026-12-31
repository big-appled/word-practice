package com.example.word_practice.data

import kotlinx.coroutines.flow.Flow

class WordRepository(private val dao: WordDao) {

    val allWords: Flow<List<WordEntity>> = dao.observeAll()
    val newCount: Flow<Int> = dao.observeNewCount()
    fun dueCount(today: String): Flow<Int> = dao.observeDueCount(today)
    val totalCount: Flow<Int> = dao.observeTotalCount()

    suspend fun newWords(shuffle: Boolean = false): List<WordEntity> =
        if (shuffle) dao.getNewWordsShuffled() else dao.getNewWords()

    suspend fun dueWords(): List<WordEntity> = dao.getDueWords(Dates.today())

    /**
     * 给一批词按列表顺序写入递增的 addedAt，
     * 保证学习队列（ORDER BY addedAt）与加入时的顺序一致（顺序或乱序）。
     */
    private fun List<WordEntity>.withOrderedAddedAt(): List<WordEntity> {
        val base = System.currentTimeMillis()
        return mapIndexed { i, w -> w.copy(addedAt = base + i) }
    }

    /** 导入词表文本，每行格式：英文 中文。shuffle = true 时打乱导入顺序。返回成功加入的词数。 */
    suspend fun importWordList(text: String, shuffle: Boolean = false): Int {
        val parsed = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) {
                    WordEntity(term = parts[0].trim(), meaning = parts[1].trim())
                } else null
            }
        if (parsed.isEmpty()) return 0
        val entities = (if (shuffle) parsed.shuffled() else parsed).withOrderedAddedAt()
        return dao.insertAll(entities).count { it != -1L }
    }

    /** 加入内置词库词，shuffle = true 时按乱序写入。返回实际加入数量。 */
    suspend fun addToeflWords(words: List<Pair<String, String>>, shuffle: Boolean = false): Int {
        val ordered = if (shuffle) words.shuffled() else words
        val entities = ordered.map { WordEntity(term = it.first, meaning = it.second) }
            .withOrderedAddedAt()
        return dao.insertAll(entities).count { it != -1L }
    }

    suspend fun addWord(term: String, meaning: String, note: String = ""): Boolean {
        if (term.isBlank()) return false
        return dao.insert(WordEntity(term = term.trim(), meaning = meaning.trim(), note = note.trim())) != -1L
    }

    suspend fun updateWord(word: WordEntity) = dao.update(word)

    /** 修改词条时可选“改回新词重新学” */
    suspend fun resetToNew(id: Long) = dao.resetToNew(id)

    suspend fun deleteWord(id: Long) = dao.delete(id)

    suspend fun clearAll() = dao.clearAll()

    suspend fun allTerms(): Set<String> = dao.allTerms().map { it.lowercase() }.toSet()

    /**
     * 一批词全部通过后应用艾宾浩斯进度：
     * 新词进入第 1 阶段，已学词阶段 +1（封顶第 6 阶段），按阶段安排下次复习日期。
     */
    suspend fun applyPassed(ids: List<Long>) {
        if (ids.isEmpty()) return
        val today = Dates.today()
        val current = dao.getByIds(ids).associateBy { it.id }
        ids.forEach { id ->
            val w = current[id] ?: return@forEach
            val nextStage = if (w.stage == 0) 1 else (w.stage + 1).coerceAtMost(STAGE_DAYS.size)
            val due = Dates.addDays(STAGE_DAYS[nextStage - 1])
            dao.applyPassed(listOf(id), nextStage, due, today)
        }
    }

    suspend fun bumpWrong(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.bumpWrong(ids)
    }
}
