package com.brainstorm.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HonoursTest {
    private fun contestant(id: String, correct: Int, answered: Int, score: Int, ranks: List<Int> = emptyList()) =
        Contestant(id, id.uppercase(), 30, 0, 0, score = score, correct = correct, answered = answered, ranks = ranks,
            longestStreak = 5, fastestMs = 2500, perfectRounds = 1, categoryCorrect = mapOf("science" to correct))

    private fun finished(vararg players: Contestant, mode: GameMode = GameMode.CLASSIC) = GameState(
        GameSetup(GameLength.STANDARD, mode = mode), players.toList(), listOf(RoundPlan(RoundType.FINAL, 1, 1)),
        players.indices.toList(), phase = Phase.FINISHED,
    )

    @Test
    fun achievementsFollowWhatHappened() {
        val game = finished(
            contestant("a", 9, 10, 900, listOf(3, 2, 1)),
            contestant("b", 2, 10, 500, listOf(1, 1, 2)),
            contestant("c", 1, 10, 100, listOf(2, 3, 3)),
        )
        val winner = Profile("a", "A", 30, 0, 0).record(game.players[0], finished = true, won = true)
        val loser = Profile("b", "B", 30, 0, 0).record(game.players[1], finished = true, won = false)
        val won = game.deserved(0, winner.stats)
        assertTrue(won.containsAll(listOf(
            Achievement.CONTESTANT, Achievement.CHAMPION, Achievement.ON_FIRE, Achievement.FLAWLESS,
            Achievement.QUICK_THINKER, Achievement.SHARPSHOOTER, Achievement.COMEBACK,
        )))
        assertTrue(Achievement.SURVIVOR !in won && Achievement.UNSTOPPABLE !in won && Achievement.REGULAR !in won)
        val lost = game.deserved(1, loser.stats)
        assertTrue(Achievement.CHAMPION !in lost && Achievement.COMEBACK !in lost && Achievement.SHARPSHOOTER !in lost)
    }

    @Test
    fun historyIsSavedAndAPlayerCanBeTakenOutOfIt() {
        val game = finished(contestant("a", 3, 4, 300), contestant("b", 2, 4, 200), mode = GameMode.CHAOS)
        val record = game.toRecord(1234L, listOf("a" to "champion", "b" to "contestant"))
        val again = Persist.readRecords(Persist.records(listOf(record, record)))
        assertEquals(listOf(record, record), again)
        assertEquals(listOf("A"), record.winners.map { it.name })
        assertEquals(listOf(Rivalry("a", "b", 2, 2, 0)), rivalries(again, listOf("a", "b", "z")))
        val without = again.without("a")
        assertEquals(2, without.size)
        assertEquals(listOf("b"), without[0].results.map { it.profileId })
        assertEquals(listOf("b" to "contestant"), without[0].earned)
        assertTrue(without.without("b").isEmpty())
    }

    @Test
    fun profilesKeepTheirHonoursAndOldSavesStillRead() {
        val profile = Profile(
            "a", "A", 30, 14, 2, achievements = setOf("champion", "flawless"), title = "champion",
            stats = ProfileStats(gamesPlayed = 3, perfectRounds = 2, fastestMs = 1800),
        )
        assertEquals(listOf(profile), Persist.readProfiles(Persist.profiles(listOf(profile))))
        assertEquals(Achievement.CHAMPION, profile.worn)
        val old = Persist.readProfiles("""[{"id":"x","name":"X","age":9,"stats":{"gamesPlayed":1}}]""").single()
        assertTrue(old.achievements.isEmpty() && old.worn == null && old.stats.fastestMs == null)
    }
}
