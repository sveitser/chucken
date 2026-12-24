package dev.canto.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.canto.CantoViewModel
import dev.canto.Lang
import dev.canto.Settings
import dev.canto.Stats
import dev.canto.UserCard
import kotlinx.serialization.Serializable

@Serializable data object StudyRoute : NavKey
@Serializable data object SettingsRoute : NavKey
@Serializable data object StatsRoute : NavKey
@Serializable data object CardsRoute : NavKey
/** [id] 0 makes a new card. */
@Serializable data class EditRoute(val id: Long) : NavKey

@Composable
fun Screens(model: CantoViewModel, settings: Settings) {
    val backStack = rememberNavBackStack(StudyRoute)
    // Guarded, so a double tap cannot empty the stack or open a screen twice.
    fun back() { if (backStack.size > 1) backStack.removeLastOrNull() }
    fun open(route: NavKey) { if (backStack.last() != route) backStack.add(route) }

    NavDisplay(
        backStack = backStack,
        onBack = ::back,
        entryProvider = entryProvider {
            entry<StudyRoute> {
                val study by model.study.collectAsStateWithLifecycle()
                val problems by model.problems.collectAsStateWithLifecycle()
                val speech by model.speech.collectAsStateWithLifecycle()
                StudyScreen(
                    study = study,
                    speech = speech,
                    settings = settings,
                    onReveal = model::reveal,
                    onGrade = model::grade,
                    onUndo = model::undo,
                    onSpeak = { card, lang -> model.speak(card, lang) },
                    onModel = { card -> model.speak(card, Lang.Cantonese, model = true) },
                    problems = problems.keys,
                    onProblem = model::toggleProblem,
                    onMore = model::learnMore,
                    onStats = { open(StatsRoute) },
                    onSettings = { open(SettingsRoute) },
                )
            }
            entry<SettingsRoute> {
                val context = LocalContext.current
                val problems by model.problems.collectAsStateWithLifecycle()
                val speech by model.speech.collectAsStateWithLifecycle()
                SettingsScreen(
                    settings = settings,
                    speech = speech,
                    onChange = model::update,
                    onVoice = model::chooseVoice,
                    onCards = { open(CardsRoute) },
                    onStats = { open(StatsRoute) },
                    problems = problems.size,
                    onShareProblems = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, model.exportProblems())
                        context.startActivity(Intent.createChooser(send, null))
                    },
                    onClearProblems = model::clearProblems,
                    onBack = ::back,
                    backup = {
                        val file by model.backupFile.collectAsStateWithLifecycle()
                        BackupSection(file, model::chooseBackupFile, model::stopBackup, model::readBackup, model::restore)
                    },
                )
            }
            entry<StatsRoute> {
                val stats by produceState<Stats?>(null) { value = model.stats() }
                StatsScreen(stats, ::back)
            }
            entry<CardsRoute> {
                val cards by model.allCards.collectAsStateWithLifecycle()
                val own by model.userCards.collectAsStateWithLifecycle()
                CardsScreen(
                    cards = cards,
                    own = own,
                    settings = settings,
                    onSpeak = { card, lang -> model.speak(card, lang) },
                    onEdit = { open(EditRoute(it)) },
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
