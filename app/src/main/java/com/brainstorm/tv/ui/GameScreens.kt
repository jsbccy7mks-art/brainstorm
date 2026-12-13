package com.brainstorm.tv.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Challenge
import com.brainstorm.engine.Plan
import com.brainstorm.engine.RoundType
import com.brainstorm.engine.rankOf
import com.brainstorm.engine.standings
import com.brainstorm.tv.AppModel
import kotlinx.coroutines.delay

@Composable
fun ContestantsScreen(model: AppModel) {
    val g = model.game ?: return
    val first = rememberFirstFocus("contestants")
    Page {
        Title("Tonight's contestants", 40.sp)
        Spacer(Modifier.height(24.dp))
        g.players.chunked(4).forEach { row ->
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (p in row) {
                    val colour = PlayerColours[p.colour.mod(PlayerColours.size)]
                    Column(
                        Modifier.width(180.dp).clip(RoundedCornerShape(18.dp)).background(MenuLook.panel)
                            .border(3.dp, colour, RoundedCornerShape(18.dp)).padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Avatar(p.avatar, p.colour, 84.dp)
                        Txt(p.name, 22.sp, White, weight = FontWeightBold, lines = 1)
                        model.profile(p.profileId)?.worn?.let { Txt("${it.emoji} ${it.title}", 13.sp, Gold, lines = 1) }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        BigButton("Let's play!", model::next, focus = first, size = 24.sp, accent = Gold)
    }
}

@Composable
fun RoundIntroScreen(model: AppModel) {
    val g = model.game ?: return
    val round = g.round
    val look = lookFor(round.type)
    val first = rememberFirstFocus("round-${g.roundIndex}")
    Page(look) {
        Txt("Round ${g.roundIndex + 1} of ${g.rounds.size}", 20.sp, Soft, weight = FontWeightBold)
        Title(round.type.title.uppercase(), 70.sp, look.accent)
        Txt(round.type.tagline, 24.sp, White, weight = FontWeightBold)
        Spacer(Modifier.height(24.dp))
        val detail = when (round.type) {
            RoundType.QUICKFIRE -> "${round.perPlayer} fast questions each, short clocks"
            RoundType.SURVIVAL -> "Two questions a turn. A wrong answer loses one of your three lives."
            RoundType.LIGHTNING -> "${round.perTurn} quick questions each, one clock for the lot"
            RoundType.CHOICE -> "${round.perPlayer} questions each, ${round.type.points} points"
            else -> "${round.perPlayer} ${if (round.perPlayer == 1) "question" else "questions"} each, ${round.type.points} points a go"
        }
        Txt(detail, 18.sp, Soft)
        val bonus = when (round.type) {
            RoundType.SURVIVAL -> "Stay in the longest to win."
            RoundType.LIGHTNING -> "Finish with time to spare for a speed bonus."
            else -> "Quick answers and winning streaks earn extra."
        }
        Txt(bonus, 16.sp, Soft)
        Spacer(Modifier.height(32.dp))
        BigButton("Start the round", model::next, focus = first, accent = look.accent, fill = look.panel, size = 24.sp)
    }
}

@Composable
fun HandoverScreen(model: AppModel) {
    val g = model.game ?: return
    val look = lookFor(g.roundType)
    val p = g.current
    val first = rememberFirstFocus("handover-${g.roundIndex}-${g.turnIndex}-${g.sudden?.rotation}-${g.sudden?.position}")
    val colour = PlayerColours[p.colour.mod(PlayerColours.size)]
    Page(look) {
        g.perfectPlayer?.let {
            Txt("⭐ Perfect round for ${g.players[it].name}! +100", 18.sp, Gold, weight = FontWeightBold)
            Spacer(Modifier.height(6.dp))
        }
        Box(Modifier.clip(RoundedCornerShape(100.dp)).border(5.dp, colour, RoundedCornerShape(100.dp)).padding(8.dp)) {
            Avatar(p.avatar, p.colour, 130.dp)
        }
        Spacer(Modifier.height(10.dp))
        Title("It's ${p.name}'s turn!", 56.sp, White, Modifier.testTag("handover"))
        val secret = if (g.challenge == Challenge.CLOSEST) " Everyone else, no peeking!" else ""
        model.profile(p.profileId)?.worn?.let { Txt("${it.emoji} ${it.title}", 16.sp, Gold, weight = FontWeightBold) }
        Txt("Pass the remote to ${p.name}.$secret", 22.sp, Soft, weight = FontWeightBold)
        Spacer(Modifier.height(16.dp))
        val rank = g.rankOf(g.currentIndex)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Fact("Score", p.score.points(), look)
            if (g.survival && g.sudden == null) Fact("Lives", hearts(p.lives), look)
            else Fact("Position", ordinal(rank), look)
            Fact("Streak", if (p.streak >= 2) "🔥 ${p.streak}" else "${p.streak}", look)
            Fact("Up next", g.challenge?.title ?: g.roundType.title, look)
        }
        Spacer(Modifier.height(24.dp))
        BigButton("I'm ready", model::ready, focus = first, accent = look.accent, fill = look.panel, size = 26.sp)
    }
}

/** Lives left in Last Brain Standing. */
fun hearts(lives: Int): String = if (lives <= 0) "Out" else "♥".repeat(lives) + "♡".repeat(Plan.LIVES - lives)

@Composable
private fun Fact(label: String, value: String, look: Look) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).background(look.panel).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(label, 13.sp, Soft)
        Title(value, 24.sp, White)
    }
}

@Composable
fun CategoryScreen(model: AppModel) {
    val g = model.game ?: return
    val look = lookFor(g.roundType)
    val categories = remember(g.turnIndex, g.roundIndex) { model.categories() }
    val first = rememberFirstFocus("category-${g.roundIndex}-${g.turnIndex}")
    Page(look) {
        Title("${g.current.name}, pick a category", 38.sp)
        Spacer(Modifier.height(18.dp))
        val columns = if (categories.size <= 8) 4 else 6
        val wide = if (columns == 4) 190.dp else 138.dp
        val high = if (categories.size <= 12) 100.dp else if (categories.size <= 18) 92.dp else 84.dp
        categories.chunked(columns).forEachIndexed { rowIndex, row ->
            Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { index, category ->
                    TvButton(
                        { model.chooseCategory(category) }, Modifier.size(wide, high).testTag("category"),
                        accent = look.accent, fill = look.panel,
                        focus = if (rowIndex == 0 && index == 0) first else null,
                    ) { focused ->
                        Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(category.emoji, 20.sp)
                            Txt(category.title, 12.sp, if (focused) Ink else White, weight = FontWeightBold, align = TextAlign.Center, lines = 2, lineHeight = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TurnSummaryScreen(model: AppModel) {
    val g = model.game ?: return
    val look = lookFor(g.roundType)
    val first = rememberFirstFocus("summary-${g.turnIndex}")
    Page(look) {
        Avatar(g.current.avatar, g.current.colour, 96.dp)
        Spacer(Modifier.height(8.dp))
        Title("${g.turnCorrect} out of ${g.round.perTurn}!", 56.sp, look.accent)
        Txt("Well played, ${g.current.name}.", 22.sp, White, weight = FontWeightBold)
        Spacer(Modifier.height(16.dp))
        Txt("Points this turn: ${g.turnPoints.points()}", 20.sp, Soft)
        if (g.turnSpeedBonus > 0) Txt("including a speed bonus of ${g.turnSpeedBonus}", 16.sp, Soft)
        Spacer(Modifier.height(28.dp))
        BigButton("Next ▶", model::next, focus = first, accent = look.accent, fill = look.panel)
    }
}

/** The scores between rounds: rows slide to their new places and points count up. */
@Composable
fun LeaderboardScreen(model: AppModel) {
    val g = model.game ?: return
    val first = rememberFirstFocus("board-${g.roundIndex}")
    val comfort = LocalComfort.current
    var moved by remember(g.roundIndex) { mutableStateOf(comfort.reducedMotion) }
    LaunchedEffect(g.roundIndex) {
        delay(900)
        moved = true
    }
    val table = g.standings()
    val before = g.players.indices.sortedByDescending { g.players[it].score - g.players[it].roundScore }
    val rowHeight = if (g.players.size > 6) 44.dp else 54.dp
    Page(lookFor(g.round.type)) {
        Title("Scores after round ${g.roundIndex + 1}", 34.sp)
        Spacer(Modifier.height(14.dp))
        Box(Modifier.width(720.dp).height(rowHeight * g.players.size)) {
            g.players.forEachIndexed { index, p ->
                val place = table.indexOfFirst { it.index == index }
                val y by animateDpAsState(
                    rowHeight * (if (moved) place else before.indexOf(index)),
                    if (comfort.reducedMotion) snap() else tween(700),
                )
                val score by animateIntAsState(
                    if (moved) p.score else p.score - p.roundScore,
                    if (comfort.reducedMotion) snap() else tween(900),
                )
                val rank = table[place].rank
                val change = if (p.ranks.size >= 2) p.ranks[p.ranks.size - 2] - p.ranks.last() else 0
                val colour = PlayerColours[p.colour.mod(PlayerColours.size)]
                Row(
                    Modifier.offset(y = y).width(720.dp).height(rowHeight - 6.dp)
                        .clip(RoundedCornerShape(12.dp)).background(if (rank == 1) LeaderRow else Ink)
                        .border(2.dp, if (rank == 1) Gold else colour, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(ordinal(rank), 18.sp, Soft, Modifier.width(48.dp), weight = FontWeightBold)
                    Box(Modifier.width(34.dp)) { if (rank == 1) Art("icon_crown", Modifier.size(30.dp)) }
                    Avatar(p.avatar, p.colour, rowHeight - 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Txt(p.name, 20.sp, White, Modifier.width(150.dp), weight = FontWeightBold, lines = 1)
                    Txt(
                        if (change > 0) "▲ $change" else if (change < 0) "▼ ${-change}" else "",
                        15.sp, if (change > 0) Right else Wrong, Modifier.width(52.dp), weight = FontWeightBold,
                    )
                    Txt(if (p.streak >= 3) "🔥 ${p.streak}" else "", 15.sp, Gold, Modifier.width(56.dp))
                    Txt("+${p.roundScore.points()} (${p.roundCorrect}/${p.roundAnswered})", 15.sp, Soft, Modifier.weight(1f), lines = 1)
                    Title(score.points(), 24.sp, Gold)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        BigButton("Next round ▶", model::next, focus = first)
    }
}

private val LeaderRow = androidx.compose.ui.graphics.Color(0xFF3B2A78)

@Composable
fun SuddenIntroScreen(model: AppModel) {
    val g = model.game ?: return
    val look = lookFor(RoundType.SUDDEN_DEATH)
    val first = rememberFirstFocus("sudden")
    Page(look) {
        Title("SUDDEN DEATH", 64.sp, look.accent)
        Txt(if (g.survival) "Still level at the end!" else "It's a tie at the top!", 22.sp, White, weight = FontWeightBold)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            for (i in g.sudden?.contenders.orEmpty()) {
                val p = g.players[i]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(p.avatar, p.colour, 90.dp)
                    Txt(p.name, 18.sp, White, weight = FontWeightBold)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Txt("One question each, everyone gets the same number of goes.", 17.sp, Soft)
        Spacer(Modifier.height(24.dp))
        BigButton("Bring it on!", model::next, focus = first, accent = look.accent, fill = look.panel, size = 24.sp)
    }
}

@Composable
fun PauseScreen(model: AppModel) {
    val g = model.game ?: return
    val first = rememberFirstFocus("pause")
    Page {
        Title("Paused", 52.sp)
        Txt("Round ${g.roundIndex + 1} of ${g.rounds.size}: ${g.round.type.title}", 17.sp, Soft)
        Spacer(Modifier.height(24.dp))
        val wide = Modifier.width(320.dp)
        BigButton("Resume game", { model.setPause(false) }, wide, focus = first, size = 22.sp)
        Spacer(Modifier.height(10.dp))
        BigButton("Sound and settings", model::openOptions, wide)
        Spacer(Modifier.height(10.dp))
        BigButton("Save and leave", model::saveAndExit, wide)
        Spacer(Modifier.height(10.dp))
        BigButton("End this game", {
            model.confirm("End this game?", "Scores from this game will not count. What was learnt about difficulty is kept.", "End game") {
                model.abandon()
            }
        }, wide, accent = Wrong)
    }
}
