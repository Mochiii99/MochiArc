package com.mochiarc.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.mochiarc.app.R
import com.mochiarc.app.MochiArcApp
import com.mochiarc.app.ui.components.ScreenScaffold
import com.mochiarc.app.ui.components.SectionHeader
import com.mochiarc.app.ui.theme.Spacing

/** Settings tab: theme, default destination, default format, engine status, about. */
@Composable
fun SettingsScreen(
    app: MochiArcApp,
    onThemeChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var theme by remember(app.prefs.themeMode) { mutableStateOf(app.prefs.themeMode) }
    var format by remember(app.prefs.defaultFormat) { mutableStateOf(app.prefs.defaultFormat) }
    val pickTree = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) app.prefs.defaultDestTree = uri.toString() }

    ScreenScaffold(title = stringResource(R.string.tab_setelan), modifier = modifier) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item { SectionHeader(title = stringResource(R.string.settings_theme)) }
            for ((value, label) in listOf(
                "" to R.string.settings_theme_system,
                "light" to R.string.settings_theme_light,
                "dark" to R.string.settings_theme_dark,
            )) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                theme = value
                                app.prefs.themeMode = value
                                onThemeChanged()
                            }
                            .padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = theme == value, onClick = null)
                        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item {
                SectionHeader(
                    title = stringResource(R.string.settings_default_dest),
                    actionLabel = stringResource(R.string.settings_pick_tree),
                    onActionClick = { pickTree.launch(null) },
                )
            }
            item {
                Text(
                    app.prefs.defaultDestTree ?: "Download/MochiArc",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SectionHeader(title = stringResource(R.string.settings_default_format)) }
            for (value in listOf("7z", "zip")) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                format = value
                                app.prefs.defaultFormat = value
                            }
                            .padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = format == value, onClick = null)
                        Text(
                            stringResource(if (value == "7z") R.string.create_format_7z else R.string.create_format_zip),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SectionHeader(title = stringResource(R.string.settings_engine)) }
            item {
                Text(
                    stringResource(
                        if (app.engine.sevenZAvailable) R.string.settings_engine_ok
                        else R.string.settings_engine_no,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SectionHeader(title = stringResource(R.string.settings_about)) }
            item {
                Text(
                    stringResource(R.string.settings_about_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
