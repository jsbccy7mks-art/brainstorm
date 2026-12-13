package com.brainstorm.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.tv.AppModel
import com.brainstorm.tv.UpdateState

/** How many lines of what is new fit on the screen. */
private const val NOTES = 7

@Composable
fun UpdateScreen(model: AppModel) {
    val state = model.updating.state
    // Each step puts the selection on its own main button.
    val first = rememberFirstFocus("update-${state::class.simpleName}-${(state as? UpdateState.Ready)?.allow}")
    Page {
        Title("Updates", 34.sp)
        Spacer(Modifier.height(12.dp))
        when (state) {
            UpdateState.Idle, UpdateState.Checking -> {
                Message("Looking for a new version…")
                Buttons { BigButton("Back", { model.back() }, focus = first) }
            }
            UpdateState.UpToDate -> {
                Message("You have the newest version.")
                Buttons { BigButton("Back", { model.back() }, focus = first) }
            }
            is UpdateState.Available -> {
                val release = state.release
                val size = if (release.sizeBytes > 0) "  ·  %.1f MB".format(release.sizeBytes / 1_000_000.0) else ""
                Txt("Version ${release.version} is ready$size", 22.sp, Gold, weight = FontWeightBold)
                Spacer(Modifier.height(10.dp))
                Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (line in release.notes.take(NOTES)) Txt("•  $line", 14.sp, Soft, lines = 1)
                }
                Buttons {
                    BigButton("Download and install", { model.updating.download(release) }, focus = first)
                    BigButton("Not now", { model.back() })
                }
            }
            is UpdateState.Downloading -> {
                Message("Downloading version ${state.release.version}:  ${state.percent}%")
                Spacer(Modifier.height(14.dp))
                Box(Modifier.width(520.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Ink)) {
                    Box(Modifier.fillMaxWidth(state.percent / 100f).fillMaxHeight().background(Gold))
                }
                Buttons { BigButton("Cancel", model.updating::cancel, focus = first) }
            }
            is UpdateState.Ready -> {
                if (state.allow) {
                    Message(
                        "Your box needs your permission first. Turn on \"Install unknown apps\" for Brainstorm, " +
                            "come back here and press Install. It is under Settings, Apps, Security and restrictions.",
                    )
                } else {
                    Message("Choose Update or Install on the box's own screen. If nothing appeared, press Install. Players and scores are kept.")
                }
                Buttons {
                    BigButton("Install", { model.updating.install(state.release, state.file) }, focus = first)
                    BigButton("Not now", { model.back() })
                }
            }
            is UpdateState.Failed -> {
                Message(state.message)
                Buttons {
                    BigButton("Try again", {
                        state.release?.let { model.updating.download(it) } ?: model.updating.check(quiet = false)
                    }, focus = first)
                    BigButton("Back", { model.back() })
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) = Txt(text, 18.sp, White, Modifier.width(640.dp), align = TextAlign.Center)

@Composable
private fun Buttons(content: @Composable () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { content() }
}
