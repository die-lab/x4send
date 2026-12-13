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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tema "Rivista": carta crema e inchiostro, serif editoriale, un solo accento bordeaux (tertiary).
 * Il tema scuro e' un'inversione calda, con l'accento schiarito per restare leggibile.
 *
 * Ruoli usati nell'app:
 * - primary / onBackground: inchiostro
 * - onSurfaceVariant: testo secondario
 * - outline: filetti forti (inchiostro), outlineVariant: filetti leggeri
 * - surfaceVariant: binario delle barre di progresso
 * - surfaceContainerHigh: carta delle copertine e dei dialoghi
 * - secondary: grigio medio delle copertine
 * - tertiary: accento bordeaux (stato, "Appena arrivato", avanzamento)
 */
private val LightCarta = lightColorScheme(
    primary = Color(0xFF1C1813),
    onPrimary = Color(0xFFF7F3EA),
    primaryContainer = Color(0xFFEDE5D6),
    onPrimaryContainer = Color(0xFF1C1813),
    secondary = Color(0xFF5A5248),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDE5D6),
    onSecondaryContainer = Color(0xFF1C1813),
    tertiary = Color(0xFF7C1D24),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF1C1813),
    surface = Color(0xFFF7F3EA),
    onSurface = Color(0xFF1C1813),
    surfaceVariant = Color(0xFFE3DACA),
    onSurfaceVariant = Color(0xFF5A5248),
    surfaceContainerLowest = Color(0xFFFBF8F2),
    surfaceContainerLow = Color(0xFFFBF8F2),
    surfaceContainer = Color(0xFFEFE8DB),
    surfaceContainerHigh = Color(0xFFE6DCC8),
    surfaceContainerHighest = Color(0xFFE0D5BF),
    outline = Color(0xFF1C1813),
    outlineVariant = Color(0xFFD9D0BF),
    error = Color(0xFFA4261B),
    onError = Color(0xFFFFFFFF),
)

private val DarkCarta = darkColorScheme(
    primary = Color(0xFFF1EBDD),
    onPrimary = Color(0xFF15120F),
    primaryContainer = Color(0xFF2E2821),
    onPrimaryContainer = Color(0xFFF1EBDD),
    secondary = Color(0xFF8E8577),
    onSecondary = Color(0xFF15120F),
    secondaryContainer = Color(0xFF2E2821),
    onSecondaryContainer = Color(0xFFF1EBDD),
    tertiary = Color(0xFFE08A84),
    onTertiary = Color(0xFF15120F),
    background = Color(0xFF15120F),
    onBackground = Color(0xFFF1EBDD),
    surface = Color(0xFF15120F),
    onSurface = Color(0xFFF1EBDD),
    surfaceVariant = Color(0xFF332D25),
    onSurfaceVariant = Color(0xFFA89F90),
    surfaceContainerLowest = Color(0xFF1B1814),
    surfaceContainerLow = Color(0xFF1B1814),
    surfaceContainer = Color(0xFF221E19),
    surfaceContainerHigh = Color(0xFF2A241D),
    surfaceContainerHighest = Color(0xFF332D25),
    outline = Color(0xFFF1EBDD),
    outlineVariant = Color(0xFF3A332B),
    error = Color(0xFFF2A79F),
    onError = Color(0xFF15120F),
)

private val Serif = FontFamily.Serif

private val CartaType = Typography().let { base ->
    base.copy(
        displaySmall = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, fontSize = 46.sp, lineHeight = 46.sp, letterSpacing = (-1.2).sp),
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
