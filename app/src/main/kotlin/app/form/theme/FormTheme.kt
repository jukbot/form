package app.form.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.R

/**
 * Brand & semantic color tokens aligned with the FORM Light Warm design system.
 * Designed for high legibility under bright gym lighting and color-blind / B&W-print parity.
 */
object FormColors {
    val CreamBg = Color(0xFFFFF7D1)
    val CreamSoft = Color(0xFFFFFDF2)
    val YellowPrimary = Color(0xFFFFD43B)
    val YellowSoft = Color(0xFFFFE98A)
    val YellowHighlight = Color(0xFFFFF0A6)
    val YellowBorder = Color(0xFFE3D79E)
    val DividerWarm = Color(0xFFEADFA8)
    val BorderDashed = Color(0xFFC9BE85)
    val KeyShadow = Color(0xFFCFCBBB)

    val CharcoalInk = Color(0xFF1F1D17)
    val InkSecondary = Color(0xFF4A463A)
    val InkMuted = Color(0xFF6A6555)
    val InkMutedLight = Color(0xFF9C9580)
    val OnDarkSecondary = Color(0xFFEDE6C8)

    val SurfaceWhite = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF1EFE6)
    val ImeTrayBg = Color(0xFFE9E7DE)
    val DisabledBg = Color(0xFFF1ECD8)
    val DisabledBorder = Color(0xFFA8A290)

    val SuccessGreen = Color(0xFF1B5E20)
    val Danger = Color(0xFFC62828)
    val DangerSoft = Color(0xFFFFEBEE)
}

val IbmPlexSansThai = FontFamily(
    Font(R.font.ibm_plex_sans_thai_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_thai_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_thai_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_thai_bold, FontWeight.Bold),
)

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

/**
 * Tabular-figure numeric text styles using Space Grotesk so live weight/countdown
 * values never jitter horizontally.
 */
object FormNumericTypography {
    val countdownBig = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 60.sp,
        lineHeight = 64.sp,
        fontFeatureSettings = "tnum",
    )
    val stepperValue = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 50.sp,
        lineHeight = 54.sp,
        fontFeatureSettings = "tnum",
    )
    val heroScore = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        fontFeatureSettings = "tnum",
    )
    val phoneDisplay = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = 1.sp,
        fontFeatureSettings = "tnum",
    )
    val metricLarge = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        fontFeatureSettings = "tnum",
    )
    val metricMedium = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        fontFeatureSettings = "tnum",
    )
    val keypadDigit = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        fontFeatureSettings = "tnum",
    )
}

private val FormLightColors = lightColorScheme(
    primary = FormColors.YellowPrimary,
    onPrimary = FormColors.CharcoalInk,
    primaryContainer = FormColors.YellowSoft,
    onPrimaryContainer = FormColors.CharcoalInk,
    secondary = FormColors.CharcoalInk,
    onSecondary = FormColors.CreamBg,
    secondaryContainer = FormColors.SurfaceMuted,
    onSecondaryContainer = FormColors.CharcoalInk,
    tertiary = FormColors.InkSecondary,
    onTertiary = FormColors.SurfaceWhite,
    background = FormColors.CreamBg,
    onBackground = FormColors.CharcoalInk,
    surface = FormColors.SurfaceWhite,
    onSurface = FormColors.CharcoalInk,
    surfaceVariant = FormColors.CreamSoft,
    onSurfaceVariant = FormColors.InkSecondary,
    outline = FormColors.CharcoalInk,
    outlineVariant = FormColors.YellowBorder,
    inverseSurface = FormColors.CharcoalInk,
    inverseOnSurface = FormColors.CreamBg,
    inversePrimary = FormColors.YellowPrimary,
    error = FormColors.Danger,
    onError = FormColors.SurfaceWhite,
    errorContainer = FormColors.DangerSoft,
    onErrorContainer = FormColors.Danger,
)

private val FormTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = IbmPlexSansThai,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

private val FormShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Custom FORM Material 3 Light Warm theme (dynamicColor explicitly disabled for kiosk brand consistency).
 */
@Composable
fun FormTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FormLightColors,
        typography = FormTypography,
        shapes = FormShapes,
        content = content,
    )
}
