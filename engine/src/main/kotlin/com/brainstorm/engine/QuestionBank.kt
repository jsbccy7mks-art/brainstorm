package com.brainstorm.engine

/** A problem found while reading a question pack. */
class PackError(message: String) : Exception(message)

object Packs {
    /** A stable id from the words themselves, so it survives reordering and pack updates. */
    fun questionId(text: String, answer: String, image: String?): String {
        var h = -3750763034362895579L // FNV-1a 64-bit offset
        for (c in (normalise(text) + "|" + normalise(answer) + "|" + (image ?: ""))) {
            h = (h xor c.code.toLong()) * 1099511628211L
        }
        return java.lang.Long.toUnsignedString(h, 36)
    }

    /** Compiled once: thousands of questions pass through here as the app starts. */
    private val spaces = Regex("\\s+")

    fun normalise(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() || it == ' ' || it in "+-−×÷=?%.:/£<>°²³½¼¾" }.trim().replace(spaces, " ")

    /**
     * Reads one pack. Lines are:
     * `!pack id`, `!version n`, `!source text`, `@ category band [challenge]` headings, and
     * `difficulty|question|correct|wrong;wrong;wrong|explanation|picture`.
     * Problems are collected in [errors]; good lines are still returned.
     */
    fun parse(text: String, fileName: String, errors: MutableList<String> = mutableListOf()): List<Question> {
        var pack = fileName
        var version = 1
        var source = ""
        var category: Category? = null
        var band: AgeBand? = null
        var challenge: Challenge? = null
        val out = ArrayList<Question>()
        text.lineSequence().forEachIndexed { i, raw ->
            val line = raw.trim()
            val where = "$fileName:${i + 1}"
            when {
                line.isEmpty() || line.startsWith("#") -> {}
                line.startsWith("!pack ") -> pack = line.substring(6).trim()
                line.startsWith("!version ") -> version = line.substring(9).trim().toIntOrNull() ?: 1
                line.startsWith("!source ") -> source = line.substring(8).trim()
                line.startsWith("@ ") -> {
                    val parts = line.substring(2).trim().split(" ")
                    category = Category.byId(parts.getOrElse(0) { "" })
                    band = parts.getOrNull(1)?.toIntOrNull()?.let { AgeBand.entries.getOrNull(it) }
                    challenge = parts.getOrNull(2)?.let { Challenge.byId(it) }
                    if (category == null || band == null || (parts.size > 2 && challenge == null)) {
                        errors.add("$where: bad heading '$line'")
                    }
                }
                else -> {
                    val f = line.split("|").map { it.trim() }
                    val c = category
                    val b = band
                    val difficulty = f[0].toIntOrNull()
                    if (c == null || b == null) errors.add("$where: question before any @ heading")
                    else if (f.size < 4 || difficulty == null || difficulty !in 1..3) errors.add("$where: bad line")
                    else {
                        val wrong = f[3].split(";").map { it.trim() }.filter { it.isNotEmpty() }
                        val options = listOf(f[2]) + wrong
                        val image = f.getOrNull(5)?.takeIf { it.isNotEmpty() }
                        val trueFalse = options.size == 2 && options.toSet() == setOf("True", "False")
                        when {
                            f[1].isEmpty() || f[2].isEmpty() -> errors.add("$where: empty question or answer")
                            !trueFalse && wrong.size !in 2..3 -> errors.add("$where: needs 2 or 3 wrong answers")
                            options.map { normalise(it) }.toSet().size != options.size -> errors.add("$where: repeated option")
                            else -> out.add(
                                Question(
                                    id = questionId(f[1], f[2], image), text = f[1], options = options,
                                    explanation = f.getOrElse(4) { "" }, category = c, band = b, difficulty = difficulty,
                                    image = image, pack = pack, packVersion = version, source = source, challenge = challenge,
                                )
                            )
                        }
                    }
                }
            }
        }
        return out
    }
}

/** All loaded questions, with duplicates (same id) dropped. */
class QuestionBank(questions: List<Question>) {
    val all: List<Question> = questions.distinctBy { it.id }
    private val byId: Map<String, Question> = all.associateBy { it.id }
    fun get(id: String): Question? = byId[id]
    val size: Int get() = all.size
}
