package pt.samuel.detetordrones

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val NightColors = darkColorScheme(
    primary = Color(0xFF82E0CB),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF123C36),
    onPrimaryContainer = Color(0xFFA6F2E0),
    secondary = Color(0xFFACCCED),
    onSecondary = Color(0xFF15324B),
    secondaryContainer = Color(0xFF20394C),
    onSecondaryContainer = Color(0xFFD3E7F9),
    tertiary = Color(0xFFFFCF93),
    onTertiary = Color(0xFF462A03),
    tertiaryContainer = Color(0xFF41301E),
    onTertiaryContainer = Color(0xFFFFDEA5),
    background = Color(0xFF0D161D),
    onBackground = Color(0xFFF0F4F5),
    surface = Color(0xFF14212B),
    onSurface = Color(0xFFF0F4F5),
    surfaceVariant = Color(0xFF22333E),
    onSurfaceVariant = Color(0xFFB7C7CF),
    outline = Color(0xFF8095A0),
    outlineVariant = Color(0xFF354854),
    error = Color(0xFFFFB4AB),
    surfaceContainer = Color(0xFF172630),
    surfaceContainerHigh = Color(0xFF1F303B),
    surfaceContainerHighest = Color(0xFF293C47),
)

private val Defaults = Typography()
private val DetetorTypography = Defaults.copy(
    headlineMedium = Defaults.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
    titleLarge = Defaults.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Defaults.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
internal fun DetetorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NightColors, typography = DetetorTypography, content = content)
}
