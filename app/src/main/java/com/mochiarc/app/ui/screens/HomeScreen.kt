package com.mochiarc.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.mochiarc.app.data.Prefs
import com.mochiarc.app.ui.components.EmptyState
import com.mochiarc.app.ui.components.ScreenScaffold
import com.mochiarc.app.ui.components.SectionHeader
import com.mochiarc.app.ui.icons.AppIcon
import com.mochiarc.app.ui.icons.AppIcons
import com.mochiarc.app.ui.theme.Spacing

data class RecentArchive(val uri: String, val name: String)

/** Arsip tab: recent archives, batch picker, URL extraction, and shared files. */
@Composable
fun HomeScreen(
    prefs: Prefs,
    onInspect: (String, String) -> Unit,
    onBatch: (List<String>, List<String>) -> Unit,
    onUrl: (String) -> Unit,
    onPickTree: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var urlText by remember { mutableStateOf("") }
    var showUrl by remember { mutableStateOf(false) }
    var recents by remember { mutableStateOf(parseRecents(prefs.recentUris)) }

    val singlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = uri.pathSegments?.lastOrNull() ?: uri.toString()
            prefs.addRecent(uri.toString())
            recents = parseRecents(prefs.recentUris)
            onInspect(uri.toString(), name)
        }
    }
    val batchPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val strings = uris.map { it.toString() }
            val names = uris.map { it.pathSegments?.lastOrNull() ?: it.toString() }
            strings.forEach { prefs.addRecent(it) }
            recents = parseRecents(prefs.recentUris)
            onBatch(strings, names)
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.tab_arsip),
        modifier = modifier,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Button(
                        onClick = { singlePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth().height48(),
                    ) {
                        AppIcon(AppIcons.Archive, contentDescription = null)
                        Text(
                            text = stringResource(R.string.home_pick_archive),
                            modifier = Modifier.padding(start = Spacing.sm),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        FilledTonalButton(
                            onClick = { batchPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f).height48(),
                        ) {
                            Text(stringResource(R.string.home_pick_batch), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showUrl = !showUrl },
                            modifier = Modifier.weight(1f).height48(),
                        ) {
                            Text(stringResource(R.string.home_from_url), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (showUrl) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            OutlinedTextField(
                                value = urlText,
                                onValueChange = { urlText = it },
                                label = { Text(stringResource(R.string.home_url_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    val u = urlText.trim()
                                    if (u.startsWith("http://") || u.startsWith("https://")) {
                                        onUrl(u)
                                        urlText = ""
                                        showUrl = false
                                    }
                                },
                                enabled = urlText.trim().startsWith("http"),
                                modifier = Modifier.fillMaxWidth().height48(),
                            ) {
                                Text(stringResource(R.string.home_url_go))
                            }
                        }
                    }
                }
            }
            if (recents.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.home_empty_title),
                        message = stringResource(R.string.home_empty_msg),
                    )
                }
            } else {
                item {
                    SectionHeader(
                        title = stringResource(R.string.home_recent_title),
                        actionLabel = stringResource(R.string.settings_pick_tree),
                        onActionClick = onPickTree,
                    )
                }
                items(recents, key = { it.uri }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspect(item.uri, item.name) }
                            .padding(vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(AppIcons.Archive),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.padding(start = Spacing.md).weight(1f)) {
                            Text(
                                item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        AppIcon(AppIcons.Share, contentDescription = null)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

private fun Modifier.height48(): Modifier = heightIn(min = Spacing.touchTarget)

private fun parseRecents(raw: List<String>): List<RecentArchive> =
    raw.map { s ->
        val split = s.indexOf('|')
        if (split > 0) RecentArchive(s.substring(0, split), s.substring(split + 1))
        else RecentArchive(s, s.substringAfterLast('/'))
    }.filter { it.name.isNotBlank() }
