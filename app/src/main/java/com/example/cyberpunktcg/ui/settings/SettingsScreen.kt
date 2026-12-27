package com.example.cyberpunktcg.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import com.example.cyberpunktcg.BuildConfig
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.model.ThemeMode
import com.example.cyberpunktcg.sensors.LightSensorState
import com.example.cyberpunktcg.update.UpdateStep
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// Send the theme choice to the Activity so it can update the whole screen.
@Composable
internal fun SettingsScreen(
    page: SettingsPage?,
    onPageChange: (SettingsPage?) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    light: LightSensorState?,
    updates: UpdateViewModel,
    unsavedDeck: Boolean,
) {
    val update by updates.state.collectAsStateWithLifecycle()
    val activity = androidx.activity.compose.LocalActivity.current as? com.example.cyberpunktcg.CompanionActivity
    val tag = activity?.currentLanguage().orEmpty()
    val languages = listOf("" to stringResource(R.string.follow_system), "en" to "English", "ru" to "Русский")
    val theme = stringResource(when (themeMode) {
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
        ThemeMode.AUTO -> R.string.theme_auto
    })
    BackHandler(enabled = page != null) { onPageChange(null) }
    key(page) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    null -> {
                        GroupLabel(R.string.settings_interface)
                        SettingsGroup {
                            SettingsRow(R.drawable.ic_moon, R.string.theme_title, theme) { onPageChange(SettingsPage.THEME) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsRow(R.drawable.ic_language, R.string.language,
                                languages.firstOrNull { it.first == tag }?.second ?: languages.first().second) {
                                onPageChange(SettingsPage.LANGUAGE)
                            }
                        }
                        GroupLabel(R.string.settings_data)
                        SettingsGroup {
                            SettingsRow(R.drawable.ic_collection, R.string.settings_catalog,
                                stringResource(R.string.settings_catalog_hint)) { onPageChange(SettingsPage.CATALOG) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsRow(R.drawable.ic_backup, R.string.settings_backup,
                                stringResource(R.string.settings_backup_hint)) { onPageChange(SettingsPage.BACKUP) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsRow(R.drawable.ic_update, R.string.updates, when {
                                update.step == UpdateStep.READY -> stringResource(R.string.update_ready, update.version.orEmpty())
                                updates.automatic -> stringResource(R.string.updates_auto_on)
                                else -> stringResource(R.string.updates_auto_off)
                            }) { onPageChange(SettingsPage.UPDATES) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsRow(R.drawable.ic_about, R.string.settings_about,
                                stringResource(R.string.settings_about_hint)) { onPageChange(SettingsPage.ABOUT) }
                        }
                    }
                    SettingsPage.THEME -> {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(Modifier.fillMaxWidth().selectableGroup()) {
                                ThemeOption(
                                    label = stringResource(R.string.theme_light),
                                    selected = themeMode == ThemeMode.LIGHT,
                                    onClick = { onPageChange(null); onThemeModeChange(ThemeMode.LIGHT) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ThemeOption(
                                    label = stringResource(R.string.theme_dark),
                                    selected = themeMode == ThemeMode.DARK,
                                    onClick = { onPageChange(null); onThemeModeChange(ThemeMode.DARK) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ThemeOption(
                                    label = stringResource(R.string.theme_auto),
                                    supportingText = stringResource(R.string.theme_auto_description),
                                    selected = themeMode == ThemeMode.AUTO,
                                    onClick = { onPageChange(null); onThemeModeChange(ThemeMode.AUTO) },
                                )
                            }
                        }
                        // Only show the light reading when Auto is on.
                        if (themeMode == ThemeMode.AUTO && light != null) {
                            Text(
                                text = when {
                                    !light.available -> stringResource(R.string.light_sensor_unavailable)
                                    light.lux == null -> stringResource(R.string.light_sensor_waiting)
                                    else -> stringResource(R.string.light_sensor_value, light.lux)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                    SettingsPage.LANGUAGE -> {
                        SettingsGroup {
                            Column(Modifier.fillMaxWidth().selectableGroup()) {
                                languages.forEach { (code, label) ->
                                    ThemeOption(label, code == tag, {
                                        onPageChange(null)
                                        activity?.changeLanguage(code)
                                    })
                                }
                            }
                        }
                    }
                    SettingsPage.CATALOG -> CatalogSettings()
                    SettingsPage.BACKUP -> BackupSettings()
                    SettingsPage.UPDATES -> {
                        UpdateSettings(update, updates.automatic, unsavedDeck, updates::changeAutomatic, updates::checkOrInstall)
                    }
                    SettingsPage.ABOUT -> {
                        Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
                        Text(stringResource(R.string.fan_notice), style = MaterialTheme.typography.bodyMedium)
                        GroupLabel(R.string.privacy_title)
                        Text(stringResource(R.string.privacy_camera), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.privacy_stack), style = MaterialTheme.typography.bodyMedium)
                        if (!BuildConfig.SAMPLE_CATALOG) {
                            Text(stringResource(R.string.privacy_network), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!BuildConfig.DEBUG) {
                            Text(stringResource(R.string.privacy_updates), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

// The top bar shows the name of the open page.
internal enum class SettingsPage(@get:StringRes val titleResId: Int) {
    THEME(R.string.theme_title),
    LANGUAGE(R.string.language),
    CATALOG(R.string.settings_catalog),
    BACKUP(R.string.settings_backup),
    UPDATES(R.string.updates),
    ABOUT(R.string.settings_about),
}

@Composable
private fun GroupLabel(title: Int) {
    Text(stringResource(title), color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp).semantics { heading() })
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column { content() }
    }
}

@Composable
private fun SettingsRow(icon: Int, title: Int, value: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_next), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ThemeOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    supportingText: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val titleColor = if (selected) colors.onPrimaryContainer else colors.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Make the whole row one choice. The radio button just shows whether it is selected.
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = titleColor)
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) titleColor else colors.onSurfaceVariant,
                )
            }
        }
    }
}
