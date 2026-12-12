package com.brainstorm.tv

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.brainstorm.engine.Category
import com.brainstorm.engine.Format
import com.brainstorm.engine.GameEngine
import com.brainstorm.engine.GameLength
import com.brainstorm.engine.GameSetup
import com.brainstorm.engine.GameState
import com.brainstorm.engine.Phase
import com.brainstorm.engine.Profile
import com.brainstorm.engine.ProfileStats
import com.brainstorm.engine.QuestionBank
import com.brainstorm.engine.RoundType
import com.brainstorm.engine.record
import com.brainstorm.engine.rankOf
import com.brainstorm.engine.standings
import com.brainstorm.tv.audio.Audio
import com.brainstorm.tv.audio.Lines
import com.brainstorm.tv.audio.Music
import com.brainstorm.tv.audio.Presenter
import com.brainstorm.tv.audio.Sfx
import com.brainstorm.tv.data.Narration
import com.brainstorm.tv.data.Settings
import com.brainstorm.tv.data.SettingsStore
import com.brainstorm.tv.data.Store
import java.util.Calendar
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data object PlayerCount : Screen
    data class Seats(val chosen: List<String> = emptyList()) : Screen
    data object Editor : Screen
    data object Length : Screen
    data object Players : Screen
    data class PlayerDetail(val id: String) : Screen
    data object Options : Screen
    data object About : Screen
    class Confirm(val title: String, val message: String, val yes: String, val action: () -> Unit) : Screen
    data object Game : Screen
}

/** A player being created or changed. [step] is 0 for the name, 1 for the age, 2 for the picture. */
data class Draft(
    val id: String? = null,
    val name: String = "",
    val age: Int = 8,
    val avatar: Int = 0,
    val colour: Int = 0,
    val step: Int = 0,
    val forSeat: Boolean = false,
)

/** Finale steps: the drum roll, then the winner, then everyone's figures. */
object Finale {
    const val SUSPENSE = 0
    const val WINNER = 1
    const val FIGURES = 2
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val settingsStore = SettingsStore(app)
    private val audio = Audio(app)
    private val presenter = Presenter(app) { speaking -> audio.duck(speaking) }
    private val lines = Lines()
    val bank = QuestionBank(store.loadQuestions())
    private val history = store.history()
    private val engine = GameEngine(bank, seen = { history[it].orEmpty() })

    var settings by mutableStateOf(settingsStore.load())
        private set
    var profiles by mutableStateOf(store.profiles())
        private set
    var lastChampion by mutableStateOf(settingsStore.lastChampion)
        private set
    var savedGame by mutableStateOf(store.game()?.takeIf { it.phase != Phase.FINISHED })
        private set

    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()
    var draft by mutableStateOf(Draft())
        private set
    var seatCount by mutableIntStateOf(3)
        private set
    private var quickStart = false
    /** Players waiting for a game length to be picked. */
    private var lineUp: List<String> = emptyList()

    var game by mutableStateOf<GameState?>(null)
        private set
    var paused by mutableStateOf(false)
        private set
    /** False during the moment of suspense after an answer is locked in. */
    var revealShown by mutableStateOf(false)
        private set
    /** True while the presenter reads the question; the clock has not started. */
    var narrating by mutableStateOf(false)
        private set
    var timeLeft by mutableLongStateOf(0L)
        private set
    var finale by mutableIntStateOf(Finale.SUSPENSE)
        private set
    private var elapsed = 0L
    private var recorded = false
    private var background = false

    init {
        applySettings()
        audio.music(Music.MENU)
    }

    // ---- moving between screens ------------------------------------------------------------

    private fun go(screen: Screen) {
        stack.add(screen)
    }

    private fun replace(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun home() {
        presenter.stop()
        stack.clear()
        stack.add(Screen.Home)
        game = null
        paused = false
        narrating = false
        audio.music(Music.MENU)
    }

    private fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** The Back button. False when there is nowhere to go back to and the app should close. */
    fun back(): Boolean {
        if (screen == Screen.Home) return false
        audio.effect(Sfx.BACK)
        when (screen) {
            Screen.Game -> {
                val g = game ?: return true.also { home() }
                if (g.phase == Phase.FINISHED) {
                    if (finale == Finale.FIGURES) finale = Finale.WINNER else if (finale == Finale.WINNER) home()
                } else setPause(!paused)
            }
            Screen.Editor -> {
                if (draft.step > 0) draft = draft.copy(step = draft.step - 1) else pop()
            }
            is Screen.Seats -> {
                val chosen = (screen as Screen.Seats).chosen
                if (chosen.isEmpty()) pop() else replace(Screen.Seats(chosen.dropLast(1)))
            }
            else -> pop()
        }
        return true
    }

    fun openPlayers() = go(Screen.Players)
    fun openPlayer(id: String) = go(Screen.PlayerDetail(id))
    fun openOptions() = go(Screen.Options)
    fun openAbout() = go(Screen.About)

    /** Asks before doing something that cannot be undone. */
    fun confirm(title: String, message: String, yes: String, action: () -> Unit) =
        go(Screen.Confirm(title, message, yes) { pop(); action() })

    fun cancelConfirm() = pop()

    // ---- setting up a game -------------------------------------------------------------------

    fun play(quick: Boolean) {
        val start = {
            quickStart = quick
            go(Screen.PlayerCount)
        }
        if (savedGame == null) start() else confirm(
            "Start a new game?", "The game you saved part way through will be closed.", "Start new game"
        ) {
            discardSaved()
            start()
        }
    }

    fun chooseCount(count: Int) {
        seatCount = count
        go(Screen.Seats())
    }

    fun seat(id: String) {
        val current = screen as? Screen.Seats ?: return
        if (id in current.chosen) return
        val chosen = current.chosen + id
        audio.effect(Sfx.JOIN)
        if (chosen.size < seatCount) {
            replace(Screen.Seats(chosen))
            return
        }
        lineUp = chosen
        if (quickStart) startGame(chosen, GameLength.QUICK) else go(Screen.Length)
    }

    fun chooseLength(length: GameLength) = startGame(lineUp, length)

    private fun season(): Set<Category> {
        if (!settings.seasonal) return emptySet()
        val today = Calendar.getInstance()
        val month = today.get(Calendar.MONTH) + 1
        val day = today.get(Calendar.DAY_OF_MONTH)
        return Category.entries.filter { it.seasonal && it.inSeason(month, day) }.toSet()
    }

    fun startGame(ids: List<String>, length: GameLength) {
        val players = ids.mapNotNull { profile(it) }
        if (players.size < 2) {
            home()
            return
        }
        discardSaved()
        presenter.stop()
        lineUp = ids
        recorded = false
        paused = false
        finale = Finale.SUSPENSE
        stack.clear()
        stack.add(Screen.Home)
        stack.add(Screen.Game)
        game = null
        apply(engine.newGame(players, GameSetup(length, settings.timers, settings.adaptive, season())))
    }

    fun continueGame() {
        var saved = savedGame ?: return
        val id = saved.questionId
        // An app update may have removed the question that was on screen; deal a fresh one instead.
        if (id != null && bank.get(id) == null) saved = saved.copy(phase = Phase.HANDOVER, questionId = null, reveal = null)
        stack.clear()
        stack.add(Screen.Home)
        stack.add(Screen.Game)
        game = saved
        timeLeft = saved.timeLeftMs
        revealShown = saved.phase == Phase.REVEAL
        finale = Finale.SUSPENSE
        recorded = false
        lineUp = saved.players.map { it.profileId }
        setPause(true)
    }

    // ---- playing -------------------------------------------------------------------------------

    private fun apply(next: GameState) {
        val old = game
        if (next === old) return
        game = next
        val newQuestion = next.phase == Phase.QUESTION &&
            (old == null || old.phase != Phase.QUESTION || old.questionId != next.questionId)
        if (newQuestion) {
            timeLeft = next.timeLeftMs
            elapsed = 0
            revealShown = false
            markSeen(next)
        }
        if (next.phase == Phase.FINISHED) finish(next) else persist()
        enter(next, old)
    }

    fun next() {
        val g = game ?: return
        if (paused) return
        if (g.phase == Phase.REVEAL && !revealShown) return
        apply(engine.next(g))
    }

    fun ready() {
        val g = game ?: return
        if (!paused) apply(engine.ready(g))
    }

    fun categories(): List<Category> = game?.let { engine.categories(it) }.orEmpty()

    fun chooseCategory(category: Category) {
        val g = game ?: return
        if (paused || g.phase != Phase.CATEGORY) return
        audio.effect(Sfx.SELECT)
        apply(engine.chooseCategory(g, category))
    }

    fun answer(panel: Int) {
        val g = game ?: return
        if (paused || g.phase != Phase.QUESTION || panel !in g.optionOrder.indices) return
        presenter.stop()
        narrating = false
        audio.effect(Sfx.LOCK)
        apply(engine.answer(engine.tick(g, timeLeft), panel, elapsed))
    }

    /** Moves the clock on. Called for every frame while a question is on screen. */
    fun tick(ms: Long) {
        val g = game ?: return
        if (g.phase != Phase.QUESTION || paused || narrating || background) return
        elapsed += ms
        if (g.timeLimitMs <= 0) return
        val before = timeLeft
        val now = (before - ms).coerceAtLeast(0)
        timeLeft = now
        if (now in 1..5000 && (before - 1) / 1000 != (now - 1) / 1000) audio.effect(Sfx.TICK)
        if (g.roundType == RoundType.LIGHTNING && now < g.timeLimitMs * 3 / 10) audio.music(Music.LIGHTNING_FAST)
        if (before / 2000 != now / 2000) persist()
        if (now == 0L) {
            presenter.stop()
            apply(engine.timeUp(engine.tick(g, 0)))
        }
    }

    /** The suspense is over: show whether the answer was right. */
    fun showReveal() {
        val g = game ?: return
        val reveal = g.reveal ?: return
        if (g.phase != Phase.REVEAL || revealShown || paused) return
        revealShown = true
        val q = engine.question(g) ?: return
        val player = g.current
        val spokenAnswer = q.answer.let { if (it.startsWith("@")) it.substringAfter('=') else it }
        val line = when {
            reveal.chosen < 0 -> {
                audio.effect(Sfx.TIME_UP)
                lines.timeUp(spokenAnswer)
            }
            reveal.correct -> {
                audio.effect(Sfx.CORRECT)
                if (player.streak >= 3 && g.sudden == null) audio.effect(Sfx.STREAK, 0.8f)
                lines.correct(player.name, if (g.sudden == null) player.streak else 0)
            }
            else -> {
                audio.effect(Sfx.WRONG)
                lines.wrong(spokenAnswer)
            }
        }
        // Lightning keeps moving, so the presenter stays brief there.
        val explain = settings.explanations && reads(player.age) && g.roundType != RoundType.LIGHTNING
        presenter.say(if (explain) "$line ${q.explanation}" else line)
    }

    fun showWinner() {
        val g = game ?: return
        if (g.phase != Phase.FINISHED || finale != Finale.SUSPENSE) return
        finale = Finale.WINNER
        audio.music(Music.VICTORY)
        audio.effect(Sfx.APPLAUSE)
        presenter.say(lines.winner(winners(g)))
    }

    fun showFigures() {
        finale = Finale.FIGURES
        audio.effect(Sfx.WHOOSH)
        presenter.stop()
    }

    fun backToWinner() {
        finale = Finale.WINNER
    }

    fun winners(g: GameState): List<String> = g.standings().filter { it.rank == 1 }.map { g.players[it.index].name }

    fun playAgain() {
        val g = game ?: return
        startGame(g.players.map { it.profileId }, g.setup.length)
    }

    fun changeLength() {
        val g = game ?: return
        lineUp = g.players.map { it.profileId }
        home()
        go(Screen.Length)
    }

    fun setPause(on: Boolean) {
        val g = game ?: return
        if (g.phase == Phase.FINISHED) return
        paused = on
        presenter.stop()
        narrating = false
        if (on) {
            persist()
            audio.music(Music.MENU)
        } else {
            audio.music(musicFor(g))
            if (g.phase == Phase.REVEAL) revealShown = true
        }
    }

    fun saveAndExit() {
        persist()
        home()
    }

    fun abandon() {
        val g = game
        if (g != null) remember(g, finished = false)
        store.clearGame()
        savedGame = null
        home()
    }

    private fun discardSaved() {
        val saved = savedGame ?: return
        remember(saved, finished = false)
        store.clearGame()
        savedGame = null
    }

    private fun persist() {
        val g = game ?: return
        if (g.phase == Phase.FINISHED) return
        val snapshot = engine.tick(g, timeLeft)
        savedGame = snapshot
        store.saveGame(snapshot)
    }

    private fun markSeen(s: GameState) {
        val id = s.questionId ?: return
        history.getOrPut(s.current.profileId) { HashMap() }[id] = System.currentTimeMillis()
        store.saveHistory(history)
    }

    /** Adds a game's answers to the saved players. */
    private fun remember(g: GameState, finished: Boolean) {
        profiles = profiles.map { profile ->
            val index = g.players.indexOfFirst { it.profileId == profile.id }
            if (index < 0) profile else profile.record(g.players[index], finished, won = finished && g.rankOf(index) == 1)
        }
        store.saveProfiles(profiles)
    }

    private fun finish(g: GameState) {
        if (recorded) return
        recorded = true
        remember(g, finished = true)
        lastChampion = winners(g).joinToString(" & ")
        settingsStore.lastChampion = lastChampion
        store.clearGame()
        savedGame = null
    }

    private fun musicFor(g: GameState): Music = when (g.phase) {
        Phase.CONTESTANTS -> Music.THEME
        Phase.LEADERBOARD -> Music.BOARD
        Phase.SUDDEN_INTRO -> Music.SUSPENSE
        Phase.FINISHED -> if (finale == Finale.SUSPENSE) Music.SUSPENSE else Music.VICTORY
        else -> when (g.roundType) {
            RoundType.BRAIN_POWER -> Music.BRAIN
            RoundType.LIGHTNING -> Music.LIGHTNING
            RoundType.PICTURE -> Music.PICTURE
            RoundType.CHOICE -> Music.CHOICE
            RoundType.FINAL -> Music.FINAL
            RoundType.SUDDEN_DEATH -> Music.SUSPENSE
        }
    }

    /** Whether questions are read out to a player of this age. */
    private fun reads(age: Int): Boolean = settings.presenter && when (settings.narration) {
        Narration.AUTO -> age <= 9
        Narration.ALWAYS -> true
        Narration.OFF -> false
    }

    /** The sound and speech that go with arriving at a new step of the game. */
    private fun enter(s: GameState, old: GameState?) {
        if (s.phase != Phase.QUESTION || s.roundType != RoundType.LIGHTNING) audio.music(musicFor(s))
        when (s.phase) {
            Phase.CONTESTANTS -> presenter.say(lines.welcome(s.players.map { it.name }))
            Phase.ROUND_INTRO -> {
                audio.effect(if (s.roundType == RoundType.LIGHTNING) Sfx.THUNDER else Sfx.WHOOSH)
                presenter.say(lines.round(s.roundIndex + 1, s.rounds.size, s.roundType))
            }
            Phase.HANDOVER -> {
                if (s.perfectPlayer != null) audio.effect(Sfx.CROWN)
                audio.effect(Sfx.TURN)
                val perfect = s.perfectPlayer?.let { "A perfect round for ${s.players[it].name}! " }.orEmpty()
                presenter.say(perfect + lines.handover(s.current.name))
            }
            Phase.CATEGORY -> presenter.say("${s.current.name}, choose your category.")
            Phase.QUESTION -> {
                if (s.roundType == RoundType.LIGHTNING && old?.phase == Phase.HANDOVER) {
                    audio.music(Music.LIGHTNING)
                    audio.effect(Sfx.GO)
                }
                if (s.roundType != RoundType.LIGHTNING && old?.phase != Phase.QUESTION) audio.effect(Sfx.WHOOSH, 0.5f)
                read(s)
            }
            Phase.REVEAL -> narrating = false
            Phase.TURN_SUMMARY -> {
                audio.effect(Sfx.SCORE)
                presenter.say(lines.lightningDone(s.current.name, s.turnCorrect, s.round.perTurn))
            }
            Phase.LEADERBOARD -> {
                audio.effect(Sfx.CROWN)
                val table = s.standings()
                val leader = s.players[table[0].index]
                val close = table.size > 1 && leader.score - s.players[table[1].index].score <= 100
                presenter.say(lines.leaderboard(leader.name, close))
            }
            Phase.SUDDEN_INTRO -> {
                audio.effect(Sfx.THUNDER)
                presenter.say(lines.suddenDeath(s.sudden?.contenders.orEmpty().map { s.players[it].name }))
            }
            Phase.FINISHED -> {
                finale = Finale.SUSPENSE
                audio.music(Music.SUSPENSE)
                audio.effect(Sfx.DRUMROLL)
                presenter.say(lines.drumroll())
            }
        }
    }

    private fun read(s: GameState) {
        val q = engine.question(s) ?: return
        if (!reads(s.current.age)) {
            presenter.stop()
            narrating = false
            return
        }
        val picture = q.options.any { it.startsWith("@") }
        val answers = when {
            picture -> ""
            q.format == Format.TRUE_FALSE -> " True, or false?"
            else -> " " + s.optionOrder.joinToString(". ") { q.options[it] } + "."
        }
        narrating = true
        presenter.say(q.text + answers) { narrating = false }
    }

    fun question() = game?.let { engine.question(it) }

    fun sound(sfx: Sfx, volume: Float = 1f) = audio.effect(sfx, volume)

    // ---- players -------------------------------------------------------------------------------

    fun profile(id: String): Profile? = profiles.firstOrNull { it.id == id }

    fun newPlayer(forSeat: Boolean, avatars: Int, colours: Int) {
        val avatar = (0 until avatars).firstOrNull { a -> profiles.none { it.avatar == a } } ?: (profiles.size % avatars)
        val colour = (0 until colours).firstOrNull { c -> profiles.none { it.colour == c } } ?: (profiles.size % colours)
        draft = Draft(avatar = avatar, colour = colour, forSeat = forSeat)
        go(Screen.Editor)
    }

    fun editPlayer(id: String) {
        val p = profile(id) ?: return
        draft = Draft(p.id, p.name, p.age, p.avatar, p.colour)
        go(Screen.Editor)
    }

    fun change(next: Draft) {
        draft = next.copy(name = next.name.take(MAX_NAME), age = next.age.coerceIn(MIN_AGE, MAX_AGE))
    }

    fun savePlayer() {
        val name = draft.name.trim()
        if (name.isEmpty()) {
            draft = draft.copy(step = 0)
            return
        }
        val existing = draft.id?.let { profile(it) }
        val saved = existing?.copy(name = name, age = draft.age, avatar = draft.avatar, colour = draft.colour,
            // A new age means what was learnt about difficulty no longer applies.
            offset = if (existing.age == draft.age) existing.offset else 0.0,
        ) ?: Profile(UUID.randomUUID().toString().take(8), name, draft.age, draft.avatar, draft.colour)
        profiles = if (existing == null) profiles + saved else profiles.map { if (it.id == saved.id) saved else it }
        store.saveProfiles(profiles)
        audio.effect(Sfx.SELECT)
        val forSeat = draft.forSeat
        pop()
        if (forSeat) seat(saved.id)
    }

    fun deletePlayer(id: String) {
        profiles = profiles.filterNot { it.id == id }
        store.saveProfiles(profiles)
        history.remove(id)
        store.saveHistory(history)
        // Leave the player's page, which no longer has anyone to show.
        if ((screen as? Screen.PlayerDetail)?.id == id) pop()
    }

    fun resetPlayer(id: String) {
        profiles = profiles.map {
            if (it.id == id) it.copy(stats = ProfileStats(), offset = 0.0, categoryOffsets = emptyMap()) else it
        }
        store.saveProfiles(profiles)
    }

    fun clearHistory() {
        history.clear()
        store.saveHistory(history)
    }

    // ---- settings and the app's life -------------------------------------------------------

    fun update(next: Settings) {
        settings = next
        settingsStore.save(next)
        applySettings()
    }

    private fun applySettings() {
        audio.volumes(settings.musicVolume, settings.effectsVolume)
        presenter.enabled = settings.presenter
        presenter.volume = settings.presenterVolume / 10f
        presenter.useVoice(settings.voice)
    }

    fun voices(): List<String> = presenter.voices()

    fun speakSample() = presenter.say("Hello, and welcome to Brainstorm!")

    fun toBackground() {
        background = true
        val g = game
        if (g != null && g.phase != Phase.FINISHED) setPause(true)
        presenter.stop()
        narrating = false
        audio.pause()
    }

    fun toForeground() {
        background = false
        audio.resume()
    }

    override fun onCleared() {
        presenter.release()
        audio.release()
    }

    companion object {
        const val MAX_NAME = 12
        const val MIN_AGE = 4
        const val MAX_AGE = 99
    }
}
