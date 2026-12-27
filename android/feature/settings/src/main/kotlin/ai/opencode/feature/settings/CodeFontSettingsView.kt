package ai.opencode.feature.settings

import ai.opencode.core.R as CoreR
import ai.opencode.core.sharing.shared
import ai.opencode.core.store.observe
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.fonts.CodeFontSharedKeys
import ai.opencode.core.ui.fonts.LocalCodeFont
import ai.opencode.core.ui.fonts.SymbolFontImportError
import ai.opencode.core.ui.fonts.currentCodeFamily
import ai.opencode.core.ui.fonts.SymbolText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp

@Composable
fun CodeFontSettingsView(store: SettingsStore) {
    val pageState by store.observe { it.codeFonts }
    val state = pageState ?: return
    val selection by remember { shared(CodeFontSharedKeys.selection).flow }.collectAsState()
    val active = LocalCodeFont.current
    val send = { action: CodeFontSettingsFeature.Action -> store.send(SettingsFeature.Action.CodeFonts(action)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) send(CodeFontSettingsFeature.Action.Picked(uri))
    }
    val error = if (state.previewExpired) stringResource(R.string.settings_code_font_preview_expired)
    else if (state.saveFailed) stringResource(R.string.settings_code_font_save_failed) else when (state.error) {
        SymbolFontImportError.InvalidFont -> stringResource(R.string.settings_code_font_invalid)
        SymbolFontImportError.TooLarge -> stringResource(R.string.settings_symbol_font_too_large)
        SymbolFontImportError.Unreadable -> stringResource(R.string.settings_symbol_font_unreadable)
        null -> if (selection != null && active == null) stringResource(R.string.settings_symbol_font_unavailable) else null
    }
    val description = stringResource(R.string.settings_code_font_description)
    val previewTitle = stringResource(R.string.settings_symbol_font_preview)
    SettingsPageScaffold(title = stringResource(R.string.settings_code_font_title), store = store, contentMaxWidth = 720.dp) {
        settingsSection(key = "code-font", footer = footerText(description)) {
            SettingsValueRow(
                title = stringResource(R.string.settings_code_font_title),
                value = selection?.displayName ?: stringResource(R.string.settings_code_font_default),
            )
            SettingsDivider(inset = true)
            SettingsButtonRow(
                title = stringResource(if (state.busy) R.string.settings_symbol_font_loading else R.string.settings_symbol_font_choose),
                onClick = { picker.launch(arrayOf("*/*")) },
                enabled = !state.busy,
            )
            if (selection != null) {
                SettingsDivider(inset = true)
                SettingsButtonRow(title = stringResource(R.string.settings_code_font_reset),
                    onClick = { send(CodeFontSettingsFeature.Action.Reset) }, enabled = !state.busy)
            }
            if (error != null) Text(error, style = SettingsText.summary, color = OpenCodeTheme.colors.danger,
                modifier = Modifier.padding(16.dp))
        }
        settingsSection(key = "code-preview", header = previewTitle) {
            val candidate = state.candidate
            if (candidate != null) {
                SettingsValueRow(title = stringResource(R.string.settings_code_font_pending), value = candidate.selection.displayName)
                SettingsDivider(inset = true)
            }
            CompositionLocalProvider(LocalCodeFont provides (candidate?.face ?: active)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val style = OpenCodeTextStyles.body.copy(fontFamily = currentCodeFamily)
                    SymbolText("Aa Bb 0123456789 [] {} ()", style = style)
                    SymbolText("const result = 123;", style = style.copy(fontWeight = FontWeight.Bold))
                    SymbolText("return result;", style = style.copy(fontStyle = FontStyle.Italic))
                    SymbolText("A " + String(Character.toChars(0xF013)) + " B " + String(Character.toChars(0xE0B8)), style = style)
                }
            }
            if (candidate != null) {
                SettingsDivider(inset = true)
                SettingsButtonRow(title = stringResource(CoreR.string.common_save),
                    onClick = { send(CodeFontSettingsFeature.Action.Apply) }, enabled = !state.busy)
                SettingsDivider(inset = true)
                SettingsButtonRow(title = stringResource(CoreR.string.common_cancel),
                    onClick = { send(CodeFontSettingsFeature.Action.Cancel) }, enabled = !state.busy)
            }
        }
    }
}
