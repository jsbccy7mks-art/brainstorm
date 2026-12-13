package com.brainstorm.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Challenge
import com.brainstorm.engine.Phase
import com.brainstorm.engine.Question
import com.brainstorm.engine.RoundType
import com.brainstorm.tv.AppModel
import kotlinx.coroutines.delay

private val letters = listOf("A", "B", "C", "D")

/** One question, from the moment it appears until the player moves on from the answer. */
@Composable
fun QuestionScreen(model: AppModel) {
    val g = model.game ?: return
    val q = model.question() ?: return
    val look = lookFor(g.roundType)
    val revealing = g.phase == Phase.REVEAL
    val shown = revealing && model.revealShown
    val key = "question-${g.roundIndex}-${g.turnIndex}-${g.questionInTurn}-${g.sudden?.rotation}-${g.sudden?.position}"
    val image = q.image
    if (model.glimpsing && g.phase == Phase.QUESTION && image != null) {
        GlimpseScreen(model, q)
        return
    }
    val closest = g.challenge == Challenge.CLOSEST
    val first = rememberFirstFocus("$key-$shown")

    // The clock only runs while there is a question to answer.
    val running = g.phase == Phase.QUESTION && !model.narrating
    val ready = LocalInputReady.current
    if (running) {
        LaunchedEffect(key) {
            var last = withFrameMillis { it }
            while (true) {
                val now = withFrameMillis { it }
                if (ready()) model.tick((now - last).coerceIn(0, 250))
                last = now
            }
        }
    }
    // Quickfire does not wait to be asked before moving on.
    if (shown && g.roundType == RoundType.QUICKFIRE) {
        LaunchedEffect(key) {
            delay(if (g.reveal?.correct == true) 2200L else 3200L)
            model.next()
        }
    }
    // A short pause between locking in and finding out.
    LaunchedEffect(key, revealing) {
        if (revealing && !model.revealShown) {
            delay(if ((g.reveal?.chosen ?: 0) < 0) 150L else 900L)
            model.showReveal()
        }
    }

    Backdrop(look) {
        Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp)) {
            Header(model, look, shown)
            TimerBar(model, look)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Txt(
                    q.text, if (image != null) 23.sp else if (q.text.length > 90) 28.sp else 34.sp, White,
                    Modifier.fillMaxWidth().testTag("question"), weight = FontWeightBold, align = TextAlign.Center, lines = 4,
                )
                if (image != null) {
                    Spacer(Modifier.height(6.dp))
                    val room = Modifier.weight(1f).fillMaxWidth()
                    if (image.startsWith("hidden:")) HiddenPicture(model, q, shown, room)
                    else QuestionPicture(
                        image, q.id, room,
                        // A memory picture stays face down until the answer is out.
                        covered = !shown && (image.startsWith("memory:") || image.startsWith("jar:")),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (closest) {
                Box(Modifier.fillMaxWidth().height(138.dp), contentAlignment = Alignment.Center) {
                    NumberPicker(model, look, "picker-$key")
                }
            } else {
                Answers(model, q, look, revealing, shown, if (revealing) null else first)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                if (shown) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Txt(
                            if (model.settings.explanations) q.explanation else "", 16.sp, White,
                            Modifier.weight(1f), lines = 2,
                        )
                        BigButton("Next ▶", model::next, accent = look.accent, fill = look.panel, focus = first)
                    }
                } else if (revealing) {
                    Txt("Locked in…", 20.sp, Gold, weight = FontWeightBold)
                } else {
                    Scoreboard(model)
                }
            }
        }
    }
}

@Composable
private fun Header(model: AppModel, look: Look, shown: Boolean) {
    val g = model.game ?: return
    val player = g.current
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val reveal = g.reveal
            if (shown && reveal != null) {
                val sudden = g.sudden != null
                val (words, colour) = when {
                    reveal.chosen < 0 -> "⏱ Time's up!" to Gold
                    reveal.correct -> (if (sudden) "✓ Correct!" else "✓ Correct!  +${reveal.points.total}") to Right
                    else -> "✕ Not quite" to Wrong
                }
                Title(words, 26.sp, colour, Modifier.testTag("verdict"))
                val extra = listOfNotNull(
                    reveal.points.speed.takeIf { it > 0 }?.let { "speed +$it" },
                    reveal.points.streak.takeIf { it > 0 }?.let { "${player.streak} in a row +$it" },
                )
                if (extra.isNotEmpty()) Txt(extra.joinToString("  ·  "), 12.sp, Soft, lines = 1)
            } else {
                Title(g.challenge?.title ?: g.roundType.title, 24.sp, look.accent)
                val where = when {
                    g.sudden != null -> "One question each"
                    g.survival -> "Lives: ${hearts(player.lives)}"
                    g.roundType == RoundType.LIGHTNING -> "Question ${g.questionInTurn + 1} of ${g.round.perTurn}  ·  ${g.turnCorrect} right"
                    else -> "Question ${g.questionNumber} of ${g.round.perPlayer}"
                }
                Txt(where, 13.sp, Soft, lines = 1)
            }
        }
        if (g.phase == Phase.QUESTION) {
            if (model.narrating) Txt("🎙 Listen…", 18.sp, Gold, weight = FontWeightBold) else Seconds(model)
            Spacer(Modifier.width(18.dp))
        }
        Row(
            Modifier.clip(RoundedCornerShape(30.dp)).background(look.panel)
                .border(2.dp, PlayerColours[player.colour.mod(PlayerColours.size)], RoundedCornerShape(30.dp))
                .padding(start = 4.dp, end = 16.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(player.avatar, player.colour, 40.dp)
            Spacer(Modifier.width(10.dp))
            Txt(player.name, 18.sp, White, weight = FontWeightBold, lines = 1)
            Spacer(Modifier.width(12.dp))
            Title(player.score.points(), 22.sp, Gold)
        }
    }
}

@Composable
private fun Seconds(model: AppModel) {
    val seconds by remember {
        derivedStateOf {
            if ((model.game?.timeLimitMs ?: 0L) <= 0L) -1 else ((model.timeLeft + 999) / 1000).toInt()
        }
    }
    if (seconds >= 0) Title("$seconds", 34.sp, if (seconds <= 5) Wrong else White)
}

/** Drawn straight from the clock, so the rest of the screen is not redrawn each frame. */
@Composable
private fun TimerBar(model: AppModel, look: Look) {
    Box(
        Modifier.fillMaxWidth().height(8.dp).drawBehind {
            val limit = model.game?.timeLimitMs ?: 0L
            if (limit <= 0L) return@drawBehind
            val fraction = (model.timeLeft.toFloat() / limit).coerceIn(0f, 1f)
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(Color(0x44FFFFFF), cornerRadius = radius)
            drawRoundRect(
                if (fraction < 0.25f) Wrong else look.accent,
                size = Size(size.width * fraction, size.height), cornerRadius = radius,
            )
        }
    )
}

@Composable
private fun Answers(
    model: AppModel,
    q: Question,
    look: Look,
    revealing: Boolean,
    shown: Boolean,
    first: androidx.compose.ui.focus.FocusRequester?,
) {
    val g = model.game ?: return
    val pictures = q.options.any { it.startsWith("@") }
    val chosen = g.reveal?.chosen ?: -1

    @Composable
    fun RowScope.panel(position: Int) {
        val option = g.optionOrder.getOrNull(position) ?: return
        val text = q.options[option]
        val picture = pictureAnswer(text)
        val size = Modifier.weight(1f).fillMaxHeight().testTag("answer-$position")

        @Composable
        fun body(colour: Color, mark: String) {
            if (picture != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AnswerArt(picture.first, if (shown) picture.second else null, colour)
                    Txt("${letters[position]} $mark", 16.sp, colour, Modifier.align(Alignment.TopStart).padding(8.dp), weight = FontWeightBold)
                }
            } else {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0x33000000)), contentAlignment = Alignment.Center) {
                        Txt(mark.ifEmpty { letters[position] }, 18.sp, colour, weight = FontWeightBold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Txt(text, if (text.length > 30) 17.sp else 21.sp, colour, Modifier.weight(1f), weight = FontWeightBold, lines = 2)
                }
            }
        }

        if (!revealing) {
            TvButton(
                { model.answer(position) }, size, accent = look.accent, fill = look.panel,
                focus = if (position == 0) first else null, silent = false,
            ) { focused -> body(if (focused) Ink else White, "") }
        } else {
            val isRight = shown && option == 0
            val isPicked = option == chosen
            val fill = when {
                isRight -> Right
                shown && isPicked -> Wrong
                isPicked -> Gold
                else -> look.panel
            }
            val colour = if (isRight || isPicked) Ink else if (shown) Soft.copy(alpha = 0.55f) else Soft
            val mark = if (isRight) "✓" else if (shown && isPicked) "✕" else ""
            val shape = RoundedCornerShape(16.dp)
            Box(
                size.clip(shape).background(fill).border(if (isRight || isPicked) 4.dp else 2.dp, if (isRight || isPicked) White else Color(0x33FFFFFF), shape),
            ) { body(colour, mark) }
        }
    }

    val count = g.optionOrder.size
    if (pictures) {
        Row(Modifier.fillMaxWidth().height(138.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 0 until count) panel(i)
        }
    } else {
        Column(Modifier.fillMaxWidth().height(138.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until count).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (i in pair) panel(i)
                }
            }
        }
    }
}

@Composable
private fun Scoreboard(model: AppModel) {
    val g = model.game ?: return
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        g.players.forEachIndexed { index, p ->
            val mine = index == g.currentIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.avatar, p.colour, if (mine) 30.dp else 24.dp)
                Spacer(Modifier.width(5.dp))
                val line = if (g.survival) hearts(p.lives) else p.score.points()
                Txt(line, if (mine) 15.sp else 13.sp, if (mine) White else Soft, weight = FontWeightBold)
            }
        }
    }
}
