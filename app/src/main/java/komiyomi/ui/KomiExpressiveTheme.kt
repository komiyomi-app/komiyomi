package komiyomi.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive look for the whole app: rounder corners and bolder headings.
 * Applied in TachiyomiTheme, so every screen (ours and Aniyomi's) picks it up.
 */
object KomiExpressiveTheme {

    /** Default M3 is 4/8/12/16/28 dp; Expressive leans rounder. */
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

    /** Same sizes as M3, heavier weights for display/headline/title text. */
    val typography: Typography = Typography().run {
        copy(
            displayLarge = displayLarge.copy(fontWeight = FontWeight.Black),
            displayMedium = displayMedium.copy(fontWeight = FontWeight.Black),
            displaySmall = displaySmall.copy(fontWeight = FontWeight.Black),
            headlineLarge = headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
            headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
            headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
            titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
            titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
            titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold),
            labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}
