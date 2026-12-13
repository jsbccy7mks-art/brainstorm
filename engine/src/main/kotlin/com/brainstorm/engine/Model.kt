package com.brainstorm.engine

/** Starting age groups. They set where a player begins, not a hard limit (see [Ability]). */
enum class AgeBand(val label: String, val min: Int, val max: Int) {
    TINY("4–6", 4, 6),
    JUNIOR("7–9", 7, 9),
    TWEEN("10–12", 10, 12),
    TEEN("13–15", 13, 15),
    YOUTH("16–17", 16, 17),
    ADULT("18+", 18, 120);

    companion object {
        fun of(age: Int): AgeBand = entries.firstOrNull { age <= it.max } ?: ADULT
    }
}

/**
 * Question categories. Adding one here (and questions that use its [id]) is all it takes.
 * [minAge] hides a category from players who are too young for it.
 */
enum class Category(val id: String, val title: String, val minAge: Int, val emoji: String) {
    GENERAL("general", "General Knowledge", 7, "💡"),
    ANIMALS("animals", "Animals & Nature", 4, "🐾"),
    COLOURS("colours", "Colours & Shapes", 4, "🎨"),
    SCIENCE("science", "Science", 7, "🔬"),
    MATHS("maths", "Numbers & Maths", 4, "🔢"),
    GEOGRAPHY("geography", "Geography", 7, "🌍"),
    HISTORY("history", "History", 10, "🏰"),
    SCREEN("screen", "Movies & TV", 4, "🎬"),
    MUSIC("music", "Music", 4, "🎵"),
    GAMING("gaming", "Gaming", 7, "🎮"),
    SPORTS("sports", "Sport", 7, "🏅"),
    FOOTBALL("football", "Football", 7, "⚽"),
    FOOD("food", "Food & Drink", 4, "🍎"),
    TECH("tech", "Technology", 10, "💻"),
    LOGIC("logic", "Logic & Puzzles", 4, "🧩"),
    SPACE("space", "Space", 7, "🚀"),
    BOOKS("books", "Books & Stories", 4, "📚"),
    LANDMARKS("landmarks", "Famous Landmarks", 10, "🗼"),
    EVERYDAY("everyday", "Everyday Knowledge", 4, "🏠"),
    CHRISTMAS("christmas", "Christmas", 4, "🎄"),
    HALLOWEEN("halloween", "Halloween", 4, "🎃");

    val seasonal: Boolean get() = this == CHRISTMAS || this == HALLOWEEN

    /** Whether a seasonal category is in season on this date. Other categories always are. */
    fun inSeason(month: Int, day: Int): Boolean = when (this) {
        CHRISTMAS -> (month == 11 && day >= 20) || month == 12 || (month == 1 && day <= 6)
        HALLOWEEN -> month == 10 || (month == 11 && day <= 2)
        else -> true
    }

    companion object {
        fun byId(id: String): Category? = entries.firstOrNull { it.id == id }
    }
}

enum class Format { CHOICE, TRUE_FALSE, PICTURE }

/** The ways to play. */
enum class GameMode(val title: String, val blurb: String) {
    CLASSIC("Classic Brainstorm", "The full game show, round by round"),
    QUICKFIRE("Quickfire", "Fast questions, short clocks, straight to the winner"),
    SURVIVAL("Last Brain Standing", "Three lives each. The last one in wins"),
    CHAOS("Total Chaos", "The wheel decides what comes next"),
}

/** What the mystery wheel can land on. [id] is how question packs name it. */
enum class Challenge(val id: String, val title: String, val blurb: String, val emoji: String) {
    TRUE_FALSE("truefalse", "True or False", "Is it true, or is it made up?", "👍"),
    ODD_ONE_OUT("odd", "Odd One Out", "One of these does not belong", "🔍"),
    MEMORY("memory", "Memory Challenge", "Look hard, then it vanishes", "🧠"),
    YEAR("year", "When Was It?", "Dates, years and what came first", "📅"),
    NUMBERS("numbers", "Number Puzzle", "Crack the sum", "🔢"),
    RIDDLE("riddle", "Riddles", "Work out what it is", "❓"),
    PATTERN("pattern", "Complete the Pattern", "What goes in the gap?", "🔷"),
    CLOSEST("closest", "Closest Wins", "Count them if you can, guess if you can't", "🎯"),
    NEXT("next", "What Comes Next?", "Finish the sequence", "⏩"),
    HIDDEN("hidden", "Hidden Picture", "Name it before it is all showing", "🎁"),
    CATEGORY("category", "Category Clash", "One subject for everybody", "⭐"),
    ;

    companion object {
        fun byId(id: String): Challenge? = entries.firstOrNull { it.id == id }
    }
}

/** One question. The correct answer is always [options]`[0]`; the screen shuffles them. */
data class Question(
    val id: String,
    val text: String,
    val options: List<String>,
    val explanation: String,
    val category: Category,
    val band: AgeBand,
    /** 1 (easier) to 3 (harder) within the band. */
    val difficulty: Int,
    val image: String? = null,
    val pack: String = "",
    val packVersion: Int = 1,
    val source: String = "",
    /** Set for questions that only appear when the mystery wheel lands on this challenge. */
    val challenge: Challenge? = null,
) {
    val format: Format = when {
        image != null || options.any { it.startsWith("@") } -> Format.PICTURE
        options.size == 2 && options.toSet() == setOf("True", "False") -> Format.TRUE_FALSE
        else -> Format.CHOICE
    }

    /** Where this sits on the single difficulty scale: band number plus a fraction. */
    val rating: Double get() = band.ordinal + (difficulty - 1) / 3.0

    val minAge: Int get() = (band.min - if (difficulty == 1) 2 else 0).coerceAtLeast(4)
    val maxAge: Int get() = if (band == AgeBand.ADULT) 120 else band.max + 3

    val answer: String get() = options[0]

    /** Null for answers that are too common to mean two questions are the same (numbers, true or false). */
    val answerKey: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (format == Format.TRUE_FALSE) return@lazy null
        val plain = Packs.normalise(answer.substringAfter('='))
        if (plain.length < 3 || plain.any { it.isDigit() }) null else plain
    }
}

enum class RoundType(val title: String, val points: Int, val tagline: String) {
    BRAIN_POWER("Brain Power", 100, "Questions picked just for you"),
    LIGHTNING("Lightning Round", 100, "Answer fast before the clock runs out"),
    PICTURE("Picture This", 150, "Look closely"),
    CHOICE("Your Choice", 200, "Pick your own category"),
    FINAL("The Final Storm", 300, "Everything to play for"),
    MYSTERY("Mystery Round", 150, "Spin the wheel to find out"),
    QUICKFIRE("Quickfire", 100, "No hanging about"),
    SURVIVAL("Last Brain Standing", 100, "Three lives each, one winner"),
    SUDDEN_DEATH("Sudden Death", 0, "One question each until there is a winner"),
}

enum class TimerMode(val title: String) { NORMAL("Normal"), RELAXED("Double time"), OFF("No timers") }

enum class GameLength(val title: String, val blurb: String) {
    QUICK("Quick Game", "Short and sharp, with a finale"),
    STANDARD("Standard Game", "All five rounds"),
    MARATHON("Marathon", "The full game show"),
}
