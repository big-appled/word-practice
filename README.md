# 背单词（Word Practice）

一个给孩子记背单词的安卓应用，Jetpack Compose 开发。功能设计参考 `ref/` 文件夹里的网页版「单词小课堂」（仅实现其本地部分，不含账号登录与云同步）。

## 功能

- **三遍学习法**：5 个词一组，① 看词 + 自动朗读，点词看中文；② 只听发音说意思；③ 看词自己读、说意思（默认 5 秒倒计时，没说出算不认识）
- 卡壳的词当场重学，直到这一组全过；学完下一组回头复习上一组；结束前把学过的词全部再考一遍
- **艾宾浩斯复习**：过关的词按 1 → 3 → 7 → 15 → 30 → 60 天自动安排复习，首页显示“今天要复习”
- **加词**：手动添加；粘贴“英文 中文”词表批量导入；内置 1739 个托福常用词按 50 词一单元加入或搜索单独加
- **词库管理**：搜索、修改（可勾选“改回新词重新学”）、删除、一键清空
- 判对错方式：孩子说出来后自己（或家长）点“说出来啦 / 没想起来”，不做自动判分
- 数据全部保存在本机（Room 数据库），无需账号、无需联网

## 技术栈

- Kotlin + Jetpack Compose（Material 3）
- Room（本地数据库）+ Kotlin 协程 / Flow
- Android TextToSpeech（单词发音，支持美音 / 英音切换）
- 最低支持 Android 10（API 29）

## 项目结构

```
app/src/main/java/com/example/word_practice/
├── MainActivity.kt          # 入口 + 底部导航（首页/学习/词库/设置）
├── Speaker.kt               # TTS 发音
├── data/                    # Room 数据层
│   ├── WordEntity.kt        # 词条模型（含复习阶段/到期日）
│   ├── WordDao.kt
│   ├── AppDatabase.kt
│   ├── WordRepository.kt    # 业务逻辑 + 艾宾浩斯调度
│   ├── SettingsRepository.kt# 学习设置（SharedPreferences）
│   ├── ToeflWords.kt        # 内置 1739 托福词
│   └── Dates.kt
├── study/
│   └── StudyViewModel.kt    # 学习会话状态机（三遍流程/重学/总复习）
└── ui/screens/              # 四个页面的 Compose 界面
ref/                         # 参考的网页版项目（不纳入版本控制）
```

## 构建

```bash
./gradlew :app:assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 日常使用

1. 先去「词库 → 添加生词」或「托福词库」加入单词
2. 首页先“开始今日复习”（有到期词时），再“学习新词”
3. 设置页可调：每组词数、每次新词数、自测倒计时秒数、英美音
