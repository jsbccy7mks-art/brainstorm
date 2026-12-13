package com.brainstorm.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.brainstorm.engine.Phase
import com.brainstorm.engine.RoundType
import com.brainstorm.tv.AppModel
import com.brainstorm.tv.Screen
import kotlinx.coroutines.delay

/** How long a new screen ignores OK, so a double press cannot skip past it. */
private const val SETTLE_MS = 450L

private fun screenKey(model: AppModel): String {
    val screen = model.screen
    val g = model.game
    return when {
        screen == Screen.Game && g != null ->
            "game/${model.paused}/${g.phase}/${g.roundIndex}/${g.turnIndex}/${g.questionInTurn}/" +
                "${g.sudden?.rotation}/${g.sudden?.position}/${model.finale}/${model.revealShown}/" +
                "${model.glimpsing}/${model.wheelTurning}/${g.round.challenge}"
        screen is Screen.Seats -> "seats/${screen.chosen.size}"
        screen == Screen.Editor -> "editor/${model.draft.step}"
        screen is Screen.Confirm -> "confirm/${screen.title}"
        screen == Screen.Update -> "update/${model.updating.state::class.simpleName}"
        else -> screen.toString()
    }
}

@Composable
fun BrainstormApp(model: AppModel) {
    val settings = model.settings
    val density = LocalDensity.current
    // The design is laid out for a 960 wide screen; larger text grows the words, not the boxes.
    val text = Density(density.density, if (settings.largeText) 1.12f else 1f)

    val current by rememberUpdatedState(screenKey(model))
    var settled by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(current) {
        delay(SETTLE_MS)
        settled = current
    }
    val ready = remember { { settled == current } }

    BackHandler(enabled = model.screen != Screen.Home) { model.back() }

    CompositionLocalProvider(
        LocalDensity provides text,
        LocalComfort provides Comfort(settings.highContrast, settings.reducedMotion),
        LocalInputReady provides ready,
        LocalSound provides { model.sound(it, 0.6f) },
    ) {
        Box(Modifier.fillMaxSize().onFocusChanged { FocusKeeper.hasFocus = it.hasFocus }) {
            when (val screen = model.screen) {
                Screen.Home -> HomeScreen(model)
                Screen.Modes -> ModesScreen(model)
                Screen.PlayerCount -> PlayerCountScreen(model)
                is Screen.Seats -> SeatsScreen(model, screen)
                Screen.Editor -> EditorScreen(model)
                Screen.Length -> LengthScreen(model)
                Screen.Players -> PlayersScreen(model)
                is Screen.PlayerDetail -> PlayerDetailScreen(model, screen.id)
                Screen.Options -> OptionsScreen(model)
                Screen.Hall -> HallScreen(model)
                Screen.About -> AboutScreen(model)
                Screen.Update -> UpdateScreen(model)
                is Screen.Confirm -> ConfirmScreen(model, screen)
                Screen.Game -> GameHost(model)
            }
        }
    }
}

@Composable
private fun GameHost(model: AppModel) {
    val g = model.game ?: return
    if (model.paused) {
        PauseScreen(model)
        return
    }
    // Each new step starts fresh, so no selection or animation carries over from the last one.
    val step = when (g.phase) {
        Phase.QUESTION, Phase.REVEAL -> "question"
        else -> g.phase.name
    }
    key(step) {
        when (g.phase) {
            Phase.CONTESTANTS -> ContestantsScreen(model)
            Phase.ROUND_INTRO -> if (g.round.type == RoundType.MYSTERY) WheelScreen(model) else RoundIntroScreen(model)
            Phase.HANDOVER -> HandoverScreen(model)
            Phase.CATEGORY -> CategoryScreen(model)
            Phase.QUESTION, Phase.REVEAL -> QuestionScreen(model)
            Phase.TURN_SUMMARY -> TurnSummaryScreen(model)
            Phase.ESTIMATE_REVEAL -> EstimateScreen(model)
            Phase.LEADERBOARD -> LeaderboardScreen(model)
            Phase.SUDDEN_INTRO -> SuddenIntroScreen(model)
            Phase.FINISHED -> FinaleScreen(model)
        }
    }
}
