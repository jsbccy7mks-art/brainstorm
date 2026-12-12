package com.brainstorm.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EngineTest {
    /** A made-up bank with enough of everything, so the rules can be tested on their own. */
    private val bank = QuestionBank(
        buildList {
            for (c in Category.entries) for (b in AgeBand.entries) for (d in 1..3) for (n in 0 until 6) {
                val picture = n >= 4
                val text = "${c.id} ${b.name} $d $n?"
                add(
                    Question(
                        id = "${c.id}-${b.name}-$d-$n", text = text,
                        options = listOf("right $text", "a", "b", "c"), explanation = "", category = c, band = b,
                        difficulty = d, image = if (picture) "shape_star" else null,
                    )
                )
            }
        }
    )

    private fun profiles(vararg ages: Int) =
        ages.mapIndexed { i, a -> Profile("p$i", "Player $i", a, i, i) }

    /** Plays to the end. [right] decides whether a given player gets a question right. */
    private fun play(
        ages: IntArray, length: GameLength, timers: TimerMode = TimerMode.NORMAL, seed: Int = 1,
        restoreEveryStep: Boolean = false, right: (GameState, Question) -> Boolean,
    ): Pair<GameState, List<Pair<Int, Question>>> {
        val engine = GameEngine(bank, Random(seed))
        var s = engine.newGame(profiles(*ages), GameSetup(length, timers, adaptive = true))
        val asked = ArrayList<Pair<Int, Question>>()
        var steps = 0
        while (s.phase != Phase.FINISHED) {
            assertTrue("game never ends", steps++ < 5000)
            if (restoreEveryStep) {
                val again = Persist.readGame(Persist.game(s))
                assertEquals(s, again)
                s = again!!
            }
            val before = s
            s = when (s.phase) {
                Phase.HANDOVER -> engine.ready(s)
                Phase.CATEGORY -> engine.chooseCategory(s, engine.categories(s).first())
                Phase.QUESTION -> {
                    val q = engine.question(s)!!
                    asked.add(s.currentIndex to q)
                    val good = s.optionOrder.indexOf(0)
                    val panel = if (right(s, q)) good else (good + 1) % s.optionOrder.size
                    val half = engine.tick(s, s.timeLimitMs / 2)
                    val after = engine.answer(half, panel, 3000)
                    // A second press does nothing: no double scoring.
                    assertEquals(after, engine.answer(after, panel, 3000))
                    assertEquals(after, engine.timeUp(after))
                    after
                }
                else -> engine.next(s)
            }
            assertTrue("stuck in ${before.phase}", s != before)
        }
        return s to asked
    }

    @Test
    fun `complete games for 2, 4 and 8 players give everyone the same number of questions`() {
        for (length in GameLength.entries) for (ages in listOf(intArrayOf(5, 30), intArrayOf(5, 30, 35, 12), intArrayOf(5, 8, 11, 14, 16, 30, 35, 70))) {
            val (s, asked) = play(ages, length, restoreEveryStep = true) { st, _ -> (st.currentIndex + st.questionNumber) % 3 != 0 }
            val main = s.players.map { p -> p.roundScores.size }
            assertTrue(main.all { it == s.rounds.size })
            val expected = Plan.questionsPerPlayer(length, ages.size)
            val counts = asked.groupingBy { it.first }.eachCount()
            if (s.sudden == null) ages.indices.forEach { assertEquals("player $it", expected, counts[it]) }
            assertEquals("no question twice", asked.size, asked.map { it.second.id }.toSet().size)
        }
    }

    @Test
    fun `a five year old only ever gets questions suited to them`() {
        val (_, asked) = play(intArrayOf(5, 30, 35), GameLength.MARATHON) { _, _ -> true }
        asked.filter { it.first == 0 }.forEach { (_, q) ->
            assertTrue("${q.id} too hard", q.rating <= Ability.upper(5))
            assertTrue("${q.id} category", q.category.minAge <= 5)
        }
        asked.filter { it.first != 0 }.forEach { (_, q) -> assertTrue("${q.id} too easy", q.band >= AgeBand.YOUTH) }
    }

    @Test
    fun `a five year old who answers well beats adults who do not`() {
        val (s, _) = play(intArrayOf(5, 30, 35), GameLength.STANDARD) { st, _ -> st.current.age == 5 }
        assertEquals(0, s.standings().first().index)
        assertEquals(1, s.standings().first().rank)
    }

    @Test
    fun `perfect play scores the same at every age`() {
        val (s, _) = play(intArrayOf(5, 30, 70), GameLength.STANDARD) { _, _ -> true }
        // All level on points, so it went to sudden death, which also ends.
        assertEquals(1, s.players.map { it.score }.toSet().size)
        assertNotNull(s.sudden)
    }

    @Test
    fun `a tie is settled by sudden death with equal goes`() {
        var goes = 0
        val (s, _) = play(intArrayOf(30, 30), GameLength.QUICK) { st, _ ->
            if (st.sudden == null) true else {
                goes++
                st.sudden.rotation < 3 || st.currentIndex == 1
            }
        }
        assertEquals(1, s.tiebreakWinner)
        assertEquals(6, goes)
        assertEquals(1, s.standings().first().index)
        assertEquals(2, s.standings().last().rank)
    }

    @Test
    fun `no timers means no speed bonus`() {
        assertEquals(100, Scoring.correct(RoundType.BRAIN_POWER, 1, 1.0, TimerMode.OFF).total)
        assertEquals(125, Scoring.correct(RoundType.BRAIN_POWER, 1, 1.0, TimerMode.NORMAL).total)
        assertEquals(0, Scoring.lightningSpeed(4, 4, 1.0, TimerMode.OFF))
        play(intArrayOf(5, 30), GameLength.QUICK, TimerMode.OFF) { _, _ -> true }
    }

    @Test
    fun `the finale is played with the leader last`() {
        val engine = GameEngine(bank, Random(3))
        var s = engine.newGame(profiles(30, 30, 30), GameSetup(GameLength.QUICK))
        while (s.rounds[s.roundIndex].type != RoundType.FINAL) {
            s = when (s.phase) {
                Phase.HANDOVER -> engine.ready(s)
                Phase.QUESTION -> {
                    val good = s.optionOrder.indexOf(0)
                    engine.answer(s, if (s.currentIndex == 1) good else (good + 1) % s.optionOrder.size, 1000)
                }
                else -> engine.next(s)
            }
        }
        assertEquals(1, s.order.last())
    }

    @Test
    fun `seen questions are avoided until the rest are used`() {
        val adults = bank.all.filter { it.category != Category.CHRISTMAS && !it.category.seasonal && it.format != Format.PICTURE && it.band == AgeBand.ADULT }
        val unseen = adults.take(12).map { it.id }.toSet()
        val history = bank.all.filter { it.id !in unseen }.associate { it.id to 1000L }
        val engine = GameEngine(bank, Random(5), seen = { history })
        var s = engine.newGame(profiles(30, 30), GameSetup(GameLength.QUICK))
        s = engine.next(engine.next(s))
        s = engine.ready(s)
        assertTrue(s.questionId in unseen)
    }

    @Test
    fun `durations are sensible`() {
        for (n in 2..8) {
            val q = Plan.estimateMinutes(GameLength.QUICK, n)
            val st = Plan.estimateMinutes(GameLength.STANDARD, n)
            val m = Plan.estimateMinutes(GameLength.MARATHON, n)
            println("players=$n quick=$q standard=$st marathon=$m")
            assertTrue(q < st && st < m)
        }
        assertTrue(Plan.estimateMinutes(GameLength.QUICK, 3) in 5..15)
        assertTrue(Plan.estimateMinutes(GameLength.STANDARD, 3) in 20..35)
        assertTrue(Plan.estimateMinutes(GameLength.MARATHON, 3) in 45..65)
    }

    @Test
    fun `profiles survive saving`() {
        val p = Profile("x", "Zoë \"Z\"", 9, 2, 3, 0.25, mapOf("maths" to -0.1), ProfileStats(3, 1, 900, 20, 30, 5, mapOf("maths" to 4), mapOf("maths" to 6)))
        assertEquals(listOf(p), Persist.readProfiles(Persist.profiles(listOf(p))))
        assertEquals(Category.MATHS, p.stats.strongest)
    }

    @Test
    fun `packs are read and mistakes reported`() {
        val errors = ArrayList<String>()
        val qs = Packs.parse("!pack t\n@ animals 0\n1|Which?|Cow|Duck;Pig|Moo.\n1|Bad|x|x\n1|Sky blue?|True|False|Yes.\n", "t", errors)
        assertEquals(2, qs.size)
        assertEquals(Format.TRUE_FALSE, qs[1].format)
        assertEquals(1, errors.size)
    }
}
