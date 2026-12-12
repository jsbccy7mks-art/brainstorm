package com.brainstorm.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

private val Card = Color(0x33000000)

/** Draws a question's picture from its short description (see the question packs). */
@Composable
fun QuestionPicture(spec: String, seed: String, modifier: Modifier = Modifier) {
    val parts = spec.split(":")
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val height = maxHeight
        val width = maxWidth
        when (parts[0]) {
            "count" -> {
                val count = parts.getOrNull(2)?.toIntOrNull() ?: 1
                val rows = if (count <= 6) 1 else if (count <= 14) 2 else 3
                val perRow = ceil(count / rows.toDouble()).toInt()
                val cell = min(min(height / rows, width / perRow), 120.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    (0 until count).chunked(perRow).forEach { row ->
                        Row { for (i in row) Art(parts[1], Modifier.size(cell)) }
                    }
                }
            }
            "zoom" -> {
                val (fx, fy, scale) = ArtRegistry.zoomFor(parts[1])
                Box(Modifier.size(height).clip(RoundedCornerShape(20.dp)).background(Color(0xFF2D1E5F))) {
                    Art(
                        parts[1],
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = (0.5f - fx) * size.width * scale
                            translationY = (0.5f - fy) * size.height * scale
                        },
                    )
                }
            }
            "sil" -> {
                val id = ArtRegistry.get(parts[1])
                if (id != null) {
                    Box(Modifier.size(height).clip(RoundedCornerShape(20.dp)).background(Color(0xFFEDEBFF)), contentAlignment = Alignment.Center) {
                        Image(
                            painterResource(id), null, Modifier.size(height * 0.85f),
                            colorFilter = ColorFilter.tint(Ink),
                        )
                    }
                }
            }
            "seq" -> {
                val items = parts[1].split(",")
                val cell = min(width / items.size - 8.dp, min(height, 100.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (item in items) {
                        Box(Modifier.size(cell).clip(RoundedCornerShape(12.dp)).background(Card), contentAlignment = Alignment.Center) {
                            if (item == "?") Title("?", 40.sp, Gold) else Art(item, Modifier.size(cell * 0.8f))
                        }
                    }
                }
            }
            "clock" -> Clock(parts[1].toInt(), parts[2].toInt(), Modifier.size(height))
            "spot" -> {
                val columns = parts[3].toInt()
                val oddRow = parts[4].toInt()
                val oddColumn = (seed.hashCode().toLong() and 0xffffffffL).mod(columns.toLong()).toInt()
                val cell = min(height / 3, (width - 100.dp) / columns)
                Column {
                    listOf("Top", "Middle", "Bottom").forEachIndexed { row, label ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt(label, 14.sp, Soft, Modifier.width(72.dp))
                            for (column in 0 until columns) {
                                Art(if (row == oddRow && column == oddColumn) parts[2] else parts[1], Modifier.size(cell))
                            }
                        }
                    }
                }
            }
            else -> Art(spec, Modifier.fillMaxHeight().aspectRatio(1.6f))
        }
    }
}

@Composable
private fun Clock(hour: Int, minute: Int, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2 * 0.96f
        val c = center
        drawCircle(Color(0xFFFF5D7A), r, c)
        drawCircle(Color.White, r * 0.9f, c)
        fun at(degrees: Double, length: Float): Offset {
            val a = Math.toRadians(degrees - 90)
            return Offset(c.x + (cos(a) * length).toFloat(), c.y + (sin(a) * length).toFloat())
        }
        for (i in 0 until 60) {
            val big = i % 5 == 0
            drawLine(Ink, at(i * 6.0, r * if (big) 0.72f else 0.82f), at(i * 6.0, r * 0.86f), if (big) r * 0.035f else r * 0.012f)
        }
        drawLine(Ink, c, at((hour % 12) * 30.0 + minute * 0.5, r * 0.46f), r * 0.085f, StrokeCap.Round)
        drawLine(Ink, c, at(minute * 6.0, r * 0.70f), r * 0.05f, StrokeCap.Round)
        drawCircle(Color(0xFFFF5D7A), r * 0.07f, c)
        drawCircle(Ink, r * 0.9f, c, style = Stroke(r * 0.02f))
    }
}

/** An answer written as "@name=Label" is shown as the picture; the label appears once answered. */
fun pictureAnswer(option: String): Pair<String, String>? =
    if (option.startsWith("@")) option.drop(1).substringBefore('=') to option.substringAfter('=') else null

@Composable
fun AnswerArt(name: String, label: String?, textColour: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Art(name, Modifier.size(if (label == null) 104.dp else 86.dp))
        if (label != null) Txt(label, 16.sp, textColour, weight = FontWeightBold, align = TextAlign.Center, lines = 1)
    }
}
