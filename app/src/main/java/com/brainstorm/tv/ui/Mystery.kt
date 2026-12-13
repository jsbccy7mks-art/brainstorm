package com.brainstorm.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.engine.Challenge
import com.brainstorm.engine.Question
import com.brainstorm.engine.RoundType
import com.brainstorm.engine.Scoring
import com.brainstorm.tv.AppModel
import com.brainstorm.tv.audio.Sfx
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlin.math.cos
import kotlin.math.sin

private val slices = listOf(
    Color(0xFFFF4D8D), Color(0xFF7A4DFF), Color(0xFF1FA8E0), Color(0xFF25B865),
    Color(0xFFE0A100), Color(0xFFF2702A),
)

/** The start of a mystery round: spin, see where it lands, then play it. */
@Composable
fun WheelScreen(model: AppModel) {
    val g = model.game ?: return
    val look = lookFor(RoundType.MYSTERY)
    val choices = remember(g.roundIndex) { model.wheelChoices() }
    val chosen = g.round.challenge
    val turning = model.wheelTurning
    val first = rememberFirstFocus("wheel-${g.roundIndex}")
    Backdrop(look) {
        Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Wheel(model, choices, chosen, turning, Modifier.size(380.dp))
            Column(Modifier.weight(1f).padding(start = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt("Round ${g.roundIndex + 1} of ${g.rounds.size}", 18.sp, Soft, weight = FontWeightBold)
                Title("MYSTERY ROUND", 46.sp, look.accent)
                Spacer(Modifier.height(12.dp))
                Column(Modifier.height(150.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (chosen == null || turning) {
                        Txt(
                            if (turning) "Round and round it goes…" else "Spin the wheel to find out what you are playing.",
                            19.sp, White, align = TextAlign.Center,
                        )
                    } else {
                        Title("${chosen.emoji}  ${chosen.title}", 30.sp, White, Modifier.testTag("challenge"))
                        Txt(chosen.blurb, 17.sp, Gold, weight = FontWeightBold, align = TextAlign.Center)
                        g.round.category?.let { Txt("Subject: ${it.title}", 17.sp, White, align = TextAlign.Center) }
                        val each = g.round.perPlayer
                        val detail = if (chosen == Challenge.CLOSEST) {
                            "Guess in secret. The nearest gets ${Scoring.CLOSEST_WIN}."
                        } else {
                            "$each ${if (each == 1) "question" else "questions"} each, ${g.round.type.points} points a go"
                        }
                        Txt(detail, 15.sp, Soft, align = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(16.dp))
                BigButton(
                    when {
                        chosen == null -> "Spin the wheel ▶"
                        turning -> "Spinning…"
                        else -> "Start the round ▶"
                    },
                    {
                        if (model.game?.round?.challenge == null) model.spin()
                        else if (!model.wheelTurning) model.next()
                    },
                    focus = first, accent = look.accent, fill = look.panel, size = 24.sp,
                )
            }
        }
    }
}

@Composable
private fun Wheel(model: AppModel, choices: List<Challenge>, chosen: Challenge?, turning: Boolean, modifier: Modifier) {
    if (choices.isEmpty()) return
    val slice = 360f / choices.size
    // How far round the wheel has to be for the chosen slice to sit under the pointer.
    val target = chosen?.let { -slice * choices.indexOf(it).coerceAtLeast(0) } ?: 0f
    val angle = remember { Animatable(if (turning) 0f else target) }
    val comfort = LocalComfort.current
    val sound = LocalSound.current
    LaunchedEffect(turning) {
        if (!turning) {
            angle.snapTo(target)
            return@LaunchedEffect
        }
        if (comfort.reducedMotion) {
            angle.snapTo(target)
            delay(700)
        } else {
            angle.animateTo(1440f + target, tween(2600, easing = CubicBezierEasing(0.15f, 0.6f, 0.15f, 1f)))
        }
        model.wheelStopped()
    }
    // A click each time a slice goes past the pointer.
    LaunchedEffect(Unit) {
        snapshotFlow { (angle.value / slice).toInt() }.drop(1).collect { if (model.wheelTurning) sound(Sfx.MOVE) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.size(350.dp).graphicsLayer { rotationZ = angle.value }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                choices.indices.forEach { i ->
                    // The last slice must not share a colour with the first.
                    val colour = if (i == choices.lastIndex && i % slices.size == 0) slices[3] else slices[i % slices.size]
                    drawArc(colour, -90f + i * slice - slice / 2, slice, useCenter = true)
                }
                drawCircle(White, style = Stroke(6.dp.toPx()))
                drawCircle(Ink, size.minDimension * 0.13f)
                drawCircle(White, size.minDimension * 0.13f, style = Stroke(4.dp.toPx()))
            }
            choices.forEachIndexed { i, challenge ->
                val a = Math.toRadians((i * slice - 90.0))
                Txt(
                    challenge.emoji, 28.sp, White,
                    Modifier.offset(x = (cos(a) * 125).dp, y = (sin(a) * 125).dp),
                )
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val top = center.y - 175.dp.toPx()
            val path = Path().apply {
                moveTo(center.x - 18.dp.toPx(), top - 14.dp.toPx())
                lineTo(center.x + 18.dp.toPx(), top - 14.dp.toPx())
                lineTo(center.x, top + 26.dp.toPx())
                close()
            }
            drawPath(path, Gold)
            drawPath(path, Ink, style = Stroke(3.dp.toPx()))
        }
        Title("?", 44.sp, Gold)
    }
}

/** A memory picture or a jar of things, on show for a little while before the question. */
@Composable
fun GlimpseScreen(model: AppModel, question: Question) {
    val g = model.game ?: return
    val image = question.image ?: return
    val look = lookFor(g.roundType)
    val key = "glimpse-${question.id}-${g.turnIndex}-${g.questionInTurn}"
    val first = rememberFirstFocus(key)
    val ms = remember(key) { model.glimpseMs() }
    val left = remember(key) { Animatable(1f) }
    LaunchedEffect(key) {
        if (ms > 0) {
            left.animateTo(0f, tween(ms.toInt(), easing = LinearEasing))
            model.glimpsed()
        }
    }
    val jar = image.startsWith("jar:")
    Backdrop(look) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Title(if (jar) "${g.current.name}, how many are there?" else "Look carefully, ${g.current.name}!", 34.sp)
            Txt(
                if (jar) "Count fast. Everyone else, keep your guesses to yourself." else "Remember what you see, and where it is.",
                16.sp, Soft,
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(8.dp)) {
                if (ms > 0) Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color(0x44FFFFFF))
                    drawRect(look.accent, size = Size(size.width * left.value, size.height))
                }
            }
            Spacer(Modifier.height(12.dp))
            QuestionPicture(image, question.id, Modifier.weight(1f).fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            BigButton(if (jar) "Ready to guess ▶" else "Got it ▶", model::glimpsed, focus = first, accent = look.accent, fill = look.panel)
        }
    }
}

/** Closest Wins: dial a number with the arrows and press OK. */
@Composable
fun NumberPicker(model: AppModel, look: Look, key: String) {
    val first = rememberFirstFocus(key)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TvButton(
            model::guess, Modifier.width(440.dp).height(108.dp).testTag("picker"),
            accent = look.accent, fill = look.panel, focus = first,
            onLeft = { model.dial(-1) }, onRight = { model.dial(1) },
            onUp = { model.dial(10) }, onDown = { model.dial(-10) },
        ) { focused ->
            val text = if (focused) Ink else White
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                Title("◀", 26.sp, text)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("▲ 10", 12.sp, text)
                    Title("${model.picked}", 46.sp, text)
                    Txt("▼ 10", 12.sp, text)
                }
                Title("▶", 26.sp, text)
            }
        }
        Spacer(Modifier.height(4.dp))
        Txt("Left and right: 1. Up and down: 10. Then OK to lock it in.", 14.sp, Soft)
    }
}

/** Everyone has guessed: the answer, and who was nearest for their age. */
@Composable
fun EstimateScreen(model: AppModel) {
    val g = model.game ?: return
    val question = model.question() ?: return
    val look = lookFor(g.roundType)
    val first = rememberFirstFocus("estimate-${g.roundIndex}-${g.turnIndex}")
    val order = g.players.indices.sortedByDescending { g.estimatePoints[it] ?: 0 }
    Page(look) {
        Title("There were ${question.answer}!", 52.sp, Gold, Modifier.testTag("verdict"))
        Txt("Younger players get a wider margin.", 14.sp, Soft)
        Spacer(Modifier.height(12.dp))
        order.chunked(4).let { columns ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                for (column in columns) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in column) {
                            val p = g.players[i]
                            val got = g.estimatePoints[i] ?: 0
                            val guess = g.guesses[i] ?: -1
                            Row(
                                Modifier.width(400.dp).height(54.dp).clip(RoundedCornerShape(14.dp)).background(look.panel)
                                    .border(2.dp, if (got == Scoring.CLOSEST_WIN) Gold else PlayerColours[p.colour.mod(PlayerColours.size)], RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(p.avatar, p.colour, 38.dp)
                                Spacer(Modifier.width(10.dp))
                                Txt(p.name, 18.sp, White, Modifier.weight(1f), weight = FontWeightBold, lines = 1)
                                Txt(if (guess < 0) "no guess" else "said $guess", 16.sp, Soft)
                                Spacer(Modifier.width(14.dp))
                                Title(if (got > 0) "+$got" else "–", 22.sp, if (got > 0) Right else Soft)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        BigButton("Next ▶", model::next, focus = first, accent = look.accent, fill = look.panel)
    }
}
