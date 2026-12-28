package com.santra.skor.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.santra.skor.R
import com.santra.skor.data.local.ThemeMode

/** Santra renkleri: antrasit zemin, beyaz yazı, gri yardımcı metin; yeşil yalnızca canlı ve seçili olan için. */
@Immutable
data class SantraColors(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val live: Color,
    val liveSoft: Color,
    val onLive: Color,
    val star: Color,
    val yellowCard: Color,
    val redCard: Color,
    val pitch: Color,
    val pitchLine: Color,
    val demo: Color,
    val onDemo: Color,
)

private val Dark = SantraColors(
    background = Color(0xFF0D0F11), surface = Color(0xFF15181B), raised = Color(0xFF1F2428), line = Color(0xFF282E33),
    text = Color(0xFFF5F7F8), muted = Color(0xFF9AA4AC), live = Color(0xFF34D978), liveSoft = Color(0xFF14301F),
    onLive = Color(0xFF05170C), star = Color(0xFFF2C14B), yellowCard = Color(0xFFF2C832), redCard = Color(0xFFF0524F),
    pitch = Color(0xFF14261C), pitchLine = Color(0xFF2B4A38), demo = Color(0xFFF2C14B), onDemo = Color(0xFF231A02),
)

private val Light = SantraColors(
    background = Color(0xFFEFF1F2), surface = Color(0xFFFFFFFF), raised = Color(0xFFE4E8EA), line = Color(0xFFDCE1E4),
    text = Color(0xFF14181B), muted = Color(0xFF5B656D), live = Color(0xFF0A7D3E), liveSoft = Color(0xFFDDF3E5),
    onLive = Color(0xFFFFFFFF), star = Color(0xFFB37A00), yellowCard = Color(0xFFE0B010), redCard = Color(0xFFCF2F2C),
    pitch = Color(0xFFDCEBE1), pitchLine = Color(0xFFAECBB9), demo = Color(0xFFF2C14B), onDemo = Color(0xFF231A02),
)

private val LocalColors = staticCompositionLocalOf { Dark }

val Fira = FontFamily(
    Font(R.font.fira_sans_regular, FontWeight.Normal),
    Font(R.font.fira_sans_medium, FontWeight.Medium),
    Font(R.font.fira_sans_semibold, FontWeight.SemiBold),
    Font(R.font.fira_sans_extrabold, FontWeight.ExtraBold),
)

/** Rakamlar eşit genişlikte: skor ve dakika değişirken satır oynamaz. */
private const val TABULAR = "tnum, lnum"

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tabular: Boolean = false) = TextStyle(
    fontFamily = Fira, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp,
    fontFeatureSettings = if (tabular) TABULAR else null,
)

object SantraType {
    val hero = style(52, 56, FontWeight.ExtraBold, tabular = true)
    val title = style(22, 28, FontWeight.SemiBold)
    val heading = style(17, 22, FontWeight.SemiBold)
    val body = style(15, 20)
    val bodyStrong = style(15, 20, FontWeight.SemiBold)
    val label = style(13, 18, FontWeight.Medium)
    val small = style(12, 16)
    val score = style(17, 20, FontWeight.SemiBold, tabular = true)
    val number = style(13, 18, FontWeight.Medium, tabular = true)
}

object Santra {
    val colors: SantraColors
        @Composable get() = LocalColors.current
}

@Composable
fun SantraTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val c = if (dark) Dark else Light
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.live, onPrimary = c.onLive, primaryContainer = c.liveSoft, onPrimaryContainer = c.live,
        secondary = c.live, onSecondary = c.onLive, secondaryContainer = c.raised, onSecondaryContainer = c.text,
        background = c.background, onBackground = c.text, surface = c.surface, onSurface = c.text,
        surfaceVariant = c.raised, onSurfaceVariant = c.muted, surfaceTint = c.surface,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.raised, surfaceContainerHighest = c.raised,
        outline = c.muted, outlineVariant = c.line, error = c.redCard, onError = Color.White,
    )
    val typography = Typography(
        titleLarge = SantraType.title, titleMedium = SantraType.heading, headlineSmall = SantraType.title,
        bodyLarge = SantraType.body, bodyMedium = SantraType.body, bodySmall = SantraType.small,
        labelLarge = SantraType.bodyStrong, labelMedium = SantraType.label, labelSmall = SantraType.small,
    )
    CompositionLocalProvider(LocalColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
