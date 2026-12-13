package com.brainstorm.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Achievement
import com.brainstorm.engine.AgeBand
import com.brainstorm.engine.Category
import com.brainstorm.engine.TimerMode
import com.brainstorm.tv.AppModel
import com.brainstorm.tv.Screen
import com.brainstorm.tv.data.Narration
import com.brainstorm.tv.data.Settings
import kotlinx.coroutines.launch

@Composable
fun PlayersScreen(model: AppModel) {
    val first = rememberFirstFocus("players-${model.profiles.size}")
    Page {
        Title("Players")
        Spacer(Modifier.height(6.dp))
        Txt("Choose a player to see their scores or change them.", 16.sp, Soft)
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val cards: List<String?> = model.profiles.map { it.id } + null
            cards.chunked(5).forEachIndexed { rowIndex, row ->
                Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEachIndexed { index, id ->
                        val profile = id?.let { model.profile(it) }
                        TvButton(
                            { if (profile != null) model.openPlayer(profile.id) else model.newPlayer(false, FREE_AVATARS, PlayerColours.size) },
                            Modifier.size(150.dp, 132.dp),
                            focus = if (rowIndex == 0 && index == 0) first else null,
                        ) { focused ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (profile != null) {
                                    Avatar(profile.avatar, profile.colour, 70.dp)
                                    Txt(profile.name, 18.sp, if (focused) Ink else White, weight = FontWeightBold, lines = 1)
                                } else {
                                    Title("+", 46.sp, if (focused) Ink else White)
                                    Txt("New player", 16.sp, if (focused) Ink else Soft)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Row(Modifier.width(360.dp).padding(vertical = 2.dp)) {
        Txt(label, 15.sp, Soft, Modifier.weight(1f))
        Txt(value, 15.sp, White, weight = FontWeightBold, lines = 1)
    }
}

@Composable
fun PlayerDetailScreen(model: AppModel, id: String) {
    val first = rememberFirstFocus("player-$id")
    val profile = model.profile(id) ?: return
    val s = profile.stats
    val recent = model.records.mapNotNull { r -> r.results.firstOrNull { it.profileId == id } }.take(6)
    val subjects = s.categoryAnswered.entries.sortedByDescending { it.value }.take(6)
        .mapNotNull { (key, asked) -> Category.byId(key)?.let { Triple(it, s.categoryCorrect[key] ?: 0, asked) } }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(profile.avatar, profile.colour, 72.dp)
            Column {
                Title(profile.name, 34.sp)
                val worn = profile.worn?.let { "  ·  ${it.emoji} ${it.title}" }.orEmpty()
                Txt("Age ${profile.age}$worn", 15.sp, Soft)
                Txt("${profile.achievements.size} of ${Achievement.entries.size} achievements", 13.sp, Gold)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Column {
                Figure("Games played", "${s.gamesPlayed}")
                Figure("Games won", "${s.gamesWon} (${s.winRate}%)")
                Figure("Highest score", s.highScore.points())
                Figure("Questions answered", "${s.answered}")
                Figure("Answered correctly", "${s.accuracy}%")
                Figure("Longest streak", "${s.longestStreak}")
                Figure("Strongest subject", s.strongest?.title ?: "Not known yet")
                Figure("Most played subject", s.favourite?.title ?: "Not known yet")
            }
            Column(Modifier.width(360.dp)) {
                Txt("By subject", 15.sp, White, weight = FontWeightBold)
                if (subjects.isEmpty()) Txt("Play a game to see this.", 14.sp, Soft)
                for ((category, right, asked) in subjects) Figure("${category.emoji} ${category.title}", "$right of $asked")
                Spacer(Modifier.height(8.dp))
                Txt("Last games", 15.sp, White, weight = FontWeightBold)
                Txt(
                    if (recent.isEmpty()) "None yet." else recent.joinToString("   ") { ordinal(it.rank) },
                    15.sp, Gold, lines = 1,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Change", { model.editPlayer(id) }, focus = first)
            if (profile.achievements.isNotEmpty()) BigButton("Change title", { model.nextTitle(id) })
            BigButton("Reset scores", {
                model.confirm("Reset ${profile.name}'s scores?", "Their games, figures, achievements and question history will be cleared.", "Reset") {
                    model.resetPlayer(id)
                }
            })
            BigButton("Delete", {
                model.confirm("Delete ${profile.name}?", "This removes the player and everything saved about them.", "Delete") {
                    model.deletePlayer(id)
                }
            }, accent = Wrong)
        }
    }
}

private fun <T> List<T>.step(current: T, by: Int): T = this[(indexOf(current) + by).mod(size)]

private fun onOff(value: Boolean) = if (value) "On" else "Off"

private fun volume(value: Int) = if (value == 0) "Off" else "■".repeat(value) + "□".repeat(10 - value)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OptionsScreen(model: AppModel) {
    val buttons = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val s = model.settings
    val voices = model.voices()
    val first = rememberFirstFocus("options")

    @Composable
    fun row(label: String, value: String, focusFirst: Boolean = false, change: (Int) -> Settings) {
        TvButton(
            { model.update(change(1)) },
            Modifier.width(640.dp).height(44.dp),
            focus = if (focusFirst) first else null,
            radius = 10.dp,
            onLeft = { model.update(change(-1)) },
            onRight = { model.update(change(1)) },
        ) { focused ->
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(label, 17.sp, if (focused) Ink else White, Modifier.weight(1f), lines = 1)
                Txt(if (focused) "◀  $value  ▶" else value, 17.sp, if (focused) Ink else Gold, weight = FontWeightBold, lines = 1)
            }
        }
    }

    // Volumes stop at the ends; the other choices go round.
    fun level(current: Int, by: Int) = (current + by).coerceIn(0, 10)

    Page {
        Title("Settings", 34.sp)
        Txt("Left and right change a setting.", 14.sp, Soft)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            row("Music volume", volume(s.musicVolume), true) { s.copy(musicVolume = level(s.musicVolume, it)) }
            row("Sound effects volume", volume(s.effectsVolume)) { s.copy(effectsVolume = level(s.effectsVolume, it)) }
            row("Presenter", onOff(s.presenter)) { s.copy(presenter = !s.presenter) }
            row("Presenter volume", volume(s.presenterVolume)) { s.copy(presenterVolume = level(s.presenterVolume, it)) }
            row("Read questions aloud", s.narration.title) { s.copy(narration = Narration.entries.step(s.narration, it)) }
            val names: List<String?> = listOf<String?>(null) + voices
            val shown = names.indexOf(s.voice).coerceAtLeast(0)
            row("Presenter voice", if (shown == 0) "Automatic (British)" else "British voice $shown of ${voices.size}") {
                s.copy(voice = names[(shown + it).mod(names.size)])
            }
            BigButton("Hear the presenter", model::speakSample, size = 16.sp)
            row("Explanations after answers", onOff(s.explanations)) { s.copy(explanations = !s.explanations) }
            row("Timers", s.timers.title) { s.copy(timers = TimerMode.entries.step(s.timers, it)) }
            row("Adapt difficulty as you play", onOff(s.adaptive)) { s.copy(adaptive = !s.adaptive) }
            row("Mystery wheel round", onOff(s.mystery)) { s.copy(mystery = !s.mystery) }
            row("Seasonal questions", onOff(s.seasonal)) { s.copy(seasonal = !s.seasonal) }
            row("Animations", if (s.reducedMotion) "Reduced" else "Full") { s.copy(reducedMotion = !s.reducedMotion) }
            row("Larger text", onOff(s.largeText)) { s.copy(largeText = !s.largeText) }
            row("High contrast", onOff(s.highContrast)) { s.copy(highContrast = !s.highContrast) }
            Txt("Timer, difficulty and wheel changes apply to the next game.", 14.sp, Soft)
            // The last row is scrolled fully into view, with room for the edge of the selected button.
            Row(
                Modifier
                    .bringIntoViewRequester(buttons)
                    .onFocusChanged { if (it.hasFocus) scope.launch { buttons.bringIntoView() } }
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BigButton("Forget asked questions", {
                    model.confirm("Forget question history?", "Questions you have already seen may come up again sooner.", "Forget") {
                        model.clearHistory()
                    }
                }, size = 16.sp)
                BigButton("About and questions", model::openAbout, size = 16.sp)
                BigButton("Check for updates", model::openUpdate, size = 16.sp)
            }
        }
    }
}

@Composable
fun AboutScreen(model: AppModel) {
    val first = rememberFirstFocus("about")
    val context = LocalContext.current
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    // Written and collected questions only; the sums, patterns and other puzzles made up by rule are not counted.
    val all = model.bank.all.filter { it.pack != "made" }
    Page {
        Title("About Brainstorm", 34.sp)
        Txt("Version $version  ·  ${all.size.points()} questions, plus made-up puzzles  ·  your players stay on this TV", 16.sp, Gold)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Column {
                Txt("By age", 17.sp, White, weight = FontWeightBold)
                for (band in AgeBand.entries) Txt("${band.label}:  ${all.count { it.band == band }}", 14.sp, Soft)
            }
            Column {
                Txt("By subject", 17.sp, White, weight = FontWeightBold)
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Category.entries.filter { c -> all.any { it.category == c } }.chunked(10).forEach { column ->
                        Column {
                            for (c in column) Txt("${c.title}:  ${all.count { it.category == c }}", 14.sp, Soft)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Txt(
            "Artwork, music and most questions were made for Brainstorm with Claude (AI), some questions with ChatGPT. Others come from the " +
                "Open Trivia Database (opentdb.com, CC BY-SA 4.0), chosen and edited. Not every answer has been checked. " +
                "Fonts: Anton and Poppins (SIL Open Font Licence).",
            13.sp, Soft, Modifier.width(720.dp), align = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        BigButton("Back", { model.back() }, focus = first)
    }
}

@Composable
fun ConfirmScreen(model: AppModel, ask: Screen.Confirm) {
    val first = rememberFirstFocus(ask.title)
    Page {
        Title(ask.title, 34.sp)
        Spacer(Modifier.height(12.dp))
        Txt(ask.message, 18.sp, Soft, Modifier.width(600.dp), align = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            BigButton("No, go back", model::cancelConfirm, focus = first)
            BigButton(ask.yes, ask.action, accent = Wrong)
        }
    }
}
