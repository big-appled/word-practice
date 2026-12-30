package com.example.word_practice.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.word_practice.data.WordEntity
import com.example.word_practice.data.WordRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class StudyMode(val label: String) {
    LEARN("学一遍"),
    AUDIO("听音说意思"),
    TEST("看词说意思"),
}

enum class StudyKind { NEW, REVIEW }

data class StudyDialog(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val dismissLabel: String? = null,
)

data class StudyUiState(
    val active: Boolean = false,
    val kind: StudyKind? = null,
    val word: WordEntity? = null,
    val mode: StudyMode = StudyMode.LEARN,
    val revealed: Boolean = false,
    val progressText: String = "",
    val timerText: String = "",
    val timerFraction: Float = 1f,
    val timerWarn: Boolean = false,
    val dialog: StudyDialog? = null,
    /** 短暂提示（toast），非空时 UI 显示后自动消失 */
    val toast: String? = null,
    val finished: Boolean = false,
    /** 递增即请求朗读当前单词 */
    val speakEvent: Long = 0,
)

data class SessionResult(
    val passedIds: List<Long>,
    val everWrongIds: List<Long>,
)

/**
 * 学习会话状态机。流程对照参考项目：
 *  - 新词：5 个一组，每组三遍（学 → 听音说意 → 看词自测），卡壳词当场重学直到全过；
 *    学完一组回头复习上一组；最后全部词总复习一遍。
 *  - 复习（到期词）：直接总复习模式。
 */
class StudyViewModel(private val repo: WordRepository) : ViewModel() {

    var ui by mutableStateOf(StudyUiState())
        private set

    var groupSize = 5
    var timeoutSec = 5

    private var session: Session? = null
    private var onFinished: ((SessionResult) -> Unit)? = null
    private var onExit: (() -> Unit)? = null

    private var armedAt = 0L
    private var timerDeadline = 0L
    private var timerTotalMs = 1

    fun startNew(onFinished: (SessionResult) -> Unit, onExit: () -> Unit) {
        viewModelScope.launch {
            val pool = repo.newWords()
            if (pool.isEmpty()) return@launch
            begin(StudyKind.NEW, pool, onFinished, onExit)
        }
    }

    fun startReview(onFinished: (SessionResult) -> Unit, onExit: () -> Unit) {
        viewModelScope.launch {
            val pool = repo.dueWords()
            if (pool.isEmpty()) return@launch
            begin(StudyKind.REVIEW, pool, onFinished, onExit)
        }
    }

    private fun begin(
        kind: StudyKind,
        words: List<WordEntity>,
        onFinished: (SessionResult) -> Unit,
        onExit: () -> Unit,
    ) {
        this.onFinished = onFinished
        this.onExit = onExit
        session = Session(kind, words, words.toMutableList(), mutableSetOf())
        ui = StudyUiState(active = true, kind = kind)
        viewModelScope.launch {
            if (kind == StudyKind.NEW) runNewFlow() else runFinalPass()
        }
    }

    // ---------------- UI 交互 ----------------

    fun onWordClick() {
        val s = session ?: return
        if (!armed()) return
        if (s.answered || ui.mode != StudyMode.LEARN || ui.revealed) return
        ui = ui.copy(revealed = true)
    }

    fun onSpeakerClick() {
        if (ui.word == null) return
        ui = ui.copy(speakEvent = System.nanoTime())
    }

    fun onYes() {
        if (!armed()) return
        answer(ok = true)
    }

    fun onNo() {
        if (!armed()) return
        answer(ok = false)
    }

    /** “接着学” */
    fun onDialogConfirm() {
        val d = ui.dialog ?: return
        if (d.dismissLabel != null) {
            ui = ui.copy(dialog = null)
            session?.resumeNextGroup = true
        } else if (ui.finished) {
            ui = ui.copy(finished = false, dialog = null)
            onExit?.invoke()
        }
    }

    /** “今天先到这” */
    fun onDialogDismiss() {
        val d = ui.dialog ?: return
        if (d.dismissLabel != null) {
            ui = ui.copy(dialog = null)
            session?.skipToFinal = true
        }
    }

    /** 完成弹窗确认，返回首页 */
    fun onFinishedDismiss() {
        ui = ui.copy(finished = false, dialog = null)
        onExit?.invoke()
    }

    /** 学习页左上角结束按钮：收尾并把已学词应用结果 */
    fun onStop() {
        val s = session ?: return
        s.stopRequested = true
        viewModelScope.launch {
            delay(150)
            finish(s)
        }
    }

    fun consumeToast() {
        if (ui.toast != null) ui = ui.copy(toast = null)
    }

    // ---------------- 内部 ----------------

    private fun armed() = System.currentTimeMillis() >= armedAt

    private class Session(
        val kind: StudyKind,
        val words: List<WordEntity>,
        val learned: MutableList<WordEntity>,
        val everWrong: MutableSet<Long>,
    ) {
        var answered = false
        var wrongThisCard = false
        var resumeNextGroup = false
        var skipToFinal = false
        var stopRequested = false
    }

    private fun answer(ok: Boolean) {
        val s = session ?: return
        if (s.answered || ui.word == null) return
        s.answered = true
        timerDeadline = 0
        if (!ok) {
            s.wrongThisCard = true
            s.everWrong.add(ui.word!!.id)
            ui = ui.copy(revealed = true)
        }
    }

    /** 展示一张卡并等待用户自评（或倒计时结束） */
    private suspend fun runCards(
        cards: List<WordEntity>,
        mode: StudyMode,
        label: String,
    ): Set<Long> {
        val wrong = mutableSetOf<Long>()
        for (i in cards.indices) {
            val s = session ?: break
            if (s.stopRequested) break
            s.answered = false
            s.wrongThisCard = false
            armedAt = System.currentTimeMillis() + 500
            timerDeadline = 0
            ui = ui.copy(
                word = cards[i],
                mode = mode,
                revealed = false,
                progressText = (if (label.isNotEmpty()) "$label · " else "") +
                    "${i + 1}/${cards.size} · ${mode.label}",
                timerText = "",
                timerFraction = 1f,
                timerWarn = false,
            )
            if (mode == StudyMode.LEARN || mode == StudyMode.AUDIO) {
                ui = ui.copy(speakEvent = System.nanoTime())
            }
            if (mode == StudyMode.TEST && timeoutSec > 0) startTimer(timeoutSec)
            // 等待回答
            while (session != null && !s.answered && !s.stopRequested) delay(40)
            if (s.stopRequested || session == null) break
            if (s.wrongThisCard) wrong.add(cards[i].id)
            delay(if (s.wrongThisCard) 1700 else 280)
        }
        timerDeadline = 0
        return wrong
    }

    private fun startTimer(sec: Int) {
        timerTotalMs = sec * 1000
        timerDeadline = System.currentTimeMillis() + timerTotalMs
    }

    init {
        viewModelScope.launch {
            while (true) {
                delay(60)
                tick()
            }
        }
    }

    private fun tick() {
        val deadline = timerDeadline
        if (deadline > 0) {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) {
                timerDeadline = 0
                answer(ok = false)
            } else {
                ui = ui.copy(
                    timerText = ((left + 999) / 1000).toString(),
                    timerFraction = left.toFloat() / timerTotalMs,
                    timerWarn = left < timerTotalMs * 0.4f,
                )
            }
        }
        // 听音模式：朗读约 1.2 秒后启动倒计时
        val s = session
        if (s != null && !s.answered && ui.mode == StudyMode.AUDIO && timerDeadline == 0L &&
            timeoutSec > 0 && System.currentTimeMillis() >= armedAt + 1200
        ) {
            startTimer(timeoutSec)
        }
    }

    private suspend fun showToast(text: String) {
        ui = ui.copy(toast = text)
        delay(1000)
        if (ui.toast == text) ui = ui.copy(toast = null)
    }

    // ---------------- 流程 ----------------

    private suspend fun runNewFlow() {
        val s = session ?: return
        val groups = s.words.chunked(groupSize)
        for (gi in groups.indices) {
            val cur = session ?: return
            if (cur.stopRequested) return
            val label = "第 ${gi + 1} 组"
            var active = groups[gi]
            // 三遍直到全过
            var round = 0
            while (active.isNotEmpty() && round < 10) {
                if (session?.stopRequested != false) return
                round++
                if (round > 1) showToast("这几个再过一遍")
                val bad1 = runCards(active, StudyMode.LEARN, label)
                if (session?.stopRequested != false) return
                val bad2 = runCards(active, StudyMode.AUDIO, label)
                if (session?.stopRequested != false) return
                val bad3 = runCards(active, StudyMode.TEST, label)
                if (session?.stopRequested != false) return
                val bad = (bad1 + bad2 + bad3).toSet()
                if (bad.isEmpty()) break
                active = active.filter { it.id in bad }
            }
            s.learned.addAll(groups[gi])
            if (session?.stopRequested != false) return
            // 回头复习上一组
            if (gi > 0) {
                reviewBatch(groups[gi - 1], "回头看第 $gi 组")
                if (session?.stopRequested != false) return
            }
            // 问是否继续下一组
            if (gi < groups.size - 1) {
                s.resumeNextGroup = false
                s.skipToFinal = false
                ui = ui.copy(
                    dialog = StudyDialog(
                        title = "这一组学完了！",
                        body = "要接着学第 ${gi + 2} 组吗？",
                        confirmLabel = "接着学",
                        dismissLabel = "今天先到这，把学过的再复习一遍",
                    )
                )
                while (session != null && !s.resumeNextGroup && !s.skipToFinal && !s.stopRequested) delay(60)
                if (session?.stopRequested != false) return
                if (s.skipToFinal) break
            }
        }
        runFinalPass()
    }

    /** 只看词说意思（带倒计时），错的重新学直到全对 */
    private suspend fun reviewBatch(cards: List<WordEntity>, label: String) {
        var active = cards
        var round = 0
        while (active.isNotEmpty() && round < 8) {
            if (session?.stopRequested != false) return
            round++
            val wrong = runCards(active, StudyMode.TEST, label)
            if (session?.stopRequested != false) return
            if (wrong.isEmpty()) return
            active = active.filter { it.id in wrong.toSet() }
            learnGroup(active, "再学一遍")
        }
    }

    /** 三遍学习直到全对 */
    private suspend fun learnGroup(cards: List<WordEntity>, label: String) {
        var active = cards
        var round = 0
        while (active.isNotEmpty() && round < 10) {
            if (session?.stopRequested != false) return
            round++
            if (round > 1) showToast("这几个再过一遍")
            val bad1 = runCards(active, StudyMode.LEARN, label)
            if (session?.stopRequested != false) return
            val bad2 = runCards(active, StudyMode.AUDIO, label)
            if (session?.stopRequested != false) return
            val bad3 = runCards(active, StudyMode.TEST, label)
            if (session?.stopRequested != false) return
            val bad = (bad1 + bad2 + bad3).toSet()
            if (bad.isEmpty()) return
            active = active.filter { it.id in bad }
        }
    }

    /** 本次全部词的最后一遍 */
    private suspend fun runFinalPass() {
        val s = session ?: return
        var active = s.learned.ifEmpty { s.words }
        var round = 0
        while (active.isNotEmpty() && round < 8) {
            if (session?.stopRequested != false) return
            round++
            if (round > 1) showToast("最后再把没记住的过一遍")
            val wrong = runCards(active, StudyMode.TEST, "总复习")
            if (session?.stopRequested != false) return
            if (wrong.isEmpty()) break
            active = active.filter { it.id in wrong.toSet() }
            if (active.isEmpty()) break
            learnGroup(active, "重新学")
        }
        finish(s)
    }

    private fun finish(s: Session) {
        val passed = (s.learned.ifEmpty { s.words }).map { it.id }
        val result = SessionResult(passedIds = passed, everWrongIds = s.everWrong.toList())
        session = null
        ui = ui.copy(
            active = false,
            finished = true,
            dialog = StudyDialog(
                title = "今天全部过关了！🎉",
                body = "这一轮一共 ${passed.size} 个词。\n明天会安排 ${passed.size} 个词的复习，别忘了。",
                confirmLabel = "回到首页",
            ),
        )
        onFinished?.invoke(result)
    }
}
