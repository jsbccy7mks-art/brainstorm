package com.brainstorm.engine

import kotlin.math.abs
import kotlin.random.Random

enum class Phase {
    CONTESTANTS, ROUND_INTRO, HANDOVER, CATEGORY, QUESTION, REVEAL, TURN_SUMMARY, ESTIMATE_REVEAL, LEADERBOARD,
    SUDDEN_INTRO, FINISHED
}

/** Choices fixed at the start of a game. [season] holds the seasonal categories that are switched on and in date. */
data class GameSetup(
    val length: GameLength,
    val timers: TimerMode = TimerMode.NORMAL,
    val adaptive: Boolean = true,
    val season: Set<Category> = emptySet(),
    val mode: GameMode = GameMode.CLASSIC,
    /** Whether a Classic game includes a mystery wheel round. */
    val mystery: Boolean = false,
)

data class Contestant(
    val profileId: String,
    val name: String,
    val age: Int,
    val avatar: Int,
    val colour: Int,
    val offset: Double = 0.0,
    val categoryOffsets: Map<String, Double> = emptyMap(),
    val score: Int = 0,
    /** Correct answers in a row; [missRun] is wrong answers in a row. */
    val streak: Int = 0,
    val missRun: Int = 0,
    val longestStreak: Int = 0,
    val correct: Int = 0,
    val answered: Int = 0,
    val roundScore: Int = 0,
    val roundCorrect: Int = 0,
    val roundAnswered: Int = 0,
    val roundScores: List<Int> = emptyList(),
    val ranks: List<Int> = emptyList(),
    val perfectRounds: Int = 0,
    val fastestMs: Long? = null,
    val categoryCorrect: Map<String, Int> = emptyMap(),
    val categoryAnswered: Map<String, Int> = emptyMap(),
    val lastCategory: String? = null,
    /** Last Brain Standing only: lives left, and the time round (from 0) when the last one went. */
    val lives: Int = Plan.LIVES,
    val outRotation: Int? = null,
)

data class Sudden(
    val contenders: List<Int>,
    val position: Int = 0,
    val right: List<Int> = emptyList(),
    val rotation: Int = 1,
)

/** [chosen] is an index into the question's options (0 is correct), or -1 when time ran out. */
data class Reveal(val chosen: Int, val correct: Boolean, val points: Points)

data class GameState(
    val setup: GameSetup,
    val players: List<Contestant>,
    val rounds: List<RoundPlan>,
    val order: List<Int>,
    val roundIndex: Int = 0,
    val turnIndex: Int = 0,
    val questionInTurn: Int = 0,
    val phase: Phase = Phase.CONTESTANTS,
    val questionId: String? = null,
    /** Which option index is shown in each answer panel. */
    val optionOrder: List<Int> = emptyList(),
    val category: Category? = null,
    val reveal: Reveal? = null,
    val timeLimitMs: Long = 0,
    val timeLeftMs: Long = 0,
    val turnCorrect: Int = 0,
    val turnPoints: Int = 0,
    val turnSpeedBonus: Int = 0,
    val usedIds: Set<String> = emptySet(),
    val usedAnswers: Set<String> = emptySet(),
    val sudden: Sudden? = null,
    val tiebreakWinner: Int? = null,
    /** Set when a player has just earned the perfect-round bonus, for the screen to celebrate. */
    val perfectPlayer: Int? = null,
    /** Closest Wins: what each player has guessed so far, or -1 for no guess. Kept hidden until all are in. */
    val guesses: Map<Int, Int> = emptyMap(),
    /** Closest Wins: the points each player got once the answer is shown. */
    val estimatePoints: Map<Int, Int> = emptyMap(),
) {
    val round: RoundPlan get() = rounds[roundIndex]
    val roundType: RoundType get() = if (sudden != null) RoundType.SUDDEN_DEATH else round.type
    val currentIndex: Int get() = sudden?.let { it.contenders[it.position] } ?: order[turnIndex % order.size]
    val current: Contestant get() = players[currentIndex]
    val questionsThisTurn: Int get() = if (sudden != null) 1 else round.perTurn

    /** How many times the remote has been right round in this round, from 0. */
    val rotation: Int get() = turnIndex / order.size

    /** The mystery challenge being played, if any. */
    val challenge: Challenge? get() = if (sudden != null) null else round.challenge

    val survival: Boolean get() = setup.mode == GameMode.SURVIVAL

    /** The current player's question number within this round, from 1. */
    val questionNumber: Int get() = rotation * round.perTurn + questionInTurn + 1
}

data class Standing(val index: Int, val rank: Int)

/**
 * Best first. Equal scores share a rank, except that a sudden death winner goes ahead. In Last Brain
 * Standing what counts is staying in: lives left, then how late a player went out, then score.
 */
fun GameState.standings(): List<Standing> {
    fun won(i: Int) = if (i == tiebreakWinner) 1 else 0
    fun lives(i: Int) = if (survival) players[i].lives else 0
    fun lasted(i: Int) = if (survival) players[i].outRotation ?: Int.MAX_VALUE else 0
    val sorted = players.indices.sortedWith(
        compareByDescending<Int> { won(it) }
            .thenByDescending { lives(it) }
            .thenByDescending { lasted(it) }
            .thenByDescending { players[it].score }
            .thenBy { it }
    )
    var rank = 0
    return sorted.mapIndexed { position, i ->
        val previous = sorted.getOrNull(position - 1)
        val tied = previous != null && previous != tiebreakWinner && lives(previous) == lives(i) &&
            lasted(previous) == lasted(i) && players[previous].score == players[i].score
        if (!tied) rank = position + 1
        Standing(i, rank)
    }
}

fun GameState.rankOf(index: Int): Int = standings().first { it.index == index }.rank

/**
 * The rules of a game. Each step takes a state and returns the next one, and a step that does not
 * fit the current phase returns the state unchanged, so nothing can be scored twice.
 */
class GameEngine(
    private val bank: QuestionBank,
    private val random: Random = Random.Default,
    /** For a profile id: question id to when it was last shown to that player. */
    private val seen: (String) -> Map<String, Long> = { emptyMap() },
) {
    fun newGame(profiles: List<Profile>, setup: GameSetup): GameState {
        require(profiles.size in Plan.MIN_PLAYERS..Plan.MAX_PLAYERS) { "Brainstorm is for 2 to 8 players" }
        val players = profiles.map {
            Contestant(it.id, it.name, it.age, it.avatar, it.colour, it.offset, it.categoryOffsets)
        }
        return GameState(
            setup = setup,
            players = players,
            rounds = Plan.rounds(setup.length, players.size, setup.mode, setup.mystery),
            order = players.indices.toList(),
        )
    }

    fun question(state: GameState): Question? = state.questionId?.let { bank.get(it) }

    fun next(s: GameState): GameState = when (s.phase) {
        Phase.CONTESTANTS -> s.copy(phase = Phase.ROUND_INTRO)
        Phase.ROUND_INTRO -> spin(s).copy(phase = Phase.HANDOVER, turnIndex = 0, questionInTurn = 0)
        Phase.ESTIMATE_REVEAL -> afterEstimate(s)
        Phase.SUDDEN_INTRO -> s.copy(phase = Phase.HANDOVER)
        Phase.LEADERBOARD -> nextRound(s)
        Phase.REVEAL -> afterReveal(s)
        Phase.TURN_SUMMARY -> endTurn(s)
        else -> s
    }

    /** Whether the wheel still has to be spun for this round. */
    fun needsSpin(s: GameState): Boolean =
        s.phase == Phase.ROUND_INTRO && s.round.type == RoundType.MYSTERY && s.round.challenge == null

    /** The challenges with enough suitable questions for every single player. */
    fun challenges(s: GameState): List<Challenge> = Challenge.entries.filter { challenge ->
        if (challenge == Challenge.CATEGORY) {
            // Classic already has Your Choice; a clash is for Total Chaos.
            s.setup.mode == GameMode.CHAOS && clashCategories(s).isNotEmpty()
        } else {
            val plan = s.round.copy(challenge = challenge)
            s.players.all { p -> bank.all.count { eligible(it, s, p, RoundType.MYSTERY, 2, plan) } >= s.round.perPlayer }
        }
    }

    private fun clashCategories(s: GameState): List<Category> = Category.entries.filter { category ->
        val plan = s.round.copy(challenge = Challenge.CATEGORY, category = category)
        s.players.all { p -> bank.all.count { eligible(it, s, p, RoundType.MYSTERY, 2, plan) } >= s.round.perPlayer }
    }

    /**
     * Spins the wheel for a mystery round. Nothing is repeated until every challenge has had a go.
     * [pick] is used by tests to ask for one in particular.
     */
    fun spin(s: GameState, pick: Challenge? = null): GameState {
        if (!needsSpin(s)) return s
        val options = challenges(s)
        check(options.isNotEmpty()) { "No mystery challenge suits these players" }
        val used = s.rounds.mapNotNull { it.challenge }.toSet()
        val fresh = options.filter { it !in used }.ifEmpty { options }
        val chosen = pick?.takeIf { it in options } ?: fresh.random(random)
        var plan = s.round.copy(challenge = chosen)
        if (chosen == Challenge.CATEGORY) plan = plan.copy(category = clashCategories(s).random(random))
        // Guesses are collected one at a time, so everyone has a go before the answer is shown.
        if (chosen == Challenge.CLOSEST) plan = plan.copy(turns = plan.perPlayer, perTurn = 1)
        return s.copy(rounds = s.rounds.replace(s.roundIndex, plan))
    }

    /** The player has the remote and pressed OK. */
    fun ready(s: GameState): GameState {
        if (s.phase != Phase.HANDOVER) return s
        val fresh = s.copy(
            turnCorrect = 0, turnPoints = 0, turnSpeedBonus = 0, category = null, perfectPlayer = null,
            timeLimitMs = 0, timeLeftMs = 0,
        )
        if (fresh.roundType == RoundType.CHOICE) return fresh.copy(phase = Phase.CATEGORY)
        if (fresh.roundType == RoundType.LIGHTNING) {
            val ms = (Timing.lightningSeconds(fresh.current.age, fresh.round.perTurn, fresh.setup.timers) ?: 0) * 1000L
            return deal(fresh.copy(timeLimitMs = ms, timeLeftMs = ms))
        }
        // Everyone guesses at the same jar, so only the first player of each go is dealt one.
        if (fresh.challenge == Challenge.CLOSEST && fresh.questionId != null) {
            val ms = (Timing.questionSeconds(fresh.current.age, fresh.setup.timers) ?: 0) * 1000L
            return fresh.copy(phase = Phase.QUESTION, timeLimitMs = ms, timeLeftMs = ms, reveal = null)
        }
        return deal(fresh)
    }

    /** Categories the current player can choose in the Your Choice round. */
    fun categories(s: GameState): List<Category> {
        val player = s.current
        val counts = HashMap<Category, Int>()
        for (q in bank.all) {
            if (eligible(q, s, player, RoundType.CHOICE, level = 0)) counts.merge(q.category, 1, Int::plus)
        }
        val enough = Category.entries.filter { (counts[it] ?: 0) >= s.questionsThisTurn }
        return enough.ifEmpty { Category.entries.filter { it.minAge <= player.age && (counts[it] ?: 0) > 0 } }
    }

    fun chooseCategory(s: GameState, category: Category): GameState {
        if (s.phase != Phase.CATEGORY) return s
        return deal(s.copy(category = category))
    }

    fun tick(s: GameState, timeLeftMs: Long): GameState =
        if (s.phase != Phase.QUESTION) s else s.copy(timeLeftMs = timeLeftMs.coerceIn(0, s.timeLimitMs))

    /** [panel] is the answer panel that was confirmed. [elapsedMs] is how long this question took. */
    fun answer(s: GameState, panel: Int, elapsedMs: Long): GameState {
        if (s.phase != Phase.QUESTION || s.challenge == Challenge.CLOSEST || panel !in s.optionOrder.indices) return s
        return score(s, s.optionOrder[panel], elapsedMs)
    }

    fun timeUp(s: GameState): GameState {
        if (s.phase != Phase.QUESTION) return s
        if (s.challenge == Challenge.CLOSEST) return guess(s.copy(timeLeftMs = 0), -1)
        return score(s.copy(timeLeftMs = 0), -1, 0)
    }

    /** Closest Wins: locks in the current player's figure. -1 means they ran out of time. */
    fun guess(s: GameState, value: Int): GameState {
        if (s.phase != Phase.QUESTION || s.challenge != Challenge.CLOSEST) return s
        val guesses = s.guesses + (s.currentIndex to value)
        if (guesses.size < s.players.size) {
            return s.copy(guesses = guesses, phase = Phase.HANDOVER, turnIndex = s.turnIndex + 1)
        }
        return scoreEstimate(s.copy(guesses = guesses))
    }

    /** Nearest for their age's margin wins; anyone else inside their margin gets something too. */
    private fun scoreEstimate(s: GameState): GameState {
        val truth = question(s)?.answer?.toIntOrNull() ?: return s
        val errors = s.guesses.filterValues { it >= 0 }.mapValues { (i, g) ->
            abs(g - truth).toDouble() / truth / Timing.margin(s.players[i].age)
        }
        val best = errors.values.minOrNull()
        val points = s.players.indices.associateWith { i ->
            val e = errors[i]
            when {
                e == null -> 0
                e == best -> Scoring.CLOSEST_WIN
                e <= 1.0 -> Scoring.CLOSEST_NEAR
                else -> 0
            }
        }
        val cat = Category.MATHS.id
        val players = s.players.mapIndexed { i, p ->
            val got = points.getValue(i)
            val right = if (got > 0) 1 else 0
            p.copy(
                score = p.score + got, roundScore = p.roundScore + got,
                correct = p.correct + right, answered = p.answered + 1,
                roundCorrect = p.roundCorrect + right, roundAnswered = p.roundAnswered + 1,
                categoryCorrect = p.categoryCorrect + (cat to ((p.categoryCorrect[cat] ?: 0) + right)),
                categoryAnswered = p.categoryAnswered + (cat to ((p.categoryAnswered[cat] ?: 0) + 1)),
            )
        }
        return s.copy(players = players, estimatePoints = points, phase = Phase.ESTIMATE_REVEAL, reveal = null)
    }

    private fun afterEstimate(s: GameState): GameState {
        val next = s.turnIndex + 1
        val cleared = s.copy(guesses = emptyMap(), estimatePoints = emptyMap(), questionId = null, reveal = null)
        return if (next < s.round.turns * s.order.size) cleared.copy(turnIndex = next, phase = Phase.HANDOVER)
        else finishRound(cleared)
    }

    private fun score(s: GameState, option: Int, elapsedMs: Long): GameState {
        val q = question(s) ?: return s
        val player = s.current
        val right = option == 0
        val type = s.roundType
        val fraction = if (s.timeLimitMs <= 0) 0.0 else s.timeLeftMs.toDouble() / s.timeLimitMs

        if (type == RoundType.SUDDEN_DEATH) {
            return s.copy(phase = Phase.REVEAL, reveal = Reveal(option, right, Points()))
        }
        val streak = if (right) player.streak + 1 else 0
        val points = if (right) Scoring.correct(type, streak, fraction, s.setup.timers) else Points()
        val target = target(s, player, q.category)
        val learnt = s.setup.adaptive
        val cat = q.category.id
        val lives = if (s.survival && !right) (player.lives - 1).coerceAtLeast(0) else player.lives
        val updated = player.copy(
            lives = lives,
            outRotation = if (lives == 0) player.outRotation ?: s.rotation else player.outRotation,
            score = player.score + points.total,
            streak = streak,
            missRun = if (right) 0 else player.missRun + 1,
            longestStreak = maxOf(player.longestStreak, streak),
            correct = player.correct + if (right) 1 else 0,
            answered = player.answered + 1,
            roundScore = player.roundScore + points.total,
            roundCorrect = player.roundCorrect + if (right) 1 else 0,
            roundAnswered = player.roundAnswered + 1,
            fastestMs = if (right && elapsedMs > 0) minOf(player.fastestMs ?: Long.MAX_VALUE, elapsedMs) else player.fastestMs,
            categoryCorrect = player.categoryCorrect + (cat to ((player.categoryCorrect[cat] ?: 0) + if (right) 1 else 0)),
            categoryAnswered = player.categoryAnswered + (cat to ((player.categoryAnswered[cat] ?: 0) + 1)),
            offset = if (learnt) Ability.learn(player.offset, right, q.rating, target) else player.offset,
            categoryOffsets = if (learnt) {
                player.categoryOffsets + (cat to Ability.learnCategory(player.categoryOffsets[cat] ?: 0.0, right))
            } else player.categoryOffsets,
        )
        return s.copy(
            players = s.players.replace(s.currentIndex, updated),
            phase = Phase.REVEAL,
            reveal = Reveal(option, right, points),
            turnCorrect = s.turnCorrect + if (right) 1 else 0,
            turnPoints = s.turnPoints + points.total,
        )
    }

    private fun afterReveal(s: GameState): GameState {
        val sudden = s.sudden
        if (sudden != null) return afterSudden(s, sudden)
        val lightning = s.roundType == RoundType.LIGHTNING
        val outOfTime = lightning && s.timeLimitMs > 0 && s.timeLeftMs <= 0
        val knockedOut = s.survival && s.current.lives <= 0
        val more = s.questionInTurn + 1 < s.round.perTurn && !outOfTime && !knockedOut
        if (more) return deal(s.copy(questionInTurn = s.questionInTurn + 1))
        if (!lightning) return endTurn(s)
        val fraction = if (s.timeLimitMs <= 0) 0.0 else s.timeLeftMs.toDouble() / s.timeLimitMs
        val bonus = Scoring.lightningSpeed(s.turnCorrect, s.round.perTurn, fraction, s.setup.timers)
        val p = s.current
        return s.copy(
            players = s.players.replace(s.currentIndex, p.copy(score = p.score + bonus, roundScore = p.roundScore + bonus)),
            phase = Phase.TURN_SUMMARY,
            turnSpeedBonus = bonus,
            turnPoints = s.turnPoints + bonus,
        )
    }

    private fun endTurn(s: GameState): GameState {
        if (s.survival) return endSurvivalTurn(s)
        var state = s
        val n = s.order.size
        val index = s.currentIndex
        val lastTurnForPlayer = s.turnIndex / n == s.round.turns - 1
        val p = s.players[index]
        if (lastTurnForPlayer && s.round.perPlayer >= 2 && p.roundCorrect == s.round.perPlayer) {
            val bonus = Scoring.PERFECT_ROUND
            state = state.copy(
                players = state.players.replace(
                    index,
                    p.copy(score = p.score + bonus, roundScore = p.roundScore + bonus, perfectRounds = p.perfectRounds + 1),
                ),
                perfectPlayer = index,
            )
        }
        val next = s.turnIndex + 1
        if (next < s.round.turns * n) {
            return state.copy(turnIndex = next, questionInTurn = 0, phase = Phase.HANDOVER, reveal = null, questionId = null)
        }
        return finishRound(state)
    }

    /** Whether the game is decided, goes to sudden death or carries on with the next player still in. */
    private fun endSurvivalTurn(s: GameState): GameState {
        val n = s.order.size
        val cleared = s.copy(reveal = null, questionId = null, questionInTurn = 0)
        val alive = s.players.indices.filter { s.players[it].lives > 0 }
        if (alive.isEmpty()) {
            // The last players went out on the same time round: they settle it between them.
            val last = s.players.indices.filter { s.players[it].outRotation == s.rotation }
            return if (last.size < 2) closeRound(cleared).copy(phase = Phase.FINISHED)
            else closeRound(cleared).copy(phase = Phase.SUDDEN_INTRO, sudden = Sudden(last))
        }
        if (alive.size == 1) {
            val survivor = alive[0]
            val stillToPlay = (s.turnIndex % n + 1 until n).any { s.order[it] == survivor }
            // If their turn could still knock them out too, they have to play it.
            if (!stillToPlay || s.players[survivor].lives > s.round.perTurn) {
                return closeRound(cleared).copy(phase = Phase.FINISHED)
            }
        }
        var next = s.turnIndex + 1
        while (s.players[s.order[next % n]].lives <= 0) next++
        if (next / n >= Plan.MAX_ROTATIONS) {
            val most = alive.maxOf { s.players[it].lives }
            val top = alive.filter { s.players[it].lives == most }
            return if (top.size == 1) closeRound(cleared).copy(phase = Phase.FINISHED, tiebreakWinner = top[0])
            else closeRound(cleared).copy(phase = Phase.SUDDEN_INTRO, sudden = Sudden(top))
        }
        return cleared.copy(turnIndex = next, phase = Phase.HANDOVER)
    }

    /** Notes each player's score and place at the end of a round. */
    private fun closeRound(s: GameState): GameState {
        val ranks = s.standings().associate { it.index to it.rank }
        return s.copy(players = s.players.mapIndexed { i, p ->
            p.copy(roundScores = p.roundScores + p.roundScore, ranks = p.ranks + ranks.getValue(i))
        })
    }

    private fun finishRound(s: GameState): GameState {
        val done = closeRound(s).copy(reveal = null, questionId = null)
        val players = done.players
        if (s.roundIndex + 1 < s.rounds.size) return done.copy(phase = Phase.LEADERBOARD)
        val best = players.maxOf { it.score }
        val tied = players.indices.filter { players[it].score == best }
        return if (tied.size > 1) done.copy(phase = Phase.SUDDEN_INTRO, sudden = Sudden(tied))
        else done.copy(phase = Phase.FINISHED)
    }

    private fun nextRound(s: GameState): GameState {
        val round = s.roundIndex + 1
        val n = s.players.size
        val rotated = List(n) { (it + round) % n }
        // The finale is played from last place to first, so the leader has the last word.
        val order = if (s.rounds[round].type == RoundType.FINAL) rotated.sortedBy { s.players[it].score } else rotated
        return s.copy(
            roundIndex = round,
            order = order,
            turnIndex = 0,
            questionInTurn = 0,
            players = s.players.map { it.copy(roundScore = 0, roundCorrect = 0, roundAnswered = 0) },
            phase = Phase.ROUND_INTRO,
            perfectPlayer = null,
        )
    }

    private fun afterSudden(s: GameState, sudden: Sudden): GameState {
        val right = if (s.reveal?.correct == true) sudden.right + s.currentIndex else sudden.right
        val position = sudden.position + 1
        val cleared = s.copy(reveal = null, questionId = null, questionInTurn = 0)
        if (position < sudden.contenders.size) {
            return cleared.copy(sudden = sudden.copy(position = position, right = right), phase = Phase.HANDOVER)
        }
        // Everyone has had the same number of goes: drop those who missed, if anyone got it.
        val survivors = if (right.isEmpty()) sudden.contenders else right
        return when {
            survivors.size == 1 -> cleared.copy(phase = Phase.FINISHED, tiebreakWinner = survivors[0])
            sudden.rotation >= MAX_SUDDEN_ROTATIONS -> cleared.copy(phase = Phase.FINISHED)
            else -> cleared.copy(sudden = Sudden(survivors, rotation = sudden.rotation + 1), phase = Phase.HANDOVER)
        }
    }

    fun target(s: GameState, player: Contestant, category: Category?): Double = Ability.target(
        age = player.age,
        offset = player.offset,
        categoryOffset = category?.let { player.categoryOffsets[it.id] } ?: 0.0,
        streak = if (player.streak > 0) player.streak else -player.missRun,
        adaptive = s.setup.adaptive,
        finale = s.roundType == RoundType.FINAL,
        pressure = if (s.survival) 0.06 * s.rotation else 0.0,
    )

    private fun deal(s: GameState): GameState {
        val q = pick(s) ?: error("No questions available")
        val order = if (q.format == Format.TRUE_FALSE) {
            listOf(q.options.indexOf("True"), q.options.indexOf("False"))
        } else q.options.indices.shuffled(random)
        var limit = s.timeLimitMs
        var left = s.timeLeftMs
        if (s.roundType != RoundType.LIGHTNING) {
            val seconds = if (s.roundType == RoundType.QUICKFIRE) Timing.quickSeconds(s.current.age, s.setup.timers)
            else Timing.questionSeconds(s.current.age, s.setup.timers)
            limit = (seconds ?: 0) * 1000L
            left = limit
        }
        val player = s.current.copy(lastCategory = q.category.id)
        return s.copy(
            players = s.players.replace(s.currentIndex, player),
            phase = Phase.QUESTION,
            questionId = q.id,
            optionOrder = order,
            reveal = null,
            timeLimitMs = limit,
            timeLeftMs = left,
            usedIds = s.usedIds + q.id,
            usedAnswers = answerKey(q)?.let { s.usedAnswers + it } ?: s.usedAnswers,
        )
    }

    /** Null for answers that are too common to mean two questions are the same (numbers, true or false). */
    private fun answerKey(q: Question): String? {
        if (q.format == Format.TRUE_FALSE) return null
        val a = Packs.normalise(q.answer.substringAfter('='))
        return if (a.length < 3 || a.any { it.isDigit() }) null else a
    }

    private fun eligible(
        q: Question, s: GameState, player: Contestant, type: RoundType, level: Int, plan: RoundPlan? = null,
    ): Boolean {
        val age = player.age
        if (q.category.minAge > age) return false
        if (q.category.seasonal && q.category !in s.setup.season) return false
        // However hard we have to look, nothing above the player's age range is ever used.
        if (q.rating > Ability.upper(age) || age < q.minAge) return false
        if (type == RoundType.MYSTERY) {
            val challenge = plan?.challenge ?: return false
            val fits = when (challenge) {
                Challenge.CATEGORY -> q.challenge == null && q.category == plan.category
                Challenge.TRUE_FALSE -> q.format == Format.TRUE_FALSE
                else -> q.challenge == challenge
            }
            if (!fits) return false
        } else {
            if (q.challenge != null) return false
            if (type == RoundType.PICTURE && q.format != Format.PICTURE) return false
            if (type != RoundType.PICTURE && type != RoundType.CHOICE && q.format == Format.PICTURE) return false
        }
        if (level < 3 && q.id in s.usedIds) return false
        if (level < 1 && answerKey(q)?.let { it in s.usedAnswers } == true) return false
        if (level < 2 && (q.rating < Ability.lower(age) || age > q.maxAge)) return false
        return true
    }

    private fun pick(s: GameState): Question? {
        val player = s.current
        val type = s.roundType
        val category = s.category
        val plan = s.round
        // A shared estimate has to suit the youngest, so it is chosen for them.
        val shared = s.challenge == Challenge.CLOSEST
        val youngest = s.players.minOf { it.age }
        val mine = seen(player.profileId)
        val others = HashSet<String>()
        s.players.forEach { if (it.profileId != player.profileId) others.addAll(seen(it.profileId).keys) }
        val oldest = mine.values.minOrNull() ?: 0L
        val span = ((mine.values.maxOrNull() ?: 0L) - oldest).coerceAtLeast(1L)
        val used = s.usedIds.mapNotNull { bank.get(it)?.category }.groupingBy { it }.eachCount()

        for (level in 0..3) {
            var best: Question? = null
            var bestCost = Double.MAX_VALUE
            for (q in bank.all) {
                if (category != null && q.category != category) continue
                if (shared && (q.challenge != Challenge.CLOSEST || q.band != AgeBand.of(youngest) || q.id in s.usedIds)) continue
                if (!shared && !eligible(q, s, player, type, level, plan)) continue
                var aim = target(s, player, q.category)
                if (type == RoundType.LIGHTNING) aim -= 0.25
                var cost = abs(q.rating - aim) * 2.0 + random.nextDouble() * 0.9
                // Unseen questions first; after that, the ones seen longest ago.
                mine[q.id]?.let { cost += 10.0 + 6.0 * (it - oldest) / span }
                if (q.id in others) cost += 0.8
                if (category == null && type != RoundType.MYSTERY) {
                    if (q.category.id == player.lastCategory) cost += 0.8
                    cost += 0.2 * (used[q.category] ?: 0)
                    if (q.category.seasonal) cost -= 0.35
                }
                if (cost < bestCost) {
                    best = q
                    bestCost = cost
                }
            }
            if (best != null) return best
        }
        // Nothing of the right kind (for example a category with no pictures): take any suitable question.
        return bank.all.filter { eligible(it, s, player, RoundType.CHOICE, 3, plan) }.randomOrNull(random)
    }

    companion object {
        const val MAX_SUDDEN_ROTATIONS = 8
    }
}

internal fun <T> List<T>.replace(index: Int, value: T): List<T> = toMutableList().also { it[index] = value }

/** The figures shown after a game. */
data class PlayerSummary(
    val index: Int,
    val rank: Int,
    val score: Int,
    val accuracy: Int,
    val longestStreak: Int,
    val bestCategory: Category?,
    val fastestMs: Long?,
    val bestRound: RoundType?,
    val perfectRounds: Int,
    /** Places climbed from their lowest point after any round. */
    val comeback: Int,
)

fun GameState.summary(): List<PlayerSummary> = standings().map { (index, rank) ->
    val p = players[index]
    val best = p.roundScores.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }
    PlayerSummary(
        index = index,
        rank = rank,
        score = p.score,
        accuracy = if (p.answered == 0) 0 else p.correct * 100 / p.answered,
        longestStreak = p.longestStreak,
        bestCategory = bestCategory(p.categoryCorrect, p.categoryAnswered, minimum = 2),
        fastestMs = p.fastestMs,
        bestRound = best?.let { rounds.getOrNull(it.index)?.type },
        perfectRounds = p.perfectRounds,
        comeback = ((p.ranks.maxOrNull() ?: rank) - rank).coerceAtLeast(0),
    )
}
