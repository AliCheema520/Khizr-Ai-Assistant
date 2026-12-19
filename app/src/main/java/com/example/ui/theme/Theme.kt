package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalKhizrTheme = staticCompositionLocalOf {
    KhizrThemeCatalog.baseSpecFor(KhizrThemeId.CLASSIC_BLUE)
}

@Composable
fun KhizrTheme(
    themeSpec: KhizrThemeSpec = KhizrThemeCatalog.baseSpecFor(KhizrThemeId.CLASSIC_BLUE),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalKhizrTheme provides themeSpec) {
        MaterialTheme(
            colorScheme = themeSpec.toMaterialColorScheme(),
            typography = themeSpec.typography,
            shapes = themeSpec.toMaterialShapes(),
            content = content
        )
    }
}
