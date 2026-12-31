package com.example.word_practice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.word_practice.data.AppDatabase
import com.example.word_practice.data.SettingsRepository
import com.example.word_practice.data.WordRepository
import com.example.word_practice.study.StudyViewModel
import com.example.word_practice.ui.screens.HomeScreen
import com.example.word_practice.ui.screens.LogViewerScreen
import com.example.word_practice.ui.screens.SettingsScreen
import com.example.word_practice.ui.screens.StudyScreen
import com.example.word_practice.ui.screens.WordsScreen
import com.example.word_practice.ui.theme.WordpracticeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repo: WordRepository
    private lateinit var settings: SettingsRepository
    private lateinit var speaker: Speaker
    private lateinit var studyFactory: StudyViewModelFactory

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AppDatabase.get(this)
        repo = WordRepository(db.wordDao())
        settings = SettingsRepository(this)
        AppLog.init(this)
        speaker = Speaker(this)
        studyFactory = StudyViewModelFactory(repo)

        setContent {
            WordpracticeTheme {
                WordpracticeApp(repo, settings, speaker, studyFactory)
            }
        }
    }

    override fun onDestroy() {
        speaker.shutdown()
        super.onDestroy()
    }
}

class StudyViewModelFactory(private val repo: WordRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return StudyViewModel(repo) as T
    }
}

@Composable
fun WordpracticeApp(
    repo: WordRepository,
    settings: SettingsRepository,
    speaker: Speaker,
    studyFactory: StudyViewModelFactory,
) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.HOME) }
    var showLogs by rememberSaveable { mutableStateOf(false) }
    val studyViewModel: StudyViewModel = viewModel(factory = studyFactory)
    val scope = rememberCoroutineScope()

    studyViewModel.groupSize = settings.groupSize
    studyViewModel.timeoutSec = settings.timeoutSec
    studyViewModel.newPerSession = settings.newPerSession
    studyViewModel.shuffleNew = settings.shuffleNewWords

    // 学习页隐藏底部导航（学习全屏进行）
    val inStudy = currentDestination == AppDestinations.STUDY

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (!inStudy) {
                NavigationBar {
                    AppDestinations.entries.forEach { dest ->
                        if (dest == AppDestinations.STUDY) return@forEach
                        NavigationBarItem(
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                            selected = dest == currentDestination,
                            onClick = { currentDestination = dest },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        // 内容消费 Scaffold 的内边距（状态栏、导航栏），避免与系统状态栏重叠
        Box(Modifier.padding(innerPadding)) {
            when (currentDestination) {
                AppDestinations.HOME -> HomeScreen(
                    repo = repo,
                    onStartNew = { currentDestination = AppDestinations.STUDY },
                    onStartReview = { currentDestination = AppDestinations.STUDY },
                )

                AppDestinations.STUDY -> {
                    LaunchedEffect(Unit) {
                        val due = repo.dueWords()
                        if (due.isNotEmpty()) {
                            studyViewModel.startReview(
                                onFinished = { result ->
                                    scope.launch {
                                        repo.applyPassed(result.passedIds)
                                        repo.bumpWrong(result.everWrongIds)
                                    }
                                },
                                onExit = { currentDestination = AppDestinations.HOME },
                            )
                        } else {
                            studyViewModel.startNew(
                                onFinished = { result ->
                                    scope.launch {
                                        repo.applyPassed(result.passedIds)
                                        repo.bumpWrong(result.everWrongIds)
                                    }
                                },
                                onExit = { currentDestination = AppDestinations.HOME },
                            )
                        }
                    }
                    StudyScreen(
                        vm = studyViewModel,
                        speak = { speaker.setAccent(settings.accent); speaker.speak(it) },
                        onStop = { },
                    )
                }

                AppDestinations.WORDS -> WordsScreen(repo, settings)

                AppDestinations.SETTINGS -> {
                    if (showLogs) {
                        LogViewerScreen(onBack = { showLogs = false })
                    } else {
                        SettingsScreen(
                            settings = settings,
                            onOpenLogs = { showLogs = true },
                        )
                    }
                }
            }
        }
    }
}

enum class AppDestinations(
    val label: String,
    val icon: ImageVector,
) {
    HOME("首页", Icons.Default.Home),
    STUDY("学习", Icons.Default.PlayArrow),
    WORDS("词库", Icons.Default.AutoStories),
    SETTINGS("设置", Icons.Default.Settings),
}
