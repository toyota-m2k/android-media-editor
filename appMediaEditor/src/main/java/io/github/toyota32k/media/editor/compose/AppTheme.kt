package io.github.toyota32k.media.editor.compose

import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

/**
 * アプリの Compose テーマ
 *
 * XML のテーマは、実行時に Settings.applyTheme() で選ばれる（android-themes のテーマ、コントラスト、Day & Night）。
 * そのため決まったパレットは持たず、Context のテーマから色を読み取って MaterialTheme に設定する。
 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dark = isSystemInDarkTheme()
    val colorScheme = remember(context, configuration, dark) {
        context.colorSchemeFromTheme(if (dark) darkColorScheme() else lightColorScheme())
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

private fun Context.colorSchemeFromTheme(base: ColorScheme): ColorScheme = base.copy(
    primary = themeColor(AppCompatR.attr.colorPrimary) ?: base.primary,
    onPrimary = themeColor(MaterialR.attr.colorOnPrimary) ?: base.onPrimary,
    primaryContainer = themeColor(MaterialR.attr.colorPrimaryContainer) ?: base.primaryContainer,
    onPrimaryContainer = themeColor(MaterialR.attr.colorOnPrimaryContainer) ?: base.onPrimaryContainer,
    inversePrimary = themeColor(MaterialR.attr.colorPrimaryInverse) ?: base.inversePrimary,
    secondary = themeColor(MaterialR.attr.colorSecondary) ?: base.secondary,
    onSecondary = themeColor(MaterialR.attr.colorOnSecondary) ?: base.onSecondary,
    secondaryContainer = themeColor(MaterialR.attr.colorSecondaryContainer) ?: base.secondaryContainer,
    onSecondaryContainer = themeColor(MaterialR.attr.colorOnSecondaryContainer) ?: base.onSecondaryContainer,
    tertiary = themeColor(MaterialR.attr.colorTertiary) ?: base.tertiary,
    onTertiary = themeColor(MaterialR.attr.colorOnTertiary) ?: base.onTertiary,
    tertiaryContainer = themeColor(MaterialR.attr.colorTertiaryContainer) ?: base.tertiaryContainer,
    onTertiaryContainer = themeColor(MaterialR.attr.colorOnTertiaryContainer) ?: base.onTertiaryContainer,
    background = themeColor(android.R.attr.colorBackground) ?: base.background,
    onBackground = themeColor(MaterialR.attr.colorOnBackground) ?: base.onBackground,
    surface = themeColor(MaterialR.attr.colorSurface) ?: base.surface,
    onSurface = themeColor(MaterialR.attr.colorOnSurface) ?: base.onSurface,
    surfaceVariant = themeColor(MaterialR.attr.colorSurfaceVariant) ?: base.surfaceVariant,
    onSurfaceVariant = themeColor(MaterialR.attr.colorOnSurfaceVariant) ?: base.onSurfaceVariant,
    inverseSurface = themeColor(MaterialR.attr.colorSurfaceInverse) ?: base.inverseSurface,
    inverseOnSurface = themeColor(MaterialR.attr.colorOnSurfaceInverse) ?: base.inverseOnSurface,
    error = themeColor(AppCompatR.attr.colorError) ?: base.error,
    onError = themeColor(MaterialR.attr.colorOnError) ?: base.onError,
    errorContainer = themeColor(MaterialR.attr.colorErrorContainer) ?: base.errorContainer,
    onErrorContainer = themeColor(MaterialR.attr.colorOnErrorContainer) ?: base.onErrorContainer,
    outline = themeColor(MaterialR.attr.colorOutline) ?: base.outline,
    outlineVariant = themeColor(MaterialR.attr.colorOutlineVariant) ?: base.outlineVariant,
    surfaceBright = themeColor(MaterialR.attr.colorSurfaceBright) ?: base.surfaceBright,
    surfaceDim = themeColor(MaterialR.attr.colorSurfaceDim) ?: base.surfaceDim,
    surfaceContainerLowest = themeColor(MaterialR.attr.colorSurfaceContainerLowest) ?: base.surfaceContainerLowest,
    surfaceContainerLow = themeColor(MaterialR.attr.colorSurfaceContainerLow) ?: base.surfaceContainerLow,
    surfaceContainer = themeColor(MaterialR.attr.colorSurfaceContainer) ?: base.surfaceContainer,
    surfaceContainerHigh = themeColor(MaterialR.attr.colorSurfaceContainerHigh) ?: base.surfaceContainerHigh,
    surfaceContainerHighest = themeColor(MaterialR.attr.colorSurfaceContainerHighest) ?: base.surfaceContainerHighest,
    onPrimaryFixedVariant = themeColor(MaterialR.attr.colorOnPrimaryFixedVariant) ?: base.onPrimaryFixedVariant,
)

/** テーマ属性の色。テーマに定義されていなければ null */
private fun Context.themeColor(@AttrRes attr: Int): Color? {
    val value = TypedValue()
    if (!theme.resolveAttribute(attr, value, true)) return null
    return when {
        value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT -> Color(value.data)
        value.resourceId != 0 -> Color(ContextCompat.getColor(this, value.resourceId))
        else -> null
    }
}
