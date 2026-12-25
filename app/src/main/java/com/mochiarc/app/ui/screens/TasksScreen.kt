package com.mochiarc.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.mochiarc.app.R
import com.mochiarc.app.data.TaskStore
import com.mochiarc.app.task.TaskScheduler
import com.mochiarc.app.ui.components.EmptyState
import com.mochiarc.app.ui.components.ScreenScaffold
import com.mochiarc.app.ui.components.SectionHeader
import com.mochiarc.app.ui.theme.LocalExtraColors
import com.mochiarc.app.ui.theme.Spacing
import com.mochiarc.engine.TaskState

/** Tasks tab: active + finished jobs, progress, cancel, retry, and resume. */
@Composable
fun TasksScreen(
    store: TaskStore,
    onCancel: (String) -> Unit,
    onResume: (String) -> Unit,
    onShareResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val all = store.all()
    val active = all.filter { it.state == TaskState.QUEUED || it.state == TaskState.RUNNING }
    val finished = all.filterNot { it.state == TaskState.QUEUED || it.state == TaskState.RUNNING }

    ScreenScaffold(title = stringResource(R.string.tab_tugas), modifier = modifier) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item { SectionHeader(title = stringResource(R.string.tasks_active)) }
            if (active.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.tasks_batch_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(active, key = { it.id }) { task -> TaskCard(task, onCancel, null) }

            item { SectionHeader(title = stringResource(R.string.tasks_finished)) }
            if (finished.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.tasks_empty_title),
                        message = stringResource(R.string.tasks_empty_msg),
                    )
                }
            }
            items(finished, key = { it.id }) { task ->
                TaskCard(task, null, {
                    if (task.state == TaskState.FAILED || task.state == TaskState.CANCELLED) {
                        onResume(task.id)
                    } else if (task.kind.name == "CREATE" && task.dest != null) {
                        task.dest?.let { onShareResult(it) }
                    }
                })
            }
            if (finished.isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = { store.clearFinished() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.tasks_clear)) }
                }
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: com.mochiarc.engine.TaskRecord,
    onCancel: ((String) -> Unit)?,
    onAction: (() -> Unit)?,
) {
    val extra = LocalExtraColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                task.sourceLabel,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.progress in 0..100) {
                LinearProgressIndicator(
                    progress = { task.progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val status = when (task.state) {
                TaskState.DONE -> stringResource(R.string.notif_done)
                TaskState.FAILED -> stringResource(R.string.notif_failed)
                TaskState.CANCELLED -> stringResource(R.string.notif_cancel)
                TaskState.RUNNING -> task.detail.ifBlank { stringResource(R.string.notif_running) }
                TaskState.QUEUED -> stringResource(R.string.loading)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (task.state) {
                        TaskState.DONE -> extra.success
                        TaskState.FAILED -> MaterialTheme.colorScheme.error
                        TaskState.CANCELLED -> extra.warning
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onCancel != null) {
                    Button(onClick = { onCancel(task.id) }) {
                        Text(stringResource(R.string.tasks_cancel))
                    }
                } else if (onAction != null) {
                    val label = if (task.state == TaskState.DONE) R.string.detail_share
                    else R.string.tasks_retry
                    OutlinedButton(onClick = onAction) { Text(stringResource(label)) }
                }
                task.error?.let { err ->
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
