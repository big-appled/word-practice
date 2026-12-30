package com.example.word_practice.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.word_practice.data.Dates
import com.example.word_practice.data.WordRepository
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(
    repo: WordRepository,
    onStartNew: () -> Unit,
    onStartReview: () -> Unit,
) {
    val all by repo.allWords.collectAsState(initial = emptyList())
    val newCount by repo.newCount.collectAsState(initial = 0)
    val dueCount by repo.dueCount(Dates.today()).collectAsState(initial = 0)

    val learned = all.count { it.stage > 0 }
    val wrongTotal = all.sumOf { it.wrongCount }
    val week = all.count { it.lastAt != null && it.lastAt!! >= Dates.addDays(-7) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = greeting(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "今天要复习 ${dueCount} 个词，还有 ${newCount} 个新词没学",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (dueCount > 0) {
            Button(onClick = onStartReview, modifier = Modifier.fillMaxWidth()) {
                Text("开始今日复习（$dueCount 个到期）")
            }
        }
        Button(
            onClick = onStartNew,
            enabled = newCount > 0,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (newCount > 0) "学习新词（剩 $newCount 个）" else "没有新词了")
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("学习统计", fontWeight = FontWeight.Bold)
                StatRow("词库总数", "${all.size}")
                StatRow("已学过", "$learned")
                StatRow("未学新词", "$newCount")
                StatRow("待复习", "$dueCount")
                StatRow("本周学习", "$week")
                StatRow("累计答错", "$wrongTotal")
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val part = when (h) {
        in 5..11 -> "早上好"
        in 12..13 -> "中午好"
        in 14..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }
    return "$part，该背单词啦"
}
