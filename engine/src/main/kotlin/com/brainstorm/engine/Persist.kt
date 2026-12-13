package com.brainstorm.engine

/** Saving and restoring profiles and a game in progress. */
object Persist {
    private fun Any?.map(): Map<*, *> = this as? Map<*, *> ?: emptyMap<String, Any>()
    private fun Any?.list(): List<*> = this as? List<*> ?: emptyList<Any>()
    private fun Map<*, *>.int(k: String, d: Int = 0) = (this[k] as? Number)?.toInt() ?: d
    private fun Map<*, *>.long(k: String, d: Long = 0) = (this[k] as? Number)?.toLong() ?: d
    private fun Map<*, *>.double(k: String, d: Double = 0.0) = (this[k] as? Number)?.toDouble() ?: d
    private fun Map<*, *>.text(k: String, d: String = "") = this[k] as? String ?: d
    private fun Map<*, *>.ints(k: String) = this[k].list().mapNotNull { (it as? Number)?.toInt() }
    private fun Map<*, *>.texts(k: String) = this[k].list().mapNotNull { it as? String }
    private fun Map<*, *>.intMap(k: String): Map<String, Int> =
        this[k].map().entries.associate { it.key.toString() to ((it.value as? Number)?.toInt() ?: 0) }
    private fun Map<*, *>.doubleMap(k: String): Map<String, Double> =
        this[k].map().entries.associate { it.key.toString() to ((it.value as? Number)?.toDouble() ?: 0.0) }

    fun profiles(profiles: List<Profile>): String = Json.write(
        profiles.map { p ->
            val s = p.stats
            mapOf(
                "id" to p.id, "name" to p.name, "age" to p.age, "avatar" to p.avatar, "colour" to p.colour,
                "offset" to p.offset, "categoryOffsets" to p.categoryOffsets,
                "achievements" to p.achievements.toList(), "title" to p.title,
                "stats" to mapOf(
                    "gamesPlayed" to s.gamesPlayed, "gamesWon" to s.gamesWon, "highScore" to s.highScore,
                    "correct" to s.correct, "answered" to s.answered, "longestStreak" to s.longestStreak,
                    "categoryCorrect" to s.categoryCorrect, "categoryAnswered" to s.categoryAnswered,
                    "perfectRounds" to s.perfectRounds, "fastestMs" to s.fastestMs,
                ),
            )
        }
    )

    fun readProfiles(text: String): List<Profile> = Json.read(text).list().map { item ->
        val m = item.map()
        val s = m["stats"].map()
        Profile(
            id = m.text("id"), name = m.text("name"), age = m.int("age", 18), avatar = m.int("avatar"),
            colour = m.int("colour"), offset = m.double("offset"), categoryOffsets = m.doubleMap("categoryOffsets"),
            stats = ProfileStats(
                s.int("gamesPlayed"), s.int("gamesWon"), s.int("highScore"), s.int("correct"), s.int("answered"),
                s.int("longestStreak"), s.intMap("categoryCorrect"), s.intMap("categoryAnswered"),
                s.int("perfectRounds"), (s["fastestMs"] as? Number)?.toLong(),
            ),
            achievements = m.texts("achievements").toSet(), title = m["title"] as? String,
        )
    }.filter { it.id.isNotEmpty() }

    fun records(records: List<GameRecord>): String = Json.write(
        records.map { r ->
            mapOf(
                "time" to r.time, "mode" to r.mode.name, "length" to r.length.name,
                "results" to r.results.map {
                    mapOf(
                        "id" to it.profileId, "name" to it.name, "score" to it.score, "rank" to it.rank,
                        "correct" to it.correct, "answered" to it.answered,
                    )
                },
                "earned" to r.earned.map { listOf(it.first, it.second) },
            )
        }
    )

    fun readRecords(text: String): List<GameRecord> = Json.read(text).list().mapNotNull { item ->
        val m = item.map()
        val mode = GameMode.entries.firstOrNull { it.name == m.text("mode") } ?: return@mapNotNull null
        val length = GameLength.entries.firstOrNull { it.name == m.text("length") } ?: return@mapNotNull null
        GameRecord(
            m.long("time"), mode, length,
            m["results"].list().map { result ->
                val r = result.map()
                Result(r.text("id"), r.text("name"), r.int("score"), r.int("rank", 1), r.int("correct"), r.int("answered"))
            },
            m["earned"].list().mapNotNull { pair ->
                val two = pair.list()
                val id = two.getOrNull(0) as? String
                val what = two.getOrNull(1) as? String
                if (id == null || what == null) null else id to what
            },
        )
    }

    fun game(s: GameState): String = Json.write(
        mapOf(
            "version" to 1,
            "length" to s.setup.length.name,
            "timers" to s.setup.timers.name,
            "adaptive" to s.setup.adaptive,
            "season" to s.setup.season.map { it.id },
            "mode" to s.setup.mode.name,
            "mystery" to s.setup.mystery,
            "players" to s.players.map { p ->
                mapOf(
                    "profileId" to p.profileId, "name" to p.name, "age" to p.age, "avatar" to p.avatar,
                    "colour" to p.colour, "offset" to p.offset, "categoryOffsets" to p.categoryOffsets,
                    "score" to p.score, "streak" to p.streak, "missRun" to p.missRun,
                    "longestStreak" to p.longestStreak, "correct" to p.correct, "answered" to p.answered,
                    "roundScore" to p.roundScore, "roundCorrect" to p.roundCorrect,
                    "roundAnswered" to p.roundAnswered, "roundScores" to p.roundScores, "ranks" to p.ranks,
                    "perfectRounds" to p.perfectRounds, "fastestMs" to p.fastestMs,
                    "categoryCorrect" to p.categoryCorrect, "categoryAnswered" to p.categoryAnswered,
                    "lastCategory" to p.lastCategory, "lives" to p.lives, "outRotation" to p.outRotation,
                )
            },
            "rounds" to s.rounds.map {
                mapOf(
                    "type" to it.type.name, "turns" to it.turns, "perTurn" to it.perTurn,
                    "challenge" to it.challenge?.name, "category" to it.category?.id,
                )
            },
            "guesses" to s.guesses.mapKeys { it.key.toString() },
            "estimatePoints" to s.estimatePoints.mapKeys { it.key.toString() },
            "order" to s.order,
            "roundIndex" to s.roundIndex,
            "turnIndex" to s.turnIndex,
            "questionInTurn" to s.questionInTurn,
            "phase" to s.phase.name,
            "questionId" to s.questionId,
            "optionOrder" to s.optionOrder,
            "category" to s.category?.id,
            "reveal" to s.reveal?.let {
                mapOf(
                    "chosen" to it.chosen, "correct" to it.correct,
                    "base" to it.points.base, "speed" to it.points.speed, "streak" to it.points.streak,
                )
            },
            "timeLimitMs" to s.timeLimitMs,
            "timeLeftMs" to s.timeLeftMs,
            "turnCorrect" to s.turnCorrect,
            "turnPoints" to s.turnPoints,
            "turnSpeedBonus" to s.turnSpeedBonus,
            "usedIds" to s.usedIds,
            "usedAnswers" to s.usedAnswers,
            "sudden" to s.sudden?.let {
                mapOf("contenders" to it.contenders, "position" to it.position, "right" to it.right, "rotation" to it.rotation)
            },
            "tiebreakWinner" to s.tiebreakWinner,
            "perfectPlayer" to s.perfectPlayer,
        )
    )

    /** Null if the save cannot be understood, rather than a half-restored game. */
    fun readGame(text: String): GameState? = runCatching {
        val m = Json.read(text).map()
        require(m.int("version") == 1)
        val players = m["players"].list().map { item ->
            val p = item.map()
            Contestant(
                profileId = p.text("profileId"), name = p.text("name"), age = p.int("age", 18),
                avatar = p.int("avatar"), colour = p.int("colour"), offset = p.double("offset"),
                categoryOffsets = p.doubleMap("categoryOffsets"), score = p.int("score"), streak = p.int("streak"),
                missRun = p.int("missRun"), longestStreak = p.int("longestStreak"), correct = p.int("correct"),
                answered = p.int("answered"), roundScore = p.int("roundScore"),
                roundCorrect = p.int("roundCorrect"), roundAnswered = p.int("roundAnswered"),
                roundScores = p.ints("roundScores"), ranks = p.ints("ranks"), perfectRounds = p.int("perfectRounds"),
                fastestMs = (p["fastestMs"] as? Number)?.toLong(), categoryCorrect = p.intMap("categoryCorrect"),
                categoryAnswered = p.intMap("categoryAnswered"), lastCategory = p["lastCategory"] as? String,
                lives = p.int("lives", Plan.LIVES), outRotation = (p["outRotation"] as? Number)?.toInt(),
            )
        }
        val rounds = m["rounds"].list().map { item ->
            val r = item.map()
            RoundPlan(
                RoundType.valueOf(r.text("type")), r.int("turns"), r.int("perTurn"),
                (r["challenge"] as? String)?.let { Challenge.valueOf(it) },
                (r["category"] as? String)?.let { Category.byId(it) },
            )
        }
        val reveal = (m["reveal"] as? Map<*, *>)?.let {
            Reveal(it.int("chosen"), it["correct"] == true, Points(it.int("base"), it.int("speed"), it.int("streak")))
        }
        val sudden = (m["sudden"] as? Map<*, *>)?.let {
            Sudden(it.ints("contenders"), it.int("position"), it.ints("right"), it.int("rotation", 1))
        }
        val order = m.ints("order")
        require(players.size in Plan.MIN_PLAYERS..Plan.MAX_PLAYERS && rounds.isNotEmpty())
        require(order.sorted() == players.indices.toList())
        require(m.int("roundIndex") in rounds.indices)
        GameState(
            setup = GameSetup(
                GameLength.valueOf(m.text("length")), TimerMode.valueOf(m.text("timers")), m["adaptive"] == true,
                m.texts("season").mapNotNull { Category.byId(it) }.toSet(),
                GameMode.entries.firstOrNull { it.name == m["mode"] } ?: GameMode.CLASSIC,
                m["mystery"] == true,
            ),
            guesses = m.intMap("guesses").mapKeys { it.key.toInt() },
            estimatePoints = m.intMap("estimatePoints").mapKeys { it.key.toInt() },
            players = players,
            rounds = rounds,
            order = order,
            roundIndex = m.int("roundIndex"),
            turnIndex = m.int("turnIndex"),
            questionInTurn = m.int("questionInTurn"),
            phase = Phase.valueOf(m.text("phase")),
            questionId = m["questionId"] as? String,
            optionOrder = m.ints("optionOrder"),
            category = (m["category"] as? String)?.let { Category.byId(it) },
            reveal = reveal,
            timeLimitMs = m.long("timeLimitMs"),
            timeLeftMs = m.long("timeLeftMs"),
            turnCorrect = m.int("turnCorrect"),
            turnPoints = m.int("turnPoints"),
            turnSpeedBonus = m.int("turnSpeedBonus"),
            usedIds = m.texts("usedIds").toSet(),
            usedAnswers = m.texts("usedAnswers").toSet(),
            sudden = sudden,
            tiebreakWinner = (m["tiebreakWinner"] as? Number)?.toInt(),
            perfectPlayer = (m["perfectPlayer"] as? Number)?.toInt(),
        )
    }.getOrNull()
}
