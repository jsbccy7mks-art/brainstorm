package com.brainstorm.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Achievement
import com.brainstorm.engine.GameLength
import com.brainstorm.engine.GameMode
import com.brainstorm.engine.Plan
import com.brainstorm.tv.AppModel
import com.brainstorm.tv.Draft
import com.brainstorm.tv.Screen

@Composable
fun HomeScreen(model: AppModel) {
    val canContinue = model.savedGame != null
    val first = rememberFirstFocus("home-$canContinue")
    Page {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1.25f), horizontalAlignment = Alignment.CenterHorizontally) {
                Art("logo", Modifier.size(170.dp))
                Title("BRAINSTORM", 66.sp)
                Txt("Everyone has a chance to win.", 20.sp, Gold, weight = FontWeightBold)
                model.lastChampion?.let {
                    Spacer(Modifier.height(16.dp))
                    Txt("👑 Reigning champion: $it", 16.sp, Soft)
                }
                latestHonour(model)?.let { Txt(it, 14.sp, Soft) }
            }
            val update = model.updating.waiting
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (update) 9.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val wide = Modifier.width(320.dp)
                if (canContinue) BigButton("Continue game", model::continueGame, wide, focus = first, accent = Gold)
                BigButton("Play Brainstorm", { model.play(GameMode.CLASSIC) }, wide, focus = if (canContinue) null else first, size = 24.sp)
                BigButton("Quick play", { model.play(GameMode.QUICKFIRE) }, wide)
                BigButton("Game modes", model::openModes, wide)
                BigButton("Hall of Fame", model::openHall, wide)
                BigButton("Players", model::openPlayers, wide)
                BigButton("Settings", model::openOptions, wide)
                // Last, so that it never moves the other buttons when it turns up.
                if (update) BigButton("⬇️ Update available", model::openUpdate, wide, accent = Gold)
            }
        }
    }
}

/** The most recently earned achievement, for the home screen. */
private fun latestHonour(model: AppModel): String? {
    val record = model.records.firstOrNull { it.earned.isNotEmpty() } ?: return null
    val (id, what) = record.earned.last()
    val name = model.profile(id)?.name ?: return null
    val achievement = Achievement.byId(what) ?: return null
    return "${achievement.emoji} $name earned ${achievement.title}"
}

internal val FontWeightBold = androidx.compose.ui.text.font.FontWeight.Bold

@Composable
fun ModesScreen(model: AppModel) {
    val first = rememberFirstFocus("modes")
    Page {
        Title("Game modes")
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (mode in GameMode.entries) {
                TvButton({ model.play(mode) }, Modifier.size(206.dp, 240.dp), focus = if (mode == GameMode.CLASSIC) first else null) { focused ->
                    val text = if (focused) Ink else White
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(modeEmoji(mode), 40.sp, text)
                        Spacer(Modifier.height(10.dp))
                        Txt(mode.title, 20.sp, text, weight = FontWeightBold, align = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Txt(mode.blurb, 15.sp, if (focused) Ink else Soft, align = TextAlign.Center)
                    }
                }
            }
        }
    }
}

private fun modeEmoji(mode: GameMode): String = when (mode) {
    GameMode.CLASSIC -> "🏆"
    GameMode.QUICKFIRE -> "⚡"
    GameMode.SURVIVAL -> "❤️"
    GameMode.CHAOS -> "🎡"
}

@Composable
fun PlayerCountScreen(model: AppModel) {
    val first = rememberFirstFocus("count")
    Page {
        Title("How many players?")
        Spacer(Modifier.height(8.dp))
        Txt("One remote, taken in turns.", 18.sp, Soft)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (count in Plan.MIN_PLAYERS..Plan.MAX_PLAYERS) {
                TvButton({ model.chooseCount(count) }, Modifier.size(92.dp, 116.dp), focus = if (count == model.seatCount) first else null) { focused ->
                    Title("$count", 56.sp, if (focused) Ink else White)
                }
            }
        }
    }
}

@Composable
fun SeatsScreen(model: AppModel, seats: Screen.Seats) {
    val free = model.profiles.filterNot { it.id in seats.chosen }
    val number = seats.chosen.size + 1
    val first = rememberFirstFocus("seats-$number-${free.size}")
    Page {
        Title("Player $number of ${model.seatCount}: who is playing?", 34.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            for (id in seats.chosen) model.profile(id)?.let { Avatar(it.avatar, it.colour, 40.dp) }
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val cards: List<String?> = free.map { it.id } + null
            cards.chunked(5).forEachIndexed { rowIndex, row ->
                Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEachIndexed { index, id ->
                        val focus = if (rowIndex == 0 && index == 0) first else null
                        val profile = id?.let { model.profile(it) }
                        TvButton(
                            { if (profile != null) model.seat(profile.id) else model.newPlayer(true, FREE_AVATARS, PlayerColours.size) },
                            Modifier.size(150.dp, 132.dp),
                            focus = focus,
                        ) { focused ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (profile != null) {
                                    Avatar(profile.avatar, profile.colour, 72.dp)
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

private val keyRows = listOf("ABCDEFGHI", "JKLMNOPQR", "STUVWXYZ-")

/** Capital first, then small letters, without needing a shift key. */
private fun typed(name: String, letter: Char): String {
    val capital = name.isEmpty() || name.last() == ' ' || name.last() == '-'
    return name + if (capital) letter else letter.lowercaseChar()
}

private val suggestions = listOf("Mum", "Dad", "Nan", "Grandad")

@Composable
fun EditorScreen(model: AppModel) {
    val draft = model.draft
    Page {
        Txt(if (draft.id == null) "New player" else "Change player", 16.sp, Soft)
        when (draft.step) {
            0 -> NameStep(model, draft)
            1 -> AgeStep(model, draft)
            else -> PictureStep(model, draft)
        }
    }
}

@Composable
private fun NameStep(model: AppModel, draft: Draft) {
    val first = rememberFirstFocus("editor-name")
    Title("What is your name?", 34.sp)
    Spacer(Modifier.height(10.dp))
    Box(
        Modifier.width(420.dp).height(56.dp).clip(RoundedCornerShape(14.dp)).background(Ink),
        contentAlignment = Alignment.Center,
    ) {
        Title(draft.name.ifEmpty { "…" }, 30.sp, Gold)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (name in suggestions) {
            BigButton(name, { model.change(draft.copy(name = name)) }, size = 15.sp)
        }
    }
    Spacer(Modifier.height(10.dp))
    for ((rowIndex, letters) in keyRows.withIndex()) {
        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            letters.forEachIndexed { index, letter ->
                TvButton(
                    { model.change(model.draft.copy(name = typed(model.draft.name, letter))) },
                    Modifier.size(54.dp, 46.dp),
                    focus = if (rowIndex == 0 && index == 0) first else null,
                    radius = 10.dp,
                ) { focused -> Txt("$letter", 20.sp, if (focused) Ink else White, weight = FontWeightBold) }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigButton("Space", {
            val name = model.draft.name
            if (name.isNotEmpty() && !name.endsWith(" ")) model.change(model.draft.copy(name = "$name "))
        }, size = 17.sp)
        BigButton("⌫ Delete", { model.change(model.draft.copy(name = model.draft.name.dropLast(1))) }, size = 17.sp)
        BigButton("Next ▶", {
            if (model.draft.name.isNotBlank()) model.change(model.draft.copy(step = 1))
        }, size = 17.sp, accent = Right)
    }
}

@Composable
private fun AgeStep(model: AppModel, draft: Draft) {
    val first = rememberFirstFocus("editor-age")
    Title("How old is ${draft.name.trim()}?", 34.sp)
    Spacer(Modifier.height(8.dp))
    Txt("This sets where the questions start. They adjust as you play.", 16.sp, Soft)
    Spacer(Modifier.height(24.dp))
    fun change(by: Int) = model.change(model.draft.copy(age = model.draft.age + by))
    TvButton(
        { model.change(model.draft.copy(step = 2)) },
        Modifier.size(260.dp, 150.dp),
        focus = first,
        onLeft = { change(-1) },
        onRight = { change(1) },
    ) { focused ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Title("◀", 30.sp, if (focused) Ink else Soft)
            Title("${draft.age}", 80.sp, if (focused) Ink else White)
            Title("▶", 30.sp, if (focused) Ink else Soft)
        }
    }
    Spacer(Modifier.height(20.dp))
    Txt("Left and right to change, OK when it is right.", 16.sp, Soft)
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton("− 10", { change(-10) }, size = 17.sp)
        BigButton("+ 10", { change(10) }, size = 17.sp)
    }
}

@Composable
private fun PictureStep(model: AppModel, draft: Draft) {
    val first = rememberFirstFocus("editor-picture")
    Title("Pick a picture and a colour", 34.sp)
    Spacer(Modifier.height(14.dp))
    val earned = draft.id?.let { model.profile(it) }?.achievements.orEmpty()
    var hint by remember { mutableStateOf("") }
    Avatars.indices.chunked(9).forEach { row ->
        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in row) {
                val open = avatarUnlocked(index, earned)
                TvButton(
                    {
                        if (open) model.change(model.draft.copy(avatar = index))
                        hint = if (open) "" else avatarHint(index)
                    },
                    Modifier.size(74.dp),
                    focus = if (index == draft.avatar) first else null,
                    radius = 37.dp,
                    fill = if (index == draft.avatar) Gold else MenuLook.panel,
                ) {
                    Avatar(index, draft.colour, 62.dp, if (open) Modifier else Modifier.alpha(0.3f))
                    if (!open) Txt("🔒", 22.sp)
                }
            }
        }
    }
    Txt(hint.ifEmpty { "Locked pictures are earned by playing." }, 14.sp, if (hint.isEmpty()) Soft else Gold)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PlayerColours.forEachIndexed { index, colour ->
            TvButton(
                { model.change(model.draft.copy(colour = index)) }, Modifier.size(48.dp), radius = 24.dp,
                fill = colour, accent = colour,
            ) {
                if (index == draft.colour) Txt("✓", 22.sp, Ink, weight = FontWeightBold)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    BigButton("Save ${draft.name.trim()}", model::savePlayer, accent = Right, size = 22.sp)
}

@Composable
fun LengthScreen(model: AppModel) {
    val first = rememberFirstFocus("length")
    val players = model.seatCount
    val mode = model.mode
    val mystery = model.settings.mystery
    Page {
        Title(if (mode == GameMode.CHAOS) "How much chaos?" else "Choose your game")
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            for (length in GameLength.entries) {
                TvButton({ model.chooseLength(length) }, Modifier.size(270.dp, 250.dp), focus = if (length == GameLength.STANDARD) first else null) { focused ->
                    val text = if (focused) Ink else White
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Title(length.title, 30.sp, text)
                        Spacer(Modifier.height(12.dp))
                        Title("about ${Plan.estimateMinutes(length, players, mode, mystery)} min", 26.sp, if (focused) Ink else Gold)
                        Spacer(Modifier.height(12.dp))
                        Txt("${Plan.questionsPerPlayer(length, players, mode, mystery)} questions each", 17.sp, text, align = TextAlign.Center)
                        val blurb = if (mode == GameMode.CHAOS) "${Plan.rounds(length, players, mode).size} spins of the wheel" else length.blurb
                        Txt(blurb, 15.sp, if (focused) Ink else Soft, align = TextAlign.Center)
                    }
                }
            }
        }
    }
}
