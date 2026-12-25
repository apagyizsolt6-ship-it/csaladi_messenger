package hu.csalad.messenger.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import hu.csalad.messenger.data.Accent
import hu.csalad.messenger.data.DarkMode
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Look
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFF0E6B5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFE8DC),
    onPrimaryContainer = Color(0xFF05382F),
    secondaryContainer = Color(0xFFD9EBE5),
    onSecondaryContainer = Color(0xFF17332C),
    background = Color(0xFFF7FAF8),
    onBackground = Color(0xFF18211E),
    surface = Color(0xFFF7FAF8),
    onSurface = Color(0xFF18211E),
    surfaceVariant = Color(0xFFE3EAE6),
    onSurfaceVariant = Color(0xFF52605A),
    surfaceContainer = Color(0xFFEDF2EF),
    surfaceContainerHigh = Color(0xFFE6ECE9)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD6C2),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF145A4D),
    onPrimaryContainer = Color(0xFFD2F5EA),
    secondaryContainer = Color(0xFF24433B),
    onSecondaryContainer = Color(0xFFD3E9E1),
    background = Color(0xFF101614),
    onBackground = Color(0xFFE2E9E5),
    surface = Color(0xFF101614),
    onSurface = Color(0xFFE2E9E5),
    surfaceVariant = Color(0xFF29332F),
    onSurfaceVariant = Color(0xFFA9B7B0),
    surfaceContainer = Color(0xFF19211E),
    surfaceContainerHigh = Color(0xFF222C28)
)

@Composable
fun MessengerTheme(content: @Composable () -> Unit) {
    val isDark = when (Look.darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val view = LocalView.current
    val window = (view.context as? Activity)?.window
    // Az állapotsor ikonjai az app témájához igazodjanak, ne a telefonéhoz
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }
    MaterialTheme(colorScheme = scheme(Look.accent, isDark), content = content)
}

private class Tones(
    val light: Color, val lightBox: Color, val onLightBox: Color,
    val dark: Color, val darkBox: Color, val onDarkBox: Color
)

private fun tones(accent: Accent): Tones = when (accent) {
    Accent.GREEN -> Tones(
        Color(0xFF0E6B5C), Color(0xFFBFE8DC), Color(0xFF05382F),
        Color(0xFF7FD6C2), Color(0xFF145A4D), Color(0xFFD2F5EA)
    )
    Accent.BLUE -> Tones(
        Color(0xFF1F5FA8), Color(0xFFCFE3FA), Color(0xFF0B2F57),
        Color(0xFF9CC7F5), Color(0xFF1D4C7E), Color(0xFFDCEBFC)
    )
    Accent.PURPLE -> Tones(
        Color(0xFF6B45A6), Color(0xFFE6D9F8), Color(0xFF2E1656),
        Color(0xFFCDB4F4), Color(0xFF503380), Color(0xFFEEE4FC)
    )
    Accent.RED -> Tones(
        Color(0xFFA83232), Color(0xFFF9D6D3), Color(0xFF4A0E0E),
        Color(0xFFF5ABA5), Color(0xFF7D2626), Color(0xFFFCE1DF)
    )
    Accent.ORANGE -> Tones(
        Color(0xFF9A5200), Color(0xFFFFDDB8), Color(0xFF3D1F00),
        Color(0xFFFFBA75), Color(0xFF704000), Color(0xFFFFE6CC)
    )
    Accent.PINK -> Tones(
        Color(0xFFA83A68), Color(0xFFFAD5E3), Color(0xFF4A0C27),
        Color(0xFFF5A9C6), Color(0xFF7C2A4C), Color(0xFFFCE1EB)
    )
}

private fun scheme(accent: Accent, isDark: Boolean): ColorScheme {
    val tones = tones(accent)
    return if (isDark) {
        Dark.copy(
            primary = tones.dark,
            onPrimary = Color(0xFF10201C),
            primaryContainer = tones.darkBox,
            onPrimaryContainer = tones.onDarkBox,
            secondaryContainer = tones.darkBox,
            onSecondaryContainer = tones.onDarkBox
        )
    } else {
        Light.copy(
            primary = tones.light,
            primaryContainer = tones.lightBox,
            onPrimaryContainer = tones.onLightBox,
            secondaryContainer = tones.lightBox,
            onSecondaryContainer = tones.onLightBox
        )
    }
}

fun accentColor(accent: Accent): Color = tones(accent).light

private val memberColors = listOf(
    Color(0xFFB4472E), Color(0xFF2E6DB4), Color(0xFF7A4FA3), Color(0xFF3F7D33),
    Color(0xFFA8651A), Color(0xFFA83A68), Color(0xFF1F7A8C), Color(0xFF6B5E4B)
)

/** Mindenki állandó színt kap az azonosítójából. */
fun memberColor(uid: String): Color = memberColors[Math.floorMod(uid.hashCode(), memberColors.size)]

@Composable
fun Avatar(name: String, color: Color, size: Dp = 48.dp, photo: ByteArray? = null) {
    val bitmap = remember(photo?.contentHashCode()) { photo?.let(Images::fromBytes) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape)
        )
        return
    }
    Box(
        modifier = Modifier.size(size).background(color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().take(1).uppercase().ifEmpty { "?" },
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = (size.value * 0.42f).sp
        )
    }
}
