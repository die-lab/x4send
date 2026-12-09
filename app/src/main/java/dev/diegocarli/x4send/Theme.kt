package dev.diegocarli.x4send

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tema "Carta": inchiostro su carta, come lo schermo e-ink dell'X4.
 * Nessun colore d'accento: solo inchiostro, carta e due grigi. Il tema scuro e' un'inversione calda.
 *
 * Ruoli usati nell'app:
 * - primary / onBackground: inchiostro
 * - onSurfaceVariant: testo secondario
 * - outline: filetti forti (inchiostro), outlineVariant: filetti leggeri
 * - surfaceVariant: binario delle barre di progresso
 * - surfaceContainerHigh: carta delle copertine e dei dialoghi
 * - secondary: grigio medio delle copertine
 */
private val LightCarta = lightColorScheme(
    primary = Color(0xFF1A1A1A),
    onPrimary = Color(0xFFF4F2EC),
    primaryContainer = Color(0xFFE6E2D8),
    onPrimaryContainer = Color(0xFF1A1A1A),
    secondary = Color(0xFF6B675E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E2D8),
    onSecondaryContainer = Color(0xFF1A1A1A),
    tertiary = Color(0xFF1A1A1A),
    onTertiary = Color(0xFFF4F2EC),
    background = Color(0xFFF4F2EC),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFF4F2EC),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFDCD8CD),
    onSurfaceVariant = Color(0xFF555149),
    surfaceContainerLowest = Color(0xFFFBFAF6),
    surfaceContainerLow = Color(0xFFFBFAF6),
    surfaceContainer = Color(0xFFFBFAF6),
    surfaceContainerHigh = Color(0xFFFBFAF6),
    surfaceContainerHighest = Color(0xFFEFECE4),
    outline = Color(0xFF1A1A1A),
    outlineVariant = Color(0xFFC9C5BA),
    error = Color(0xFFA4261B),
    onError = Color(0xFFFFFFFF),
)

private val DarkCarta = darkColorScheme(
    primary = Color(0xFFECE8DE),
    onPrimary = Color(0xFF161512),
    primaryContainer = Color(0xFF2E2C26),
    onPrimaryContainer = Color(0xFFECE8DE),
    secondary = Color(0xFF8F8A7E),
    onSecondary = Color(0xFF161512),
    secondaryContainer = Color(0xFF2E2C26),
    onSecondaryContainer = Color(0xFFECE8DE),
    tertiary = Color(0xFFECE8DE),
    onTertiary = Color(0xFF161512),
    background = Color(0xFF161512),
    onBackground = Color(0xFFECE8DE),
    surface = Color(0xFF161512),
    onSurface = Color(0xFFECE8DE),
    surfaceVariant = Color(0xFF34312B),
    onSurfaceVariant = Color(0xFFA8A397),
    surfaceContainerLowest = Color(0xFF1E1D19),
    surfaceContainerLow = Color(0xFF1E1D19),
    surfaceContainer = Color(0xFF24221D),
    surfaceContainerHigh = Color(0xFF24221D),
    surfaceContainerHighest = Color(0xFF2E2C26),
    outline = Color(0xFFECE8DE),
    outlineVariant = Color(0xFF3A3730),
    error = Color(0xFFF2A79F),
    onError = Color(0xFF161512),
)

private val Serif = FontFamily.Serif

private val CartaType = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontFamily = Serif),
        titleMedium = base.titleMedium.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
        titleSmall = base.titleSmall.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
    )
}

private val CartaShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

@Composable
fun CartaTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkCarta else LightCarta,
        typography = CartaType,
        shapes = CartaShapes,
        content = content,
    )
}
