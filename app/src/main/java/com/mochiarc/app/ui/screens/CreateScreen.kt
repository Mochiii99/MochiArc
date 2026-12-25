package com.mochiarc.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.mochiarc.app.R
import com.mochiarc.app.MochiArcApp
import com.mochiarc.app.task.TaskScheduler
import com.mochiarc.app.ui.components.SectionHeader
import com.mochiarc.app.ui.components.ScreenScaffold
import com.mochiarc.app.ui.icons.AppIcon
import com.mochiarc.app.ui.icons.AppIcons
import com.mochiarc.app.ui.theme.Spacing
import com.mochiarc.engine.CreateOptions
import com.mochiarc.engine.TaskKind
import com.mochiarc.engine.TaskRecord
import java.io.File

/** Create tab: source selection, format, AES-256, split volume, and background run. */
@Composable
fun CreateScreen(
    app: MochiArcApp,
    initialSources: List<String>,
    initialNames: List<String>,
    onEnqueue: (TaskRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sources by remember(initialSources) { mutableStateOf(initialSources) }
    var names by remember(initialNames) { mutableStateOf(initialNames) }
    var name by remember { mutableStateOf("arsip") }
    var format by remember(app.prefs.defaultFormat) { mutableStateOf(app.prefs.defaultFormat) }
    var level by remember { mutableStateOf(5) }
    var password by remember { mutableStateOf("") }
    var splitMb by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }

    val pickFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            sources = sources + uris.map { it.toString() }
            names = names + uris.map { it.pathSegments?.lastOrNull() ?: it.toString() }
        }
    }
    val pickDest = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) destination = uri.toString() }

    ScreenScaffold(title = stringResource(R.string.tab_buat), modifier = modifier) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                SectionHeader(
                    title = stringResource(R.string.create_sources),
                    actionLabel = stringResource(R.string.create_add_more),
                    onActionClick = { pickFiles.launch(arrayOf("*/*")) },
                )
                if (names.isEmpty()) {
                    Text(
                        stringResource(R.string.loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(
                names,
                key = { index, _ -> sources.getOrNull(index) ?: index.toString() },
            ) { index, label ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(AppIcons.File),
                        contentDescription = null,
                        modifier = Modifier.padding(end = Spacing.sm),
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.IconButton(
                        onClick = {
                            sources = sources.filterIndexed { i, _ -> i != index }
                            names = names.filterIndexed { i, _ -> i != index }
                        },
                    ) {
                        Icon(painterResource(AppIcons.Close), contentDescription = stringResource(R.string.cancel))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.create_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Text(stringResource(R.string.create_format), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FormatChoice(
                        label = stringResource(R.string.create_format_7z),
                        selected = format == "7z",
                        onClick = { format = "7z" },
                        modifier = Modifier.weight(1f),
                    )
                    FormatChoice(
                        label = stringResource(R.string.create_format_zip),
                        selected = format == "zip",
                        onClick = { format = "zip" },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Text(stringResource(R.string.create_level), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    for ((value, labelRes) in listOf(
                        1 to R.string.create_level_fast,
                        5 to R.string.create_level_balanced,
                        9 to R.string.create_level_best,
                    )) {
                        FormatChoice(
                            label = stringResource(labelRes),
                            selected = level == value,
                            onClick = { level = value },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.create_password)) },
                    placeholder = { Text(stringResource(R.string.create_password_aes)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = splitMb,
                    onValueChange = { splitMb = it.filter { c -> c.isDigit() } },
                    label = { Text(stringResource(R.string.create_split_size)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.create_split),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = splitMb.isNotEmpty(),
                        onCheckedChange = { splitMb = if (it) "10" else "" },
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = { pickDest.launch(null) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget),
                ) {
                    Text(
                        destination.ifBlank { stringResource(R.string.create_dest) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item {
                Button(
                    onClick = {
                        val split = splitMb.toLongOrNull()?.let { it * 1_048_576L }
                        val outName = name.ifBlank { "arsip" } + if (format == "zip") ".zip" else ".7z"
                        val outDir = destination.ifBlank {
                            File(android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_DOWNLOADS), "MochiArc").absolutePath
                        }
                        val outFile = File(outDir, outName).absolutePath
                        val record = TaskRecord(
                            id = TaskScheduler.newId(),
                            kind = TaskKind.CREATE,
                            source = sources.joinToString("\n"),
                            sourceLabel = outName,
                            dest = outFile,
                            password = password.ifBlank { null },
                            options = CreateOptions(
                                format = format, level = level,
                                password = password.ifBlank { null },
                                splitBytes = split,
                            ),
                        )
                        TaskScheduler.enqueue(app, record)
                        onEnqueue(record)
                    },
                    enabled = sources.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget),
                ) {
                    AppIcon(AppIcons.ArchivePlus, contentDescription = null)
                    Text(stringResource(R.string.create_run), modifier = Modifier.padding(start = Spacing.sm))
                }
            }
        }
    }
}

@Composable
private fun FormatChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected) Button(onClick = onClick, modifier = modifier) { Text(label, maxLines = 1) }
    else OutlinedButton(onClick = onClick, modifier = modifier) { Text(label, maxLines = 1) }
}
