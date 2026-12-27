package ai.opencode.feature.settings

import ai.opencode.core.sharing.shared
import ai.opencode.core.experiments.ExperimentalFeature
import ai.opencode.core.experiments.key
import ai.opencode.core.ui.fonts.SymbolFontSharedKeys
import ai.opencode.core.ui.fonts.CodeFontSharedKeys
import ai.opencode.core.ui.fonts.InterfaceFontSharedKeys
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource

/** Settings > Appearance > Fonts, with independently enabled font roles. */
@Composable
fun FontsSettingsView(store: SettingsStore) {
    val returnFocus = rememberSettingsReturnFocus(store, page = SettingsPage.Fonts)
    val interfaceFontsEnabled by remember { shared(ExperimentalFeature.interfaceFonts.key).flow }.collectAsState()
    val codeFontsEnabled by remember { shared(ExperimentalFeature.codeFonts.key).flow }.collectAsState()
    val symbolFontsEnabled by remember { shared(ExperimentalFeature.symbolFonts.key).flow }.collectAsState()

    SettingsPageScaffold(title = stringResource(R.string.settings_symbol_fonts_title), store = store, contentMaxWidth = 720.dp) {
        if (interfaceFontsEnabled) {
            settingsSection(key = "interface-font") {
                val selection by remember { shared(InterfaceFontSharedKeys.selection).flow }.collectAsState()
                SettingsRow(
                    title = stringResource(R.string.settings_interface_font_title),
                    symbol = null,
                    value = selection?.displayName ?: stringResource(R.string.settings_interface_font_default),
                    modifier = returnFocus.on(SettingsPage.InterfaceFonts),
                ) {
                    returnFocus.opened(SettingsPage.InterfaceFonts)
                    store.send(SettingsFeature.Action.PagePushed(SettingsPage.InterfaceFonts))
                }
            }
        }
        if (codeFontsEnabled) {
            settingsSection(key = "code-font") {
                val selection by remember { shared(CodeFontSharedKeys.selection).flow }.collectAsState()
                SettingsRow(
                    title = stringResource(R.string.settings_code_font_title),
                    symbol = null,
                    value = selection?.displayName ?: stringResource(R.string.settings_code_font_default),
                    modifier = returnFocus.on(SettingsPage.CodeFonts),
                ) {
                    returnFocus.opened(SettingsPage.CodeFonts)
                    store.send(SettingsFeature.Action.PagePushed(SettingsPage.CodeFonts))
                }
            }
        }
        if (symbolFontsEnabled) {
            settingsSection(key = "symbol-fonts") {
                val selection by remember { shared(SymbolFontSharedKeys.selection).flow }.collectAsState()
                SettingsRow(
                    title = stringResource(R.string.settings_symbol_font_title),
                    symbol = null,
                    value = selection?.displayName ?: stringResource(R.string.settings_symbol_font_none),
                    modifier = returnFocus.on(SettingsPage.SymbolFonts),
                ) {
                    returnFocus.opened(SettingsPage.SymbolFonts)
                    store.send(SettingsFeature.Action.PagePushed(SettingsPage.SymbolFonts))
                }
            }
        }
    }
}
