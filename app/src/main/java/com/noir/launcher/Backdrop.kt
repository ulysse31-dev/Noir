package com.noir.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope

// Fond « Terre » : brun très sombre, avec de très grandes lueurs rouille, ocre et olive,
// sans bord visible, et un grain fin par-dessus.
private val BASE = Color(0xFF0B0705)
private val RUST = Color(0xFFA8421D)
private val OCHRE = Color(0xFFC79A2E)
private val OLIVE = Color(0xFF4A5A20)

/** Force du grain (0 = aucun, 0.2 = bien visible). */
private const val GRAIN_ALPHA = 0.12f

/** [strength] : 1 = pleine couleur ; moins = plus sombre (page notes). */
@Composable
fun Backdrop(strength: Float = 1f) {
    val tile = remember { noiseTile() }
    val grain = remember(tile) { ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)) }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(BASE)
        glow(Offset(0f, size.height * 0.04f), size.width * 1.05f, RUST, 0.36f * strength)
        glow(Offset(size.width, size.height * 0.46f), size.width * 1.0f, OCHRE, 0.22f * strength)
        glow(Offset(size.width * 0.1f, size.height * 0.95f), size.width * 1.05f, OLIVE, 0.36f * strength)
        drawRect(brush = grain, alpha = GRAIN_ALPHA)
    }
}

/** Lueur à bords doux : l'opacité retombe progressivement jusqu'à zéro, pour qu'on ne voie pas de « boule ». */
private fun DrawScope.glow(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawRect(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.3f to color.copy(alpha = alpha * 0.62f),
            0.55f to color.copy(alpha = alpha * 0.28f),
            0.8f to color.copy(alpha = alpha * 0.07f),
            1f to color.copy(alpha = 0f),
            center = center,
            radius = radius,
        ),
    )
}

/** Petite tuile de bruit (points clairs ou sombres, 2 px), répétée sur tout l'écran. */
private fun noiseTile(): ImageBitmap {
    val n = 256
    val cell = 2
    val half = n / cell
    val rnd = java.util.Random(7L)
    val values = IntArray(half * half) {
        val a = rnd.nextInt(256)
        val rgb = if (rnd.nextBoolean()) 0xFFFFFF else 0x000000
        (a shl 24) or rgb
    }
    val px = IntArray(n * n)
    for (y in 0 until n) {
        for (x in 0 until n) {
            px[y * n + x] = values[(y / cell) * half + (x / cell)]
        }
    }
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}
