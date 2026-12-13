package com.brainstorm.engine

/** A saved player. Everything here stays on the device. */
data class Profile(
    val id: String,
    val name: String,
    val age: Int,
    val avatar: Int,
    val colour: Int,
    /** Learnt difficulty adjustment, overall and by category id. */
    val offset: Double = 0.0,
    val categoryOffsets: Map<String, Double> = emptyMap(),
    val stats: ProfileStats = ProfileStats(),
    /** Achievement ids, and the one chosen to show under their name. */
    val achievements: Set<String> = emptySet(),
    val title: String? = null,
) {
    val worn: Achievement? get() = title?.takeIf { it in achievements }?.let { Achievement.byId(it) }
}

data class ProfileStats(
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val highScore: Int = 0,
    val correct: Int = 0,
    val answered: Int = 0,
    val longestStreak: Int = 0,
    val categoryCorrect: Map<String, Int> = emptyMap(),
    val categoryAnswered: Map<String, Int> = emptyMap(),
    val perfectRounds: Int = 0,
    val fastestMs: Long? = null,
) {
    val accuracy: Int get() = if (answered == 0) 0 else correct * 100 / answered
    val winRate: Int get() = if (gamesPlayed == 0) 0 else gamesWon * 100 / gamesPlayed

    /** The category answered best, once it has been tried a few times. */
    val strongest: Category?
        get() = bestCategory(categoryCorrect, categoryAnswered, minimum = 3)

    val favourite: Category?
        get() = categoryAnswered.maxByOrNull { it.value }?.let { Category.byId(it.key) }
}

fun bestCategory(correct: Map<String, Int>, answered: Map<String, Int>, minimum: Int): Category? {
    val pool = answered.filter { it.value >= minimum }.ifEmpty { answered }
    val best = pool.keys.maxWithOrNull(
        compareBy<String>({ (correct[it] ?: 0).toDouble() / (pool[it] ?: 1) }, { correct[it] ?: 0 })
    ) ?: return null
    return if ((correct[best] ?: 0) == 0) null else Category.byId(best)
}

private fun add(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> =
    (a.keys + b.keys).associateWith { (a[it] ?: 0) + (b[it] ?: 0) }

/** Folds one game into a saved profile. A game left part way keeps what was learnt but is not counted as played. */
fun Profile.record(c: Contestant, finished: Boolean, won: Boolean): Profile = copy(
    offset = c.offset,
    categoryOffsets = c.categoryOffsets,
    stats = stats.copy(
        gamesPlayed = stats.gamesPlayed + if (finished) 1 else 0,
        gamesWon = stats.gamesWon + if (finished && won) 1 else 0,
        highScore = if (finished) maxOf(stats.highScore, c.score) else stats.highScore,
        correct = stats.correct + c.correct,
        answered = stats.answered + c.answered,
        longestStreak = maxOf(stats.longestStreak, c.longestStreak),
        categoryCorrect = add(stats.categoryCorrect, c.categoryCorrect),
        categoryAnswered = add(stats.categoryAnswered, c.categoryAnswered),
        perfectRounds = stats.perfectRounds + c.perfectRounds,
        fastestMs = listOfNotNull(stats.fastestMs, c.fastestMs).minOrNull(),
    ),
)
