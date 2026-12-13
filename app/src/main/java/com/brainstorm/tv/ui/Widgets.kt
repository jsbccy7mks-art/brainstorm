package com.brainstorm.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brainstorm.tv.audio.Sfx

/** Keeps the remote from ever being left with nothing selected. */
object FocusKeeper {
    var hasFocus = false
    var restore: (() -> Unit)? = null
}

/** False for a moment after the screen changes, so one press can never act twice. */
val LocalInputReady = staticCompositionLocalOf<() -> Boolean> { { true } }
val LocalSound = staticCompositionLocalOf<(Sfx) -> Unit> { {} }

/** Selects this screen's main button when it appears, and again if the selection is ever lost. */
@Composable
fun rememberFirstFocus(key: Any?): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(key) {
        FocusKeeper.restore = { runCatching { requester.requestFocus() } }
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
    return requester
}

@Composable
fun Txt(
    text: String,
    size: TextUnit = 18.sp,
    colour: Color = White,
    modifier: Modifier = Modifier,
    font: FontFamily = Body,
    weight: FontWeight = FontWeight.Medium,
    align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE,
    lineHeight: TextUnit = TextUnit.Unspecified,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = colour, fontSize = size, fontFamily = font, textAlign = align,
            fontWeight = if (font == Display) FontWeight.Normal else weight,
            lineHeight = if (lineHeight == TextUnit.Unspecified) size * (if (font == Display) 1.2f else 1.3f) else lineHeight,
        ),
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Title(text: String, size: TextUnit = 40.sp, colour: Color = White, modifier: Modifier = Modifier) =
    Txt(text, size, colour, modifier, font = Display, align = TextAlign.Center)

private val confirmKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA)

/**
 * Everything that can be pressed. It acts only when OK goes down and comes up on the same button,
 * after the screen has settled. Selecting it never presses it.
 */
@Composable
fun TvButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MenuLook.accent,
    fill: Color = MenuLook.panel,
    focus: FocusRequester? = null,
    radius: Dp = 16.dp,
    silent: Boolean = false,
    onLeft: (() -> Unit)? = null,
    onRight: (() -> Unit)? = null,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    val ready = LocalInputReady.current
    val sound = LocalSound.current
    val comfort = LocalComfort.current
    val click by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(radius)
    // Always present, so moving the main-button role never rebuilds a button that is selected.
    val own = remember { FocusRequester() }
    Box(
        modifier
            .graphicsLayer {
                val s = if (focused && !comfort.reducedMotion) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .focusRequester(focus ?: own)
            .onFocusChanged {
                if (it.isFocused && !focused && !silent) sound(Sfx.MOVE)
                focused = it.isFocused
                if (!it.isFocused) armed = false
            }
            .onKeyEvent { event ->
                when {
                    event.key in confirmKeys -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (event.nativeKeyEvent.repeatCount == 0) armed = ready()
                        } else if (event.type == KeyEventType.KeyUp) {
                            val fire = armed
                            armed = false
                            if (fire) click()
                        }
                        true
                    }
                    event.key == Key.DirectionLeft && onLeft != null -> {
                        if (event.type == KeyEventType.KeyDown) onLeft()
                        true
                    }
                    event.key == Key.DirectionRight && onRight != null -> {
                        if (event.type == KeyEventType.KeyDown) onRight()
                        true
                    }
                    event.key == Key.DirectionUp && onUp != null -> {
                        if (event.type == KeyEventType.KeyDown) onUp()
                        true
                    }
                    event.key == Key.DirectionDown && onDown != null -> {
                        if (event.type == KeyEventType.KeyDown) onDown()
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { if (ready()) click() } }
            .clip(shape)
            .background(if (focused) accent else fill)
            .border(if (focused) 4.dp else 2.dp, if (focused) White else accent.copy(alpha = if (comfort.highContrast) 1f else 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        content(focused)
    }
}

/** A plain button with a label. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MenuLook.accent,
    fill: Color = MenuLook.panel,
    focus: FocusRequester? = null,
    size: TextUnit = 20.sp,
) {
    TvButton(onClick, modifier, accent, fill, focus) { focused ->
        Txt(
            text, size, if (focused) Ink else White, Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            weight = FontWeight.Bold, align = TextAlign.Center, lines = 1,
        )
    }
}

/** A solid backdrop with two bright rings, so each round has its own colour. */
@Composable
fun Backdrop(look: Look, content: @Composable BoxScope.() -> Unit) {
    val comfort = LocalComfort.current
    Box(
        Modifier.fillMaxSize().drawBehind {
            if (comfort.highContrast) {
                drawRect(Color.Black)
            } else {
                drawRect(Brush.verticalGradient(listOf(look.top, look.bottom)))
                drawCircle(look.accent.copy(alpha = 0.22f), size.height * 0.55f, Offset(-size.width * 0.02f, -size.height * 0.05f), style = Stroke(size.height * 0.035f))
                drawCircle(look.second.copy(alpha = 0.20f), size.height * 0.7f, Offset(size.width * 1.03f, size.height * 1.1f), style = Stroke(size.height * 0.045f))
            }
        }
    ) {
        content()
    }
}

/** A full screen with the television's safe margins. */
@Composable
fun Page(look: Look = MenuLook, content: @Composable ColumnScope.() -> Unit) {
    Backdrop(look) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}

@Composable
fun Art(name: String, modifier: Modifier = Modifier) {
    val id = ArtRegistry.get(name) ?: return
    Image(painterResource(id), contentDescription = null, modifier = modifier)
}

@Composable
fun Avatar(avatar: Int, colour: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(PlayerColours[colour.mod(PlayerColours.size)]),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 0.88f).clip(CircleShape).background(Color(0xFF221650)), contentAlignment = Alignment.Center) {
            Art("avatar_" + Avatars[avatar.mod(Avatars.size)], Modifier.size(size * 0.72f))
        }
    }
}

fun Int.points(): String = "%,d".format(this)

fun ordinal(n: Int): String = when {
    n % 100 in 11..13 -> "${n}th"
    n % 10 == 1 -> "${n}st"
    n % 10 == 2 -> "${n}nd"
    n % 10 == 3 -> "${n}rd"
    else -> "${n}th"
}
