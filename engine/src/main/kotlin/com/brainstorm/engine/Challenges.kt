package com.brainstorm.engine

import kotlin.random.Random

/**
 * Mystery challenges that can be made up by rule: sums, sequences, patterns, memory sets, hidden
 * pictures and jars to count. They are built the same way every time the game starts, so a saved
 * game finds its question again. The written challenges (riddles and so on) live in the packs.
 */
object Challenges {
    private val animals = listOf(
        "bear", "bee", "butterfly", "cat", "dog", "duck", "elephant", "fish", "fox", "frog", "giraffe", "lion",
        "monkey", "octopus", "owl", "panda", "penguin", "pig", "rabbit", "snail", "snake", "turtle", "whale", "zebra",
    ).map { "animal_$it" to it.replaceFirstChar(Char::uppercase) }
    private val objects = listOf(
        "apple", "balloon", "banana", "bicycle", "car", "clock", "cup", "drum", "football", "glasses", "guitar",
        "house", "key", "lightbulb", "rocket", "scissors", "tree", "umbrella",
    ).map { "obj_$it" to it.replaceFirstChar(Char::uppercase) }
    private val shapes = listOf(
        "circle", "diamond", "heart", "hexagon", "oval", "pentagon", "rectangle", "square", "star", "triangle",
    ).map { "shape_$it" to it.replaceFirstChar(Char::uppercase) }
    private val landmarks = listOf(
        "land_bigben" to "Big Ben", "land_colosseum" to "Colosseum", "land_eiffel" to "Eiffel Tower",
        "land_fuji" to "Mount Fuji", "land_liberty" to "Statue of Liberty", "land_opera" to "Sydney Opera House",
        "land_pisa" to "Tower of Pisa", "land_pyramids" to "The Pyramids", "land_sphinx" to "The Sphinx",
        "land_stonehenge" to "Stonehenge", "land_tajmahal" to "Taj Mahal", "land_towerbridge" to "Tower Bridge",
    )

    // Each age gets its own questions: the same sum or picture is never filed under two of them.
    fun all(): List<Question> {
        val used = HashSet<String>()
        return AgeBand.entries.flatMap { band ->
            (numbers(band) + sequences(band) + patterns(band) + memory(band) + hidden(band) + jars(band))
                .filter { used.add("${it.text}|${it.image}") }
        }
    }

    /** A separate stream for each kind and age, so changing one never reshuffles the others. */
    private fun random(challenge: Challenge, band: AgeBand) = Random(9000 + challenge.ordinal * 100 + band.ordinal)

    private fun make(
        challenge: Challenge, band: AgeBand, difficulty: Int, category: Category, text: String,
        options: List<String>, explanation: String, image: String? = null,
    ) = Question(
        // The picture and the choices are part of what makes these different from each other.
        id = Packs.questionId(text, options.joinToString(";"), image),
        text = text, options = options, explanation = explanation, category = category, band = band,
        difficulty = difficulty, image = image, pack = "made", challenge = challenge,
    )

    /** Three wrong numbers close to the right one, never below zero. */
    private fun near(answer: Int, random: Random, spread: Int): List<String> {
        val wrong = LinkedHashSet<Int>()
        var reach = spread.coerceAtLeast(2)
        var tries = 0
        while (wrong.size < 3) {
            val v = answer + random.nextInt(-reach, reach + 1)
            if (v != answer && v >= 0) wrong.add(v)
            if (++tries % 20 == 0) reach++
        }
        return wrong.map { it.toString() }
    }

    /** Draws until there are [count] different questions, or the well runs dry. */
    private fun collect(count: Int, draw: (Int) -> Question): List<Question> {
        val out = LinkedHashMap<String, Question>()
        var i = 0
        while (out.size < count && i < count * 8) {
            val q = draw(i++)
            // Never the same question or picture twice, even with different choices.
            out.putIfAbsent("${q.text}|${q.image}", q)
        }
        return out.values.toList()
    }

    private fun numbers(band: AgeBand): List<Question> {
        val r = random(Challenge.NUMBERS, band)
        return collect(36) { i ->
            val d = i % 3 + 1
            val (text, answer, why) = when (band) {
                AgeBand.TINY -> {
                    val a = r.nextInt(1, 2 + d)
                    val b = r.nextInt(1, 2 + d)
                    if (r.nextBoolean() || a == b) Triple("What is $a + $b?", a + b, "$a and $b more makes ${a + b}.")
                    else Triple("What is ${maxOf(a, b)} take away ${minOf(a, b)}?", maxOf(a, b) - minOf(a, b),
                        "Start at ${maxOf(a, b)} and count back ${minOf(a, b)}.")
                }
                AgeBand.JUNIOR -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(6, 12 * d); val b = r.nextInt(5, 10 * d); Triple("What is $a + $b?", a + b, "$a + $b = ${a + b}.") }
                    1 -> { val a = r.nextInt(12, 14 * d + 6); val b = r.nextInt(3, a - 2); Triple("What is $a − $b?", a - b, "$a − $b = ${a - b}.") }
                    else -> { val a = listOf(2, 5, 10, 3)[r.nextInt(1 + d)]; val b = r.nextInt(2, 11); Triple("What is $a × $b?", a * b, "$b lots of $a make ${a * b}.") }
                }
                AgeBand.TWEEN -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(3 + d, 8 + d * 2); val b = r.nextInt(4, 13); Triple("What is $a × $b?", a * b, "$a × $b = ${a * b}.") }
                    1 -> { val a = r.nextInt(3, 8 + d); val b = r.nextInt(4, 13); Triple("What is ${a * b} ÷ $a?", b, "$a × $b = ${a * b}.") }
                    else -> { val a = r.nextInt(3, 6 + d); val b = r.nextInt(3, 9); val c = r.nextInt(2, 20); Triple("What is $a × $b + $c?", a * b + c, "Multiply first: ${a * b} + $c.") }
                }
                AgeBand.TEEN -> when (r.nextInt(3)) {
                    0 -> { val p = listOf(10, 25, 50, 20, 15, 5)[r.nextInt(2 * d)]; val n = r.nextInt(2, 6 + d * 3) * 20; Triple("What is $p% of $n?", n * p / 100, "10% of $n is ${n / 10}.") }
                    1 -> { val x = r.nextInt(4, 15 * d); val a = r.nextInt(5, 30); Triple("If x + $a = ${x + a}, what is x?", x, "${x + a} − $a = $x.") }
                    else -> { val x = r.nextInt(3, 8 + d * 2); Triple("What is $x squared?", x * x, "$x × $x = ${x * x}.") }
                }
                AgeBand.YOUTH -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(2, 4 + d); val x = r.nextInt(3, 13); val b = r.nextInt(2, 15); Triple("If ${a}x − $b = ${a * x - b}, what is x?", x, "${a}x = ${a * x}, so x = $x.") }
                    1 -> { val p = listOf(15, 35, 40, 60, 75, 12)[r.nextInt(2 * d)]; val n = r.nextInt(2, 8 + d * 3) * 100; Triple("What is $p% of $n?", n * p / 100, "1% of $n is ${n / 100}.") }
                    else -> { val a = r.nextInt(9, 12 + d * 2); val b = r.nextInt(2, 5); Triple("What is $a² − $b³?", a * a - b * b * b, "${a * a} − ${b * b * b}.") }
                }
                AgeBand.ADULT -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(12, 16 + d * 6); val b = r.nextInt(4, 10); val c = r.nextInt(11, 40); Triple("What is $a × $b − $c?", a * b - c, "${a * b} − $c.") }
                    1 -> { val p = listOf(15, 35, 45, 65, 17, 12)[r.nextInt(2 * d)]; val n = r.nextInt(2, 6 + d * 2) * 100; Triple("What is $p% of $n?", n * p / 100, "1% of $n is ${n / 100}.") }
                    else -> { val x = r.nextInt(6, 12 + d * 3); val a = r.nextInt(2, 6); val b = r.nextInt(3, 25); Triple("Think of $x, times it by $a, add $b. What do you get?", x * a + b, "${x * a} + $b.") }
                }
            }
            val spread = if (answer < 12) 3 else if (answer < 100) 6 else 20
            make(Challenge.NUMBERS, band, d, Category.MATHS, text, listOf("$answer") + near(answer, r, spread), why)
        }
    }

    private fun sequences(band: AgeBand): List<Question> {
        val r = random(Challenge.NEXT, band)
        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val months = listOf(
            "January", "February", "March", "April", "May", "June", "July", "August", "September", "October",
            "November", "December",
        )

        fun numeric(d: Int, terms: List<Int>, answer: Int, why: String): Question = make(
            Challenge.NEXT, band, d, Category.LOGIC, "What comes next?  ${terms.joinToString(", ")}, …",
            listOf("$answer") + near(answer, r, if (answer < 12) 3 else if (answer < 100) 7 else 25), why,
        )

        fun words(d: Int, run: List<String>, answer: String, others: List<String>, why: String): Question = make(
            Challenge.NEXT, band, d, Category.LOGIC, "What comes next?  ${run.joinToString(", ")}, …",
            listOf(answer) + others.filter { it != answer && it !in run }.shuffled(r).take(3), why,
        )

        fun letters(d: Int, step: Int): Question {
            val start = r.nextInt(0, 26 - step * 4)
            val run = (0 until 4).map { ('A' + start + it * step).toString() }
            val answer = 'A' + start + 4 * step
            val others = ('A'..'Z').map { it.toString() }
            val why = if (step == 1) "It is the alphabet." else "Jump $step letters each time."
            return words(d, run, answer.toString(), others, why)
        }

        return collect(24) { i ->
            val d = i % 3 + 1
            when (band) {
                AgeBand.TINY -> if (i % 4 == 3) letters(d, 1) else {
                    val start = r.nextInt(1, 2 + d * 2)
                    numeric(d, listOf(start, start + 1, start + 2), start + 3, "Keep counting up by one.")
                }
                AgeBand.JUNIOR -> when (r.nextInt(3)) {
                    0 -> { val s = listOf(2, 5, 10)[r.nextInt(3)]; val a = s * r.nextInt(1, 3 + d); numeric(d, listOf(a, a + s, a + 2 * s), a + 3 * s, "Count up in ${s}s.") }
                    1 -> { val a = r.nextInt(10, 12 + d * 6); numeric(d, listOf(a, a - 1, a - 2), a - 3, "Count backwards by one.") }
                    else -> { val a = r.nextInt(0, 4); words(d, days.subList(a, a + 3), days[a + 3], days, "They are days of the week, in order.") }
                }
                AgeBand.TWEEN -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(1, 3 + d); numeric(d, listOf(a, a * 2, a * 4, a * 8), a * 16, "Double each time.") }
                    1 -> { val s = r.nextInt(6, 9 + d * 2); val a = r.nextInt(1, 20); numeric(d, listOf(a, a + s, a + 2 * s, a + 3 * s), a + 4 * s, "Add $s each time.") }
                    else -> { val a = r.nextInt(0, 8); words(d, months.subList(a, a + 3), months[a + 3], months, "They are months, in order.") }
                }
                AgeBand.TEEN -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(1, 4 + d * 2); numeric(d, (0..3).map { (a + it) * (a + it) }, (a + 4) * (a + 4), "Square numbers.") }
                    1 -> { val a = r.nextInt(1, 20); val s = r.nextInt(1, 3 + d); val t = generateSequence(a to s) { (v, step) -> (v + step) to (step + 1) }.map { it.first }.take(5).toList(); numeric(d, t.take(4), t[4], "The gap grows by one each time.") }
                    else -> letters(d, 1 + d)
                }
                AgeBand.YOUTH -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(1, 6); val b = a + r.nextInt(1, 3 + d); val t = generateSequence(a to b) { (x, y) -> y to (x + y) }.map { it.first }.take(6).toList(); numeric(d, t.take(5), t[5], "Add the last two together.") }
                    1 -> { val a = r.nextInt(1, 3 + d); numeric(d, (0..3).map { val n = a + it; n * n * n }, (a + 4) * (a + 4) * (a + 4), "Cube numbers.") }
                    else -> { val a = r.nextInt(2, 5 + d); numeric(d, listOf(a, a * 3, a * 9, a * 27), a * 81, "Multiply by three each time.") }
                }
                AgeBand.ADULT -> when (r.nextInt(3)) {
                    0 -> { val a = r.nextInt(1, 9); val b = r.nextInt(20, 40); val s = r.nextInt(2, 3 + d); numeric(d, listOf(a, b, a + s, b - s, a + 2 * s, b - 2 * s), a + 3 * s, "Two sequences take turns: one goes up, one goes down.") }
                    1 -> { val a = r.nextInt(2, 6 + d * 3); numeric(d, (0..3).map { val n = a + it; n * n + 1 }, (a + 4) * (a + 4) + 1, "Each is a square number plus one.") }
                    else -> { val a = r.nextInt(1, 6); val t = generateSequence(a) { it * 2 + d }.take(6).toList(); numeric(d, t.take(5), t[5], "Double it and add $d.") }
                }
            }
        }
    }

    private fun patterns(band: AgeBand): List<Question> {
        val r = random(Challenge.PATTERN, band)
        // Each letter is a different picture; the last place is the gap.
        val shapesFor = when (band) {
            AgeBand.TINY -> listOf("ABABA", "ABABAB", "AABAAB")
            AgeBand.JUNIOR -> listOf("AABAAB", "ABCABC", "ABBABB")
            AgeBand.TWEEN -> listOf("ABBAABB", "ABCCABCC", "AABBCCAA")
            AgeBand.TEEN -> listOf("ABAABAAAB", "ABCBABCB", "AABCAABC")
            AgeBand.YOUTH -> listOf("ABCCBAABC", "ABBCCCABB", "ABCDABCD")
            AgeBand.ADULT -> listOf("ABCCBAABCC", "ABBCCCAB", "ABCDDCBAAB")
        }
        val pool = if (band.ordinal <= 1) shapes else shapes + objects
        return collect(24) { i ->
            val d = i % 3 + 1
            val form = shapesFor[d - 1]
            val picked = pool.shuffled(r).take(4)
            val art = picked.map { it.first }
            val items = form.dropLast(1).map { art[it - 'A'] }
            val answer = picked[form.last() - 'A']
            val wrong = (picked.filter { it != answer } + pool.filter { it !in picked }.shuffled(r)).take(3)
            make(
                Challenge.PATTERN, band, d, Category.LOGIC, "What goes in the gap?",
                (listOf(answer) + wrong).map { "@${it.first}=${it.second}" },
                "${answer.second} keeps the pattern going.",
                "seq:" + (items + "?").joinToString(","),
            )
        }
    }

    private fun memory(band: AgeBand): List<Question> {
        val r = random(Challenge.MEMORY, band)
        val size = 3 + band.ordinal
        val pool = animals + objects
        return collect(24) { i ->
            val d = i % 3 + 1
            val shown = pool.shuffled(r).take(size)
            val image = "memory:" + shown.joinToString(",") { it.first }
            if (band.ordinal >= 2 && i % 3 == 2) {
                // Where something was is harder than whether it was there.
                val at = r.nextInt(shown.size)
                val place = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth")[at]
                val answer = shown[at]
                make(
                    Challenge.MEMORY, band, d, Category.LOGIC, "Which one was $place, counting from the left?",
                    (listOf(answer) + shown.filter { it != answer }.shuffled(r).take(3)).map { "@${it.first}=${it.second}" },
                    "${answer.second} was $place.", image,
                )
            } else {
                val missing = pool.filter { it !in shown }.random(r)
                make(
                    Challenge.MEMORY, band, d, Category.LOGIC, "Which one was NOT there?",
                    (listOf(missing) + shown.shuffled(r).take(if (size > 3) 3 else 2)).map { "@${it.first}=${it.second}" },
                    "There was no ${missing.second.lowercase()}.", image,
                )
            }
        }
    }

    private fun hidden(band: AgeBand): List<Question> {
        val r = random(Challenge.HIDDEN, band)
        val grid = 3 + band.ordinal
        fun hide(d: Int, pool: List<Pair<String, String>>, answer: Pair<String, String>, category: Category) = make(
            Challenge.HIDDEN, band, d, category, "Something is hiding. What is it?",
            (listOf(answer) + pool.filter { it != answer }.shuffled(r).take(3)).map { it.second },
            "The answer was ${answer.second}.",
            "hidden:${answer.first}:$grid",
        )
        return collect(24) { i ->
            val d = i % 3 + 1
            when {
                band.ordinal <= 1 -> {
                    val pool = if (i % 2 == 0) animals else objects
                    hide(d, pool, pool.random(r), if (i % 2 == 0) Category.ANIMALS else Category.EVERYDAY)
                }
                i % 2 == 0 -> hide(d, landmarks, landmarks.random(r), Category.LANDMARKS)
                else -> hide(d, animals, animals.random(r), Category.ANIMALS)
            }
        }
    }

    private fun jars(band: AgeBand): List<Question> {
        val r = random(Challenge.CLOSEST, band)
        val range = when (band) {
            AgeBand.TINY -> 6..15
            AgeBand.JUNIOR -> 12..28
            else -> 22..60
        }
        val things = listOf(
            "shape_star" to "stars", "obj_apple" to "apples", "obj_balloon" to "balloons", "animal_bee" to "bees",
            "obj_football" to "footballs", "animal_fish" to "fish", "shape_heart" to "hearts",
        )
        return collect(24) { i ->
            val (art, name) = things[r.nextInt(things.size)]
            val count = r.nextInt(range.first, range.last + 1)
            make(
                Challenge.CLOSEST, band, i % 3 + 1, Category.MATHS, "How many $name did you see?", listOf("$count"),
                "There were $count.", "jar:$art:$count",
            )
        }
    }
}
