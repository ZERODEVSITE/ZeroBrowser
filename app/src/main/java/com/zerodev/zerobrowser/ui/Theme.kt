package com.zerodev.zerobrowser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zerodev.zerobrowser.R

val Gold = Color(0xFFF5B312)
val Ink = Color(0xFF07080B)

val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal), Font(R.font.cairo_bold, FontWeight.Bold), Font(R.font.cairo_black, FontWeight.Black),
)

private fun typo(): Typography {
    val b = Typography()
    return Typography(
        displayLarge = b.displayLarge.copy(fontFamily = Cairo), displayMedium = b.displayMedium.copy(fontFamily = Cairo),
        displaySmall = b.displaySmall.copy(fontFamily = Cairo), headlineLarge = b.headlineLarge.copy(fontFamily = Cairo),
        headlineMedium = b.headlineMedium.copy(fontFamily = Cairo), headlineSmall = b.headlineSmall.copy(fontFamily = Cairo),
        titleLarge = b.titleLarge.copy(fontFamily = Cairo), titleMedium = b.titleMedium.copy(fontFamily = Cairo),
        titleSmall = b.titleSmall.copy(fontFamily = Cairo), bodyLarge = b.bodyLarge.copy(fontFamily = Cairo),
        bodyMedium = b.bodyMedium.copy(fontFamily = Cairo), bodySmall = b.bodySmall.copy(fontFamily = Cairo),
        labelLarge = b.labelLarge.copy(fontFamily = Cairo), labelMedium = b.labelMedium.copy(fontFamily = Cairo),
        labelSmall = b.labelSmall.copy(fontFamily = Cairo),
    )
}

private val DarkScheme = darkColorScheme(
    primary = Gold, onPrimary = Color.Black, secondary = Color(0xFFFFD36B), background = Ink, surface = Color(0xFF12141A),
    onBackground = Color(0xFFF2F2F2), onSurface = Color(0xFFF2F2F2), surfaceVariant = Color(0xFF1C1F27),
    onSurfaceVariant = Color(0xFFB9BDC8), error = Color(0xFFFF6B6B), outline = Color(0x33FFFFFF),
)
private val LightScheme = lightColorScheme(
    primary = Color(0xFFC98A00), onPrimary = Color.White, secondary = Color(0xFFB8860B), background = Color(0xFFF7F5EF),
    surface = Color.White, onBackground = Color(0xFF14161B), onSurface = Color(0xFF14161B), surfaceVariant = Color(0xFFEDEAE0),
    onSurfaceVariant = Color(0xFF55596A), error = Color(0xFFC62828), outline = Color(0x33000000),
)

val LocalDark = compositionLocalOf { true }
val LocalReduce = compositionLocalOf { false }

@Composable
fun ZeroTheme(theme: Int, reduce: Boolean, content: @Composable () -> Unit) {
    val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark, LocalReduce provides reduce) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = typo(), content = content)
    }
}

@Composable fun t(ar: String, en: String): String =
    if (LocalConfiguration.current.locales[0].language == "ar") ar else en

@Composable
fun Modifier.zeroBg(): Modifier {
    val dark = LocalDark.current; val reduce = LocalReduce.current
    val base = MaterialTheme.colorScheme.background
    return if (reduce) this.background(base)
    else this.background(base).background(Brush.radialGradient(
        listOf(Gold.copy(alpha = if (dark) 0.16f else 0.18f), Color.Transparent), center = Offset(120f, 0f), radius = 1100f))
        .background(Brush.radialGradient(listOf(Color(0xFF3B6BFF).copy(alpha = if (dark) 0.10f else 0.06f), Color.Transparent),
            center = Offset(1000f, 2200f), radius = 1300f))
}

/** Liquid Glass: سطح زجاجي شفاف بحدود متدرجة. عند تفعيل «تقليل المؤثرات» يصبح لوناً صلباً. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(22.dp)): Modifier {
    val dark = LocalDark.current; val reduce = LocalReduce.current
    val fill: Brush = when {
        reduce -> SolidColor(MaterialTheme.colorScheme.surfaceVariant)
        dark -> Brush.verticalGradient(listOf(Color.White.copy(0.15f), Color.White.copy(0.05f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(0.92f), Color.White.copy(0.62f)))
    }
    val border = Brush.linearGradient(if (dark) listOf(Color.White.copy(0.40f), Color.White.copy(0.04f)) else listOf(Color.White, Color.Black.copy(0.08f)))
    return this.clip(shape).background(fill, shape).border(1.dp, border, shape)
}
