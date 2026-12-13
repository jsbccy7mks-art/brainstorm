package com.brainstorm.tv.data

import android.content.Context
import android.util.Log
import com.brainstorm.engine.Challenges
import com.brainstorm.engine.GameRecord
import com.brainstorm.engine.GameState
import com.brainstorm.engine.Json
import com.brainstorm.engine.Persist
import com.brainstorm.engine.Profile
import com.brainstorm.engine.Question
import com.brainstorm.engine.Packs
import java.io.File
import java.util.concurrent.Executors

/** Player profiles, the game in progress and which questions each player has seen, all kept on the device. */
class Store(context: Context) {
    private val dir: File = context.filesDir
    private val assets = context.applicationContext.assets
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "store").apply { isDaemon = true } }

    private fun read(name: String): String? = runCatching {
        File(dir, name).takeIf { it.exists() }?.readText()
    }.getOrNull()

    /** Written beside the real file and then swapped in, so a power cut never leaves half a file. */
    private fun write(name: String, text: String?) = writeLater(name) { text }

    /** [content] is put together away from the screen, for the files that grow large. */
    private fun writeLater(name: String, content: () -> String?) {
        writer.execute {
            runCatching {
                val text = content()
                val target = File(dir, name)
                if (text == null) {
                    target.delete()
                } else {
                    val temp = File(dir, "$name.tmp")
                    temp.writeText(text)
                    if (!temp.renameTo(target)) {
                        target.delete()
                        temp.renameTo(target)
                    }
                }
            }.onFailure { Log.w("Brainstorm", "Could not save $name", it) }
        }
    }

    fun loadQuestions(): List<Question> {
        val errors = mutableListOf<String>()
        val questions = assets.list("questions").orEmpty().filter { it.endsWith(".txt") }.sorted().flatMap { name ->
            val text = assets.open("questions/$name").bufferedReader().use { it.readText() }
            Packs.parse(text, name, errors)
        }
        errors.forEach { Log.w("Brainstorm", "Question pack: $it") }
        // The puzzles that are made up by rule sit alongside the written ones.
        return questions + Challenges.all()
    }

    fun profiles(): List<Profile> {
        val text = read("profiles.json") ?: return emptyList()
        return runCatching { Persist.readProfiles(text) }.getOrElse {
            // Keep the unreadable file so nothing is lost for good.
            write("profiles.bad", text)
            emptyList()
        }
    }

    fun saveProfiles(profiles: List<Profile>) = write("profiles.json", Persist.profiles(profiles))

    fun records(): List<GameRecord> {
        val text = read("records.json") ?: return emptyList()
        return runCatching { Persist.readRecords(text) }.getOrElse {
            write("records.bad", text)
            emptyList()
        }
    }

    fun saveRecords(records: List<GameRecord>) = write("records.json", Persist.records(records))

    fun game(): GameState? = read("game.json")?.let { Persist.readGame(it) }

    fun saveGame(state: GameState) = write("game.json", Persist.game(state))

    fun clearGame() = write("game.json", null)

    fun history(): MutableMap<String, MutableMap<String, Long>> {
        val out = HashMap<String, MutableMap<String, Long>>()
        runCatching {
            val root = Json.read(read("history.json") ?: return out) as? Map<*, *> ?: return out
            for ((profile, seen) in root) {
                val entries = seen as? Map<*, *> ?: continue
                out[profile.toString()] = HashMap(entries.entries.associate {
                    it.key.toString() to ((it.value as? Number)?.toLong() ?: 0L)
                })
            }
        }
        return out
    }

    fun saveHistory(history: Map<String, Map<String, Long>>) {
        val copy = history.mapValues { HashMap(it.value) }
        writeLater("history.json") { Json.write(copy) }
    }
}
