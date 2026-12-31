package com.example.word_practice.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.word_practice.AppLog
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
    /** 每次学习新词数量（默认 10，即两组） */
    var newPerSession = 10
    /** 开启后新词从所有未学词中随机抽取（不按加入顺序） */
    var shuffleNew = false

    private var session: Session? = null
    private var onFinished: ((SessionResult) -> Unit)? = null
    private var onExit: (() -> Unit)? = null

    private var armedAt = 0L
    private var timerDeadline = 0L
    private var timerTotalMs = 1
    /** runCards 中途退出时已回答过的词，onStop 时补进 learned */
    private var pendingAnswered: Set<Long> = emptySet()

    fun startNew(onFinished: (SessionResult) -> Unit, onExit: () -> Unit) {
        viewModelScope.launch {
            val pool = repo.newWords(shuffleNew)
            if (pool.isEmpty()) return@launch
            // 每次只取一组，学完后由用户选择是否再学一组
            begin(StudyKind.NEW, pool.take(groupSize), onFinished, onExit)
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
        pendingAnswered = emptySet()
        // learned 从空开始，实际学完一组后才加入
        session = Session(kind, words, mutableListOf(), mutableSetOf())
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

    /** 完成弹窗 confirm：再学一组 */
    fun onFinishedConfirm() {
        if (ui.dialog == null) return
        ui = ui.copy(finished = false, dialog = null)
        val cb = onFinished
        val exit = onExit
        onFinished = null
        onExit = null
        startNew(
            onFinished = { result -> cb?.invoke(result) },
            onExit = { exit?.invoke() },
        )
    }

    /** 完成弹窗 dismiss：返回首页 */
    fun onFinishedDismiss() {
        ui = ui.copy(finished = false, dialog = null)
        onExit?.invoke()
    }

    /** 学习页左上角结束按钮：立刻收尾，把已答过的词计入已学 */
    fun onStop() {
        val s = session ?: return
        if (s.stopRequested) return
        s.stopRequested = true
        // 把中途已回答但未走完三遍的词补进 learned
        val already = s.learned.map { it.id }.toSet()
        val toAdd = s.words.filter { it.id in pendingAnswered && it.id !in already }
        s.learned.addAll(toAdd)
        finish(s)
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
        var answeredCount = 0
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
            answeredCount++
            if (s.wrongThisCard) wrong.add(cards[i].id)
            delay(if (s.wrongThisCard) 1700 else 280)
        }
        timerDeadline = 0
        // 中途退出：只把实际回答过的词计入已学，未答的保持新词状态
        val answered = cards.take(answeredCount).map { it.id }.toSet()
        pendingAnswered = (pendingAnswered + answered).toSet()
        return wrong + answered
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
        // 每次只学一组（words 本身就是 startNew 取的一组）
        val group = s.words
        val label = "第 1 组"
        var active = group
        var answeredAll = false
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
            if (bad.isEmpty()) { answeredAll = true; break }
            active = active.filter { it.id in bad }
        }
        if (session?.stopRequested != false) return
        if (answeredAll) {
            s.learned.addAll(group)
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
        var active = s.learned.toList().ifEmpty { return finish(s) }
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
        val passed = s.learned.map { it.id }
        AppLog.d("StudyVM", "finish: words=${s.words.size} learned=${s.learned.size} passed=$passed")
        val result = SessionResult(passedIds = passed, everWrongIds = s.everWrong.toList())
        session = null
        pendingAnswered = emptySet()
        ui = ui.copy(
            active = false,
            finished = true,
            word = null,
            dialog = StudyDialog(
                title = "今天全部过关了！🎉",
                body = "这一轮一共 ${passed.size} 个词。\n明天会安排 ${passed.size} 个词的复习，别忘了。",
                confirmLabel = "再学一组",
                dismissLabel = "今天到这了",
            ),
        )
        onFinished?.invoke(result)
    }
}
