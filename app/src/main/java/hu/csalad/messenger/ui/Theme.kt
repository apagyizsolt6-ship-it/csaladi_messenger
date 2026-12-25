package hu.csalad.messenger.ui

import androidx.compose.foundation.background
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
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content
    )
}

private val memberColors = listOf(
    Color(0xFFB4472E), Color(0xFF2E6DB4), Color(0xFF7A4FA3), Color(0xFF3F7D33),
    Color(0xFFA8651A), Color(0xFFA83A68), Color(0xFF1F7A8C), Color(0xFF6B5E4B)
)

/** Mindenki állandó színt kap az azonosítójából. */
fun memberColor(uid: String): Color = memberColors[Math.floorMod(uid.hashCode(), memberColors.size)]

@Composable
fun Avatar(name: String, color: Color, size: Dp = 48.dp) {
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
