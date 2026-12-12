package com.brainstorm.tv.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.brainstorm.tv.R

enum class Music(val res: Int, val loops: Boolean = true) {
    THEME(R.raw.music_theme, loops = false),
    MENU(R.raw.music_menu),
    BRAIN(R.raw.music_brain),
    LIGHTNING(R.raw.music_lightning),
    LIGHTNING_FAST(R.raw.music_lightning_fast),
    PICTURE(R.raw.music_picture),
    CHOICE(R.raw.music_choice),
    FINAL(R.raw.music_final),
    SUSPENSE(R.raw.music_suspense),
    BOARD(R.raw.music_board),
    VICTORY(R.raw.music_victory),
}

enum class Sfx(val res: Int) {
    MOVE(R.raw.sfx_move),
    SELECT(R.raw.sfx_select),
    BACK(R.raw.sfx_back),
    LOCK(R.raw.sfx_lock),
    CORRECT(R.raw.sfx_correct),
    WRONG(R.raw.sfx_wrong),
    TICK(R.raw.sfx_tick),
    TIME_UP(R.raw.sfx_timeup),
    SCORE(R.raw.sfx_score),
    STREAK(R.raw.sfx_streak),
    WHOOSH(R.raw.sfx_whoosh),
    REVEAL(R.raw.sfx_reveal),
    JOIN(R.raw.sfx_join),
    CROWN(R.raw.sfx_crown),
    TURN(R.raw.sfx_turn),
    GO(R.raw.sfx_go),
    THUNDER(R.raw.sfx_thunder),
    DRUMROLL(R.raw.sfx_drumroll),
    APPLAUSE(R.raw.sfx_applause),
}

/** Music and sound effects. A TV that cannot play something simply stays quiet. */
class Audio(private val context: Context) {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val pool: SoundPool? = runCatching {
        SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attributes).build()
    }.getOrNull()
    private val ids = HashMap<Sfx, Int>()
    private val handler = Handler(Looper.getMainLooper())

    private var player: MediaPlayer? = null
    private var playing: Music? = null
    private var paused = false
    private var musicVolume = 0.5f
    private var effectsVolume = 0.8f
    private var ducked = false
    private var level = 0f

    init {
        for (s in Sfx.entries) runCatching { pool?.load(context, s.res, 1)?.let { ids[s] = it } }
    }

    fun volumes(music: Int, effects: Int) {
        musicVolume = music / 10f
        effectsVolume = effects / 10f
        apply()
    }

    fun effect(sfx: Sfx, volume: Float = 1f) {
        if (effectsVolume <= 0f || paused) return
        val v = (effectsVolume * volume).coerceIn(0f, 1f)
        runCatching { ids[sfx]?.let { pool?.play(it, v, v, 1, 0, 1f) } }
    }

    /** Switches the backing track; asking for the one already playing carries on uninterrupted. */
    fun music(track: Music?) {
        if (track == playing) return
        stopPlayer()
        playing = track
        if (track == null || paused) return
        start(track)
    }

    private fun start(track: Music) {
        runCatching {
            val p = MediaPlayer()
            context.resources.openRawResourceFd(track.res).use {
                p.setAudioAttributes(attributes)
                p.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            p.isLooping = track.loops
            p.setOnPreparedListener { ready ->
                if (player === ready && !paused) {
                    apply()
                    ready.start()
                }
            }
            player = p
            apply()
            p.prepareAsync()
        }.onFailure { Log.w("Brainstorm", "Music unavailable", it) }
    }

    /** Turns the music down while the presenter is speaking. */
    fun duck(on: Boolean) {
        ducked = on
        apply()
    }

    private fun apply() {
        level = musicVolume * (if (ducked) 0.3f else 0.75f)
        runCatching { player?.setVolume(level, level) }
    }

    fun pause() {
        paused = true
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
        runCatching { pool?.autoPause() }
    }

    fun resume() {
        if (!paused) return
        paused = false
        runCatching { pool?.autoResume() }
        val p = player
        if (p != null) runCatching { p.start() } else playing?.let { start(it) }
    }

    private fun stopPlayer() {
        val p = player ?: return
        player = null
        runCatching { p.release() }
    }

    fun release() {
        stopPlayer()
        playing = null
        runCatching { pool?.release() }
    }
}
