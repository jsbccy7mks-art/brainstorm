package com.brainstorm.tv

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.brainstorm.engine.Achievement
import com.brainstorm.engine.Category
import com.brainstorm.engine.Challenge
import com.brainstorm.engine.GameMode
import com.brainstorm.engine.Question
import com.brainstorm.engine.TimerMode
import com.brainstorm.engine.GameEngine
import com.brainstorm.engine.GameLength
import com.brainstorm.engine.GameSetup
import com.brainstorm.engine.GameState
import com.brainstorm.engine.Phase
import com.brainstorm.engine.Profile
import com.brainstorm.engine.ProfileStats
import com.brainstorm.engine.QuestionBank
import com.brainstorm.engine.RoundType
import com.brainstorm.engine.Scoring
import com.brainstorm.engine.record
import com.brainstorm.engine.rankOf
import com.brainstorm.engine.standings
import com.brainstorm.engine.deserved
import com.brainstorm.engine.toRecord
import com.brainstorm.engine.without
import com.brainstorm.tv.audio.Audio
import com.brainstorm.tv.audio.Lines
import com.brainstorm.tv.audio.Music
import com.brainstorm.tv.audio.Presenter
import com.brainstorm.tv.audio.Sfx
import com.brainstorm.tv.data.Narration
import com.brainstorm.tv.data.Settings
import com.brainstorm.tv.data.SettingsStore
import com.brainstorm.tv.data.Store
import com.brainstorm.tv.ui.avatarUnlocked
import java.util.Calendar
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data object Modes : Screen
    data object PlayerCount : Screen
    data class Seats(val chosen: List<String> = emptyList()) : Screen
    data object Editor : Screen
    data object Length : Screen
    data object Players : Screen
    data class PlayerDetail(val id: String) : Screen
    data object Options : Screen
    data object Hall : Screen
    data object About : Screen
    data object Update : Screen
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
    val updating = Updating(app)
    val bank = QuestionBank(store.loadQuestions())
    private val history = store.history()
    private val engine = GameEngine(bank, seen = { history[it].orEmpty() })

    var settings by mutableStateOf(settingsStore.load())
        private set
    var profiles by mutableStateOf(store.profiles())
        private set
    /** Finished games, newest first. */
    var records by mutableStateOf(store.records())
        private set
    /** What was earned in the game that has just finished: who, and what. */
    var newHonours by mutableStateOf(emptyList<Pair<String, List<Achievement>>>())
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
    /** The way to play that is being set up. */
    var mode by mutableStateOf(GameMode.CLASSIC)
        private set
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
    /** True while the mystery wheel is turning. */
    var wheelTurning by mutableStateOf(false)
        private set
    /** True while a memory picture or a jar is on show, before it is hidden and the clock starts. */
    var glimpsing by mutableStateOf(false)
        private set
    /** The number dialled in so far in Closest Wins. */
    var picked by mutableIntStateOf(0)
        private set
    private var elapsed = 0L
    private var recorded = false
    private var background = false

    init {
        applySettings()
        audio.music(Music.MENU)
        updating.check(quiet = true)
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
        wheelTurning = false
        glimpsing = false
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
            // Leaving part way stops the download, so the installer can never appear over a game.
            Screen.Update -> {
                updating.cancel()
                pop()
            }
            else -> pop()
        }
        return true
    }

    fun openPlayers() = go(Screen.Players)
    fun openPlayer(id: String) = go(Screen.PlayerDetail(id))
    fun openOptions() = go(Screen.Options)
    fun openModes() = go(Screen.Modes)
    fun openHall() = go(Screen.Hall)
    fun openAbout() = go(Screen.About)

    fun openUpdate() {
        go(Screen.Update)
        updating.check(quiet = false)
    }

    /** Asks before doing something that cannot be undone. */
    fun confirm(title: String, message: String, yes: String, action: () -> Unit) =
        go(Screen.Confirm(title, message, yes) { pop(); action() })

    fun cancelConfirm() = pop()

    // ---- setting up a game -------------------------------------------------------------------

    fun play(chosen: GameMode) {
        val start = {
            mode = chosen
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
        when (mode) {
            GameMode.QUICKFIRE -> startGame(chosen, GameLength.QUICK, mode)
            GameMode.SURVIVAL -> startGame(chosen, GameLength.STANDARD, mode)
            else -> go(Screen.Length)
        }
    }

    fun chooseLength(length: GameLength) = startGame(lineUp, length, mode)

    private fun season(): Set<Category> {
        if (!settings.seasonal) return emptySet()
        val today = Calendar.getInstance()
        val month = today.get(Calendar.MONTH) + 1
        val day = today.get(Calendar.DAY_OF_MONTH)
        return Category.entries.filter { it.seasonal && it.inSeason(month, day) }.toSet()
    }

    fun startGame(ids: List<String>, length: GameLength, gameMode: GameMode = GameMode.CLASSIC) {
        val players = ids.mapNotNull { profile(it) }
        if (players.size < 2) {
            home()
            return
        }
        discardSaved()
        presenter.stop()
        lineUp = ids
        mode = gameMode
        recorded = false
        paused = false
        wheelTurning = false
        glimpsing = false
        finale = Finale.SUSPENSE
        stack.clear()
        stack.add(Screen.Home)
        stack.add(Screen.Game)
        game = null
        apply(engine.newGame(
            players,
            GameSetup(length, settings.timers, settings.adaptive, season(), gameMode, settings.mystery),
        ))
    }

    fun continueGame() {
        var saved = savedGame ?: return
        val id = saved.questionId
        // An app update may have removed the question that was on screen; deal a fresh one instead.
        if (id != null && bank.get(id) == null) {
            // Everyone has to guess at the same jar, so that go round starts again from its first player.
            val turn = if (saved.challenge == Challenge.CLOSEST) saved.turnIndex - saved.turnIndex % saved.players.size
            else saved.turnIndex
            saved = saved.copy(
                phase = Phase.HANDOVER, turnIndex = turn, questionId = null, reveal = null, guesses = emptyMap(),
            )
        }
        stack.clear()
        stack.add(Screen.Home)
        stack.add(Screen.Game)
        game = saved
        timeLeft = saved.timeLeftMs
        revealShown = saved.phase == Phase.REVEAL
        finale = Finale.SUSPENSE
        recorded = false
        wheelTurning = false
        glimpsing = saved.phase == Phase.QUESTION && needsGlimpse(engine.question(saved))
        picked = 0
        mode = saved.setup.mode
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
            picked = 0
            glimpsing = needsGlimpse(engine.question(next))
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
        if (paused || glimpsing || g.phase != Phase.QUESTION || panel !in g.optionOrder.indices) return
        presenter.stop()
        narrating = false
        audio.effect(Sfx.LOCK)
        apply(engine.answer(engine.tick(g, timeLeft), panel, elapsed))
    }

    // ---- the mystery wheel and its challenges -------------------------------------------------

    /** What can be on the wheel for the people playing. */
    fun wheelChoices(): List<Challenge> = game?.let { engine.challenges(it) }.orEmpty()

    /** [pick] lets a test ask for one challenge in particular. */
    fun spin(pick: Challenge? = null) {
        val g = game ?: return
        if (paused || !engine.needsSpin(g)) return
        presenter.stop()
        wheelTurning = true
        game = engine.spin(g, pick)
        persist()
    }

    fun wheelStopped() {
        if (!wheelTurning) return
        wheelTurning = false
        val challenge = game?.challenge ?: return
        audio.effect(Sfx.REVEAL)
        presenter.say(lines.challenge(challenge, game?.round?.category?.title))
    }

    private fun needsGlimpse(q: Question?): Boolean =
        q?.image?.let { it.startsWith("memory:") || it.startsWith("jar:") } == true

    /** How long a memory picture or jar stays up, or 0 to wait for OK. */
    fun glimpseMs(): Long {
        val g = game ?: return 0
        if (g.setup.timers == TimerMode.OFF) return 0
        val parts = engine.question(g)?.image?.split(":") ?: return 0
        val base = when {
            parts[0] == "memory" -> 1500L * parts[1].split(",").size
            g.current.age <= 9 -> 6000L
            else -> 4500L
        }
        return if (g.setup.timers == TimerMode.RELAXED) base * 2 else base
    }

    /** The picture goes away and the question begins. */
    fun glimpsed() {
        val g = game ?: return
        if (!glimpsing || paused || g.phase != Phase.QUESTION) return
        glimpsing = false
        audio.effect(Sfx.WHOOSH)
        read(g)
    }

    fun dial(by: Int) {
        if (paused || glimpsing) return
        val next = (picked + by).coerceIn(0, MAX_GUESS)
        if (next != picked) audio.effect(Sfx.MOVE, 0.6f)
        picked = next
    }

    /** Locks in the number dialled in for Closest Wins. */
    fun guess() {
        val g = game ?: return
        if (paused || glimpsing || g.phase != Phase.QUESTION || g.challenge != Challenge.CLOSEST) return
        // Nothing dialled yet, so a stray press does not lock in a nought.
        if (picked <= 0) return
        presenter.stop()
        narrating = false
        audio.effect(Sfx.LOCK)
        apply(engine.guess(engine.tick(g, timeLeft), picked))
    }

    /** Moves the clock on. Called for every frame while a question is on screen. */
    fun tick(ms: Long) {
        val g = game ?: return
        if (g.phase != Phase.QUESTION || paused || narrating || glimpsing || background) return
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
            val stopped = engine.tick(g, 0)
            // A number already dialled in still counts when the clock runs out.
            apply(if (g.challenge == Challenge.CLOSEST && picked > 0) engine.guess(stopped, picked) else engine.timeUp(stopped))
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
        // The fast rounds keep moving, so the presenter stays brief there.
        val quick = g.roundType == RoundType.LIGHTNING || g.roundType == RoundType.QUICKFIRE
        val explain = settings.explanations && reads(player.age) && !quick
        val out = if (g.survival && g.sudden == null && !reveal.correct && player.lives == 0) " " + lines.knockedOut(player.name) else ""
        presenter.say((if (explain) "$line ${q.explanation}" else line) + out)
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
        startGame(g.players.map { it.profileId }, g.setup.length, g.setup.mode)
    }

    /** Whether the finished game had lengths to choose from. */
    fun hasLengths(gameMode: GameMode): Boolean = gameMode == GameMode.CLASSIC || gameMode == GameMode.CHAOS

    fun changeGame() {
        val g = game ?: return
        lineUp = g.players.map { it.profileId }
        seatCount = lineUp.size
        mode = g.setup.mode
        home()
        go(if (hasLengths(mode)) Screen.Length else Screen.Modes)
    }

    fun setPause(on: Boolean) {
        val g = game ?: return
        if (g.phase == Phase.FINISHED) return
        paused = on
        presenter.stop()
        narrating = false
        wheelTurning = false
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
        honour(g)
        lastChampion = winners(g).joinToString(" & ")
        settingsStore.lastChampion = lastChampion
        store.clearGame()
        savedGame = null
    }

    /** Hands out achievements and adds the game to the history. */
    private fun honour(g: GameState) {
        val earned = ArrayList<Pair<String, List<Achievement>>>()
        val pairs = ArrayList<Pair<String, String>>()
        profiles = profiles.map { profile ->
            val index = g.players.indexOfFirst { it.profileId == profile.id }
            if (index < 0) return@map profile
            val fresh = g.deserved(index, profile.stats).filter { it.id !in profile.achievements }
            if (fresh.isEmpty()) return@map profile
            earned.add(profile.name to fresh)
            fresh.forEach { pairs.add(profile.id to it.id) }
            profile.copy(achievements = profile.achievements + fresh.map { it.id })
        }
        store.saveProfiles(profiles)
        newHonours = earned
        records = (listOf(g.toRecord(System.currentTimeMillis(), pairs)) + records).take(MAX_RECORDS)
        store.saveRecords(records)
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
            RoundType.MYSTERY -> Music.PICTURE
            RoundType.QUICKFIRE -> Music.LIGHTNING
            RoundType.SURVIVAL -> Music.FINAL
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
                if (glimpsing) {
                    narrating = false
                    presenter.say(lines.lookCarefully(s.current.name))
                } else read(s)
            }
            Phase.ESTIMATE_REVEAL -> {
                narrating = false
                audio.effect(Sfx.REVEAL)
                val nearest = s.estimatePoints.filterValues { it == Scoring.CLOSEST_WIN }.keys.map { s.players[it].name }
                presenter.say(lines.estimate(engine.question(s)?.answer.orEmpty(), nearest))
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
        narrating = true
        presenter.say(lines.question(q, s.optionOrder, guessing = s.challenge == Challenge.CLOSEST)) { narrating = false }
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
        forgetRecords(id)
        // Leave the player's page, which no longer has anyone to show.
        if ((screen as? Screen.PlayerDetail)?.id == id) pop()
    }

    fun resetPlayer(id: String) {
        profiles = profiles.map {
            if (it.id != id) it else it.copy(
                stats = ProfileStats(), offset = 0.0, categoryOffsets = emptyMap(), achievements = emptySet(),
                title = null,
                // A picture that had to be earned goes back with the achievements.
                avatar = if (avatarUnlocked(it.avatar, emptySet())) it.avatar else 0,
            )
        }
        store.saveProfiles(profiles)
        history.remove(id)
        store.saveHistory(history)
        forgetRecords(id)
    }

    private fun forgetRecords(id: String) {
        records = records.without(id)
        store.saveRecords(records)
    }

    /** Wipes the Hall of Fame. Players keep their own figures and achievements. */
    fun clearGames() {
        records = emptyList()
        store.saveRecords(records)
    }

    /** Moves on to the next title the player has earned, or to none. */
    fun nextTitle(id: String) {
        val p = profile(id) ?: return
        val choices: List<String?> = listOf<String?>(null) + Achievement.entries.map { it.id }.filter { it in p.achievements }
        val next = choices[(choices.indexOf(p.title).coerceAtLeast(0) + 1) % choices.size]
        profiles = profiles.map { if (it.id == id) it.copy(title = next) else it }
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
        const val MAX_GUESS = 199
        const val MAX_RECORDS = 200
    }
}
