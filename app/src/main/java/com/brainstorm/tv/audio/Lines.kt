package com.brainstorm.tv.audio

import com.brainstorm.engine.Challenge
import com.brainstorm.engine.Format
import com.brainstorm.engine.Question
import com.brainstorm.engine.RoundType
import kotlin.random.Random

/** What the presenter says. Several wordings for each moment, never the same one twice running. */
class Lines(private val random: Random = Random.Default) {
    private val last = HashMap<String, Int>()

    private fun pick(key: String, vararg options: String): String {
        var i = random.nextInt(options.size)
        if (options.size > 1 && i == last[key]) i = (i + 1) % options.size
        last[key] = i
        return options[i]
    }

    private fun list(names: List<String>): String =
        if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString(", ") + " and " + names.last()

    fun welcome(names: List<String>): String = pick(
        "welcome",
        "Welcome to Brainstorm! Tonight's contestants are ${list(names)}. Everyone has a chance to win.",
        "Hello and welcome to Brainstorm! Playing tonight: ${list(names)}. Good luck, everyone!",
        "It's time for Brainstorm! Please welcome ${list(names)}!",
    )

    fun round(number: Int, total: Int, type: RoundType): String {
        val intro = when {
            total == 1 -> "Here we go."
            number == total -> "And now, the last round."
            else -> "Round $number."
        }
        val about = when (type) {
            RoundType.BRAIN_POWER -> "Brain Power. Questions picked just for you."
            RoundType.LIGHTNING -> "The Lightning Round. Answer fast!"
            RoundType.PICTURE -> "Picture This. Look very closely."
            RoundType.CHOICE -> "Your Choice. Pick a category you love."
            RoundType.FINAL -> "The Final Storm. Harder questions, bigger points. Anything can happen."
            RoundType.MYSTERY -> "The Mystery Round. Spin the wheel!"
            RoundType.QUICKFIRE -> "Quickfire. Think fast!"
            RoundType.SURVIVAL -> "Last Brain Standing. Three lives each. Stay in the game!"
            RoundType.SUDDEN_DEATH -> "Sudden Death!"
        }
        return "$intro $about"
    }

    fun challenge(challenge: Challenge, category: String?): String =
        if (challenge == Challenge.CATEGORY && category != null) "Category Clash! Everyone gets $category."
        else "${challenge.title}! ${challenge.blurb}"

    fun lookCarefully(name: String): String = pick("look", "Look carefully, $name!", "Eyes on the screen, $name!")

    fun knockedOut(name: String): String = "That was the last life. $name is out."

    fun estimate(answer: String, nearest: List<String>): String = when (nearest.size) {
        0 -> "There were $answer. Nobody scores this time."
        else -> "There were $answer. ${list(nearest)} ${if (nearest.size == 1) "was" else "were"} closest!"
    }

    /** A question read aloud. When [guessing], its one "choice" is the answer and must not be said. */
    fun question(q: Question, order: List<Int>, guessing: Boolean): String = q.text + when {
        guessing || q.options.any { it.startsWith("@") } -> ""
        q.format == Format.TRUE_FALSE -> " True, or false?"
        else -> " " + order.joinToString(". ") { q.options[it] } + "."
    }

    fun handover(name: String): String = pick(
        "handover",
        "$name, it's your turn. Pass the remote to $name.",
        "Over to you, $name!",
        "$name, you're up. Press OK when you're ready.",
        "Next to play, it's $name.",
    )

    fun correct(name: String, streak: Int): String = when {
        streak >= 5 -> pick("hot", "$name is unstoppable! $streak in a row!", "Incredible! That's $streak in a row for $name.")
        streak >= 3 -> pick("streak", "That's $streak in a row, $name!", "$name is on fire!")
        else -> pick(
            "correct", "Correct!", "That's right, $name!", "Spot on!", "Brilliant, $name!", "Yes! Well done.",
            "Great answer!", "You've got it!",
        )
    }

    fun wrong(answer: String?): String {
        val start = pick("wrong", "Not quite.", "Good try.", "Ooh, close one.", "Not this time.", "Unlucky.")
        return if (answer == null) start else "$start The answer is $answer."
    }

    fun timeUp(answer: String?): String = if (answer == null) "Time's up!" else "Time's up! The answer is $answer."

    fun lightningDone(name: String, right: Int, asked: Int): String = when (right) {
        asked -> "A clean sweep! All $asked for $name!"
        0 -> "A tricky set, $name. The next one could be yours."
        else -> "$right out of $asked for $name."
    }

    fun leaderboard(leader: String, closeRace: Boolean): String = if (closeRace) {
        pick("board", "It's very close. $leader is just ahead.", "There's hardly anything in it! $leader leads.")
    } else {
        pick("board", "Here are the scores. $leader is in the lead.", "$leader leads the way, but it's not over yet.")
    }

    fun suddenDeath(names: List<String>): String =
        "We have a tie! ${list(names)} go to sudden death. One question each."

    fun drumroll(): String = pick("final", "What a game! The winner of Brainstorm is...", "The scores are in. Tonight's champion is...")

    fun winner(names: List<String>): String = if (names.size == 1) {
        "${names[0]}! Congratulations, ${names[0]}, you are the Brainstorm champion!"
    } else {
        "It's a draw! ${list(names)} share the crown!"
    }
}
