package hu.csalad.messenger.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Brush
import hu.csalad.messenger.data.ColorChoice
import hu.csalad.messenger.data.hslArgb
import hu.csalad.messenger.data.readableFill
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import hu.csalad.messenger.data.AppFont
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MessengerTheme(content: @Composable () -> Unit) {
    val isDark = Look.premium || when (Look.darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK, DarkMode.BLACK -> true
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
    MaterialTheme(
        colorScheme = if (Look.premium) premiumScheme
        else scheme(Look.color, isDark, Look.darkMode == DarkMode.BLACK),
        typography = typography(Look.font)
    ) {
        // A választott betűméret a telefon saját beállítására szorzódik rá
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale * Look.textSize.scale),
            content = content
        )
    }
}

/** A választott betűtípus minden szövegstílusra. */
@Composable
private fun typography(font: AppFont): Typography {
    val family = remember(font) { fontFamily(font) } ?: return Typography()
    val base = Typography()
    fun TextStyle.styled() = copy(fontFamily = family)
    return Typography(
        displayLarge = base.displayLarge.styled(),
        displayMedium = base.displayMedium.styled(),
        displaySmall = base.displaySmall.styled(),
        headlineLarge = base.headlineLarge.styled(),
        headlineMedium = base.headlineMedium.styled(),
        headlineSmall = base.headlineSmall.styled(),
        titleLarge = base.titleLarge.styled(),
        titleMedium = base.titleMedium.styled(),
        titleSmall = base.titleSmall.styled(),
        bodyLarge = base.bodyLarge.styled(),
        bodyMedium = base.bodyMedium.styled(),
        bodySmall = base.bodySmall.styled(),
        labelLarge = base.labelLarge.styled(),
        labelMedium = base.labelMedium.styled(),
        labelSmall = base.labelSmall.styled()
    )
}

fun fontFamily(font: AppFont): FontFamily? =
    font.family?.let { FontFamily(Typeface.create(it, Typeface.NORMAL)) }

private fun hsl(h: Float, s: Float, l: Float) = Color(hslArgb(h, s, l))

private fun scheme(choice: ColorChoice, isDark: Boolean, isBlack: Boolean): ColorScheme {
    val h = choice.hue
    // A nagyon fakó (szürkés) színeknél a háttér is maradjon fakó
    val s = choice.sat
    fun tint(amount: Float) = minOf(amount, s)
    return if (isDark) {
        val background = if (isBlack) Color.Black else hsl(h, tint(0.22f), 0.08f)
        val card = hsl(h, tint(0.18f), if (isBlack) 0.11f else 0.14f)
        val box = hsl(h, tint(0.35f), 0.20f)
        darkColorScheme(
            primary = hsl(h, s, 0.80f),
            onPrimary = hsl(h, tint(0.5f), 0.10f),
            primaryContainer = box,
            onPrimaryContainer = hsl(h, s, 0.90f),
            secondaryContainer = box,
            onSecondaryContainer = hsl(h, s, 0.90f),
            background = background,
            onBackground = Color(0xFFF2F4F8),
            surface = background,
            onSurface = Color(0xFFF2F4F8),
            surfaceVariant = hsl(h, tint(0.18f), 0.22f),
            onSurfaceVariant = Color(0xFFA8B0BF),
            surfaceContainerLow = card,
            surfaceContainer = card,
            surfaceContainerHigh = card,
            surfaceContainerHighest = hsl(h, tint(0.18f), 0.18f),
            outlineVariant = hsl(h, tint(0.18f), 0.24f)
        )
    } else {
        val background = hsl(h, tint(0.35f), 0.96f)
        val box = hsl(h, tint(0.60f), 0.92f)
        lightColorScheme(
            primary = Color(readableFill(h, s, minOf(choice.lig, 0.32f))),
            onPrimary = Color.White,
            primaryContainer = box,
            onPrimaryContainer = hsl(h, s, 0.16f),
            secondaryContainer = box,
            onSecondaryContainer = hsl(h, s, 0.16f),
            background = background,
            onBackground = Color(0xFF161A22),
            surface = background,
            onSurface = Color(0xFF161A22),
            surfaceVariant = hsl(h, tint(0.30f), 0.90f),
            onSurfaceVariant = Color(0xFF555D6E),
            surfaceContainerLow = Color.White,
            surfaceContainer = Color.White,
            surfaceContainerHigh = Color.White,
            surfaceContainerHighest = hsl(h, tint(0.30f), 0.93f),
            outlineVariant = hsl(h, tint(0.25f), 0.86f)
        )
    }
}

val Gold = Color(0xFFE3C282)
private val GoldDeep = Color(0xFFC79C52)
private val GoldInk = Color(0xFF1A1406)
private val Night = Color(0xFF0B0F1A)
private val NightCard = Color(0xFF171C2A)

private val premiumScheme = darkColorScheme(
    primary = Gold,
    onPrimary = GoldInk,
    primaryContainer = Color(0xFF252B3D),
    onPrimaryContainer = Gold,
    secondaryContainer = Color(0xFF252B3D),
    onSecondaryContainer = Gold,
    background = Night,
    onBackground = Color(0xFFF6F1E7),
    surface = Night,
    onSurface = Color(0xFFF6F1E7),
    surfaceVariant = Color(0xFF222838),
    onSurfaceVariant = Color(0xFFA9A69F),
    surfaceContainerLow = NightCard,
    surfaceContainer = NightCard,
    surfaceContainerHigh = NightCard,
    surfaceContainerHighest = Color(0xFF232939),
    outlineVariant = Color(0xFF3A3526)
)

/** A képernyők háttere; prémiumban felülről halvány kék fény. */
@Composable
fun screenBrush(): Brush =
    if (Look.premium) Brush.verticalGradient(listOf(Color(0xFF1B2744), Night, Color(0xFF07090F)))
    else SolidColor(MaterialTheme.colorScheme.background)

/** Kitöltés (gombok, saját buborék). Konkrét szín megadásakor azt mutatja (színminták). */
fun fillColor(choice: ColorChoice? = null): Color {
    if (choice == null && Look.premium) return Gold
    val c = choice ?: Look.color
    return Color(readableFill(c.hue, c.sat, c.lig))
}

fun fillBrush(choice: ColorChoice? = null): Brush {
    if (choice == null && Look.premium) {
        return Brush.linearGradient(listOf(Color(0xFFF0D9A4), GoldDeep))
    }
    val c = choice ?: Look.color
    val first = fillColor(c)
    val second = c.hue2?.let { Color(readableFill(it, c.sat, c.lig)) } ?: first
    return Brush.linearGradient(listOf(first, second))
}

/** A kitöltésen olvasható szöveg és ikon színe. */
fun onFill(): Color = if (Look.premium) GoldInk else Color.White

/** Profilkép körüli arany keret a prémium kinézetben. */
fun Modifier.goldRing(width: Dp = 2.dp): Modifier =
    if (Look.premium) border(width, Gold, CircleShape).padding(width + 1.dp) else this

private val memberColors = listOf(
    Color(0xFFB4472E), Color(0xFF2E6DB4), Color(0xFF7A4FA3), Color(0xFF3F7D33),
    Color(0xFFA8651A), Color(0xFFA83A68), Color(0xFF1F7A8C), Color(0xFF6B5E4B)
)

/** Mindenki állandó színt kap az azonosítójából. */
fun memberColor(uid: String): Color = memberColors[Math.floorMod(uid.hashCode(), memberColors.size)]

@Composable
fun Avatar(
    name: String,
    color: Color,
    size: Dp = 48.dp,
    photo: ByteArray? = null,
    ring: Boolean = true
) {
    val bitmap = remember(photo?.contentHashCode()) { photo?.let(Images::fromBytes) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).then(if (ring) Modifier.goldRing() else Modifier).clip(CircleShape)
        )
        return
    }
    Box(
        modifier = Modifier.size(size).then(if (ring) Modifier.goldRing() else Modifier).background(color, CircleShape),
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
