package com.brainstorm.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** The other ways to play and the mystery wheel, using the questions that ship in the app. */
class ModesTest {
    private val packs = File(System.getProperty("packs") ?: "app/src/main/assets/questions")
    private val made = Challenges.all()
    private val bank = QuestionBank(
        packs.listFiles { f -> f.name.endsWith(".txt") }!!.sortedBy { it.name }
            .flatMap { Packs.parse(it.readText(), it.name) } + made
    )

    private fun profiles(vararg ages: Int) = ages.mapIndexed { i, a -> Profile("p$i", "Player $i", a, i, i) }

    private class Game(val end: GameState, val asked: List<Pair<Int, Question>>, val states: List<GameState>)

    private fun play(
        engine: GameEngine, start: GameState, restore: Boolean = true,
        right: (GameState) -> Boolean, guess: (GameState, Int) -> Int = { _, truth -> truth },
    ): Game {
        var s = start
        val asked = ArrayList<Pair<Int, Question>>()
        val states = ArrayList<GameState>()
        var steps = 0
        while (s.phase != Phase.FINISHED) {
            assertTrue("game never ends", steps++ < 6000)
            if (restore) {
                val again = Persist.readGame(Persist.game(s))
                assertEquals(s, again)
                s = again!!
            }
            states.add(s)
            val before = s
            s = when (s.phase) {
                Phase.HANDOVER -> {
                    assertTrue("a player who is out was handed the remote", s.sudden != null || !s.survival || s.current.lives > 0)
                    engine.ready(s)
                }
                Phase.CATEGORY -> engine.chooseCategory(s, engine.categories(s).first())
                Phase.QUESTION -> {
                    val q = engine.question(s)!!
                    asked.add(s.currentIndex to q)
                    if (s.challenge == Challenge.CLOSEST) {
                        val after = engine.guess(engine.tick(s, s.timeLimitMs / 2), guess(s, q.answer.toInt()))
                        assertEquals("a second press scored again", after, engine.guess(after, 1))
                        after
                    } else {
                        val good = s.optionOrder.indexOf(0)
                        val panel = if (right(s)) good else (good + 1) % s.optionOrder.size
                        val after = engine.answer(engine.tick(s, s.timeLimitMs / 2), panel, 3000)
                        assertEquals(after, engine.answer(after, panel, 3000))
                        after
                    }
                }
                else -> engine.next(s)
            }
            assertTrue("stuck in ${before.phase}", s != before)
        }
        return Game(s, asked, states)
    }

    private val tables = listOf(
        intArrayOf(5, 30), intArrayOf(5, 30, 35), intArrayOf(4, 8, 11, 14, 17), intArrayOf(4, 6, 8, 11, 14, 17, 68, 99),
    )

    private fun suits(game: Game, ages: IntArray) {
        for ((player, q) in game.asked) {
            // A jar to count is shared, so it is chosen for the youngest.
            if (q.challenge == Challenge.CLOSEST) continue
            val age = ages[player]
            assertTrue("age $age was asked ${q.text}", age >= q.minAge && q.rating <= Ability.upper(age) && q.category.minAge <= age)
        }
    }

    @Test
    fun everyModeFinishesAndSuitsEveryAge() {
        for (mode in GameMode.entries) for ((n, ages) in tables.withIndex()) for (length in GameLength.entries) {
            val engine = GameEngine(bank, Random(n * 10L + length.ordinal + mode.ordinal * 100))
            val start = engine.newGame(profiles(*ages), GameSetup(length, mode = mode, mystery = true))
            val dice = Random(n + length.ordinal)
            val game = play(engine, start, right = { dice.nextInt(3) != 0 }, guess = { _, truth -> truth + dice.nextInt(-9, 10).coerceAtLeast(-truth) })
            suits(game, ages)
            assertEquals("a question came up twice in one game", game.asked.map { it.second.id }.distinct().size,
                game.asked.filter { it.second.challenge != Challenge.CLOSEST }.size +
                    game.asked.filter { it.second.challenge == Challenge.CLOSEST }.map { it.second.id }.distinct().size)
            if (mode != GameMode.SURVIVAL) {
                val expected = Plan.questionsPerPlayer(length, ages.size, mode, mystery = true)
                game.end.players.forEach {
                    // Sudden death answers are not counted in the totals.
                    assertEquals("$mode $length for ${ages.size}", expected, it.answered)
                }
            }
        }
    }

    @Test
    fun everyChallengeCanBePlayedByEveryAge() {
        val ages = intArrayOf(4, 6, 9, 12, 15, 17, 30, 99)
        val setup = GameSetup(GameLength.STANDARD, mode = GameMode.CHAOS)
        val probe = GameEngine(bank, Random(1))
        val first = probe.next(probe.newGame(profiles(*ages), setup))
        assertEquals(Challenge.entries.toList(), probe.challenges(first))
        for (challenge in Challenge.entries) {
            val engine = GameEngine(bank, Random(challenge.ordinal.toLong()))
            var s = engine.next(engine.newGame(profiles(*ages), setup))
            s = engine.spin(s, challenge)
            assertEquals(challenge, s.round.challenge)
            assertEquals("spinning again changes nothing", s, engine.spin(s, Challenge.RIDDLE))
            val asked = ArrayList<Pair<Int, Question>>()
            var steps = 0
            while (s.phase != Phase.LEADERBOARD) {
                assertTrue("$challenge never ends", steps++ < 200)
                s = when (s.phase) {
                    Phase.HANDOVER -> engine.ready(s)
                    Phase.QUESTION -> {
                        asked.add(s.currentIndex to engine.question(s)!!)
                        if (s.challenge == Challenge.CLOSEST) engine.guess(s, 20) else engine.answer(s, 0, 1000)
                    }
                    else -> engine.next(s)
                }
            }
            assertEquals("$challenge", ages.size * s.round.perPlayer, asked.size)
            for ((player, q) in asked) {
                when (challenge) {
                    Challenge.CATEGORY -> assertEquals(s.round.category, q.category)
                    Challenge.TRUE_FALSE -> assertEquals(Format.TRUE_FALSE, q.format)
                    else -> assertEquals(challenge, q.challenge)
                }
                if (challenge != Challenge.CLOSEST) assertTrue(q.rating <= Ability.upper(ages[player]))
            }
        }
    }

    @Test
    fun theWheelDoesNotRepeatItselfAndClassicHasNoCategoryClash() {
        val engine = GameEngine(bank, Random(11))
        val game = play(
            engine, engine.newGame(profiles(30, 35), GameSetup(GameLength.MARATHON, mode = GameMode.CHAOS)),
            right = { it.currentIndex == 0 },
        )
        val chosen = game.end.rounds.map { it.challenge!! }
        assertEquals(chosen.size, chosen.toSet().size)

        val classic = engine.newGame(profiles(30, 35), GameSetup(GameLength.STANDARD, mystery = true))
        assertTrue(classic.rounds.any { it.type == RoundType.MYSTERY })
        val atWheel = classic.copy(phase = Phase.ROUND_INTRO, roundIndex = classic.rounds.indexOfFirst { it.type == RoundType.MYSTERY })
        assertTrue(Challenge.CATEGORY !in engine.challenges(atWheel))
        assertTrue(engine.newGame(profiles(30, 35), GameSetup(GameLength.STANDARD)).rounds.none { it.type == RoundType.MYSTERY })
    }

    @Test
    fun lastBrainStandingIsTheOneStillIn() {
        val engine = GameEngine(bank, Random(3))
        val start = engine.newGame(profiles(5, 30, 35), GameSetup(GameLength.STANDARD, mode = GameMode.SURVIVAL))
        // Only the five year old gets anything right.
        val game = play(engine, start, right = { it.currentIndex == 0 })
        assertEquals(0, game.end.standings().first().index)
        assertEquals(listOf(3, 0, 0), game.end.players.map { it.lives })
        // Three wrong answers each, two at a go: a second turn ends at the third miss.
        assertEquals(3, game.asked.count { it.first == 1 })
        assertEquals(3, game.asked.count { it.first == 2 })
        assertNull(game.end.sudden)
        assertEquals(1, game.end.rankOf(0))
    }

    @Test
    fun goingOutOnTheSameTimeRoundMeansSuddenDeath() {
        val engine = GameEngine(bank, Random(4))
        val start = engine.newGame(profiles(30, 30, 30), GameSetup(GameLength.STANDARD, mode = GameMode.SURVIVAL))
        // Nobody gets anything right until the decider, when the second player does.
        val game = play(engine, start, right = { it.sudden != null && it.currentIndex == 1 })
        assertNotNull(game.end.sudden)
        assertEquals(1, game.end.tiebreakWinner)
        assertEquals(1, game.end.standings().first().index)
        assertTrue(game.end.players.all { it.lives == 0 && it.outRotation == 1 })
    }

    @Test
    fun aSurvivalGameWhereNobodyMissesStillEnds() {
        val engine = GameEngine(bank, Random(5))
        val start = engine.newGame(profiles(30, 30), GameSetup(GameLength.STANDARD, mode = GameMode.SURVIVAL))
        val game = play(engine, start, restore = false, right = { it.sudden == null || it.currentIndex == 0 })
        assertEquals(0, game.end.tiebreakWinner)
        assertTrue(game.asked.size <= 2 * 2 * Plan.MAX_ROTATIONS + 2)
    }

    @Test
    fun closestGivesYoungPlayersAWiderMarginAndHidesTheirGuesses() {
        val engine = GameEngine(bank, Random(6))
        var s = engine.next(engine.newGame(profiles(5, 30, 35), GameSetup(GameLength.QUICK, mode = GameMode.CHAOS)))
        s = engine.next(engine.spin(s, Challenge.CLOSEST))
        s = engine.ready(s)
        val question = engine.question(s)!!
        assertEquals("the jar suits the youngest", AgeBand.TINY, question.band)
        val truth = question.answer.toInt()
        // The child is three out, one adult is two out, the other a long way out.
        val kid = truth + 3
        for (value in listOf(kid, truth + 2, truth + 30)) {
            if (s.phase == Phase.HANDOVER) s = engine.ready(s)
            assertEquals("everyone sees the same jar", question.id, s.questionId)
            assertTrue("no scores before everyone has guessed", s.players.all { it.score == 0 })
            s = engine.guess(s, value)
        }
        assertEquals(Phase.ESTIMATE_REVEAL, s.phase)
        val margins = listOf(3.0 / truth / Timing.margin(5), 2.0 / truth / Timing.margin(30))
        assertEquals(if (margins[0] <= margins[1]) Scoring.CLOSEST_WIN else if (margins[0] <= 1) Scoring.CLOSEST_NEAR else 0, s.players[0].score)
        assertEquals(0, s.players[2].score)
        assertEquals(s.players.map { it.score }, listOf(0, 1, 2).map { s.estimatePoints[it] })
        val next = engine.next(s)
        assertTrue(next.guesses.isEmpty() && next.questionId == null)
    }

    @Test
    fun quickfireIsShortWithAShorterClock() {
        val engine = GameEngine(bank, Random(8))
        var s = engine.newGame(profiles(30, 35), GameSetup(GameLength.QUICK, mode = GameMode.QUICKFIRE))
        assertEquals(listOf(RoundPlan(RoundType.QUICKFIRE, 3, 2)), s.rounds)
        s = engine.ready(engine.next(engine.next(s)))
        assertEquals(12_000L, s.timeLimitMs)
        assertTrue(Plan.estimateMinutes(GameLength.QUICK, 3, GameMode.QUICKFIRE) <= 8)
    }

    @Test
    fun madeUpChallengesAreSoundAndTheirPicturesExist() {
        assertEquals("two made-up questions share an id", made.size, made.map { it.id }.toSet().size)
        assertEquals("the same every time", made.map { it.id }, Challenges.all().map { it.id })
        val drawables = File(packs, "../../res/drawable")
        fun exists(name: String) = File(drawables, "art_$name.xml").isFile
        for (q in made) {
            val labels = q.options.map { it.substringAfter('=') }
            assertEquals("repeated choice in ${q.text} ${q.options}", labels.size, labels.toSet().size)
            if (q.challenge != Challenge.CLOSEST) assertTrue("too few choices: ${q.text} ${q.options}", q.options.size in 3..4)
            q.options.filter { it.startsWith("@") }.forEach { assertTrue(it, exists(it.drop(1).substringBefore('='))) }
            val image = q.image ?: continue
            val parts = image.split(":")
            val pictures = when (parts[0]) {
                "seq", "memory" -> parts[1].split(",").filter { it != "?" }
                else -> listOf(parts[1])
            }
            pictures.forEach { assertTrue("$image: no picture $it", exists(it)) }
            if (parts[0] == "memory" && q.text.contains("NOT")) assertTrue(q.answer.drop(1).substringBefore('=') !in pictures)
        }
        for (challenge in listOf(Challenge.NUMBERS, Challenge.NEXT, Challenge.PATTERN, Challenge.MEMORY, Challenge.HIDDEN, Challenge.CLOSEST)) {
            for (band in AgeBand.entries) {
                val n = made.count { it.challenge == challenge && it.band == band }
                assertTrue("$challenge ${band.label} has only $n", n >= 10)
            }
        }
    }
}
