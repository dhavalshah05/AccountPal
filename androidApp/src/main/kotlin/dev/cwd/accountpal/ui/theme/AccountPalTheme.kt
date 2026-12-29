package dev.cwd.accountpal.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cwd.accountpal.R

internal fun useDarkTheme(preference: String?, systemDark: Boolean): Boolean = when (preference) {
    "Light" -> false
    "Dark" -> true
    else -> systemDark
}

private val dmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_semibold, FontWeight(620)),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
    Font(R.font.dm_sans_extrabold, FontWeight(805)),
)

private fun textStyle(size: Int, lineHeight: Int, weight: Int, spacing: Float = 0f) = TextStyle(
    fontFamily = dmSans,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = FontWeight(weight),
    letterSpacing = spacing.sp,
)

private val typography = Typography(
    displayLarge = textStyle(57, 64, 805, -1.6f),
    displayMedium = textStyle(45, 52, 805, -1.6f),
    displaySmall = textStyle(38, 44, 805, -1.6f),
    headlineLarge = textStyle(29, 34, 805, -1.6f),
    headlineMedium = textStyle(24, 30, 700, -1f),
    headlineSmall = textStyle(21, 26, 700, -0.5f),
    titleLarge = textStyle(23, 30, 805, -1f),
    titleMedium = textStyle(15, 22, 700),
    titleSmall = textStyle(14, 20, 620),
    bodyLarge = textStyle(15, 24, 400),
    bodyMedium = textStyle(14, 20, 400),
    bodySmall = textStyle(13, 18, 400),
    labelLarge = textStyle(14, 20, 620),
    labelMedium = textStyle(13, 18, 620),
    labelSmall = textStyle(12, 16, 500),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
internal fun AccountPalTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) darkColors else lightColors,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
