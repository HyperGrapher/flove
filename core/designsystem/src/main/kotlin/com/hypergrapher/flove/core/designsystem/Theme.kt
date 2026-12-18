package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/** Flove is dark only: there is no light scheme and no dynamic colour. */
@Composable
fun FloveTheme(content: @Composable () -> Unit) {
    val windowClass = currentWindowClass()
    val colors = FloveColors()
    val type = if (windowClass.compact) FloveTypography.compact() else FloveTypography()
    val scheme =
        darkColorScheme(
            primary = colors.rose,
            onPrimary = colors.text,
            secondary = colors.violet,
            onSecondary = colors.text,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.card,
            onSurfaceVariant = colors.text2,
            outline = colors.line2,
            outlineVariant = colors.line,
            error = colors.error,
            scrim = colors.scrim,
        )
    CompositionLocalProvider(
        LocalFloveColors provides colors,
        LocalFloveTypography provides type,
        LocalWindowClass provides windowClass,
        LocalFloveSpacing provides if (windowClass.compact) FloveSpacing.compact() else FloveSpacing(),
        LocalFloveRadii provides FloveRadii(),
        LocalFloveSizes provides FloveSizes(),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes =
                Shapes(
                    small = RoundedCornerShape(FloveRadii().md),
                    medium = RoundedCornerShape(FloveRadii().lg),
                    large = RoundedCornerShape(FloveRadii().xl),
                    extraLarge = RoundedCornerShape(FloveRadii().x2l),
                ),
            typography =
                Typography(
                    bodyLarge = type.body,
                    bodyMedium = type.body,
                    bodySmall = type.small,
                    titleLarge = type.title,
                    titleMedium = type.heading,
                    labelLarge = type.label,
                ),
            content = content,
        )
    }
}

/** Access to the tokens: `FloveTheme.colors.rose`, `FloveTheme.type.body`, `FloveTheme.spacing.s4`. */
object FloveTheme {
    val colors: FloveColors
        @Composable @ReadOnlyComposable
        get() = LocalFloveColors.current
    val type: FloveTypography
        @Composable @ReadOnlyComposable
        get() = LocalFloveTypography.current
    val spacing: FloveSpacing
        @Composable @ReadOnlyComposable
        get() = LocalFloveSpacing.current
    val radii: FloveRadii
        @Composable @ReadOnlyComposable
        get() = LocalFloveRadii.current
    val sizes: FloveSizes
        @Composable @ReadOnlyComposable
        get() = LocalFloveSizes.current
}
