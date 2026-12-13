package com.brainstorm.tv.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Achievement
import com.brainstorm.engine.PlayerSummary
import com.brainstorm.engine.RoundType
import com.brainstorm.engine.standings
import com.brainstorm.engine.summary
import com.brainstorm.tv.AppModel
import com.brainstorm.tv.Finale
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun FinaleScreen(model: AppModel) {
    when (model.finale) {
        Finale.SUSPENSE -> Suspense(model)
        Finale.WINNER -> Winner(model)
        else -> Figures(model)
    }
}

@Composable
private fun Suspense(model: AppModel) {
    LaunchedEffect(Unit) {
        delay(3200)
        model.showWinner()
    }
    val comfort = LocalComfort.current
    val pulse by rememberInfiniteTransition().animateFloat(
        0.92f, 1.08f, infiniteRepeatable(tween(420), RepeatMode.Reverse),
    )
    Page(lookFor(RoundType.FINAL)) {
        Art("icon_trophy", Modifier.size(150.dp).graphicsLayer {
            if (!comfort.reducedMotion) {
                scaleX = pulse
                scaleY = pulse
            }
        })
        Spacer(Modifier.height(20.dp))
        Title("And the winner is…", 52.sp, Gold)
    }
}

private class Piece(val x: Float, val offset: Float, val speed: Float, val spin: Float, val colour: Int, val size: Float)

@Composable
private fun Confetti() {
    val comfort = LocalComfort.current
    val pieces = remember {
        val r = Random(4)
        List(if (comfort.reducedMotion) 45 else 110) {
            Piece(r.nextFloat(), r.nextFloat(), 0.12f + r.nextFloat() * 0.18f, r.nextFloat() * 360, r.nextInt(8), 8f + r.nextFloat() * 10f)
        }
    }
    var time by remember { mutableLongStateOf(0L) }
    if (!comfort.reducedMotion) {
        LaunchedEffect(Unit) {
            val start = withInfiniteAnimationFrameMillis { it }
            while (true) withInfiniteAnimationFrameMillis { time = it - start }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val seconds = time / 1000f
        for (p in pieces) {
            val y = ((p.offset + seconds * p.speed) % 1.1f - 0.05f) * size.height
            val x = p.x * size.width + sin(seconds * 2 + p.spin) * 14f
            rotate(p.spin + seconds * 120 * p.speed * 5, Offset(x, y)) {
                drawRect(PlayerColours[p.colour], Offset(x, y), Size(p.size, p.size * 0.55f))
            }
        }
    }
}

@Composable
private fun Winner(model: AppModel) {
    val g = model.game ?: return
    val first = rememberFirstFocus("winner")
    val table = g.standings()
    val winners = model.winners(g)
    Box(Modifier.fillMaxSize()) {
        Page(MenuLook) {
            val headline = when {
                winners.size != 1 -> "It's a draw!"
                g.survival -> "${winners[0]} is the Last Brain Standing!"
                else -> "${winners[0]} wins Brainstorm!"
            }
            Title(headline, if (g.survival) 40.sp else 46.sp, Gold, Modifier.testTag("winner"))
            if (winners.size > 1) Txt(winners.joinToString(" and ") + " share the crown", 20.sp, White)
            if (winners.size == 1 && g.tiebreakWinner != null) Txt("Won in sudden death", 18.sp, White)
            Spacer(Modifier.height(10.dp))
            // Second on the left, champion in the middle, third on the right.
            val podium = listOf(1, 0, 2).mapNotNull { table.getOrNull(it) }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (standing in podium) {
                    val p = g.players[standing.index]
                    val block = if (standing.rank == 1) 124.dp else if (standing.rank == 2) 98.dp else 76.dp
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (standing.rank == 1) Art("icon_crown", Modifier.size(46.dp))
                        Avatar(p.avatar, p.colour, if (standing.rank == 1) 112.dp else 78.dp)
                        Txt(p.name, 19.sp, White, weight = FontWeightBold, lines = 1)
                        Column(
                            Modifier.width(170.dp).height(block)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                .background(PlayerColours[p.colour.mod(PlayerColours.size)]),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Title(ordinal(standing.rank), 26.sp, Ink)
                            Title(if (g.survival && p.lives > 0) hearts(p.lives) else p.score.points(), 20.sp, Ink)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            BigButton("Full results ▶", model::showFigures, focus = first, accent = Gold)
        }
        Confetti()
    }
}

private fun cell(s: PlayerSummary, column: Int): String = when (column) {
    0 -> s.score.points()
    1 -> "${s.accuracy}%"
    2 -> "${s.longestStreak}"
    3 -> s.bestCategory?.let { "${it.emoji} ${it.title}" } ?: "–"
    4 -> s.fastestMs?.let { "%.1fs".format(it / 1000.0) } ?: "–"
    5 -> s.bestRound?.title ?: "–"
    6 -> if (s.comeback > 0) "▲ ${s.comeback}" else "–"
    else -> "${s.perfectRounds}"
}

private val headings = listOf("Score", "Correct", "Streak", "Best subject", "Fastest", "Best round", "Comeback", "Perfect")
private val widths = listOf(70, 66, 54, 176, 62, 130, 80, 58)

@Composable
private fun Figures(model: AppModel) {
    val g = model.game ?: return
    val first = rememberFirstFocus("figures")
    val rows = g.summary()
    Page(MenuLook) {
        Title("Tonight's results", 30.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.padding(horizontal = 8.dp)) {
            Txt("Player", 12.sp, Soft, Modifier.width(166.dp))
            headings.forEachIndexed { i, h -> Txt(h, 12.sp, Soft, Modifier.width(widths[i].dp), align = TextAlign.Center) }
        }
        for (s in rows) {
            val p = g.players[s.index]
            Row(
                Modifier.padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp)).background(Ink)
                    .border(1.dp, PlayerColours[p.colour.mod(PlayerColours.size)], RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp).height(if (rows.size > 6) 34.dp else 42.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.width(166.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("${s.rank}", 14.sp, Gold, Modifier.width(18.dp), weight = FontWeightBold)
                    Avatar(p.avatar, p.colour, 28.dp)
                    Spacer(Modifier.width(6.dp))
                    Txt(p.name, 14.sp, White, weight = FontWeightBold, lines = 1)
                }
                headings.indices.forEach { i ->
                    Txt(cell(s, i), 13.sp, White, Modifier.width(widths[i].dp), align = TextAlign.Center, lines = 1)
                }
            }
        }
        if (model.newHonours.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            // Grouped by what was earned, so a full table of eight still fits.
            val line = Achievement.entries.mapNotNull { achievement ->
                val names = model.newHonours.filter { achievement in it.second }.map { it.first }
                if (names.isEmpty()) return@mapNotNull null
                val who = if (names.size > 2 && names.size == g.players.size) "everyone" else names.joinToString(", ")
                "${achievement.emoji} ${achievement.title}: $who"
            }.joinToString("   ·   ")
            Txt(
                "New achievements!  $line", 14.sp, Gold, Modifier.width(860.dp).testTag("honours"),
                weight = FontWeightBold, align = TextAlign.Center, lines = 2,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Play again", model::playAgain, focus = first, accent = Gold, size = 18.sp)
            BigButton("Change game", model::changeGame, size = 18.sp)
            BigButton("Hall of Fame", model::openHall, size = 18.sp)
            BigButton("Back to winner", model::backToWinner, size = 18.sp)
            BigButton("Home", model::home, size = 18.sp)
        }
    }
}
