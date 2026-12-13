package com.brainstorm.engine

/** Things a player can earn. [id] is what is saved; [title] can be worn under their name. */
enum class Achievement(val id: String, val title: String, val how: String, val emoji: String) {
    CONTESTANT("contestant", "Contestant", "Finish a game", "🎬"),
    CHAMPION("champion", "Champion", "Win a game", "🏆"),
    ON_FIRE("onfire", "On Fire", "Five right in a row", "🔥"),
    UNSTOPPABLE("unstoppable", "Unstoppable", "Ten right in a row", "🚀"),
    FLAWLESS("flawless", "Flawless", "Every question right in a round", "💎"),
    QUICK_THINKER("quick", "Quick Thinker", "Right within three seconds", "⚡"),
    SHARPSHOOTER("sharp", "Sharpshooter", "8 in 10 right over 10 or more", "🎯"),
    COMEBACK("comeback", "Comeback Kid", "Come from last to win (3+ players)", "📈"),
    SURVIVOR("survivor", "Survivor", "Win Last Brain Standing", "🛡️"),
    CHAOS_MASTER("chaos", "Chaos Master", "Win Total Chaos", "🎡"),
    REGULAR("regular", "Regular", "Play ten games", "📺"),
    SERIAL_WINNER("serial", "Serial Winner", "Win five games", "👑"),
    CENTURY("century", "Century", "100 right answers altogether", "💯"),
    ALL_ROUNDER("allrounder", "All-Rounder", "Right in ten different subjects", "🌍");

    companion object {
        fun byId(id: String): Achievement? = entries.firstOrNull { it.id == id }
    }
}

/**
 * What the player at [index] of this finished game has done to deserve. [stats] is their record with
 * this game already added.
 */
fun GameState.deserved(index: Int, stats: ProfileStats): List<Achievement> {
    val p = players[index]
    val won = rankOf(index) == 1
    return Achievement.entries.filter {
        when (it) {
            Achievement.CONTESTANT -> stats.gamesPlayed >= 1
            Achievement.CHAMPION -> stats.gamesWon >= 1
            Achievement.ON_FIRE -> stats.longestStreak >= 5
            Achievement.UNSTOPPABLE -> stats.longestStreak >= 10
            Achievement.FLAWLESS -> stats.perfectRounds >= 1
            Achievement.QUICK_THINKER -> (stats.fastestMs ?: Long.MAX_VALUE) <= 3000
            Achievement.SHARPSHOOTER -> p.answered >= 10 && p.correct * 10 >= p.answered * 8
            Achievement.COMEBACK -> won && players.size >= 3 && p.ranks.dropLast(1).any { r -> r >= players.size }
            Achievement.SURVIVOR -> won && setup.mode == GameMode.SURVIVAL
            Achievement.CHAOS_MASTER -> won && setup.mode == GameMode.CHAOS
            Achievement.REGULAR -> stats.gamesPlayed >= 10
            Achievement.SERIAL_WINNER -> stats.gamesWon >= 5
            Achievement.CENTURY -> stats.correct >= 100
            Achievement.ALL_ROUNDER -> stats.categoryCorrect.count { c -> c.value > 0 } >= 10
        }
    }
}

/** How one player did in one finished game. */
data class Result(
    val profileId: String,
    val name: String,
    val score: Int,
    val rank: Int,
    val correct: Int,
    val answered: Int,
)

/** A finished game, kept for the Hall of Fame. [earned] pairs a profile id with an achievement id. */
data class GameRecord(
    val time: Long,
    val mode: GameMode,
    val length: GameLength,
    val results: List<Result>,
    val earned: List<Pair<String, String>> = emptyList(),
) {
    val winners: List<Result> get() = results.filter { it.rank == 1 }
}

fun GameState.toRecord(time: Long, earned: List<Pair<String, String>>): GameRecord = GameRecord(
    time, setup.mode, setup.length,
    standings().map { (index, rank) ->
        val p = players[index]
        Result(p.profileId, p.name, p.score, rank, p.correct, p.answered)
    },
    earned,
)

/** Two players who have met: who has finished above whom. */
data class Rivalry(val first: String, val second: String, val games: Int, val firstAhead: Int, val secondAhead: Int)

/** Every pair among [ids] who have played a game together, the most-met first. */
fun rivalries(records: List<GameRecord>, ids: List<String>): List<Rivalry> {
    val out = ArrayList<Rivalry>()
    for (i in ids.indices) for (j in i + 1 until ids.size) {
        var games = 0
        var first = 0
        var second = 0
        for (record in records) {
            val a = record.results.firstOrNull { it.profileId == ids[i] } ?: continue
            val b = record.results.firstOrNull { it.profileId == ids[j] } ?: continue
            games++
            if (a.rank < b.rank) first++ else if (b.rank < a.rank) second++
        }
        if (games > 0) out.add(Rivalry(ids[i], ids[j], games, first, second))
    }
    return out.sortedByDescending { it.games }
}

/** The history with one player taken out of it; games nobody else played in go too. */
fun List<GameRecord>.without(profileId: String): List<GameRecord> = mapNotNull { record ->
    val rest = record.results.filter { it.profileId != profileId }
    if (rest.size == record.results.size) record
    else if (rest.isEmpty()) null
    else record.copy(results = rest, earned = record.earned.filter { it.first != profileId })
}
