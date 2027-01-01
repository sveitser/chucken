package dev.canto.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.canto.CantoViewModel
import dev.canto.Lang
import dev.canto.Settings
import dev.canto.UserCard
import dev.canto.isFlagged
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute : NavKey
@Serializable data object StudyRoute : NavKey
@Serializable data object RoadRoute : NavKey
@Serializable data object TonesRoute : NavKey
@Serializable data object TopicsRoute : NavKey
@Serializable data object SettingsRoute : NavKey
@Serializable data object StatsRoute : NavKey
@Serializable data object ToneStatsRoute : NavKey
@Serializable data class OneToneRoute(val tone: Int) : NavKey
@Serializable data object CardsRoute : NavKey
/** [id] 0 makes a new card. */
@Serializable data class EditRoute(val id: Long) : NavKey

@Composable
fun Screens(model: CantoViewModel, settings: Settings) {
    val backStack = rememberNavBackStack(HomeRoute)
    // Guarded, so a double tap cannot empty the stack or open a screen twice.
    fun back() {
        // Only leaving the app keeps it playing. Study speaks too.
        if (backStack.last() == RoadRoute) model.stopRoad()
        if (backStack.last() == TonesRoute || backStack.last() == StudyRoute) model.stopTones()
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
    fun open(route: NavKey) { if (backStack.last() != route) backStack.add(route) }

    NavDisplay(
        backStack = backStack,
        onBack = ::back,
        entryProvider = entryProvider {
            entry<HomeRoute> {
                val study by model.study.collectAsStateWithLifecycle()
                val stats by model.stats.collectAsStateWithLifecycle()
                // Also after a new day, an undo or a restored backup.
                LaunchedEffect(study.session) { model.refreshStats() }
                val recordings by model.recordings.state.collectAsStateWithLifecycle()
                HomeScreen(
                    study = study,
                    stats = stats,
                    topic = settings.topic,
                    recordings = recordings.takeIf { settings.recordings },
                    onDownload = model.recordings::download,
                    onStudy = { model.startStudy(); open(StudyRoute) },
                    onMore = { model.learnMore(); open(StudyRoute) },
                    onTopics = { open(TopicsRoute) },
                    onTones = { open(TonesRoute) },
                    onRoad = { model.startRoad(); open(RoadRoute) },
                    onStats = { open(StatsRoute) },
                    onSettings = { open(SettingsRoute) },
                )
            }
            entry<StudyRoute> {
                val study by model.study.collectAsStateWithLifecycle()
                val tones by model.tones.collectAsStateWithLifecycle()
                val problems by model.problems.collectAsStateWithLifecycle()
                val speech by model.speech.collectAsStateWithLifecycle()
                val recordings by model.recordings.state.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val pleco = remember { hasPleco(context) }
                StudyScreen(
                    study = study,
                    tones = tones,
                    onTone = model::pickTone,
                    speech = speech,
                    settings = settings,
                    recorded = study.session?.current?.key in recordings.have,
                    lookup = Lookup(
                        model::words,
                        onSay = if (speech.lacks(Lang.Cantonese)) null else model::say,
                        onPleco = if (pleco) { word -> openPleco(context, word.text) } else null,
                    ),
                    onReveal = model::reveal,
                    onGrade = model::grade,
                    onUndo = model::undo,
                    onSpeak = { card, lang -> model.play(card, lang) },
                    problems = problems,
                    onReport = model::report,
                    onMark = model::mark,
                    onTakeBack = model::takeBackReport,
                    onRemove = model::remove,
                    onMore = model::learnMore,
                    onStats = { open(StatsRoute) },
                    onBack = ::back,
                )
            }
            entry<TonesRoute> {
                val tones by model.tones.collectAsStateWithLifecycle()
                val speech by model.speech.collectAsStateWithLifecycle()
                val recordings by model.recordings.state.collectAsStateWithLifecycle()
                val canLookBack by model.canLookBack.collectAsStateWithLifecycle()
                val problems by model.problems.collectAsStateWithLifecycle()
                // Turning the phone keeps the question. Without one, it may be that the recordings had to come first.
                LaunchedEffect(recordings.busy) { if (model.tones.value?.question == null) model.startTones() }
                ToneScreen(
                    tones, settings, speech, { card, lang -> model.play(card, lang) }, model::pickTone, ::back,
                    onMet = model::metVoice,
                    onLookBack = (model::lookBack).takeIf { canLookBack },
                    onLookOn = model::lookOn,
                    flagged = tones?.question?.isFlagged(problems) == true,
                    onFlag = { tones?.question?.let(model::flag) },
                    onDrill = { drill -> model.update { it.copy(drill = drill) } },
                    onBefore = { on -> model.update { it.copy(withBefore = on) } },
                    recordings = recordings,
                    onDownload = model.recordings::download,
                )
            }
            entry<TopicsRoute> {
                val cards by model.allCards.collectAsStateWithLifecycle()
                val removed by model.removed.collectAsStateWithLifecycle()
                TopicsScreen(
                    cards = remember(cards, removed) { cards.filter { it.key !in removed } },
                    selected = settings.topic,
                    onSelect = { topic -> model.update { it.withTopic(topic) }; back() },
                    onBack = ::back,
                )
            }
            entry<RoadRoute> {
                val state by model.road.state.collectAsStateWithLifecycle()
                val speech by model.speech.collectAsStateWithLifecycle()
                val recordings by model.recordings.state.collectAsStateWithLifecycle()
                RoadScreen(
                    state = state,
                    speech = speech,
                    settings = settings,
                    recorded = state.card?.key in recordings.have,
                    // It ends by itself after a long pause.
                    onPlay = { if (state.card == null) model.startRoad() else model.road.play() },
                    onPause = model.road::pause,
                    onPrevious = model.road::previous,
                    onNext = model.road::next,
                    onChange = model::update,
                    onBack = ::back,
                )
            }
            entry<SettingsRoute> {
                val context = LocalContext.current
                val problems by model.problems.collectAsStateWithLifecycle()
                val speech by model.speech.collectAsStateWithLifecycle()
                val recordings by model.recordings.state.collectAsStateWithLifecycle()
                SettingsScreen(
                    settings = settings,
                    speech = speech,
                    recordings = recordings,
                    onDownload = model.recordings::download,
                    onChange = model::update,
                    onVoice = model::chooseVoice,
                    onCards = { open(CardsRoute) },
                    problems = problems.size,
                    onShareProblems = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, model.exportProblems())
                        context.startActivity(Intent.createChooser(send, null))
                    },
                    onClearProblems = model::clearProblems,
                    onBack = ::back,
                    sync = {
                        val state by model.sync.state.collectAsStateWithLifecycle()
                        SyncSection(state, model.sync::invite, model.sync::join, model.sync::turnOff)
                    },
                    backup = {
                        val file by model.backupFile.collectAsStateWithLifecycle()
                        BackupSection(file, model::chooseBackupFile, model::stopBackup, model::readBackup, model::merge)
                    },
                )
            }
            entry<StatsRoute> {
                val stats by model.stats.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { model.refreshStats() }
                StatsScreen(stats, ::back, onTones = { open(ToneStatsRoute) })
            }
            entry<ToneStatsRoute> {
                val stats by model.stats.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { model.refreshStats() }
                ToneStatsScreen(stats?.tones, settings, onTone = { open(OneToneRoute(it)) }, onBack = ::back)
            }
            entry<OneToneRoute> { route ->
                val stats by model.stats.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { model.refreshStats() }
                OneToneScreen(stats?.tones, route.tone, settings, ::back)
            }
            entry<CardsRoute> {
                val cards by model.allCards.collectAsStateWithLifecycle()
                val own by model.userCards.collectAsStateWithLifecycle()
                val removed by model.removed.collectAsStateWithLifecycle()
                CardsScreen(
                    cards = cards,
                    own = own,
                    removed = removed,
                    settings = settings,
                    onSpeak = { card, lang -> model.speak(card, lang) },
                    onEdit = { open(EditRoute(it)) },
                    onPutBack = model::putBack,
                    onBack = ::back,
                )
            }
            entry<EditRoute> { route ->
                val own by model.userCards.collectAsStateWithLifecycle()
                EditScreen(
                    card = own.find { it.id == route.id } ?: UserCard(),
                    onSave = { model.save(it); back() },
                    onDelete = { model.delete(it); back() },
                    onBack = ::back,
                )
            }
        },
    )
}
