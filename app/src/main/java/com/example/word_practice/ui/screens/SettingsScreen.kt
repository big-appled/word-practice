package com.example.word_practice.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.word_practice.AppLog
import com.example.word_practice.data.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(settings: SettingsRepository, onOpenLogs: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var tapCount by remember { mutableIntStateOf(0) }
    var shuffleNewWords by remember { mutableStateOf(settings.shuffleNewWords) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("学习设置", fontWeight = FontWeight.Bold)
                SettingSlider(
                    title = "每组词数",
                    value = settings.groupSize,
                    range = 3..10,
                    onChange = { settings.groupSize = it },
                )
                SettingSlider(
                    title = "每次学新词数",
                    value = settings.newPerSession,
                    range = 5..30,
                    onChange = { settings.newPerSession = it },
                )
                SettingSlider(
                    title = "看词自测倒计时（秒，0 为关闭）",
                    value = settings.timeoutSec,
                    range = 0..10,
                    onChange = { settings.timeoutSec = it },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("新词乱序背诵")
                        Text(
                            "开启后每次学新词都从全部未学词中随机抽取，已加入的存量词也会打乱",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = shuffleNewWords,
                        onCheckedChange = {
                            shuffleNewWords = it
                            settings.shuffleNewWords = it
                        },
                    )
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("发音", fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("口音", modifier = Modifier.weight(1f))
                    SingleChoiceSegmentedButtonRow {
                        SegmentedButton(
                            selected = settings.accent == "us",
                            onClick = { settings.accent = "us" },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) { Text("美音") }
                        SegmentedButton(
                            selected = settings.accent == "uk",
                            onClick = { settings.accent = "uk" },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) { Text("英音") }
                    }
                }
                Text(
                    "朗读使用系统语音合成（TTS）。如听不到声音，请在系统设置中安装英文语音数据。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            "数据全部保存在本机（Room 数据库），无需账号登录。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // 连续点击 5 次打开日志查看器
        Text(
            "v1.0 · 本地背单词",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            tapCount++
                            if (tapCount >= 5) {
                                tapCount = 0
                                onOpenLogs()
                            } else {
                                scope.launch {
                                    delay(2000)
                                    tapCount = 0
                                }
                            }
                        },
                    )
                },
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun LogViewerScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回")
            }
            Text("运行日志", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { AppLog.clear() }) {
                Text("清空", style = MaterialTheme.typography.labelMedium)
            }
        }
        Card(Modifier.fillMaxSize()) {
            Text(
                text = remember { AppLog.readAll() },
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

@Composable
private fun SettingSlider(
    title: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
) {
    var v by remember(value) { mutableIntStateOf(value) }
    var f by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f))
            Text(
                if (range.first == 0 && v == 0) "关闭" else "$v",
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = f,
            onValueChange = {
                f = it
                v = it.toInt()
            },
            onValueChangeFinished = { onChange(v) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}
