package com.brainstorm.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Achievement
import com.brainstorm.engine.Profile
import com.brainstorm.engine.rivalries
import com.brainstorm.tv.AppModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val tabs = listOf("Past games", "Family records", "Rivalries", "Achievements")

/** The family's history: who has won, who holds the records and who is ahead of whom. */
@Composable
fun HallScreen(model: AppModel) {
    var tab by remember { mutableIntStateOf(0) }
    val first = rememberFirstFocus("hall")
    Page {
        Title("Hall of Fame", 34.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tabs.forEachIndexed { i, name ->
                TvButton(
                    { tab = i }, focus = if (i == 0) first else null, radius = 12.dp,
                    fill = if (tab == i) Chosen else MenuLook.panel,
                ) { focused ->
                    Txt(name, 16.sp, if (focused) Ink else White, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), weight = FontWeightBold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (tab) {
                0 -> PastGames(model)
                1 -> Records(model)
                2 -> Rivalries(model)
                else -> Achievements(model)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Back", { model.back() }, size = 16.sp)
            if (model.records.isNotEmpty()) BigButton("Clear game history", {
                model.confirm(
                    "Clear the game history?",
                    "Past games and rivalries will be wiped. Players keep their own scores and achievements.", "Clear",
                ) { model.clearGames() }
            }, size = 16.sp)
        }
    }
}

private val Chosen = androidx.compose.ui.graphics.Color(0xFF4A2FA8)

@Composable
private fun Line(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.width(820.dp).height(36.dp).clip(RoundedCornerShape(10.dp)).background(MenuLook.panel)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun Empty(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Txt(text, 18.sp, Soft, align = TextAlign.Center)
    }
}

@Composable
private fun PastGames(model: AppModel) {
    val records = model.records.take(7)
    if (records.isEmpty()) {
        Empty("No games finished yet. The winners will be listed here.")
        return
    }
    val day = remember { SimpleDateFormat("d MMM", Locale.UK) }
    for (record in records) {
        val names = record.winners.joinToString(" & ") { model.profile(it.profileId)?.name ?: it.name }
        Line {
            Txt(day.format(Date(record.time)), 15.sp, Soft, Modifier.width(80.dp))
            Txt("👑 $names", 17.sp, White, Modifier.weight(1f), weight = FontWeightBold, lines = 1)
            Txt(record.mode.title, 15.sp, Soft, Modifier.width(200.dp), lines = 1)
            Txt("${record.results.size} players", 15.sp, Soft, Modifier.width(90.dp))
            Title(record.winners.firstOrNull()?.score?.points().orEmpty(), 18.sp, Gold)
        }
    }
}

@Composable
private fun Records(model: AppModel) {
    val players = model.profiles.filter { it.stats.gamesPlayed > 0 }
    if (players.isEmpty()) {
        Empty("Finish a game to start setting records.")
        return
    }
    fun holders(value: (Profile) -> Long?, lowest: Boolean = false): Pair<String, Long>? {
        val scored = players.mapNotNull { p -> value(p)?.let { p to it } }
        val best = (if (lowest) scored.minOfOrNull { it.second } else scored.maxOfOrNull { it.second }) ?: return null
        if (!lowest && best <= 0) return null
        return scored.filter { it.second == best }.joinToString(" & ") { it.first.name } to best
    }
    val rows = listOf(
        Triple("🏆 Most games won", holders({ it.stats.gamesWon.toLong() })) { v: Long -> "$v" },
        Triple("📈 Highest score", holders({ it.stats.highScore.toLong() })) { v: Long -> v.toInt().points() },
        Triple("🔥 Longest streak", holders({ it.stats.longestStreak.toLong() })) { v: Long -> "$v in a row" },
        Triple("🎯 Best accuracy", holders({ p -> p.stats.accuracy.toLong().takeIf { p.stats.answered >= 20 } })) { v: Long -> "$v%" },
        Triple("⚡ Fastest right answer", holders({ it.stats.fastestMs }, lowest = true)) { v: Long -> "%.1fs".format(v / 1000.0) },
        Triple("💎 Flawless rounds", holders({ it.stats.perfectRounds.toLong() })) { v: Long -> "$v" },
        Triple("📺 Most games played", holders({ it.stats.gamesPlayed.toLong() })) { v: Long -> "$v" },
    )
    for ((label, holder, show) in rows) {
        Line {
            Txt(label, 16.sp, Soft, Modifier.width(280.dp))
            Txt(holder?.first ?: "Not set yet", 17.sp, White, Modifier.weight(1f), weight = FontWeightBold, lines = 1)
            Title(holder?.let { show(it.second) }.orEmpty(), 18.sp, Gold)
        }
    }
}

@Composable
private fun Rivalries(model: AppModel) {
    val all = rivalries(model.records, model.profiles.map { it.id }).take(7)
    if (all.isEmpty()) {
        Empty("Play a game together to start a rivalry.")
        return
    }
    for (r in all) {
        val a = model.profile(r.first) ?: continue
        val b = model.profile(r.second) ?: continue
        Line {
            Avatar(a.avatar, a.colour, 28.dp)
            Spacer(Modifier.width(8.dp))
            Txt(a.name, 17.sp, White, Modifier.width(170.dp), weight = FontWeightBold, lines = 1)
            Title("${r.firstAhead} – ${r.secondAhead}", 20.sp, Gold)
            Spacer(Modifier.width(16.dp))
            Avatar(b.avatar, b.colour, 28.dp)
            Spacer(Modifier.width(8.dp))
            Txt(b.name, 17.sp, White, Modifier.width(170.dp), weight = FontWeightBold, lines = 1)
            Txt("${r.games} ${if (r.games == 1) "game" else "games"} together", 14.sp, Soft, Modifier.weight(1f), align = TextAlign.End)
        }
    }
}

@Composable
private fun Achievements(model: AppModel) {
    Achievement.entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (achievement in pair) {
                val holders = model.profiles.filter { achievement.id in it.achievements }
                Row(
                    Modifier.width(420.dp).height(38.dp).clip(RoundedCornerShape(10.dp)).background(MenuLook.panel)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(achievement.emoji, 18.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(achievement.title, 13.sp, if (holders.isEmpty()) Soft else Gold, weight = FontWeightBold, lines = 1, lineHeight = 15.sp)
                        Txt(achievement.how, 11.sp, Soft, lines = 1, lineHeight = 13.sp)
                    }
                    holders.take(5).forEach { Avatar(it.avatar, it.colour, 24.dp, Modifier.padding(start = 2.dp).size(24.dp)) }
                }
            }
        }
    }
}
