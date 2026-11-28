package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val RoyalLightColorScheme = lightColorScheme(
    primary = RoyalBluePrimary,
    onPrimary = PureWhite,
    primaryContainer = RoyalBlueSoft,
    onPrimaryContainer = RoyalNavyDeep,
    secondary = RoyalBlueAccent,
    onSecondary = PureWhite,
    secondaryContainer = RoyalBlueSoft,
    onSecondaryContainer = RoyalNavyDeep,
    tertiary = RoyalNavyDeep,
    onTertiary = PureWhite,
    background = LightGreyBg,
    onBackground = DarkNavyText,
    surface = PureWhite,
    onSurface = DarkNavyText,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = SlateText,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = ErrorRed,
    onError = PureWhite,
    errorContainer = ErrorRedSoftBg,
    onErrorContainer = ErrorRed
)

private val RoyalDarkColorScheme = darkColorScheme(
    primary = RoyalBlueAccent,
    onPrimary = PureWhite,
    primaryContainer = RoyalBluePrimary,
    onPrimaryContainer = IvoryText,
    secondary = IceBlueHighlight,
    onSecondary = RoyalNavyDeep,
    secondaryContainer = MidnightSurfaceVariant,
    onSecondaryContainer = IceBlueHighlight,
    tertiary = RoyalBlueAccent,
    onTertiary = PureWhite,
    background = MidnightBg,
    onBackground = IvoryText,
    surface = MidnightSurface,
    onSurface = IvoryText,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = MutedBlueText,
    outline = RoyalBlueContainerDark,
    outlineVariant = RoyalBlueContainerDark,
    error = ErrorRed,
    onError = PureWhite,
    errorContainer = MidnightSurfaceVariant,
    onErrorContainer = ErrorRedSoftBg
)

val RoyalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RoyalMoneyTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RoyalDarkColorScheme else RoyalLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RoyalTypography,
        shapes = RoyalShapes,
        content = content
    )
}
