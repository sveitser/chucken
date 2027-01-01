package dev.canto

import kotlin.math.roundToInt

val Interface.strings: Strings
    get() = when (this) {
        Interface.English -> EnglishStrings
        Interface.Simplified -> SimplifiedStrings
        Interface.Traditional -> TraditionalStrings
    }

/** Everything the app says, so that a language missing something does not compile. */
interface Strings {
    fun lang(lang: Lang): String
    val english: String
    val back: String
    val settings: String

    // Home
    val study: String
    val left: String
    fun learnMore(count: Int): String
    val done: String
    val road: String
    val stats: String
    fun answersToday(count: Int): String
    fun today(time: String, streak: Int): String
    fun makeup(review: Int, new: Int): String

    // Topics
    val topic: String
    val allTopics: String
    fun topic(topic: Topic): String
    fun cardCount(count: Int): String
    /** Says what is played there, as the cards do not. */
    fun road(topic: Topic?) = if (topic == null) road else "$road · ${topic(topic)}"
    fun tones(topic: Topic?) = if (topic == null) tones else "$tones · ${topic(topic)}"

    // Tones
    val tones: String
    /** Of the tones 1 to 6. */
    val toneNames: List<String>
    fun whichTone(character: String): String
    /** For a syllable that is only heard. */
    val whichHeard: String
    /** For a syllable that shows without its tone. */
    val whichWord: String
    /** What to practise tones with. */
    val toneAsks: String
    val sounds: String
    val words: String
    val sentences: String
    fun drill(drill: Drill) = when (drill) {
        Drill.Sounds -> sounds
        Drill.Words -> words
        Drill.Sentences -> sentences
    }
    /** How to hear a syllable: only it, or the word it is in. */
    val alone: String
    val wholeWord: String
    fun voice(number: Int): String
    val voiceHow: String
    val begin: String
    val needsRecordings: String
    /** The tones 2 and 5 as one. */
    val risingTones: String
    /** The tones 3 and 6 as one. */
    val levelTones: String
    fun toneName(tones: List<Int>) = if (tones.size == 1) toneNames[tones[0] - 1] else if (2 in tones) risingTones else levelTones
    /** [tone] is null after a whole word, which has more than one. */
    fun itsTone(reading: String, tone: Int?): String
    /** For when the choice left open which tone it is. */
    fun rightTone(reading: String, tone: Int?): String
    fun toneScore(right: Int, total: Int): String
    /** Shows the tone answered before again. */
    val lookBack: String
    /** On from there. */
    val lookOn: String
    val onlySyllable: String
    /** A tone or its sound seems wrong. */
    val flagTone: String
    val flaggedTone: String
    val right: String
    val wrong: String

    // Recordings
    val getRecordings: String
    fun recordingsSize(count: Int, megabytes: Int): String
    fun downloading(have: Int, all: Int): String
    val downloadFailed: String
    fun recordings(count: Int): String

    // Study
    fun leftToday(count: Int): String
    val undo: String
    val markWrong: String
    val report: String
    val share: String
    val remove: String
    val tapWrong: String
    val voice: String
    val unflag: String
    fun noVoice(lang: Lang): String
    val getVoice: String
    fun playLang(lang: Lang): String
    val playing: String
    val copy: String
    val lookUp: String
    val notInDictionary: String
    fun copyText(text: String): String
    val showMeaning: String
    val showCantonese: String
    val cross: String
    val soon: String
    val tick: String
    fun shows(shows: Shows): String
    fun then(then: Then): String
    val thenMore: String
    fun inDays(days: Int): String
    fun reviewed(count: Int): String
    fun nextReview(days: Int): String
    val seeStats: String

    // On the road
    val silent: String
    val previous: String
    val pause: String
    val play: String
    val next: String
    val earlier: String
    val later: String

    // Settings
    val recorded: String
    val engine: String
    val phoneDefault: String
    val speed: String
    val autoSpeak: String
    val learning: String
    val newPerDay: String
    val soundOnly: String
    fun soundAfter(answers: Int): String
    fun learnedOn(day: Int?): String
    val always: String
    val never: String
    val mixTones: String
    val mixTonesDetail: String
    val fourTones: String
    val fourTonesDetail: String
    val toneSeconds: String
    fun seconds(seconds: Float): String
    val allCards: String
    val card: String
    val front: String
    val meaning: String
    val romanization: String
    val font: String
    val toneColors: String
    val script: String
    val problems: String
    fun problems(count: Int): String
    val clear: String
    val export: String
    val appearance: String
    val language: String
    val theme: String
    fun theme(theme: ThemeMode): String
    val colors: String
    fun colors(colors: ColorTheme) = when (colors) {
        ColorTheme.Neon -> neon
        ColorTheme.Phone -> phoneColors
        ColorTheme.RosePine -> "Rosé Pine"
        else -> colors.name
    }
    val neon: String
    val phoneColors: String
    val noneInstalled: String
    val loading: String
    fun voiceOf(lang: Lang): String
    fun voiceNumber(number: Int, taiwan: Boolean): String
    val notDownloaded: String
    val needsInternet: String
    val onPhone: String
    val moreVoices: String
    val collapse: String
    val expand: String

    // Backup
    val sync: String
    val syncDevices: String
    val syncOff: String
    val showCode: String
    val showCodeHow: String
    val scanCode: String
    val scanCodeHow: String
    val notACode: String
    val noCamera: String
    val connected: String
    val join: String
    val joinHow: String
    val connect: String
    /** The browser refuses to store more. */
    val notSaved: String
    fun syncState(state: SyncState): String
    val backup: String
    val keepBackup: String
    val chooseBackup: String
    val backupFailed: String
    val saving: String
    /** At a day and a time like 09:05. */
    fun saved(month: Int, day: Int, time: String): String
    val stop: String
    val merge: String
    val googleBackup: String
    val notABackup: String
    val mergeTitle: String
    fun mergeText(studied: Int, own: Int): String
    val merged: String
    val add: String
    val cancel: String
    val ok: String

    // Stats
    val studied: String
    fun ofCards(count: Int): String
    val time: String
    fun timeToday(time: String): String
    val streak: String
    fun days(count: Int): String
    val todayIncluded: String
    val todayMissing: String
    val knew: String
    fun ofAnswers(count: Int): String
    val solid: String
    val solidDetail: String
    val due: String
    val dueDetail: String
    val vocabulary: String
    fun words(count: Int): String
    fun share(percent: Int): String
    /** The graph, for a screen reader. */
    fun growth(from: Int, since: String, to: Int): String
    val growthLater: String
    val answersADay: String

    // Tone stats
    fun ofLast(count: Int): String
    /** How it was before. */
    fun percentOn(percent: Int, day: String): String
    fun guessing(percent: Int): String
    val eachTone: String
    /** A page about one tone. */
    fun toneTitle(tone: Int): String
    val rightOverTime: String
    /** What was chosen for [tone] in one of the ways to practise. */
    fun pickedFor(tone: Int, drill: Drill): String
    val pickedLater: String
    val tonesLater: String
    /** The graph, for a screen reader. */
    fun percents(from: Int, since: String, to: Int): String
    fun answers(count: Int): String
    fun day(month: Int, day: Int): String
    val today: String
    fun duration(minutes: Int, any: Boolean): String

    // Cards
    val cards: String
    val addCard: String
    fun search(count: Int): String
    val noMatch: String
    val putBack: String
    val edit: String
    val newCard: String
    val editCard: String
    val mandarinField: String
    val pinyin: String
    val pinyinHint: String
    val jyutping: String
    val jyutpingHint: String
    val save: String
    val delete: String
    val deleteTitle: String
    val deleteText: String
    val deleteYes: String
    val deleteNo: String
}

/** To one place after the point, and none for a whole number. */
private fun short(number: Float) = "${(number * 10).roundToInt() / 10.0}".removeSuffix(".0")

private object EnglishStrings : Strings {
    /** 1,000 */
    private fun grouped(n: Int) = "$n".reversed().chunked(3).joinToString(",").reversed()
    private fun count(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "${grouped(n)} $many"

    override fun lang(lang: Lang) = lang.name
    override val english = "English"
    override val back = "Back"
    override val settings = "Settings"

    override val study = "Study"
    override val left = "left today"
    override fun learnMore(count: Int) = "Learn $count more"
    override val done = "Done for today"
    override val road = "On the road"
    override val tones = "Tones"
    override val toneNames = listOf("high", "rising", "mid", "low falling", "low rising", "low")
    override val risingTones = "rising"
    override val levelTones = "level"
    override fun whichTone(character: String) = "Which tone is $character?"
    override val whichHeard = "Which tone do you hear?"
    override val whichWord = "Which one was it?"
    override val toneAsks = "Practise with"
    override val sounds = "Sounds"
    override val words = "Words"
    override val alone = "Alone"
    override val wholeWord = "Whole word"
    override val sentences = "Sentences"
    override fun voice(number: Int) = "Voice $number"
    override val voiceHow = "Listen to how high and how low it goes. Next come single syllables of this voice."
    override val begin = "Start"
    override val needsRecordings = "This needs the recordings."
    override fun itsTone(reading: String, tone: Int?) = "It's $reading${tone?.let { ", " + toneNames[it - 1] }.orEmpty()}"
    override fun rightTone(reading: String, tone: Int?) = "Right, $reading${tone?.let { ", " + toneNames[it - 1] }.orEmpty()}"
    override fun toneScore(right: Int, total: Int) = "$right of $total right"
    override val lookBack = "Last answer"
    override val lookOn = "Next"
    override val onlySyllable = "Syllable"
    override val flagTone = "Report as wrong"
    override val flaggedTone = "Reported as wrong, tap to take back"
    override val right = "Right"
    override val wrong = "Wrong"
    override val stats = "Stats"
    override fun answersToday(count: Int) = if (count == 1) "answer today" else "answers today"
    override fun today(time: String, streak: Int) = "$time, $streak-day streak"
    override fun makeup(review: Int, new: Int) = listOfNotNull("$review to review".takeIf { review > 0 }, "$new new".takeIf { new > 0 }).joinToString(", ")

    override val topic = "Topic"
    override val allTopics = "All topics"
    override fun topic(topic: Topic) = when (topic) {
        Topic.Swearing -> "Swearing"
        Topic.Arguing -> "Arguing"
        Topic.Greetings -> "Hello, thanks, sorry"
        Topic.Phone -> "Phone and messages"
        Topic.Food -> "Food and drink"
        Topic.Cooking -> "Cooking"
        Topic.EatingOut -> "Eating out"
        Topic.Shopping -> "Shopping"
        Topic.Money -> "Money"
        Topic.Work -> "Work"
        Topic.School -> "School and languages"
        Topic.Home -> "Home"
        Topic.Family -> "Family"
        Topic.Love -> "Love and dating"
        Topic.Feelings -> "Feelings"
        Topic.Health -> "Health"
        Topic.Looks -> "Clothes and looks"
        Topic.Time -> "Time and dates"
        Topic.Transport -> "Getting around"
        Topic.Travel -> "Travel"
        Topic.Nature -> "Nature and weather"
        Topic.Leisure -> "Free time"
        Topic.News -> "News and crime"
    }
    override fun cardCount(count: Int) = count(count, "card")

    override val getRecordings = "Download the recordings"
    override fun recordingsSize(count: Int, megabytes: Int) = "${count(count, "clip")}, about $megabytes MB"
    override fun downloading(have: Int, all: Int) = "Downloading, $have of $all"
    override val downloadFailed = "Some did not arrive. Tap to try again."
    override fun recordings(count: Int) = "${count(count, "recording")} on this phone"

    override fun leftToday(count: Int) = "$count left"
    override val undo = "Undo last grade"
    override val markWrong = "Mark what is wrong"
    override val report = "Report a problem"
    override val share = "Share as a picture"
    override val remove = "Remove from deck"
    override val tapWrong = "Tap what's wrong"
    override val voice = "Voice"
    override val unflag = "Unflag"
    override fun noVoice(lang: Lang) = "No ${lang.name} voice on this phone"
    override val getVoice = "Get one"
    override fun playLang(lang: Lang) = "Play ${lang.name}"
    override val playing = "Playing"
    override val copy = "Copy text"
    override val lookUp = "Look up"
    override val notInDictionary = "Not in the dictionary"
    override fun copyText(text: String) = "Copy  $text"
    override val showMeaning = "Show meaning"
    override val showCantonese = "Show Cantonese"
    override val cross = "Cross, I missed it"
    override val soon = "again soon"
    override val tick = "Tick, I knew it"
    override fun shows(shows: Shows) = when (shows) {
        Shows.Everything -> "Everything shows"
        Shows.Most -> "Some is hidden"
        Shows.Little -> "Most is hidden"
        Shows.Sound -> soundOnly
    }
    override fun then(then: Then) = when (then) {
        Then.Less -> "then with less"
        Then.Sound -> "then sound only"
        Then.Learned -> "learned by ear"
    }
    override val thenMore = "with more showing"
    override fun inDays(days: Int) = when {
        days == 1 -> "tomorrow"
        days < 60 -> "in $days days"
        days < 730 -> "in ${days / 30} months"
        else -> "in ${days / 365} years"
    }
    override fun reviewed(count: Int) = if (count == 0) "Nothing is due." else "${count(count, "card")} reviewed."
    override fun nextReview(days: Int) = " The next review is ${inDays(days)}."
    override val seeStats = "See your stats"

    override val silent = "Nothing could be played. Check the voices in Settings."
    override val previous = "Previous card"
    override val pause = "Pause"
    override val play = "Play"
    override val next = "Next card"
    override val earlier = "Play earlier"
    override val later = "Play later"

    override val recorded = "Recorded Cantonese"
    override val engine = "Speech engine"
    override val phoneDefault = "Phone default"
    override val speed = "Speed"
    override val autoSpeak = "Speak automatically"
    override val learning = "Learning"
    override val newPerDay = "New cards a day"
    override val soundOnly = "Sound only"
    override fun soundAfter(answers: Int) = when (answers) {
        0 -> "always"
        Settings.NEVER -> "never"
        else -> "after ${count(answers, "right answer")}"
    }
    override fun learnedOn(day: Int?) = when (day) {
        null -> "Everything always shows."
        1 -> "Nothing to read, from the first time."
        else -> "Each time you know a card, more of it is hidden. If you always do, you learn it on day $day."
    }
    override val always = "Always"
    override val never = "Never"
    override val mixTones = "Mix in tones"
    override val mixTonesDetail = "A tone question after every third card"
    override val fourTones = "Tones to tell apart"
    override val fourTonesDetail = "With 4, tones 2 and 5 count as one, and so do 3 and 6"
    override val toneSeconds = "Show right or wrong for"
    override fun seconds(seconds: Float) = "${short(seconds)} s"
    override val allCards = "All cards, and your own"
    override val card = "Card"
    override val front = "Front of card"
    override val meaning = "Meaning in"
    override val romanization = "Romanization"
    override val font = "Character font"
    override val toneColors = "Colour characters by tone"
    override val script = "Mandarin script"
    override val problems = "Reported problems"
    override fun problems(count: Int) = if (count == 0) "None. Tap the flag on a card." else count(count, "card")
    override val clear = "Clear"
    override val export = "Export"
    override val appearance = "Appearance"
    override val language = "Language"
    override val theme = "Theme"
    override fun theme(theme: ThemeMode) = theme.name
    override val colors = "Colours"
    override val neon = "Neon"
    override val phoneColors = "Phone's own"
    override val noneInstalled = "None installed"
    override val loading = "Loading"
    override fun voiceOf(lang: Lang) = "${lang.name} voice"
    override fun voiceNumber(number: Int, taiwan: Boolean) = "Voice $number${if (taiwan) " (Taiwan)" else ""}"
    override val notDownloaded = "Not downloaded"
    override val needsInternet = "Needs internet"
    override val onPhone = "On phone"
    override val moreVoices = "Get more voices"
    override val collapse = "Collapse"
    override val expand = "Expand"

    override val sync = "Sync"
    override val syncDevices = "Keep your devices the same"
    override val syncOff = "Connect them once with a code. After that it happens by itself. No account, and nobody else can read it."
    override val showCode = "Show a code"
    override val showCodeHow = "In the app on your other device, go to Settings and Scan a code. To use the web app there, scan this with the phone's camera. Do not show it to anyone else: with it they can read your progress."
    override val scanCode = "Scan a code"
    override val scanCodeHow = "On your other device, go to Settings and Show a code."
    override val notACode = "That is not a code from Chucken."
    override val noCamera = "Chucken needs the camera to scan the code. You can allow it in the phone's settings."
    override val connected = "Connected"
    override val join = "Connect this browser?"
    override val joinHow = "It will have the same progress and cards as the device that showed you the code. Only do this if that device is yours."
    override val connect = "Connect"
    override val notSaved = "This browser cannot store your answers. Free some space, or they are gone when you close this page."
    override fun syncState(state: SyncState) = when (state.problem) {
        SyncProblem.Offline -> "No connection. It goes on by itself."
        SyncProblem.Other -> "That did not work. It tries again by itself."
        null -> if (state.done) "Up to date" else "Syncing"
    }
    override val backup = "Backup"
    override val keepBackup = "Keep a backup file"
    override val chooseBackup = "Choose a place once, like Google Drive. It is updated whenever you leave the app."
    override val backupFailed = "Could not save. Tap to choose a file again."
    override val saving = "Saving"
    override fun saved(month: Int, day: Int, time: String) = "Saved ${day(month, day)}, $time"
    override val stop = "Stop"
    override val merge = "Add a backup file"
    override val googleBackup = "Android also saves your progress to your Google account about once a day, if backup is on in the phone's settings."
    override val notABackup = "That file is not a Chucken backup, or it was cut short. Nothing was changed."
    override val mergeTitle = "Add this backup?"
    override fun mergeText(studied: Int, own: Int) = "It has $studied studied cards and $own of your own. Your progress here is kept, and the two become one."
    override val merged = "The backup is added."
    override val add = "Add"
    override val cancel = "Cancel"
    override val ok = "OK"

    override val studied = "Cards studied"
    override fun ofCards(count: Int) = "of ${grouped(count)}"
    override val time = "Time studied"
    override fun timeToday(time: String) = "$time today"
    override val streak = "Streak"
    override fun days(count: Int) = count(count, "day")
    override val todayIncluded = "Today included"
    override val todayMissing = "Not studied today"
    override val knew = "Knew it"
    override fun ofAnswers(count: Int) = "of $count answers"
    override val solid = "Solid"
    override val solidDetail = "known for 3+ weeks"
    override val due = "Due by tomorrow"
    override val dueDetail = "cards to review"
    override val vocabulary = "Estimated vocabulary"
    override fun words(count: Int) = if (count == 1) "word" else "words"
    override fun share(percent: Int) = "They make up about $percent% of everyday Hong Kong speech."
    override fun growth(from: Int, since: String, to: Int) = "From $from words on $since to $to today"
    override val growthLater = "Once you have studied on two days, a graph shows how it grows."
    override val answersADay = "Answers a day"
    override fun ofLast(count: Int) = "of the last $count"
    override fun percentOn(percent: Int, day: String) = "$percent% on $day"
    override fun guessing(percent: Int) = "just guessing, $percent%"
    override val eachTone = "Each tone"
    override fun toneTitle(tone: Int) = "Tone $tone, ${toneNames[tone - 1]}"
    override val rightOverTime = "Right answers over time"
    override fun pickedFor(tone: Int, drill: Drill) = "${drill(drill)}: what you chose for tone $tone"
    override val pickedLater = "This fills up as you practise from now on."
    override val tonesLater = "Shows after a few answers."
    override fun percents(from: Int, since: String, to: Int) = "From $from percent right on $since to $to percent today"
    override fun answers(count: Int) = count(count, "answer")
    override fun day(month: Int, day: Int) = "$day ${"JanFebMarAprMayJunJulAugSepOctNovDec".substring(month * 3 - 3, month * 3)}"
    override val today = "Today"
    override fun duration(minutes: Int, any: Boolean) = when {
        minutes == 0 -> if (any) "under 1 min" else "0 min"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }

    override val cards = "Cards"
    override val addCard = "Add card"
    override fun search(count: Int) = "Search ${count(count, "card")}"
    override val noMatch = "No card matches."
    override val putBack = "Put back"
    override val edit = "Edit"
    override val newCard = "New card"
    override val editCard = "Edit card"
    override val mandarinField = "Mandarin (simplified)"
    override val pinyin = "Pinyin"
    override val pinyinHint = "Leave empty to fill it in for you"
    override val jyutping = "Jyutping"
    override val jyutpingHint = "One syllable per character, like nei5 hou2"
    override val save = "Save card"
    override val delete = "Delete card"
    override val deleteTitle = "Delete this card?"
    override val deleteText = "Its review history goes too."
    override val deleteYes = "Delete"
    override val deleteNo = "Keep"
}

private object SimplifiedStrings : Strings {
    override fun lang(lang: Lang) = when (lang) { Lang.Cantonese -> "粤语"; Lang.Mandarin -> "普通话"; Lang.English -> "英语" }
    override val english = "英语"
    override val back = "返回"
    override val settings = "设置"

    override val study = "开始学习"
    override val left = "张待学"
    override fun learnMore(count: Int) = "再学 $count 张"
    override val done = "今天学完了"
    override val road = "路上听"
    override val tones = "声调"
    override val toneNames = listOf("高平", "高升", "中平", "低降", "低升", "低平")
    override val risingTones = "升"
    override val levelTones = "中低平"
    override fun whichTone(character: String) = "“$character”是第几声？"
    override val whichHeard = "你听到第几声？"
    override val whichWord = "是哪一个字？"
    override val toneAsks = "练习"
    override val sounds = "单音"
    override val words = "单字"
    override val alone = "单独听"
    override val wholeWord = "整个词"
    override val sentences = "句子"
    override fun voice(number: Int) = "声音 $number"
    override val voiceHow = "听听这个声音有多高、多低。接下来是它说的单个字音。"
    override val begin = "开始"
    override val needsRecordings = "这项练习需要下载录音。"
    override fun itsTone(reading: String, tone: Int?) = "是 $reading${tone?.let { "，" + toneNames[it - 1] }.orEmpty()}"
    override fun rightTone(reading: String, tone: Int?) = "对，$reading${tone?.let { "，" + toneNames[it - 1] }.orEmpty()}"
    override fun toneScore(right: Int, total: Int) = "答对 $right / $total"
    override val lookBack = "上一题"
    override val lookOn = "继续"
    override val onlySyllable = "只听这个字"
    override val flagTone = "报告有错"
    override val flaggedTone = "已报告有错，点按取消"
    override val right = "对"
    override val wrong = "错"
    override val stats = "统计"
    override fun answersToday(count: Int) = "次作答（今天）"
    override fun today(time: String, streak: Int) = "$time，连续 $streak 天"
    override fun makeup(review: Int, new: Int) = listOfNotNull("复习 $review 张".takeIf { review > 0 }, "新卡 $new 张".takeIf { new > 0 }).joinToString("，")

    override val topic = "话题"
    override val allTopics = "所有话题"
    override fun topic(topic: Topic) = when (topic) {
        Topic.Swearing -> "粗口"
        Topic.Arguing -> "吵架"
        Topic.Greetings -> "你好、谢谢、对不起"
        Topic.Phone -> "电话和短信"
        Topic.Food -> "吃喝"
        Topic.Cooking -> "做饭"
        Topic.EatingOut -> "在外面吃"
        Topic.Shopping -> "购物"
        Topic.Money -> "钱"
        Topic.Work -> "工作"
        Topic.School -> "学校和语言"
        Topic.Home -> "家"
        Topic.Family -> "家人"
        Topic.Love -> "恋爱"
        Topic.Feelings -> "心情"
        Topic.Health -> "健康"
        Topic.Looks -> "衣着和外表"
        Topic.Time -> "时间和日期"
        Topic.Transport -> "交通"
        Topic.Travel -> "旅行"
        Topic.Nature -> "自然和天气"
        Topic.Leisure -> "娱乐"
        Topic.News -> "新闻和犯罪"
    }
    override fun cardCount(count: Int) = "$count 张"

    override val getRecordings = "下载真人录音"
    override fun recordingsSize(count: Int, megabytes: Int) = "$count 段，约 $megabytes MB"
    override fun downloading(have: Int, all: Int) = "正在下载，$have / $all"
    override val downloadFailed = "部分录音没有下载成功，点按重试。"
    override fun recordings(count: Int) = "手机上有 $count 段录音"

    override fun leftToday(count: Int) = "剩 $count 张"
    override val undo = "撤销上一次评分"
    override val markWrong = "标出哪里有错"
    override val report = "报告问题"
    override val share = "分享图片"
    override val remove = "移出卡组"
    override val tapWrong = "点按有错的地方"
    override val voice = "语音"
    override val unflag = "取消报告"
    override fun noVoice(lang: Lang) = "手机上没有${lang(lang)}语音"
    override val getVoice = "去下载"
    override fun playLang(lang: Lang) = "播放${lang(lang)}"
    override val playing = "正在播放"
    override val copy = "复制文字"
    override val lookUp = "查词"
    override val notInDictionary = "词典里没有"
    override fun copyText(text: String) = "复制  $text"
    override val showMeaning = "显示意思"
    override val showCantonese = "显示粤语"
    override val cross = "叉，没答出来"
    override val soon = "稍后再来"
    override val tick = "勾，答对了"
    override fun shows(shows: Shows) = when (shows) {
        Shows.Everything -> "全部显示"
        Shows.Most -> "隐藏了一些"
        Shows.Little -> "隐藏了大部分"
        Shows.Sound -> soundOnly
    }
    override fun then(then: Then) = when (then) {
        Then.Less -> "下次显示更少"
        Then.Sound -> "下次只有声音"
        Then.Learned -> "听懂就学会了"
    }
    override val thenMore = "下次显示更多"
    override fun inDays(days: Int) = when {
        days == 1 -> "明天"
        days < 60 -> "$days 天后"
        days < 730 -> "${days / 30} 个月后"
        else -> "${days / 365} 年后"
    }
    override fun reviewed(count: Int) = if (count == 0) "没有要复习的卡片。" else "学了 $count 张卡片。"
    override fun nextReview(days: Int) = "下次复习：${inDays(days)}。"
    override val seeStats = "查看统计"

    override val silent = "什么都播放不了。请在设置里检查语音。"
    override val previous = "上一张"
    override val pause = "暂停"
    override val play = "播放"
    override val next = "下一张"
    override val earlier = "提前"
    override val later = "延后"

    override val recorded = "粤语真人录音"
    override val engine = "语音引擎"
    override val phoneDefault = "手机默认"
    override val speed = "速度"
    override val autoSpeak = "自动朗读"
    override val learning = "学习"
    override val newPerDay = "每天新卡"
    override val soundOnly = "只听声音"
    override fun soundAfter(answers: Int) = when (answers) {
        0 -> "始终"
        Settings.NEVER -> "从不"
        else -> "答对 $answers 次后"
    }
    override fun learnedOn(day: Int?) = when (day) {
        null -> "始终全部显示。"
        1 -> "从第一次起就没有文字。"
        else -> "每答对一次，就多隐藏一些。一直答对的话，第 $day 天学会。"
    }
    override val always = "始终"
    override val never = "从不"
    override val mixTones = "穿插声调题"
    override val mixTonesDetail = "每三张卡片后来一道声调题"
    override val fourTones = "区分几个声调"
    override val fourTonesDetail = "选 4 时，第 2、5 声算同一声，第 3、6 声也是"
    override val toneSeconds = "对错显示时间"
    override fun seconds(seconds: Float) = "${short(seconds)} 秒"
    override val allCards = "全部卡片和自制卡片"
    override val card = "卡片"
    override val front = "卡片正面"
    override val meaning = "释义语言"
    override val romanization = "粤语拼音"
    override val font = "汉字字体"
    override val toneColors = "按声调给汉字上色"
    override val script = "普通话字形"
    override val problems = "已报告的问题"
    override fun problems(count: Int) = if (count == 0) "没有。点按卡片上的旗子即可报告。" else "$count 张卡片"
    override val clear = "清除"
    override val export = "导出"
    override val appearance = "外观"
    override val language = "界面语言"
    override val theme = "主题"
    override fun theme(theme: ThemeMode) = when (theme) { ThemeMode.System -> "系统"; ThemeMode.Light -> "浅色"; ThemeMode.Dark -> "深色" }
    override val colors = "配色"
    override val neon = "霓虹"
    override val phoneColors = "跟随手机"
    override val noneInstalled = "未安装"
    override val loading = "加载中"
    override fun voiceOf(lang: Lang) = "${lang(lang)}语音"
    override fun voiceNumber(number: Int, taiwan: Boolean) = "语音 $number${if (taiwan) "（台湾）" else ""}"
    override val notDownloaded = "未下载"
    override val needsInternet = "需要联网"
    override val onPhone = "已在手机上"
    override val moreVoices = "下载更多语音"
    override val collapse = "收起"
    override val expand = "展开"

    override val sync = "同步"
    override val syncDevices = "让你的设备保持一致"
    override val syncOff = "用二维码连接一次，之后自动同步。无需账号，别人也看不到内容。"
    override val showCode = "显示二维码"
    override val showCodeHow = "在另一台设备的应用里，打开设置，点按「扫描二维码」。如果那台手机想用网页版，用相机扫描即可。不要给别人看：有了它就能看到你的进度。"
    override val scanCode = "扫描二维码"
    override val scanCodeHow = "在另一台设备上打开设置，点按「显示二维码」。"
    override val notACode = "这不是 Chucken 的二维码。"
    override val noCamera = "扫描二维码需要使用相机。你可以在手机设置里允许。"
    override val connected = "已连接"
    override val join = "连接这个浏览器？"
    override val joinHow = "它会和显示二维码的设备有相同的进度和卡片。只有那是你自己的设备时才连接。"
    override val connect = "连接"
    override val notSaved = "浏览器无法保存你的答案。请清理空间，否则关闭页面后答案会丢失。"
    override fun syncState(state: SyncState) = when (state.problem) {
        SyncProblem.Offline -> "没有网络。恢复后自动继续。"
        SyncProblem.Other -> "同步失败。稍后自动重试。"
        null -> if (state.done) "已同步" else "正在同步"
    }
    override val backup = "备份"
    override val keepBackup = "保存备份文件"
    override val chooseBackup = "只需选一次位置，例如 Google 云端硬盘。每次离开应用时都会更新。"
    override val backupFailed = "保存失败。点按重新选择文件。"
    override val saving = "正在保存"
    override fun saved(month: Int, day: Int, time: String) = "已保存：${day(month, day)} $time"
    override val stop = "停止"
    override val merge = "加入备份文件"
    override val googleBackup = "如果手机设置里开启了备份，Android 也会大约每天一次把学习进度保存到你的 Google 账号。"
    override val notABackup = "这个文件不是 Chucken 的备份，或者不完整。没有作任何更改。"
    override val mergeTitle = "加入这个备份？"
    override fun mergeText(studied: Int, own: Int) = "备份里有 $studied 张学过的卡片和 $own 张自制卡片。这里的进度会保留，两边合并在一起。"
    override val merged = "备份已加入。"
    override val add = "加入"
    override val cancel = "取消"
    override val ok = "好"

    override val studied = "学过的卡片"
    override fun ofCards(count: Int) = "共 $count 张"
    override val time = "学习时间"
    override fun timeToday(time: String) = "今天 $time"
    override val streak = "连续学习"
    override fun days(count: Int) = "$count 天"
    override val todayIncluded = "包括今天"
    override val todayMissing = "今天还没学"
    override val knew = "答对"
    override fun ofAnswers(count: Int) = "共 $count 次作答"
    override val solid = "记牢了"
    override val solidDetail = "能记住三周以上"
    override val due = "明天前到期"
    override val dueDetail = "张要复习"
    override val vocabulary = "估计词汇量"
    override fun words(count: Int) = "个词"
    override fun share(percent: Int) = "约占香港日常口语的 $percent%。"
    override fun growth(from: Int, since: String, to: Int) = "从 $since 的 $from 个词到今天的 $to 个词"
    override val growthLater = "学习满两天后，这里会显示增长的图表。"
    override val answersADay = "每天作答"
    override fun ofLast(count: Int) = "最近 $count 题"
    override fun percentOn(percent: Int, day: String) = "$day：$percent%"
    override fun guessing(percent: Int) = "乱猜 $percent%"
    override val eachTone = "每个声调"
    override fun toneTitle(tone: Int) = "第 $tone 声，${toneNames[tone - 1]}"
    override val rightOverTime = "答对的比例"
    override fun pickedFor(tone: Int, drill: Drill) = "${drill(drill)}：第 $tone 声你选了什么"
    override val pickedLater = "从现在起，练习后这里会有数据。"
    override val tonesLater = "多答几题后显示。"
    override fun percents(from: Int, since: String, to: Int) = "从${since}答对 $from% 到今天 $to%"
    override fun answers(count: Int) = "$count 次"
    override fun day(month: Int, day: Int) = "${month}月${day}日"
    override val today = "今天"
    override fun duration(minutes: Int, any: Boolean) = when {
        minutes == 0 -> if (any) "不到 1 分钟" else "0 分钟"
        minutes < 60 -> "$minutes 分钟"
        else -> "${minutes / 60} 小时 ${minutes % 60} 分"
    }

    override val cards = "卡片"
    override val addCard = "添加卡片"
    override fun search(count: Int) = "搜索 $count 张卡片"
    override val noMatch = "没有匹配的卡片。"
    override val putBack = "放回"
    override val edit = "编辑"
    override val newCard = "新卡片"
    override val editCard = "编辑卡片"
    override val mandarinField = "普通话（简体）"
    override val pinyin = "拼音"
    override val pinyinHint = "留空会自动填写"
    override val jyutping = "粤拼"
    override val jyutpingHint = "每个字一个音节，例如 nei5 hou2"
    override val save = "保存卡片"
    override val delete = "删除卡片"
    override val deleteTitle = "删除这张卡片？"
    override val deleteText = "它的复习记录也会一并删除。"
    override val deleteYes = "删除"
    override val deleteNo = "保留"
}

private object TraditionalStrings : Strings {
    override fun lang(lang: Lang) = when (lang) { Lang.Cantonese -> "粵語"; Lang.Mandarin -> "普通話"; Lang.English -> "英語" }
    override val english = "英文"
    override val back = "返回"
    override val settings = "設定"

    override val study = "開始學習"
    override val left = "張待學"
    override fun learnMore(count: Int) = "再學 $count 張"
    override val done = "今天學完了"
    override val road = "路上聽"
    override val tones = "聲調"
    override val toneNames = listOf("高平", "高升", "中平", "低降", "低升", "低平")
    override val risingTones = "升"
    override val levelTones = "中低平"
    override fun whichTone(character: String) = "「$character」是第幾聲？"
    override val whichHeard = "你聽到第幾聲？"
    override val whichWord = "是哪一個字？"
    override val toneAsks = "練習"
    override val sounds = "單音"
    override val words = "單字"
    override val alone = "單獨聽"
    override val wholeWord = "整個詞"
    override val sentences = "句子"
    override fun voice(number: Int) = "聲音 $number"
    override val voiceHow = "聽聽這個聲音有多高、多低。接下來是它說的單個字音。"
    override val begin = "開始"
    override val needsRecordings = "這項練習需要下載錄音。"
    override fun itsTone(reading: String, tone: Int?) = "是 $reading${tone?.let { "，" + toneNames[it - 1] }.orEmpty()}"
    override fun rightTone(reading: String, tone: Int?) = "對，$reading${tone?.let { "，" + toneNames[it - 1] }.orEmpty()}"
    override fun toneScore(right: Int, total: Int) = "答對 $right / $total"
    override val lookBack = "上一題"
    override val lookOn = "繼續"
    override val onlySyllable = "只聽這個字"
    override val flagTone = "回報有錯"
    override val flaggedTone = "已回報有錯，點按取消"
    override val right = "對"
    override val wrong = "錯"
    override val stats = "統計"
    override fun answersToday(count: Int) = "次作答（今天）"
    override fun today(time: String, streak: Int) = "$time，連續 $streak 天"
    override fun makeup(review: Int, new: Int) = listOfNotNull("複習 $review 張".takeIf { review > 0 }, "新卡 $new 張".takeIf { new > 0 }).joinToString("，")

    override val topic = "話題"
    override val allTopics = "所有話題"
    override fun topic(topic: Topic) = when (topic) {
        Topic.Swearing -> "粗口"
        Topic.Arguing -> "吵架"
        Topic.Greetings -> "你好、謝謝、對不起"
        Topic.Phone -> "電話和簡訊"
        Topic.Food -> "吃喝"
        Topic.Cooking -> "做飯"
        Topic.EatingOut -> "在外面吃"
        Topic.Shopping -> "購物"
        Topic.Money -> "錢"
        Topic.Work -> "工作"
        Topic.School -> "學校和語言"
        Topic.Home -> "家"
        Topic.Family -> "家人"
        Topic.Love -> "戀愛"
        Topic.Feelings -> "心情"
        Topic.Health -> "健康"
        Topic.Looks -> "衣著和外表"
        Topic.Time -> "時間和日期"
        Topic.Transport -> "交通"
        Topic.Travel -> "旅行"
        Topic.Nature -> "自然和天氣"
        Topic.Leisure -> "娛樂"
        Topic.News -> "新聞和犯罪"
    }
    override fun cardCount(count: Int) = "$count 張"

    override val getRecordings = "下載真人錄音"
    override fun recordingsSize(count: Int, megabytes: Int) = "$count 段，約 $megabytes MB"
    override fun downloading(have: Int, all: Int) = "正在下載，$have / $all"
    override val downloadFailed = "部分錄音沒有下載成功，點按重試。"
    override fun recordings(count: Int) = "手機上有 $count 段錄音"

    override fun leftToday(count: Int) = "剩 $count 張"
    override val undo = "復原上一次評分"
    override val markWrong = "標出哪裏有錯"
    override val report = "回報問題"
    override val share = "分享圖片"
    override val remove = "移出卡組"
    override val tapWrong = "點按有錯的地方"
    override val voice = "語音"
    override val unflag = "取消回報"
    override fun noVoice(lang: Lang) = "手機上沒有${lang(lang)}語音"
    override val getVoice = "去下載"
    override fun playLang(lang: Lang) = "播放${lang(lang)}"
    override val playing = "正在播放"
    override val copy = "複製文字"
    override val lookUp = "查詞"
    override val notInDictionary = "詞典裏沒有"
    override fun copyText(text: String) = "複製  $text"
    override val showMeaning = "顯示意思"
    override val showCantonese = "顯示粵語"
    override val cross = "叉，沒答出來"
    override val soon = "稍後再來"
    override val tick = "剔，答對了"
    override fun shows(shows: Shows) = when (shows) {
        Shows.Everything -> "全部顯示"
        Shows.Most -> "隱藏了一些"
        Shows.Little -> "隱藏了大部分"
        Shows.Sound -> soundOnly
    }
    override fun then(then: Then) = when (then) {
        Then.Less -> "下次顯示更少"
        Then.Sound -> "下次只有聲音"
        Then.Learned -> "聽懂就學會了"
    }
    override val thenMore = "下次顯示更多"
    override fun inDays(days: Int) = when {
        days == 1 -> "明天"
        days < 60 -> "$days 天後"
        days < 730 -> "${days / 30} 個月後"
        else -> "${days / 365} 年後"
    }
    override fun reviewed(count: Int) = if (count == 0) "沒有要複習的卡片。" else "學了 $count 張卡片。"
    override fun nextReview(days: Int) = "下次複習：${inDays(days)}。"
    override val seeStats = "查看統計"

    override val silent = "甚麼都播放不了。請在設定裏檢查語音。"
    override val previous = "上一張"
    override val pause = "暫停"
    override val play = "播放"
    override val next = "下一張"
    override val earlier = "提前"
    override val later = "延後"

    override val recorded = "粵語真人錄音"
    override val engine = "語音引擎"
    override val phoneDefault = "手機預設"
    override val speed = "速度"
    override val autoSpeak = "自動朗讀"
    override val learning = "學習"
    override val newPerDay = "每天新卡"
    override val soundOnly = "只聽聲音"
    override fun soundAfter(answers: Int) = when (answers) {
        0 -> "始終"
        Settings.NEVER -> "從不"
        else -> "答對 $answers 次後"
    }
    override fun learnedOn(day: Int?) = when (day) {
        null -> "始終全部顯示。"
        1 -> "從第一次起就沒有文字。"
        else -> "每答對一次，就多隱藏一些。一直答對的話，第 $day 天學會。"
    }
    override val always = "始終"
    override val never = "從不"
    override val mixTones = "穿插聲調題"
    override val mixTonesDetail = "每三張卡片後來一道聲調題"
    override val fourTones = "區分幾個聲調"
    override val fourTonesDetail = "選 4 時，第 2、5 聲算同一聲，第 3、6 聲也是"
    override val toneSeconds = "對錯顯示時間"
    override fun seconds(seconds: Float) = "${short(seconds)} 秒"
    override val allCards = "全部卡片和自製卡片"
    override val card = "卡片"
    override val front = "卡片正面"
    override val meaning = "釋義語言"
    override val romanization = "粵語拼音"
    override val font = "漢字字體"
    override val toneColors = "按聲調給漢字上色"
    override val script = "普通話字形"
    override val problems = "已回報的問題"
    override fun problems(count: Int) = if (count == 0) "沒有。點按卡片上的旗子即可回報。" else "$count 張卡片"
    override val clear = "清除"
    override val export = "匯出"
    override val appearance = "外觀"
    override val language = "介面語言"
    override val theme = "主題"
    override fun theme(theme: ThemeMode) = when (theme) { ThemeMode.System -> "系統"; ThemeMode.Light -> "淺色"; ThemeMode.Dark -> "深色" }
    override val colors = "配色"
    override val neon = "霓虹"
    override val phoneColors = "跟隨手機"
    override val noneInstalled = "未安裝"
    override val loading = "載入中"
    override fun voiceOf(lang: Lang) = "${lang(lang)}語音"
    override fun voiceNumber(number: Int, taiwan: Boolean) = "語音 $number${if (taiwan) "（台灣）" else ""}"
    override val notDownloaded = "未下載"
    override val needsInternet = "需要連線"
    override val onPhone = "已在手機上"
    override val moreVoices = "下載更多語音"
    override val collapse = "收起"
    override val expand = "展開"

    override val sync = "同步"
    override val syncDevices = "讓你的裝置保持一致"
    override val syncOff = "用二維碼連接一次，之後自動同步。無需帳號，別人也看不到內容。"
    override val showCode = "顯示二維碼"
    override val showCodeHow = "在另一部裝置的應用程式裏，打開設定，點按「掃描二維碼」。如果那部手機想用網頁版，用相機掃描即可。不要給別人看：有了它就能看到你的進度。"
    override val scanCode = "掃描二維碼"
    override val scanCodeHow = "在另一部裝置上打開設定，點按「顯示二維碼」。"
    override val notACode = "這不是 Chucken 的二維碼。"
    override val noCamera = "掃描二維碼需要使用相機。你可以在手機設定裏允許。"
    override val connected = "已連接"
    override val join = "連接這個瀏覽器？"
    override val joinHow = "它會和顯示二維碼的裝置有相同的進度和卡片。只有那是你自己的裝置時才連接。"
    override val connect = "連接"
    override val notSaved = "瀏覽器無法儲存你的答案。請清理空間，否則關閉頁面後答案會遺失。"
    override fun syncState(state: SyncState) = when (state.problem) {
        SyncProblem.Offline -> "沒有網絡。恢復後自動繼續。"
        SyncProblem.Other -> "同步失敗。稍後自動重試。"
        null -> if (state.done) "已同步" else "正在同步"
    }
    override val backup = "備份"
    override val keepBackup = "保存備份檔案"
    override val chooseBackup = "只需選一次位置，例如 Google 雲端硬碟。每次離開應用程式時都會更新。"
    override val backupFailed = "儲存失敗。點按重新選擇檔案。"
    override val saving = "正在儲存"
    override fun saved(month: Int, day: Int, time: String) = "已儲存：${day(month, day)} $time"
    override val stop = "停止"
    override val merge = "加入備份檔案"
    override val googleBackup = "如果手機設定裏開啟了備份，Android 也會大約每天一次把學習進度儲存到你的 Google 帳戶。"
    override val notABackup = "這個檔案不是 Chucken 的備份，或者不完整。沒有作任何更改。"
    override val mergeTitle = "加入這個備份？"
    override fun mergeText(studied: Int, own: Int) = "備份裏有 $studied 張學過的卡片和 $own 張自製卡片。這裏的進度會保留，兩邊合併在一起。"
    override val merged = "備份已加入。"
    override val add = "加入"
    override val cancel = "取消"
    override val ok = "好"

    override val studied = "學過的卡片"
    override fun ofCards(count: Int) = "共 $count 張"
    override val time = "學習時間"
    override fun timeToday(time: String) = "今天 $time"
    override val streak = "連續學習"
    override fun days(count: Int) = "$count 天"
    override val todayIncluded = "包括今天"
    override val todayMissing = "今天還沒學"
    override val knew = "答對"
    override fun ofAnswers(count: Int) = "共 $count 次作答"
    override val solid = "記牢了"
    override val solidDetail = "能記住三週以上"
    override val due = "明天前到期"
    override val dueDetail = "張要複習"
    override val vocabulary = "估計詞彙量"
    override fun words(count: Int) = "個詞"
    override fun share(percent: Int) = "約佔香港日常口語的 $percent%。"
    override fun growth(from: Int, since: String, to: Int) = "從 $since 的 $from 個詞到今天的 $to 個詞"
    override val growthLater = "學習滿兩天後，這裡會顯示增長的圖表。"
    override val answersADay = "每天作答"
    override fun ofLast(count: Int) = "最近 $count 題"
    override fun percentOn(percent: Int, day: String) = "$day：$percent%"
    override fun guessing(percent: Int) = "亂猜 $percent%"
    override val eachTone = "每個聲調"
    override fun toneTitle(tone: Int) = "第 $tone 聲，${toneNames[tone - 1]}"
    override val rightOverTime = "答對的比例"
    override fun pickedFor(tone: Int, drill: Drill) = "${drill(drill)}：第 $tone 聲你選了甚麼"
    override val pickedLater = "從現在起，練習後這裏會有數據。"
    override val tonesLater = "多答幾題後顯示。"
    override fun percents(from: Int, since: String, to: Int) = "從${since}答對 $from% 到今天 $to%"
    override fun answers(count: Int) = "$count 次"
    override fun day(month: Int, day: Int) = "${month}月${day}日"
    override val today = "今天"
    override fun duration(minutes: Int, any: Boolean) = when {
        minutes == 0 -> if (any) "不到 1 分鐘" else "0 分鐘"
        minutes < 60 -> "$minutes 分鐘"
        else -> "${minutes / 60} 小時 ${minutes % 60} 分"
    }

    override val cards = "卡片"
    override val addCard = "新增卡片"
    override fun search(count: Int) = "搜尋 $count 張卡片"
    override val noMatch = "沒有符合的卡片。"
    override val putBack = "放回"
    override val edit = "編輯"
    override val newCard = "新卡片"
    override val editCard = "編輯卡片"
    override val mandarinField = "普通話（簡體）"
    override val pinyin = "拼音"
    override val pinyinHint = "留空會自動填寫"
    override val jyutping = "粵拼"
    override val jyutpingHint = "每個字一個音節，例如 nei5 hou2"
    override val save = "儲存卡片"
    override val delete = "刪除卡片"
    override val deleteTitle = "刪除這張卡片？"
    override val deleteText = "它的複習紀錄也會一併刪除。"
    override val deleteYes = "刪除"
    override val deleteNo = "保留"
}
