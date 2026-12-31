package com.example.word_practice.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.word_practice.data.GAOKAO_WORDS
import com.example.word_practice.data.SettingsRepository
import com.example.word_practice.data.TOEFL_WORDS
import com.example.word_practice.data.WordEntity
import com.example.word_practice.data.WordRepository
import com.example.word_practice.data.ZHONGKAO_WORDS
import kotlinx.coroutines.launch

private const val WORD_UNIT = 50

@Composable
fun WordsScreen(repo: WordRepository, settings: SettingsRepository) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("我的词库") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("添加生词") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("中考词库") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("高考词库") })
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("托福词库") })
        }
        when (tab) {
            0 -> BankTab(repo)
            1 -> ImportTab(repo, settings)
            2 -> WordListTab(repo, "中考", ZHONGKAO_WORDS, settings)
            3 -> WordListTab(repo, "高考", GAOKAO_WORDS, settings)
            4 -> WordListTab(repo, "托福", TOEFL_WORDS, settings)
        }
    }
}

// ---------------- 我的词库 ----------------

@Composable
private fun BankTab(repo: WordRepository) {
    val scope = rememberCoroutineScope()
    val all by repo.allWords.collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<WordEntity?>(null) }
    var deleting by remember { mutableStateOf<WordEntity?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val filtered = remember(all, query) {
        if (query.isBlank()) all
        else all.filter {
            it.term.contains(query, true) || it.meaning.contains(query, true)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("搜索英文或中文") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "共 ${filtered.size} 词",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showClearConfirm = true }) { Text("一键清空") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.id }) { w ->
                Card(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editing = w },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(w.term, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                WordBadges(w)
                            }
                            Text(
                                w.meaning,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { deleting = w }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    // 编辑弹窗
    editing?.let { w ->
        EditWordDialog(
            word = w,
            onDismiss = { editing = null },
            onSave = { term, meaning, note, reset ->
                scope.launch {
                    repo.updateWord(w.copy(term = term, meaning = meaning, note = note))
                    if (reset) repo.resetToNew(w.id)
                    editing = null
                    message = "已保存"
                }
            },
        )
    }

    // 删除确认
    deleting?.let { w ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除单词") },
            text = { Text("确定删除 “${w.term}” 吗？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.deleteWord(w.id) }
                    deleting = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空词库") },
            text = { Text("确定清空全部 ${all.size} 个词吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.clearAll() }
                    showClearConfirm = false
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("取消") } },
        )
    }

    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("好") } },
        )
    }
}

@Composable
private fun WordBadges(w: WordEntity) {
    val badges = buildList {
        if (w.stage == 0) add("新词")
        else if (w.stage >= 6) add("已掌握")
        else add("复习${w.stage}")
        if (w.dueDate != null && w.stage > 0) add(w.dueDate)
    }
    badges.forEach {
        Text(
            " $it",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun EditWordDialog(
    word: WordEntity,
    onDismiss: () -> Unit,
    onSave: (term: String, meaning: String, note: String, resetToNew: Boolean) -> Unit,
) {
    var term by remember { mutableStateOf(word.term) }
    var meaning by remember { mutableStateOf(word.meaning) }
    var note by remember { mutableStateOf(word.note) }
    var reset by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑单词") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = term,
                    onValueChange = { term = it },
                    label = { Text("英文") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = meaning,
                    onValueChange = { meaning = it },
                    label = { Text("中文意思") },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（也算对的说法等）") },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(
                        checked = reset,
                        onCheckedChange = { reset = it },
                    )
                    Text("改回新词重新学")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(term.trim(), meaning.trim(), note.trim(), reset) }) {
                Text("保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

// ---------------- 添加生词 ----------------

@Composable
private fun AddOrderSelector(shuffle: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "添加顺序",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(
                selected = !shuffle,
                onClick = { onChange(false) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text("顺序") }
            SegmentedButton(
                selected = shuffle,
                onClick = { onChange(true) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text("乱序") }
        }
    }
}

@Composable
private fun ImportTab(repo: WordRepository, settings: SettingsRepository) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var shuffleImport by remember { mutableStateOf(settings.addShuffle) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("手动添加", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = term,
            onValueChange = { term = it },
            label = { Text("英文单词") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = meaning,
            onValueChange = { meaning = it },
            label = { Text("中文意思") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("备注（可选）") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                scope.launch {
                    if (repo.addWord(term, meaning, note)) {
                        message = "已添加 $term"
                        term = ""; meaning = ""; note = ""
                    } else {
                        message = "添加失败：单词为空或已存在"
                    }
                }
            },
            enabled = term.isNotBlank() && meaning.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("添加") }

        Spacer(Modifier.height(8.dp))
        Text("批量导入词表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "每行一个词：英文 中文（例如 borrow 借入；借来）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AddOrderSelector(shuffle = shuffleImport) {
            shuffleImport = it
            settings.addShuffle = it
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 6,
            placeholder = { Text("abandon 放弃；遗弃`nabnormal 异常的") },
        )
        Button(
            onClick = {
                scope.launch {
                    val n = repo.importWordList(text, shuffleImport)
                    message = if (n > 0) "成功导入 $n 个词" else "没有识别到有效词行"
                    if (n > 0) text = ""
                }
            },
            enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("导入") }
    }

    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("好") } },
        )
    }
}

// ---------------- 内置词库（中考 / 高考 / 托福） ----------------

@Composable
private fun WordListTab(
    repo: WordRepository,
    label: String,
    wordList: List<Pair<String, String>>,
    settings: SettingsRepository,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var addShuffle by remember { mutableStateOf(settings.addShuffle) }
    val all by repo.allWords.collectAsState(initial = emptyList())
    val addedSet = remember(all) { all.map { it.term.lowercase() }.toSet() }

    val results = remember(query, wordList) {
        if (query.isBlank()) emptyList()
        else wordList.filter {
            it.first.contains(query, true) || it.second.contains(query)
        }.take(60)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label + "词库：共 " + wordList.size + " 词，已加入 " + addedSet.size + " 词。按 50 词一单元加入，也可以搜索后单独加。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("搜索英文或中文") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
        )
        if (query.isBlank()) {
            AddOrderSelector(shuffle = addShuffle) {
                addShuffle = it
                settings.addShuffle = it
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val n = repo.addToeflWords(wordList, addShuffle)
                        message = if (n > 0) {
                            if (addShuffle) "已乱序加入 $n 个词" else "加入了 $n 个词"
                        } else "词都在词库里了"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("把全部 ${wordList.size} 词加入词库") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(wordList.size / WORD_UNIT + if (wordList.size % WORD_UNIT == 0) 0 else 1) { unitIndex ->
                    val part = wordList.subList(
                        unitIndex * WORD_UNIT,
                        minOf((unitIndex + 1) * WORD_UNIT, wordList.size),
                    )
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("第 ${unitIndex + 1} 单元", fontWeight = FontWeight.Bold)
                                Text(
                                    part.first().first + " ~ " + part.last().first,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    val n = repo.addToeflWords(part, addShuffle)
                                    message = if (n > 0) "加入了 $n 个词" else "这个单元的词都在词库里了"
                                }
                            }) { Text("加入") }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(results, key = { it.first }) { (t, m) ->
                    val added = t.lowercase() in addedSet
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t, fontWeight = FontWeight.Bold)
                                Text(
                                    m,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val n = repo.addToeflWords(listOf(t to m))
                                        if (n > 0) message = "已加入 $t"
                                    }
                                },
                                enabled = !added,
                            ) { Text(if (added) "已加入" else "加入") }
                        }
                    }
                }
            }
            if (results.isEmpty()) Text("没有匹配的词")
        }
    }

    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("好") } },
        )
    }
}
