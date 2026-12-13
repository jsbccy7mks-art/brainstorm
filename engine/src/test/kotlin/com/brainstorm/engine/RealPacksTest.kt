package com.brainstorm.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Runs the real question packs that ship in the app. */
class RealPacksTest {
    private val errors = mutableListOf<String>()
    private val questions = File(System.getProperty("packs") ?: "app/src/main/assets/questions")
        .listFiles { f -> f.name.endsWith(".txt") }!!.sortedBy { it.name }
        .flatMap { Packs.parse(it.readText(), it.name, errors) }
    private val bank = QuestionBank(questions)

    @Test
    fun everyPackReadsCleanlyAndThereAreOverFiveThousand() {
        assertEquals(emptyList<String>(), errors)
        assertEquals("two questions share an id", questions.size, bank.size)
        assertTrue("only ${bank.size} questions", bank.size >= 5000)
    }

    @Test
    fun everyAgeHasEnoughForLongGames() {
        for (age in listOf(4, 5, 6, 7, 9, 10, 12, 13, 15, 16, 17, 18, 30, 35, 70)) {
            val mine = bank.all.filter { age >= it.minAge && age <= it.maxAge && !it.category.seasonal }
            val pictures = mine.count { it.format == Format.PICTURE }
            val words = mine.size - pictures
            assertTrue("age $age has only $pictures picture questions", pictures >= 30)
            assertTrue("age $age has only $words written questions", words >= 100)
        }
    }

    @Test
    fun familyOfFiveThirtyAndThirtyFivePlaysMarathonsWithoutRepeats() {
        val family = listOf(
            Profile("a", "Kid", 5, 0, 0),
            Profile("b", "Mum", 30, 1, 1),
            Profile("c", "Dad", 35, 2, 2),
        )
        val seen = mutableMapOf<String, MutableMap<String, Long>>()
        var clock = 0L
        val engine = GameEngine(bank, Random(7)) { seen[it].orEmpty() }
        repeat(4) { night ->
            var state = engine.newGame(family, GameSetup(GameLength.MARATHON, season = setOf(Category.CHRISTMAS)))
            var steps = 0
            val asked = mutableListOf<String>()
            val random = Random(night.toLong())
            while (state.phase != Phase.FINISHED) {
                assertTrue("game never ends", ++steps < 2000)
                state = when (state.phase) {
                    Phase.CONTESTANTS, Phase.ROUND_INTRO, Phase.SUDDEN_INTRO -> engine.next(state)
                    Phase.HANDOVER -> engine.ready(state)
                    Phase.CATEGORY -> engine.chooseCategory(state, engine.categories(state).random(random))
                    Phase.QUESTION -> {
                        val q = engine.question(state)!!
                        val player = state.current
                        assertTrue("${player.name} (${player.age}) was asked: ${q.text}", player.age >= q.minAge)
                        asked += q.id
                        seen.getOrPut(player.profileId) { mutableMapOf() }[q.id] = ++clock
                        engine.answer(state, random.nextInt(state.optionOrder.size), 3000)
                    }
                    else -> engine.next(state)
                }
            }
            assertEquals("a question came up twice in one game", asked.size, asked.toSet().size)
        }
    }
}
