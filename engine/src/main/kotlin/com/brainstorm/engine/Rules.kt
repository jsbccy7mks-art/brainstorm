package com.brainstorm.engine

import kotlin.math.roundToInt

/** Fair play: difficulty follows each player, points and question counts are identical for everyone. */
object Ability {
    const val MIN_OFFSET = -0.8
    const val MAX_OFFSET = 0.8

    /** The starting point on the difficulty scale (see [Question.rating]) for an age. */
    fun base(age: Int): Double {
        val band = AgeBand.of(age)
        if (band == AgeBand.ADULT) return 5.3
        val span = band.max - band.min + 1
        val within = (age - band.min).coerceIn(0, span - 1).toDouble() / span
        return band.ordinal + within
    }

    /** Never below this: keeps a question from being babyish for the player. */
    fun lower(age: Int): Double = base(age) - 1.2

    /** Never above this: keeps a question appropriate however well the player is doing. */
    fun upper(age: Int): Double = base(age) + 0.9

    /**
     * The difficulty to aim for. [offset] is learnt from past answers, [categoryOffset] is the
     * player's strength or weakness in this subject, [streak] is positive for a run of correct
     * answers and negative for a run of wrong ones.
     */
    fun target(
        age: Int, offset: Double, categoryOffset: Double, streak: Int, adaptive: Boolean, finale: Boolean,
        /** Extra stretch that builds up as an elimination game goes on. */
        pressure: Double = 0.0,
    ): Double {
        var t = base(age)
        if (adaptive) {
            t += offset + categoryOffset
            if (streak >= 3) t += 0.15
            if (streak <= -2) t -= 0.25
        }
        if (finale) t += 0.35
        t += pressure
        return t.coerceIn(lower(age), upper(age)).coerceAtLeast(0.0)
    }

    /** The new overall offset after an answer to a question of [rating] by a player aimed at [target]. */
    fun learn(offset: Double, correct: Boolean, rating: Double, target: Double): Double {
        val stretch = (rating - target).coerceIn(-0.5, 0.5)
        val step = if (correct) 0.07 + 0.08 * stretch else -0.09 + 0.08 * stretch
        return (offset + step).coerceIn(MIN_OFFSET, MAX_OFFSET)
    }

    fun learnCategory(offset: Double, correct: Boolean): Double =
        (offset + if (correct) 0.06 else -0.08).coerceIn(-0.5, 0.5)
}

/** What one answer was worth, so the screen can show exactly why. */
data class Points(val base: Int = 0, val speed: Int = 0, val streak: Int = 0) {
    val total: Int get() = base + speed + streak
}

object Scoring {
    const val PERFECT_ROUND = 100

    private fun round5(v: Double): Int = (v / 5.0).roundToInt() * 5

    fun streakBonus(streakAfter: Int): Int = when {
        streakAfter >= 5 -> 50
        streakAfter == 4 -> 30
        streakAfter == 3 -> 20
        else -> 0
    }

    /**
     * Points for one correct answer. The speed bonus depends on the share of the player's own
     * time that was left, so a child with a longer clock gains nothing over an adult.
     * Lightning answers get their speed bonus once, at the end of the turn.
     */
    fun correct(round: RoundType, streakAfter: Int, fractionLeft: Double, timers: TimerMode): Points {
        if (round == RoundType.SUDDEN_DEATH) return Points()
        val speed = if (timers == TimerMode.OFF || round == RoundType.LIGHTNING) 0
        else round5(round.points * 0.25 * fractionLeft.coerceIn(0.0, 1.0))
        return Points(round.points, speed, streakBonus(streakAfter))
    }

    const val CLOSEST_WIN = 200
    const val CLOSEST_NEAR = 100

    fun lightningSpeed(correct: Int, asked: Int, fractionLeft: Double, timers: TimerMode): Int =
        if (timers == TimerMode.OFF || asked == 0) 0
        else round5(100.0 * fractionLeft.coerceIn(0.0, 1.0) * correct / asked)
}

object Timing {
    /** Seconds for one question, or null with timers off. */
    fun questionSeconds(age: Int, timers: TimerMode): Int? {
        val s = when {
            age <= 6 -> 30
            age <= 9 -> 25
            age <= 12 -> 22
            else -> 20
        }
        return when (timers) {
            TimerMode.NORMAL -> s
            TimerMode.RELAXED -> s * 2
            TimerMode.OFF -> null
        }
    }

    /**
     * How far out, as a share of the true figure, still counts as near in Closest Wins.
     * Younger players get a wider margin, so they can win it too.
     */
    fun margin(age: Int): Double = when {
        age <= 6 -> 0.40
        age <= 9 -> 0.30
        age <= 12 -> 0.22
        age <= 15 -> 0.16
        else -> 0.12
    }

    /** Quickfire runs on a shorter clock. */
    fun quickSeconds(age: Int, timers: TimerMode): Int? = questionSeconds(age, timers)?.let { it * 3 / 5 }

    /** Seconds for a whole Lightning turn of [questions]. The question count is what caps the score. */
    fun lightningSeconds(age: Int, questions: Int, timers: TimerMode): Int? {
        val each = when {
            age <= 6 -> 14
            age <= 9 -> 12
            age <= 12 -> 10
            else -> 8
        }
        return when (timers) {
            TimerMode.NORMAL -> each * questions
            TimerMode.RELAXED -> each * questions * 2
            TimerMode.OFF -> null
        }
    }
}

/**
 * [turns] turns for every player, each of [perTurn] questions before the remote is passed on.
 * A mystery round has no [challenge] until the wheel has been spun.
 */
data class RoundPlan(
    val type: RoundType,
    val turns: Int,
    val perTurn: Int,
    val challenge: Challenge? = null,
    /** The subject everyone gets in a Category Clash. */
    val category: Category? = null,
) {
    val perPlayer: Int get() = turns * perTurn
}

object Plan {
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 8
    const val LIVES = 3
    /** Last Brain Standing is settled by sudden death if it is still going after this many times round. */
    const val MAX_ROTATIONS = 12

    fun rounds(
        length: GameLength,
        players: Int,
        mode: GameMode = GameMode.CLASSIC,
        mystery: Boolean = false,
    ): List<RoundPlan> {
        val crowd = players >= 5
        fun r(type: RoundType, turns: Int, perTurn: Int) = RoundPlan(type, turns, perTurn)
        return when (mode) {
            GameMode.CLASSIC -> classic(length, crowd, mystery)
            GameMode.QUICKFIRE -> listOf(r(RoundType.QUICKFIRE, if (crowd) 2 else 3, 2))
            GameMode.SURVIVAL -> listOf(r(RoundType.SURVIVAL, 1, 2))
            GameMode.CHAOS -> List(
                when (length) {
                    GameLength.QUICK -> 3
                    GameLength.STANDARD -> 5
                    GameLength.MARATHON -> 8
                }
            ) { r(RoundType.MYSTERY, 1, if (crowd) 1 else 2) }
        }
    }

    private fun classic(length: GameLength, crowd: Boolean, mystery: Boolean): List<RoundPlan> {
        fun r(type: RoundType, turns: Int, perTurn: Int) = RoundPlan(type, turns, perTurn)
        val wheel = if (mystery) r(RoundType.MYSTERY, 1, if (crowd) 1 else 2) else null
        return when (length) {
            GameLength.QUICK -> listOfNotNull(
                r(RoundType.BRAIN_POWER, 1, 2),
                r(RoundType.LIGHTNING, 1, if (crowd) 3 else 4),
                if (crowd) null else r(RoundType.PICTURE, 1, 2),
                r(RoundType.FINAL, 1, 1),
            )
            GameLength.STANDARD -> listOfNotNull(
                r(RoundType.BRAIN_POWER, if (crowd) 1 else 2, 2),
                r(RoundType.LIGHTNING, 1, if (crowd) 4 else 6),
                r(RoundType.PICTURE, if (crowd) 1 else 2, 2),
                wheel,
                r(RoundType.CHOICE, 1, if (crowd) 2 else 3),
                r(RoundType.FINAL, 1, if (crowd) 1 else 2),
            )
            GameLength.MARATHON -> listOfNotNull(
                r(RoundType.BRAIN_POWER, if (crowd) 2 else 4, if (crowd) 2 else 3),
                r(RoundType.LIGHTNING, 1, if (crowd) 6 else 10),
                r(RoundType.PICTURE, if (crowd) 2 else 3, if (crowd) 2 else 3),
                wheel,
                r(RoundType.CHOICE, if (crowd) 2 else 3, if (crowd) 2 else 3),
                wheel,
                r(RoundType.FINAL, 1, if (crowd) 2 else 3),
            )
        }
    }

    /** Questions each player gets. Last Brain Standing has no fixed number. */
    fun questionsPerPlayer(
        length: GameLength, players: Int, mode: GameMode = GameMode.CLASSIC, mystery: Boolean = false,
    ): Int = rounds(length, players, mode, mystery).sumOf { it.perPlayer }

    /** A realistic estimate in minutes, counting reading, answering, handovers and the show between rounds. */
    fun estimateMinutes(
        length: GameLength, players: Int, mode: GameMode = GameMode.CLASSIC, mystery: Boolean = false,
    ): Int {
        var seconds = 60.0 + players * 6 // opening and finale introductions
        seconds += 60.0 // final results
        if (mode == GameMode.SURVIVAL) {
            // Most players are out within about five times round.
            seconds += 5 * players * (2 * 20.0 + 8.0)
            return (seconds / 60.0).roundToInt()
        }
        for (round in rounds(length, players, mode, mystery)) {
            val each = when (round.type) {
                RoundType.LIGHTNING -> 10.0
                RoundType.QUICKFIRE -> 14.0
                RoundType.CHOICE, RoundType.FINAL, RoundType.MYSTERY -> 25.0
                else -> 22.0
            }
            seconds += players * round.perPlayer * each
            seconds += players * round.turns * 8.0 // passing the remote
            seconds += if (length == GameLength.QUICK) 25.0 else 40.0
        }
        return (seconds / 60.0).roundToInt().coerceAtLeast(3)
    }
}
