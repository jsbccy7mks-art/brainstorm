package com.brainstorm.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import com.brainstorm.tv.data.InstallResult
import com.brainstorm.tv.data.Release
import com.brainstorm.tv.data.Updates
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
    /** Fetched and waiting for the box. [allow] is true while Brainstorm may not yet install things. */
    data class Ready(val release: Release, val file: File, val allow: Boolean) : UpdateState
    data class Failed(val message: String, val release: Release?) : UpdateState
}

/** Where an update has got to. Everything here is called on the main thread. */
class Updating(private val context: Context) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    private val main = Handler(Looper.getMainLooper())

    /** Goes up each time something new is started, so that late answers from before are dropped. */
    @Volatile private var turn = 0

    private fun installed(): Long =
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    /** True when there is something newer to offer. */
    val waiting: Boolean
        get() = when (val s = state) {
            is UpdateState.Available, is UpdateState.Downloading, is UpdateState.Ready -> true
            is UpdateState.Failed -> s.release != null
            else -> false
        }

    private fun later(mine: Int, next: () -> UpdateState) {
        main.post { if (mine == turn) state = next() }
    }

    /** [quiet] is the look taken as the app opens: if it cannot be done, nothing is said. */
    fun check(quiet: Boolean) {
        if (waiting || (state == UpdateState.Checking && quiet)) return
        val mine = ++turn
        if (!quiet) state = UpdateState.Checking
        Updates.worker.execute {
            val answer = runCatching { Updates.latest() }
            main.post {
                if (mine != turn) return@post
                state = answer.fold(
                    { if (it.build > installed()) UpdateState.Available(it) else UpdateState.UpToDate },
                    { if (quiet) UpdateState.Idle else UpdateState.Failed(Updates.explain(it), null) },
                )
            }
        }
    }

    /** Fetches [release] and then asks the box to install it. */
    fun download(release: Release) {
        val mine = ++turn
        state = UpdateState.Downloading(release, 0)
        Updates.worker.execute {
            runCatching {
                Updates.download(context, release, { mine != turn }) { percent ->
                    later(mine) { UpdateState.Downloading(release, percent) }
                }
            }.fold(
                { file -> main.post { if (mine == turn) install(release, file) } },
                { error -> later(mine) { UpdateState.Failed(Updates.explain(error), release) } },
            )
        }
    }

    fun install(release: Release, file: File) {
        state = runCatching { Updates.install(context, file) }.fold(
            {
                if (it == InstallResult.NO_INSTALLER) UpdateState.Failed("This box has no installer.", release)
                else UpdateState.Ready(release, file, it == InstallResult.NEEDS_PERMISSION)
            },
            { UpdateState.Failed(Updates.explain(it), release) },
        )
    }

    fun cancel() {
        val downloading = state as? UpdateState.Downloading ?: return
        turn++
        state = UpdateState.Available(downloading.release)
    }
}
