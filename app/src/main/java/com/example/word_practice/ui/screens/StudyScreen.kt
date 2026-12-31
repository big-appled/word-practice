package com.example.word_practice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.word_practice.study.StudyMode
import com.example.word_practice.study.StudyViewModel

@Composable
fun StudyScreen(
    vm: StudyViewModel,
    speak: (String) -> Unit,
    onStop: () -> Unit,
) {
    val ui = vm.ui

    // 朗读请求
    LaunchedEffect(ui.speakEvent) {
        if (ui.speakEvent != 0L) ui.word?.let { speak(it.term) }
    }

    if (!ui.active && !ui.finished && ui.word == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        // 顶部：结束 + 进度
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.onStop(); onStop() }) {
                Icon(Icons.Default.Close, contentDescription = "结束")
            }
            Spacer(Modifier.weight(1f))
            Text(ui.progressText, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(8.dp))
        // 倒计时条
        LinearProgressIndicator(
            progress = { ui.timerFraction },
            modifier = Modifier.fillMaxWidth(),
            color = if (ui.timerWarn) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
        )
        if (ui.timerText.isNotEmpty()) {
            Text(
                ui.timerText,
                modifier = Modifier.align(Alignment.End),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Spacer(Modifier.height(24.dp))

        // 单词卡区域
        val word = ui.word
        if (word != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (ui.mode != StudyMode.AUDIO || ui.revealed) {
                        Text(
                            text = word.term,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.clickable { vm.onWordClick() },
                        )
                    } else {
                        // 听音模式：显示喇叭
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "听发音",
                            modifier = Modifier
                                .clickable { vm.onSpeakerClick() }
                                .padding(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "听发音，说出意思，然后读一遍这个词",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { vm.onSpeakerClick() }) { Text("再听一遍") }
                    }

                    if (ui.revealed) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = word.meaning,
                            fontSize = 22.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (word.note.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                word.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = when (ui.mode) {
                                StudyMode.LEARN -> "点一下单词看意思，然后大声读出来、说出中文"
                                StudyMode.AUDIO -> ""
                                StudyMode.TEST -> "读出单词，再说出意思"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // 自评按钮
        val (yesLabel, noLabel) = if (ui.mode == StudyMode.LEARN) "会了" to "还不会"
        else "说出来啦" to "没想起来"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedButton(
                onClick = vm::onNo,
                modifier = Modifier.weight(1f),
            ) { Text(noLabel) }
            Button(
                onClick = vm::onYes,
                modifier = Modifier.weight(1f),
            ) { Text(yesLabel) }
        }
    }

    // toast 提示
    ui.toast?.let { msg ->
        LaunchedEffect(msg) {
            kotlinx.coroutines.delay(900)
            vm.consumeToast()
        }
        Dialog(onDismissRequest = {}) {
            Surface(shape = RoundedCornerShape(12.dp)) {
                Text(
                    msg,
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }

    // 对话弹窗（继续学/结束 或 完成）
    ui.dialog?.let { d ->
        if (d.confirmLabel.isEmpty()) return@let
        AlertDialog(
            onDismissRequest = {},
            title = { Text(d.title) },
            text = { Text(d.body) },
            confirmButton = {
                TextButton(onClick = vm::onDialogConfirm) { Text(d.confirmLabel) }
            },
            dismissButton = d.dismissLabel?.let {
                { TextButton(onClick = vm::onDialogDismiss) { Text(it) } }
            },
        )
    }

    // 完成弹窗
    if (ui.finished) {
        AlertDialog(
            onDismissRequest = vm::onFinishedDismiss,
            title = { Text(ui.dialog?.title ?: "完成") },
            text = { Text(ui.dialog?.body ?: "") },
            confirmButton = {
                TextButton(onClick = vm::onFinishedConfirm) { Text(ui.dialog?.confirmLabel ?: "好") }
            },
            dismissButton = {
                ui.dialog?.dismissLabel?.let {
                    TextButton(onClick = vm::onFinishedDismiss) { Text(it) }
                }
            },
        )
    }
}
