package com.beehepbe.apkeditorpro

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = Color(0xFF3566F0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6ECFF),
    onPrimaryContainer = Color(0xFF0E2A80),
    secondary = Color(0xFF5A6788),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEAEEF8),
    onSecondaryContainer = Color(0xFF1B2540),
    tertiary = Color(0xFF00897B),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFF0F2F8),
    onSurfaceVariant = Color(0xFF5B6070),
    outline = Color(0xFFD3D8E4),
    outlineVariant = Color(0xFFE6E9F1),
    error = Color(0xFFD93F4C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE8EA),
    onErrorContainer = Color(0xFF7A1620)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DB6FF),
    onPrimary = Color(0xFF0B1E5C),
    primaryContainer = Color(0xFF263A82),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFFB4BEDA),
    onSecondary = Color(0xFF1E2842),
    secondaryContainer = Color(0xFF2A3350),
    onSecondaryContainer = Color(0xFFDDE3F7),
    tertiary = Color(0xFF63D2C3),
    background = Color(0xFF0F1115),
    onBackground = Color(0xFFE6E8EF),
    surface = Color(0xFF1A1D25),
    onSurface = Color(0xFFE6E8EF),
    surfaceVariant = Color(0xFF252936),
    onSurfaceVariant = Color(0xFFA9AEBD),
    outline = Color(0xFF3C4152),
    outlineVariant = Color(0xFF2C3040),
    error = Color(0xFFFF8A94),
    onError = Color(0xFF4A0A12),
    errorContainer = Color(0xFF5A1C24),
    onErrorContainer = Color(0xFFFFDADD)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = colors, shapes = AppShapes, content = content)
}

/** Soft, wide, low-contrast shadow. */
fun Modifier.softShadow(radius: Dp = 20.dp, elevation: Dp = 12.dp): Modifier = this.shadow(
    elevation = elevation,
    shape = RoundedCornerShape(radius),
    clip = false,
    ambientColor = Color(0x1A000000),
    spotColor = Color(0x33000000)
)

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.softShadow(radius),
        shape = RoundedCornerShape(radius),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}
