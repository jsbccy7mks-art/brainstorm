package com.brainstorm.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.brainstorm.engine.Achievement
import com.brainstorm.engine.Challenge
import com.brainstorm.engine.GameMode
import com.brainstorm.engine.GameLength
import com.brainstorm.engine.Phase
import com.brainstorm.engine.Plan
import com.brainstorm.engine.RoundType
import com.brainstorm.tv.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Drives the real app with remote control presses, on a pretend 1080p television.
 * Screens are saved under app/build/screens so they can be looked at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi", application = QuietApp::class)
class RemoteTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val model: AppModel get() = rule.activity.model
    private val saved = HashSet<String>()

    /** Lets time go by in small steps, so that every change is drawn and acted on as on a real screen. */
    private fun pass(ms: Long) {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idle()
        var left = ms
        while (left > 0) {
            val step = minOf(left, 50L)
            rule.mainClock.advanceTimeBy(step)
            looper.idleFor(Duration.ofMillis(step))
            left -= step
        }
    }

    private fun begin() {
        rule.mainClock.autoAdvance = false
        // Start from an empty television, whatever ran before.
        rule.runOnUiThread {
            if (model.savedGame != null) model.abandon()
            model.profiles.map { it.id }.forEach { model.deletePlayer(it) }
            model.clearHistory()
            model.update(Settings())
        }
        pass(1000)
    }

    private fun press(code: Int, after: Long = 700) {
        rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        pass(after)
    }

    private fun ok(after: Long = 700) = press(KeyEvent.KEYCODE_DPAD_CENTER, after)
    private fun up() = press(KeyEvent.KEYCODE_DPAD_UP, 300)
    private fun down() = press(KeyEvent.KEYCODE_DPAD_DOWN, 300)
    private fun left() = press(KeyEvent.KEYCODE_DPAD_LEFT, 300)
    private fun right() = press(KeyEvent.KEYCODE_DPAD_RIGHT, 300)

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        pass(700)
    }

    private fun selected(): Boolean = rule.onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty()

    private fun selectedSays(text: String): Boolean =
        rule.onAllNodes(isFocused() and (hasText(text, substring = true) or hasAnyDescendant(hasText(text, substring = true))))
            .fetchSemanticsNodes().isNotEmpty()

    private fun assertSelected(where: String) = assertTrue("Nothing is selected on $where", selected())

    private fun assertOn(text: String) = assertTrue("Expected '$text' to be selected (${model.screen})", selectedSays(text))

    private fun moveTo(text: String, move: () -> Unit, most: Int = 20) {
        var steps = 0
        while (!selectedSays(text) && steps++ < most) move()
        assertOn(text)
    }

    private fun picture(name: String) {
        if (!saved.add(name)) return
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val dir = File("build/screens").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private val names = listOf("Ava", "Ben", "Cleo", "Dan", "Evie", "Finn", "Gran", "Harrison Lee")

    private fun addPlayers(vararg ages: Int): List<String> {
        rule.runOnUiThread {
            ages.forEachIndexed { i, age ->
                model.newPlayer(false, 13, 8)
                model.change(model.draft.copy(name = names[i], age = age))
                model.savePlayer()
            }
        }
        pass(700)
        return model.profiles.map { it.id }
    }

    private fun where(): String {
        val g = model.game ?: return "no game"
        return "${g.phase} r${g.roundIndex} t${g.turnIndex} q${g.questionInTurn} " +
            "s${g.sudden?.rotation}/${g.sudden?.position} ${model.revealShown} " +
            "${g.round.challenge} ${model.glimpsing} ${model.wheelTurning}"
    }

    private val played = HashSet<Challenge>()

    /** Does whatever this screen asks for, with the remote. Fails if that changed nothing. */
    private fun advance(label: String) {
        // Let the wheel stop before pressing anything else.
        var waits = 0
        while (model.wheelTurning) {
            assertSelected("the turning wheel")
            pass(500)
            assertTrue("The wheel never stopped", ++waits < 20)
        }
        // Like every new screen, the stopped wheel ignores OK for a moment.
        if (waits > 0) pass(700)
        val g = model.game!!
        val before = where()
        assertSelected(before)
        g.challenge?.let { if (g.phase == Phase.QUESTION) played.add(it) }
        val closest = g.challenge == Challenge.CLOSEST && g.phase == Phase.QUESTION && !model.glimpsing
        when {
            model.glimpsing && g.phase == Phase.QUESTION -> picture("$label-glimpse-${g.challenge?.id}")
            g.phase == Phase.QUESTION -> picture("$label-question-${g.challenge?.id ?: g.roundType.name.lowercase()}")
            g.phase == Phase.REVEAL -> picture("$label-reveal-${g.challenge?.id ?: g.roundType.name.lowercase()}")
            g.phase == Phase.ROUND_INTRO && g.round.challenge != null -> picture("$label-wheel-stopped")
            else -> picture("$label-${g.phase.name.lowercase()}")
        }
        if (closest) {
            up(); right()
            assertEquals(11, model.picked)
        }
        ok(1800)
        assertNotEquals("OK did nothing", before, where())
    }

    /** Presses OK on whatever each screen offers first until the game is over. */
    private fun playToTheEnd(label: String) {
        var presses = 0
        while (model.game!!.phase != Phase.FINISHED) {
            advance(label)
            assertTrue("The game never ended", ++presses < 1500)
        }
    }

    private fun checkFinale(label: String, players: Int, length: GameLength) {
        pass(300)
        picture("$label-suspense")
        pass(4500)
        assertEquals(Finale.WINNER, model.finale)
        picture("$label-winner")
        assertOn("Full results")
        val g = model.game!!
        if (g.setup.mode != GameMode.SURVIVAL) {
            val each = Plan.questionsPerPlayer(length, players, g.setup.mode, g.setup.mystery)
            for (p in g.players) assertEquals("questions for ${p.name}", each, p.answered)
        }
        ok()
        assertEquals(Finale.FIGURES, model.finale)
        picture("$label-results")
        assertOn("Play again")
        assertEquals(players, model.profiles.count { it.stats.gamesPlayed == 1 })
        assertTrue(model.profiles.any { it.stats.gamesWon == 1 })
        assertNull("A finished game must not offer to continue", model.savedGame)
        assertEquals("the game is in the history", players, model.records.first().results.size)
        assertTrue("everyone has finished a game", model.profiles.all { Achievement.CONTESTANT.id in it.achievements })
        assertEquals(players, model.newHonours.size)
    }

    @Test
    fun menusAndNewPlayersWithOnlyTheRemote() {
        begin()
        picture("menu-home")
        assertOn("Play Brainstorm")
        ok()
        assertEquals(Screen.PlayerCount, model.screen)
        picture("menu-count")
        assertOn("3")
        left()
        ok()
        picture("menu-seats")
        assertOn("New player")
        ok()
        assertEquals(Screen.Editor, model.screen)
        picture("menu-name")
        assertOn("A")
        ok(); right(); ok()
        assertEquals("Ab", model.draft.name)
        down(); down(); down()
        moveTo("Next", ::right)
        ok()
        picture("menu-age")
        assertSelected("the age step")
        repeat(3) { left() }
        assertEquals(5, model.draft.age)
        ok()
        picture("menu-picture")
        assertSelected("the picture step")
        moveTo("Save", ::down, 6)
        ok()

        // Second player, using Back once along the way.
        assertOn("New player")
        ok()
        moveTo("A", ::left, 2)
        ok()
        down(); down(); down()
        moveTo("Next", ::right)
        ok()
        back()
        assertEquals(0, model.draft.step)
        down(); down(); down(); down()
        moveTo("Next", ::right)
        ok()
        assertEquals(1, model.draft.step)
        ok()
        moveTo("Save", ::down, 6)
        ok()

        assertEquals(Screen.Length, model.screen)
        picture("menu-length")
        assertOn("Standard Game")
        left()
        assertOn("Quick Game")
        ok()
        assertEquals(Screen.Game, model.screen)
        assertEquals(Phase.CONTESTANTS, model.game!!.phase)
        picture("menu-contestants")
        assertSelected("the contestants")
    }

    @Test
    fun settingsAndPlayerPages() {
        begin()
        addPlayers(9, 40)
        moveTo("Settings", ::down, 6)
        ok()
        assertEquals(Screen.Options, model.screen)
        picture("menu-settings")
        assertOn("Music volume")
        val volume = model.settings.musicVolume
        left()
        assertEquals(volume - 1, model.settings.musicVolume)
        right()
        assertEquals(volume, model.settings.musicVolume)
        repeat(18) {
            down()
            assertSelected("settings row")
        }
        picture("menu-settings-end")
        moveTo("About", ::right, 3)
        ok()
        picture("menu-about")
        assertOn("Back")
        ok()
        assertEquals(Screen.Options, model.screen)
        assertSelected("settings again")
        back()
        assertEquals(Screen.Home, model.screen)

        moveTo("Players", ::down, 6)
        ok()
        picture("menu-players")
        assertSelected("players")
        ok()
        picture("menu-player")
        assertOn("Change")
        right(); right()
        assertOn("Delete")
        ok()
        assertOn("No, go back")
        picture("menu-confirm")
        right()
        ok()
        assertEquals(Screen.Players, model.screen)
        assertEquals(1, model.profiles.size)
        assertSelected("players after deleting")
    }

    @Test
    fun oneHeldPressCannotSkipAhead() {
        begin()
        val ids = addPlayers(30, 35)
        rule.runOnUiThread { model.startGame(ids, GameLength.STANDARD) }
        pass(800)
        ok(); ok()
        assertEquals(Phase.HANDOVER, model.game!!.phase)
        // Two quick presses: the second lands before the question has settled.
        ok(30)
        ok(700)
        assertEquals(Phase.QUESTION, model.game!!.phase)
        assertNull(model.game!!.reveal)
    }

    @Test
    fun pauseSaveAndCarryOn() {
        begin()
        val ids = addPlayers(30, 35)
        rule.runOnUiThread { model.startGame(ids, GameLength.STANDARD) }
        pass(800)
        ok(); ok(); ok(1500)
        assertEquals(Phase.QUESTION, model.game!!.phase)
        val question = model.game!!.questionId
        val time = model.timeLeft
        assertTrue("The clock is not running", time < model.game!!.timeLimitMs)
        back()
        assertTrue(model.paused)
        picture("menu-pause")
        assertOn("Resume")
        val held = model.timeLeft
        pass(5000)
        assertEquals(held, model.timeLeft)
        down(); down()
        assertOn("Save and leave")
        ok()
        assertEquals(Screen.Home, model.screen)
        picture("menu-home-continue")
        assertOn("Continue game")

        // Read back from the files, as after the TV has been switched off. The model's own application is
        // used because Android keeps the first one it was given for the life of the test runner.
        // Saving happens on its own thread, so wait for it to finish.
        val store = AppModel::class.java.getDeclaredField("store").apply { isAccessible = true }.get(model)!!
        val writer = store.javaClass.getDeclaredField("writer").apply { isAccessible = true }.get(store)
        (writer as java.util.concurrent.ExecutorService).submit {}.get(10, java.util.concurrent.TimeUnit.SECONDS)
        val again = AppModel(model.getApplication<android.app.Application>())
        assertNotNull("The saved game was not restored", again.savedGame)
        assertEquals(question, again.savedGame!!.questionId)
        assertEquals(held, again.savedGame!!.timeLeftMs)

        ok()
        assertTrue(model.paused)
        assertEquals(question, model.game!!.questionId)
        assertEquals(held, model.timeLeft)
        ok(1000)
        assertEquals(Phase.QUESTION, model.game!!.phase)
        assertSelected("the question after resuming")

        // Leaving the app pauses too.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        pass(2000)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        pass(700)
        assertTrue(model.paused)
        assertSelected("pause after coming back")
        assertTrue(model.game!!.players.all { it.answered == 0 })
    }

    @Test
    fun timeRunsOut() {
        begin()
        val ids = addPlayers(30, 35)
        rule.runOnUiThread { model.startGame(ids, GameLength.STANDARD) }
        pass(800)
        ok(); ok(); ok()
        assertEquals(Phase.QUESTION, model.game!!.phase)
        pass(45_000)
        assertEquals(Phase.REVEAL, model.game!!.phase)
        assertEquals(-1, model.game!!.reveal!!.chosen)
        assertTrue(model.revealShown)
        picture("menu-timeout")
        assertOn("Next")
    }

    @Test
    fun theFamilyPlaysAStandardGame() {
        begin()
        val ids = addPlayers(5, 30, 35)
        rule.runOnUiThread { model.startGame(ids, GameLength.STANDARD) }
        pass(800)
        playToTheEnd("family")
        checkFinale("family", 3, GameLength.STANDARD)
        ok(1000)
        assertEquals(Phase.CONTESTANTS, model.game!!.phase)
        assertSelected("a rematch")
    }

    @Test
    fun twoPlayersPlayAQuickGame() {
        begin()
        val ids = addPlayers(8, 45)
        rule.runOnUiThread { model.startGame(ids, GameLength.QUICK) }
        pass(800)
        playToTheEnd("two")
        checkFinale("two", 2, GameLength.QUICK)
    }

    @Test
    fun eightPlayersPlayAStandardGameWithLargeText() {
        begin()
        val ids = addPlayers(4, 6, 8, 11, 14, 17, 68, 99)
        rule.runOnUiThread {
            model.update(model.settings.copy(largeText = true))
            model.startGame(ids, GameLength.STANDARD)
        }
        pass(800)
        playToTheEnd("eight")
        checkFinale("eight", 8, GameLength.STANDARD)
    }

    /** Starts a game from the home screen's mode list, using only the remote. */
    private fun pick(mode: String, players: Int) {
        moveTo("Game modes", ::down, 6)
        ok()
        assertEquals(Screen.Modes, model.screen)
        picture("menu-modes")
        moveTo(mode, ::right, 4)
        ok()
        assertEquals(Screen.PlayerCount, model.screen)
        moveTo("$players", ::left, 8)
        ok()
        repeat(players) {
            moveTo(names[it], ::right, 8)
            ok()
        }
    }

    @Test
    fun quickPlayMovesItselfOn() {
        begin()
        addPlayers(30, 35)
        moveTo("Quick play", ::down, 6)
        ok()
        assertEquals(Screen.PlayerCount, model.screen)
        assertEquals(GameMode.QUICKFIRE, model.mode)
        back()
        pick("Quickfire", 2)
        assertEquals(Screen.Game, model.screen)
        assertEquals(GameMode.QUICKFIRE, model.game!!.setup.mode)
        ok(1800); ok(1800); ok(1800)
        assertEquals(Phase.QUESTION, model.game!!.phase)
        val first = model.game!!.questionId
        ok(1200)
        assertEquals(Phase.REVEAL, model.game!!.phase)
        pass(4000)
        assertEquals("the next question should arrive by itself", Phase.QUESTION, model.game!!.phase)
        assertNotEquals(first, model.game!!.questionId)
        playToTheEnd("quickfire")
        checkFinale("quickfire", 2, GameLength.QUICK)
    }

    @Test
    fun lastBrainStandingToTheEnd() {
        begin()
        addPlayers(6, 30, 35)
        pick("Last Brain Standing", 3)
        assertEquals(GameMode.SURVIVAL, model.game!!.setup.mode)
        playToTheEnd("survival")
        checkFinale("survival", 3, GameLength.STANDARD)
        assertTrue(model.game!!.players.count { it.lives > 0 } <= 1)
    }

    @Test
    fun totalChaosFromTheMenu() {
        begin()
        addPlayers(5, 35)
        pick("Total Chaos", 2)
        assertEquals(Screen.Length, model.screen)
        picture("menu-length-chaos")
        ok()
        assertEquals(GameMode.CHAOS, model.game!!.setup.mode)
        playToTheEnd("chaos")
        checkFinale("chaos", 2, GameLength.STANDARD)
    }

    @Test
    fun everyWheelChallengeWorksWithTheRemote() {
        begin()
        val ids = addPlayers(5, 10, 35)
        rule.runOnUiThread { model.startGame(ids, GameLength.STANDARD, GameMode.CHAOS) }
        pass(800)
        for (challenge in Challenge.entries) {
            rule.runOnUiThread { model.startGame(ids, GameLength.STANDARD, GameMode.CHAOS) }
            pass(800)
            ok(1800)
            assertEquals(Phase.ROUND_INTRO, model.game!!.phase)
            picture("wheel-before")
            rule.runOnUiThread { model.spin(challenge) }
            pass(1200)
            picture("wheel-turning")
            var guard = 0
            while (model.game!!.phase != Phase.LEADERBOARD) {
                advance("wheel")
                assertTrue("$challenge never ended its round", ++guard < 80)
            }
            assertEquals(challenge, model.game!!.round.challenge)
        }
        assertEquals(Challenge.entries.toSet(), played)
    }

    @Test
    fun hallOfFameTitlesAndHistory() {
        begin()
        val ids = addPlayers(30, 35)
        rule.runOnUiThread { model.startGame(ids, GameLength.QUICK) }
        pass(800)
        playToTheEnd("hall")
        pass(4500)
        ok()
        assertEquals(Finale.FIGURES, model.finale)
        picture("hall-results")
        moveTo("Hall of Fame", ::right, 5)
        ok()
        assertEquals(Screen.Hall, model.screen)
        picture("hall-past")
        assertOn("Past games")
        for ((tab, shot) in listOf("Family records" to "records", "Rivalries" to "rivalries", "Achievements" to "achievements")) {
            moveTo(tab, ::right, 2)
            ok()
            assertSelected(tab)
            picture("hall-$shot")
        }
        back()
        assertEquals(Screen.Game, model.screen)
        assertSelected("the results again")
        moveTo("Home", ::right, 6)
        ok()
        picture("hall-home")

        moveTo("Players", ::down, 6)
        ok()
        ok()
        assertOn("Change")
        moveTo("Change title", ::right, 2)
        ok()
        assertNotNull(model.profiles.first().worn)
        picture("hall-player")

        back(); back()
        moveTo("Hall of Fame", ::down, 6)
        ok()
        down()
        moveTo("Clear game history", ::right, 3)
        ok()
        assertOn("No, go back")
        right()
        ok()
        assertEquals(Screen.Hall, model.screen)
        assertTrue(model.records.isEmpty())
        assertSelected("the empty hall")
        picture("hall-empty")

        rule.runOnUiThread { model.startGame(ids, GameLength.QUICK) }
        pass(800)
        picture("hall-contestants-with-title")
    }

    @Test
    fun lockedPicturesCannotBePicked() {
        begin()
        addPlayers(30, 35)
        rule.runOnUiThread { model.editPlayer(model.profiles.first().id) }
        pass(700)
        rule.runOnUiThread { model.change(model.draft.copy(step = 2)) }
        pass(700)
        val before = model.draft.avatar
        down()
        moveTo("🔒", ::right, 9)
        ok()
        assertEquals("a locked picture was picked", before, model.draft.avatar)
        picture("menu-picture-locked")
    }

    @Test
    fun aMarathonWithoutTimers() {
        begin()
        val ids = addPlayers(5, 30, 35, 12)
        rule.runOnUiThread {
            model.update(model.settings.copy(timers = com.brainstorm.engine.TimerMode.OFF, presenter = false))
            model.startGame(ids, GameLength.MARATHON)
        }
        pass(800)
        var seenFinal = false
        while (!seenFinal) {
            seenFinal = model.game!!.roundType == RoundType.FINAL
            advance("marathon")
        }
        playToTheEnd("marathon")
        checkFinale("marathon", 4, GameLength.MARATHON)
    }
}
