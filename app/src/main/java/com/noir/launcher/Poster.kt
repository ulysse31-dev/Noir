package com.noir.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Inclinaison du téléphone, lissée, entre -1 et 1 sur chaque axe.
 * Lue seulement dans des lambdas de dessin : aucune recomposition à chaque mesure.
 */
@Composable
fun rememberTilt(active: Boolean): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(active) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var sx = 0f
        var sy = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                // x : gauche/droite ; y : le téléphone penché vers l'avant ou l'arrière (0 = tenu en main).
                val tx = (-e.values[0] / 9.81f / 0.5f).coerceIn(-1f, 1f)
                val ty = ((e.values[2] / 9.81f - 0.35f) / 0.5f).coerceIn(-1f, 1f)
                sx += (tx - sx) * 0.08f
                sy += (ty - sy) * 0.08f
                tilt.value = Offset(sx, sy)
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        if (active && sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { sm.unregisterListener(listener) }
    }
    return tilt
}

/**
 * Grain façon pellicule : les formes (dégradés de gris) sont dessinées une fois,
 * puis chaque pixel reçoit un bruit fin. Le blanc se dissout en points, le noir reste du noir.
 * [f] est l'échelle du dessin (1 = 393 x 392 px).
 */
private fun buildGrain(w: Int, h: Int, f: Float): Bitmap {
    val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(src)
    val ox = w - 393f * f
    val white = 0xFFFFFFFF.toInt()
    val black = 0xFF000000.toInt()
    fun paintOf(shader: Shader) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).also { it.shader = shader }

    // Carré en haut à droite.
    c.drawRect(
        ox + 243f * f, 0f, ox + 393f * f, 150f * f,
        paintOf(
            LinearGradient(
                ox + 393f * f, 0f, ox + 243f * f, 150f * f,
                intArrayOf(white, 0xFFD8D8D8.toInt(), black), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            ),
        ),
    )

    // Demi-disque au milieu à gauche.
    val dome = Path().apply {
        moveTo(16f * f, 258f * f)
        arcTo(RectF(16f * f, 138f * f, 256f * f, 378f * f), 180f, 180f)
        close()
    }
    c.drawPath(
        dome,
        paintOf(
            RadialGradient(
                190f * f, 270f * f, 125f * f,
                intArrayOf(white, 0xFF9A9A9A.toInt(), 0xFF2A2A2A.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            ),
        ),
    )

    // Quart de disque en bas à droite.
    val quarter = Path().apply {
        moveTo(ox + 393f * f, 260f * f)
        lineTo(ox + 393f * f, 390f * f)
        lineTo(ox + 263f * f, 390f * f)
        arcTo(RectF(ox + 263f * f, 260f * f, ox + 523f * f, 520f * f), 180f, 90f)
        close()
    }
    c.drawPath(
        quarter,
        paintOf(
            RadialGradient(
                ox + 393f * f, 390f * f, 135f * f,
                intArrayOf(white, 0xFF8A8A8A.toInt(), 0xFF2E2E2E.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP,
            ),
        ),
    )

    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    src.recycle()
    var seed = 0x9E3779B9.toInt()
    for (i in px.indices) {
        val p = px[i]
        val a = p ushr 24
        if (a == 0) {
            px[i] = 0
            continue
        }
        val g = ((p shr 16) and 0xFF) / 255f * (a / 255f)
        if (g < 0.03f) {
            px[i] = 0
            continue
        }
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 17)
        seed = seed xor (seed shl 5)
        val n1 = (seed and 0xFFFFFF) / 16777216f
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 17)
        seed = seed xor (seed shl 5)
        val n2 = (seed and 0xFFFFFF) / 16777216f
        val n = (n1 + n2) * 0.5f
        val d = g + 0.75f * (0.5f - n)
        val alpha = (1.15f * d - 0.05f).coerceIn(0f, 1f)
        px[i] = ((alpha * 255f).toInt() shl 24) or 0x00FFFFFF
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

/**
 * Accueil « affiche » : date et température, puis l'heure en très gros chiffres gras
 * (heures au-dessus, minutes en dessous) sur des formes géométriques en grain.
 * Parallaxe : les formes (plan lointain) et les chiffres (plan proche) bougent
 * en sens opposés quand on incline le téléphone et quand on glisse vers une autre page.
 */
@Composable
fun PosterClock(
    resumeTick: Int,
    playKey: Int,
    temp: Int?,
    active: Boolean,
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
    val tilt = rememberTilt(active)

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
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val f = minOf(h / 392f, w / 393f)
            val grain: ImageBitmap? by produceState<ImageBitmap?>(null, w, h) {
                value = if (w > 0 && h > 0) {
                    withContext(Dispatchers.Default) { buildGrain(w, h, f).asImageBitmap() }
                } else {
                    null
                }
            }
            val paint = remember {
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).also {
                    it.color = 0xFFFFFFFF.toInt()
                    it.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    it.letterSpacing = -0.047f
                }
            }

            // Plan lointain : les formes en grain.
            Canvas(
                Modifier
                    .fillMaxSize()
                    .riseIn(delayMillis = 120, key = playKey)
                    .graphicsLayer {
                        translationX = pageOffset() * 0.30f * size.width - tilt.value.x * 18.dp.toPx()
                        translationY = -tilt.value.y * 14.dp.toPx()
                    },
            ) {
                grain?.let { drawImage(it) }
            }

            // Plan proche : les chiffres.
            Canvas(
                Modifier
                    .fillMaxSize()
                    .riseIn(delayMillis = 60, key = playKey)
                    .graphicsLayer {
                        translationX = -pageOffset() * 0.10f * size.width + tilt.value.x * 8.dp.toPx()
                        translationY = tilt.value.y * 6.dp.toPx()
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
