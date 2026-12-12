package com.brainstorm.tv.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale

/**
 * The game-show host, using the television's own text-to-speech in British English. Every line has
 * a time limit, so a silent or missing voice can never leave the game waiting.
 */
class Presenter(context: Context, private val onSpeaking: (Boolean) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null
    private var done: (() -> Unit)? = null
    private var token = 0
    var enabled = true
    var volume = 1f
    private var voiceName: String? = null

    /** True once a voice has started up and can speak English. */
    val available: Boolean get() = ready

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                handler.post { started(status) }
            }
        }.onFailure { Log.w("Brainstorm", "No text-to-speech", it) }
    }

    private fun started(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        runCatching {
            var result = engine.setLanguage(Locale.UK)
            if (result < TextToSpeech.LANG_AVAILABLE) result = engine.setLanguage(Locale.ENGLISH)
            if (result < TextToSpeech.LANG_AVAILABLE) return
            engine.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            engine.setSpeechRate(1.0f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = finished(utteranceId)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = finished(utteranceId)
                override fun onStop(utteranceId: String?, interrupted: Boolean) = Unit
            })
            ready = true
            chooseVoice()
        }
    }

    /** British voices that work without the internet, for the Settings screen. */
    fun voices(): List<String> = runCatching {
        tts?.voices.orEmpty()
            .filter { it.locale.language == "en" && it.locale.country == "GB" && !it.isNetworkConnectionRequired }
            .map { it.name }.sorted()
    }.getOrDefault(emptyList())

    fun useVoice(name: String?) {
        voiceName = name
        chooseVoice()
    }

    private fun chooseVoice() {
        if (!ready) return
        runCatching {
            val engine = tts ?: return
            val all: Set<Voice> = engine.voices.orEmpty()
            val chosen = all.firstOrNull { it.name == voiceName }
                ?: all.filter { it.locale.language == "en" && it.locale.country == "GB" && !it.isNetworkConnectionRequired }
                    .maxByOrNull { it.quality }
            if (chosen != null) engine.setVoice(chosen)
        }
    }

    /** Speaks [line], replacing anything being said. [then] always runs, exactly once, unless cut off. */
    fun say(line: String, then: (() -> Unit)? = null) {
        stop()
        val text = spoken(line)
        val engine = tts
        if (!enabled || volume <= 0f || !ready || engine == null || text.isBlank()) {
            then?.invoke()
            return
        }
        val id = "line${++token}"
        waiting = id
        done = then
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
        val ok = runCatching { engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) }
            .getOrDefault(TextToSpeech.ERROR)
        if (ok != TextToSpeech.SUCCESS) {
            finish(id)
            return
        }
        onSpeaking(true)
        handler.postDelayed({ finish(id) }, 2500L + text.length * 95L)
    }

    private fun finished(id: String?) {
        if (id != null) handler.post { finish(id) }
    }

    private fun finish(id: String) {
        if (waiting != id) return
        waiting = null
        handler.removeCallbacksAndMessages(null)
        onSpeaking(false)
        val then = done
        done = null
        then?.invoke()
    }

    fun stop() {
        if (waiting == null) return
        waiting = null
        done = null
        handler.removeCallbacksAndMessages(null)
        runCatching { tts?.stop() }
        onSpeaking(false)
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }

    companion object {
        /** Removes pictures from the text and spells out sums, so it sounds natural. */
        fun spoken(line: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < line.length) {
                val code = line.codePointAt(i)
                i += Character.charCount(code)
                val type = Character.getType(code)
                val picture = code >= 0x1F000 || type == Character.OTHER_SYMBOL.toInt() && code != 0x00B0 ||
                    code == 0x200D || code in 0xFE00..0xFE0F
                if (!picture) out.appendCodePoint(code)
            }
            return out.toString()
                .replace("×", " times ")
                .replace("÷", " divided by ")
                .replace("−", " minus ")
                .replace(Regex("(?<=\\d) - (?=\\d)"), " minus ")
                .replace("=", " equals ")
                .replace("²", " squared")
                .replace("³", " cubed")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
