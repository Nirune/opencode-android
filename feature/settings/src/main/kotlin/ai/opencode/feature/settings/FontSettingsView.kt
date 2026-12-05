package ai.opencode.feature.settings

import ai.opencode.core.dependencies.dependency
import ai.opencode.core.fonts.CustomFonts
import ai.opencode.core.fonts.FontCatalog
import ai.opencode.core.fonts.FontLibraryClient
import ai.opencode.core.fonts.FontRole
import ai.opencode.core.fonts.FontSelection
import ai.opencode.core.ui.OpenCodeFonts
import ai.opencode.core.ui.OpenCodeTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Settings › Appearance › Fonts: the two choices, a preview, and the imported files. */
@Composable
internal fun FontSettings(send: (HomeSettingsFeature.Action) -> Unit) {
    val library = remember { dependency(FontLibraryClient) }
    val catalog by library.catalog.collectAsState()
    LaunchedEffect(Unit) { send(HomeSettingsFeature.Action.FontsAppeared) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) send(HomeSettingsFeature.Action.FontPicked(uri.toString()))
    }
    Column(Modifier.fillMaxWidth()) {
        FontRow(FontRole.Ui, catalog, send)
        FontRow(FontRole.Code, catalog, send)
        FontPreview(catalog.selected)
        SettingsButtonRow(stringResource(R.string.settings_appearance_fonts_add), onClick = { picker.launch(arrayOf("*/*")) })
        if (catalog.importFailed) {
            Text(
                stringResource(R.string.settings_appearance_fonts_failed),
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = SettingsText.summary,
                color = OpenCodeTheme.colors.danger,
            )
        }
        for (name in catalog.fonts) {
            SettingsButtonRow(
                stringResource(R.string.settings_appearance_fonts_remove, name),
                onClick = { send(HomeSettingsFeature.Action.FontRemoved(name)) },
                destructive = true,
            )
        }
        if (catalog.selected != FontSelection()) {
            SettingsButtonRow(stringResource(R.string.settings_appearance_fonts_reset), onClick = { send(HomeSettingsFeature.Action.FontsReset) })
        }
        if (catalog.needsRestart) {
            SettingsButtonRow(stringResource(R.string.settings_appearance_fonts_restart), onClick = { send(HomeSettingsFeature.Action.FontRestartTapped) })
        }
    }
}

@Composable
private fun FontRow(role: FontRole, catalog: FontCatalog, send: (HomeSettingsFeature.Action) -> Unit) {
    val builtIn = if (role == FontRole.Ui) "Inter" else "OpenMono"
    val options = buildList {
        add(SettingsMenuOption(FontSelection.DEFAULT, builtIn))
        if (role == FontRole.Ui) add(SettingsMenuOption(FontSelection.SYSTEM, stringResource(R.string.settings_appearance_fonts_system)))
        for (name in catalog.fonts) add(SettingsMenuOption(name, name.substringBeforeLast('.')))
    }
    val selected = catalog.selected.of(role)
    SettingsMenuRow(
        title = stringResource(if (role == FontRole.Ui) R.string.settings_appearance_fonts_ui else R.string.settings_appearance_fonts_code),
        value = options.firstOrNull { it.value == selected }?.title ?: builtIn,
        selection = selected,
        options = options,
        onSelect = { send(HomeSettingsFeature.Action.FontSelected(role, it)) },
    )
}

/** The selected fonts at work, before the restart that puts them everywhere. */
@Composable
private fun FontPreview(selected: FontSelection) {
    val ui = remember(selected.ui) { CustomFonts.family(selected.ui) ?: OpenCodeFonts.inter }
    val code = remember(selected.code) { CustomFonts.family(selected.code) ?: OpenCodeFonts.openMono }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.settings_appearance_fonts_preview), style = SettingsText.title.copy(fontFamily = ui), color = OpenCodeTheme.colors.text)
        Text("fun main() = println(0O 1lI)", style = SettingsText.summary.copy(fontFamily = code), color = OpenCodeTheme.colors.secondaryText)
    }
}
