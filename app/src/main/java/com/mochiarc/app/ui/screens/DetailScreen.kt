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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.mochiarc.app.ui.components.ScreenScaffold
import com.mochiarc.app.ui.components.SectionHeader
import com.mochiarc.app.ui.icons.AppIcon
import com.mochiarc.app.ui.icons.AppIcons
import com.mochiarc.app.ui.theme.Spacing
import com.mochiarc.engine.ArchiveInfo
import com.mochiarc.engine.CancelToken
import com.mochiarc.engine.TaskKind
import com.mochiarc.engine.TaskRecord
import com.mochiarc.engine.humanSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Archive detail: inspect entries, password, destination, extract/test/repair. */
@Composable
fun DetailScreen(
    app: MochiArcApp,
    archiveUri: String,
    displayName: String,
    onBack: () -> Unit,
    onEnqueue: (TaskRecord) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var info by remember(archiveUri) { mutableStateOf<ArchiveInfo?>(null) }
    var error by remember(archiveUri) { mutableStateOf<String?>(null) }
    var password by remember(archiveUri) { mutableStateOf("") }
    var skipExisting by remember(archiveUri) { mutableStateOf(true) }
    var selected by remember(archiveUri) { mutableStateOf<Set<Int>>(emptySet()) }
    var localPath by remember(archiveUri) { mutableStateOf<String?>(null) }

    val destPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) localPath = uri.toString() }

    LaunchedEffect(archiveUri, password) {
        error = null
        info = null
        val result = withContext(Dispatchers.IO) {
            try {
                val file = resolveLocal(app, archiveUri)
                if (file == null) {
                    null to "Berkas arsip tidak dapat dibaca"
                } else {
                    localPath = localPath ?: file.parentFile?.absolutePath
                    val inspected = app.engine.inspect(
                        file.absolutePath, password.ifBlank { null }, CancelToken(),
                    )
                    inspected to null
                }
            } catch (e: Exception) {
                null to (e.message ?: "Gagal membaca arsip")
            }
        }
        info = result.first
        error = result.second
    }

    ScreenScaffold(
        title = displayName,
        modifier = modifier,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.detail_entries),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    info?.let { currentInfo ->
                        Text(
                            stringResource(R.string.detail_files, currentInfo.fileCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            error?.let { currentError ->
                item {
                    Text(
                        currentError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (info == null && error == null) {
                item {
                    Row(
                        modifier = Modifier.padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.loading))
                    }
                }
            }
            info?.let { current ->
                if (current.passwordRequired) {
                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(stringResource(R.string.detail_password)) },
                            placeholder = { Text(stringResource(R.string.detail_password_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.detail_skip_existing),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = skipExisting, onCheckedChange = { skipExisting = it })
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Button(
                            onClick = {
                                enqueueTask(
                                    app, TaskKind.EXTRACT, archiveUri, displayName,
                                    password, localPath, skipExisting, onEnqueue,
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = Spacing.touchTarget),
                        ) {
                            AppIcon(AppIcons.Download, contentDescription = null)
                            Text(
                                stringResource(R.string.detail_extract),
                                modifier = Modifier.padding(start = Spacing.xs),
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        FilledTonalButton(
                            onClick = {
                                enqueueTask(
                                    app, TaskKind.TEST, archiveUri, displayName,
                                    password, localPath, skipExisting, onEnqueue,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.detail_test)) }
                        OutlinedButton(
                            onClick = {
                                enqueueTask(
                                    app, TaskKind.REPAIR, archiveUri, displayName,
                                    password, localPath, skipExisting, onEnqueue,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.detail_repair)) }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedButton(
                            onClick = { destPicker.launch(null) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.detail_dest)) }
                        OutlinedButton(
                            onClick = { onShare(archiveUri) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.detail_share)) }
                    }
                }
                item {
                    SectionHeader(
                        title = stringResource(R.string.detail_selected, selected.size),
                        actionLabel = stringResource(R.string.cancel).takeIf { selected.isNotEmpty() },
                        onActionClick = { selected = emptySet() }.takeIf { selected.isNotEmpty() },
                    )
                }
                itemsIndexed(current.entries, key = { _, e -> e.name }) { index, entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = index in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + index else selected - index
                            },
                        )
                        Icon(
                            painter = painterResource(
                                if (entry.isDir) AppIcons.Folder else AppIcons.File,
                            ),
                            contentDescription = null,
                            modifier = Modifier.padding(end = Spacing.sm),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.encrypted) {
                                Text(
                                    stringResource(R.string.detail_encrypted),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                        if (!entry.isDir) {
                            Text(
                                formatBytes(entry.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    var v = bytes.toDouble()
    var unit = "B"
    for (u in arrayOf("KB", "MB", "GB", "TB")) {
        if (v < 1024) break
        v /= 1024
        unit = u
    }
    return if (unit == "B") "${v.toLong()} $unit" else "%.1f %s".format(v, unit)
}

private fun resolveLocal(app: MochiArcApp, uri: String): File? {
    if (!uri.startsWith("content://")) return File(uri).takeIf { it.exists() }
    val parsed = android.net.Uri.parse(uri)
    val name = androidx.documentfile.provider.DocumentFile.fromSingleUri(app, parsed)?.name
        ?: "arsip"
    val out = File(app.filesDir, "work/inspect/$name")
    out.parentFile?.mkdirs()
    return try {
        app.contentResolver.openInputStream(parsed)?.use { ins ->
            out.outputStream().use { fos -> ins.copyTo(fos) }
        }
        out.takeIf { it.exists() && it.length() > 0L }
    } catch (_: Exception) {
        null
    }
}

private fun enqueueTask(
    app: MochiArcApp,
    kind: TaskKind,
    archiveUri: String,
    displayName: String,
    password: String,
    dest: String?,
    skipExisting: Boolean,
    onEnqueue: (TaskRecord) -> Unit,
) {
    val record = TaskRecord(
        id = com.mochiarc.app.task.TaskScheduler.newId(),
        kind = kind,
        source = archiveUri,
        sourceLabel = displayName,
        dest = dest,
        password = password.ifBlank { null },
        skipExisting = skipExisting,
    )
    com.mochiarc.app.task.TaskScheduler.enqueue(app, record)
    onEnqueue(record)
}
