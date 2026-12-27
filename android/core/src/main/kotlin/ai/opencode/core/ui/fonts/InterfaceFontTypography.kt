package ai.opencode.core.ui.fonts

import ai.opencode.core.ui.OpenCodeFonts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

val LocalActiveInterfaceFont = compositionLocalOf<InterfaceFontFace?> { null }
val LocalInterfaceFont = compositionLocalOf<InterfaceFontFace?> { null }

val currentInterfaceFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalInterfaceFont.current?.family ?: OpenCodeFonts.system

@Composable
@ReadOnlyComposable
fun TextStyle.withInterfaceFont(): TextStyle =
    if (fontFamily == OpenCodeFonts.system) copy(fontFamily = currentInterfaceFamily) else this

@Composable
fun InterfaceFontTypography(face: InterfaceFontFace?, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalInterfaceFont provides face, content = content)
}
