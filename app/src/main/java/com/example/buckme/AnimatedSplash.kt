package com.example.buckme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val APP_CREATOR = "Vaishnav Balpande"

/**
 * A logo drawn on a 100 x 100 grid. Each stroke is one continuous line and is
 * drawn in order, so the logo appears to build itself. [fill] fades in last.
 */
class SplashLogo(val strokes: List<Path>, val fill: Path? = null, val fillAlpha: Float = 1f, val strokeWidth: Float = 5f)

/** Small helpers for describing logos on the 100 x 100 grid. */
object LogoPaths {
    fun line(vararg xy: Float, close: Boolean = false) = Path().apply {
        moveTo(xy[0], xy[1])
        var i = 2
        while (i < xy.size) { lineTo(xy[i], xy[i + 1]); i += 2 }
        if (close) close()
    }
    fun roundRect(l: Float, t: Float, r: Float, b: Float, radius: Float) =
        Path().apply { addRoundRect(RoundRect(l, t, r, b, CornerRadius(radius, radius))) }
    fun oval(l: Float, t: Float, r: Float, b: Float) = Path().apply { addOval(Rect(l, t, r, b)) }
}

/**
 * Loading screen: the logo builds itself, the app name types in, and the
 * creator's name fades in at the bottom. Calls [onFinished] when done (~2.5 s).
 */
@Composable
fun AnimatedSplash(
    appName: String,
    logo: SplashLogo,
    accent: Color,
    background: Color,
    textColor: Color,
    subtleColor: Color,
    onFinished: () -> Unit,
) {
    val build = remember { Animatable(0f) }
    val typed = remember { Animatable(0f) }
    val credit = remember { Animatable(0f) }
    val exit = remember { Animatable(1f) }
    val pulse by rememberInfiniteTransition(label = "splash").animateFloat(
        initialValue = 0.35f, targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "glow",
    )

    LaunchedEffect(Unit) {
        build.animateTo(1f, tween(1300, easing = FastOutSlowInEasing))
        launch { credit.animateTo(1f, tween(700)) }
        typed.animateTo(appName.length.toFloat(), tween(60 * appName.length, easing = LinearEasing))
        delay(700)
        exit.animateTo(0f, tween(300))
        onFinished()
    }

    val strokeShare = if (logo.fill != null) 0.8f else 1f
    val fillProgress = if (logo.fill != null) ((build.value - 0.8f) / 0.2f).coerceIn(0f, 1f) else build.value

    Box(Modifier.fillMaxSize().background(background).alpha(exit.value)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(132.dp).scale(0.92f + 0.08f * fillProgress)) {
                // Soft glow that breathes once the logo is complete.
                drawCircle(accent.copy(alpha = 0.18f * pulse * fillProgress), radius = size.minDimension * 0.62f)
                scale(size.width / 100f, size.height / 100f, pivot = Offset.Zero) {
                    logo.fill?.let { drawPath(it, accent.copy(alpha = logo.fillAlpha * fillProgress)) }
                    val measure = PathMeasure()
                    val n = logo.strokes.size
                    logo.strokes.forEachIndexed { i, path ->
                        val start = strokeShare * i / n
                        val t = ((build.value - start) / (strokeShare / n)).coerceIn(0f, 1f)
                        if (t <= 0f) return@forEachIndexed
                        measure.setPath(path, false)
                        val segment = Path()
                        measure.getSegment(0f, measure.length * t, segment, true)
                        drawPath(segment, accent, style = Stroke(width = logo.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            BasicText(
                text = typedName(appName, typed.value.toInt()),
                style = TextStyle(color = textColor, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = GoogleSans),
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 36.dp).alpha(credit.value),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText("Created by", style = TextStyle(color = subtleColor, fontSize = 12.sp, textAlign = TextAlign.Center, letterSpacing = 2.sp, fontFamily = GoogleSans))
            Spacer(Modifier.height(4.dp))
            BasicText(APP_CREATOR, style = TextStyle(color = textColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontFamily = GoogleSans))
        }
    }
}

/** Keeps the full name laid out (no jumping) while revealing it letter by letter. */
private fun typedName(name: String, shown: Int): AnnotatedString = buildAnnotatedString {
    val n = shown.coerceIn(0, name.length)
    append(name.substring(0, n))
    pushStyle(SpanStyle(color = Color.Transparent))
    append(name.substring(n))
    pop()
}
