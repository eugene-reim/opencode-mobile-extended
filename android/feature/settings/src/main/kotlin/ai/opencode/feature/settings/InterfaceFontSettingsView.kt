package ai.opencode.feature.settings

import ai.opencode.core.R as CoreR
import ai.opencode.core.sharing.shared
import ai.opencode.core.store.observe
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.fonts.InterfaceFontSharedKeys
import ai.opencode.core.ui.fonts.LocalActiveInterfaceFont
import ai.opencode.core.ui.fonts.SymbolFontImportError
import ai.opencode.core.ui.fonts.InterfaceFontTypography
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp

@Composable
fun InterfaceFontSettingsView(store: SettingsStore) {
    val pageState by store.observe { it.interfaceFonts }
    val state = pageState ?: return
    val selection by remember { shared(InterfaceFontSharedKeys.selection).flow }.collectAsState()
    val active = LocalActiveInterfaceFont.current
    val send = { action: InterfaceFontSettingsFeature.Action -> store.send(SettingsFeature.Action.InterfaceFonts(action)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) send(InterfaceFontSettingsFeature.Action.Picked(uri))
    }
    val error = if (state.previewExpired) stringResource(R.string.settings_code_font_preview_expired)
    else if (state.saveFailed) stringResource(R.string.settings_code_font_save_failed) else when (state.error) {
        SymbolFontImportError.InvalidFont -> stringResource(R.string.settings_interface_font_invalid)
        SymbolFontImportError.TooLarge -> stringResource(R.string.settings_symbol_font_too_large)
        SymbolFontImportError.Unreadable -> stringResource(R.string.settings_symbol_font_unreadable)
        null -> if (selection != null && active == null) stringResource(R.string.settings_symbol_font_unavailable) else null
    }
    val description = stringResource(R.string.settings_interface_font_description)
    val previewTitle = stringResource(R.string.settings_symbol_font_preview)
    SettingsPageScaffold(title = stringResource(R.string.settings_interface_font_title), store = store, contentMaxWidth = 720.dp) {
        settingsSection(key = "interface-font", footer = footerText(description)) {
            SettingsValueRow(
                title = stringResource(R.string.settings_interface_font_title),
                value = selection?.displayName ?: stringResource(R.string.settings_interface_font_default),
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
                    onClick = { send(InterfaceFontSettingsFeature.Action.Reset) }, enabled = !state.busy)
            }
            if (error != null) Text(error, style = SettingsText.summary, color = OpenCodeTheme.colors.danger,
                modifier = Modifier.padding(16.dp))
        }
        settingsSection(key = "interface-preview", header = previewTitle) {
            val candidate = state.candidate
            if (candidate != null) {
                SettingsValueRow(title = stringResource(R.string.settings_code_font_pending), value = candidate.selection.displayName)
                SettingsDivider(inset = true)
            }
            InterfaceFontTypography(candidate?.face ?: active) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val style = OpenCodeTextStyles.body
                    Text(stringResource(R.string.settings_interface_font_sample), style = style)
                    Text(stringResource(R.string.settings_interface_font_sample), style = style.copy(fontWeight = FontWeight.Bold))
                    Text(stringResource(R.string.settings_interface_font_sample), style = style.copy(fontStyle = FontStyle.Italic))
                    Text(stringResource(R.string.settings_interface_font_scripts), style = style)
                }
            }
            if (candidate != null) {
                SettingsDivider(inset = true)
                SettingsButtonRow(title = stringResource(CoreR.string.common_save),
                    onClick = { send(InterfaceFontSettingsFeature.Action.Apply) }, enabled = !state.busy)
                SettingsDivider(inset = true)
                SettingsButtonRow(title = stringResource(CoreR.string.common_cancel),
                    onClick = { send(InterfaceFontSettingsFeature.Action.Cancel) }, enabled = !state.busy)
            }
        }
    }
}
