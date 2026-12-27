package com.noir.launcher

import android.content.Context
import android.graphics.Typeface
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Accueil « affiche » : date et température, puis l'heure en très gros chiffres gras
 * (heures au-dessus, minutes en dessous), seuls sur le noir.
 * Parallaxe au glissement seulement : les chiffres se décalent légèrement quand on change de page.
 */
@Composable
fun PosterClock(
    resumeTick: Int,
    playKey: Int,
    temp: Int?,
    pageOffset: () -> Float,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val is24 = remember(resumeTick) { DateFormat.is24HourFormat(context) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(resumeTick) {
        while (true) {
            now = ZonedDateTime.now()
            delay(60_000L - (System.currentTimeMillis() % 60_000L) + 20L)
        }
    }
    val hourFormat = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "HH" else "h") }
    val minuteFormat = remember { DateTimeFormatter.ofPattern("mm") }
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()) }
    val dateText = remember(now) {
        now.format(dateFormat).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
    val hh = now.format(hourFormat)
    val mm = now.format(minuteFormat)

    // Toucher l'heure ouvre l'appli Horloge.
    Column(modifier.tappable { openClock(context) }) {
        Row(
            Modifier
                .fillMaxWidth()
                .riseIn(key = playKey),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(text = dateText, style = NoirType.Date)
            if (temp != null) BasicText(text = "$temp°", style = NoirType.Temp)
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val paint = remember {
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).also {
                    it.color = 0xFFFFFFFF.toInt()
                    it.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    it.letterSpacing = -0.047f
                }
            }

            // Les chiffres : aussi grands que la place le permet (hauteur ou largeur).
            val f = remember(w, h) {
                paint.textSize = 190f
                val textW = paint.measureText("08") + 6f
                if (w > 0f && h > 0f) minOf(h / 392f, w / textW) else 1f
            }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .riseIn(delayMillis = 60, key = playKey)
                    .graphicsLayer {
                        translationX = -pageOffset() * 0.10f * size.width
                    },
            ) {
                drawIntoCanvas { cv ->
                    paint.textSize = 190f * f
                    cv.nativeCanvas.drawText(hh, -6f * f, 140f * f, paint)
                    cv.nativeCanvas.drawText(mm, -6f * f, 392f * f, paint)
                }
            }
        }
    }
}
