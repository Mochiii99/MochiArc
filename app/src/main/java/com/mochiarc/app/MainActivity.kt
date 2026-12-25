package com.mochiarc.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.mochiarc.app.share.ShareIntents
import com.mochiarc.app.task.IncomingAction
import com.mochiarc.app.task.IncomingIntents
import com.mochiarc.app.task.TaskScheduler
import com.mochiarc.app.task.UrlArchiveDownloader
import com.mochiarc.app.ui.MochiArcShell
import com.mochiarc.app.ui.Tab
import com.mochiarc.app.ui.screens.CreateScreen
import com.mochiarc.app.ui.screens.DetailScreen
import com.mochiarc.app.ui.screens.HomeScreen
import com.mochiarc.app.ui.screens.SettingsScreen
import com.mochiarc.app.ui.screens.TasksScreen
import com.mochiarc.app.ui.theme.AppTheme
import com.mochiarc.engine.TaskKind
import com.mochiarc.engine.TaskRecord
import kotlinx.coroutines.launch
import java.io.File

/** Main entry: four-tab navigation plus share-sheet / deep-link handling. */
class MainActivity : ComponentActivity() {

    private var currentTab by mutableStateOf(Tab.ARSIP)
    private var detail by mutableStateOf<Pair<String, String>?>(null)
    private var createSources by mutableStateOf<List<String>>(emptyList())
    private var createNames by mutableStateOf<List<String>>(emptyList())
    private var themeRevision by mutableStateOf(0)

    private val requestNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Notification permission is optional; tasks still run in background. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MochiArcApp
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        handleIntent(intent)
        setContent {
            val dark = when (app.prefs.themeMode) {
                "light" -> false
                "dark" -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            // themeRevision keeps recomposition wired when the user picks a new mode.
            @Suppress("UNUSED_VARIABLE") val rev = themeRevision
            val snackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            AppTheme(darkTheme = dark) {
                if (detail != null) {
                    detail?.let { (uri, label) ->
                        DetailScreen(
                            app = app,
                            archiveUri = uri,
                            displayName = label,
                            onBack = { detail = null },
                            onEnqueue = {
                                currentTab = Tab.TUGAS
                                detail = null
                                scope.launch { snackbar.showSnackbar(getString(R.string.snack_task_started)) }
                            },
                            onShare = { uri -> shareUri(app, uri) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    MochiArcShell(
                        tab = currentTab,
                        onTabChange = { currentTab = it },
                        snackbarHostState = snackbar,
                    ) { modifier ->
                        when (currentTab) {
                            Tab.ARSIP -> HomeScreen(
                                prefs = app.prefs,
                                onInspect = { uri, name -> detail = uri to name },
                                onBatch = { uris, names -> enqueueBatch(uris, names) },
                                onUrl = { url -> startUrl(url) },
                                onPickTree = {
                                    // Default destination can be set from Setelan as well.
                                    currentTab = Tab.SETELAN
                                },
                                modifier = modifier,
                            )
                            Tab.BUAT -> CreateScreen(
                                app = app,
                                initialSources = createSources,
                                initialNames = createNames,
                                onEnqueue = {
                                    currentTab = Tab.TUGAS
                                    scope.launch { snackbar.showSnackbar(getString(R.string.snack_task_started)) }
                                },
                                modifier = modifier,
                            )
                            Tab.TUGAS -> TasksScreen(
                                store = app.taskStore,
                                onCancel = { TaskScheduler.cancel(app, it) },
                                onResume = { resumeTask(app, it) },
                                onShareResult = { shareUri(app, it) },
                                modifier = modifier,
                            )
                            Tab.SETELAN -> SettingsScreen(
                                app = app,
                                onThemeChanged = { themeRevision++ },
                                modifier = modifier,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.hasExtra(EXTRA_TAB)) {
            currentTab = runCatching { Tab.valueOf(intent.getStringExtra(EXTRA_TAB) ?: "") }
                .getOrDefault(Tab.ARSIP)
        }
        when (val action = IncomingIntents.parse(intent)) {
            is IncomingAction.Inspect -> {
                detail = action.uri.toString() to action.displayName
                (application as MochiArcApp).prefs.addRecent(action.uri.toString())
            }
            is IncomingAction.CreateFromShare -> {
                createSources = action.uris.map { it.toString() }
                createNames = action.names
                currentTab = Tab.BUAT
            }
            is IncomingAction.ExtractHere -> {
                enqueueBatch(
                    listOf(action.uri.toString()),
                    listOf(action.displayName),
                    folderOverride = action.folderUri?.toString(),
                )
                currentTab = Tab.TUGAS
            }
            null -> Unit
        }
    }

    /** Batch: each archive is extracted into its own folder named after the title. */
    private fun enqueueBatch(
        uris: List<String>,
        names: List<String>,
        folderOverride: String? = null,
    ) {
        val app = application as MochiArcApp
        uris.forEachIndexed { index, uri ->
            val title = names.getOrNull(index) ?: "arsip_$index"
            app.prefs.addRecent(uri)
            val task = TaskRecord(
                id = TaskScheduler.newId(),
                kind = TaskKind.EXTRACT,
                source = uri,
                sourceLabel = title,
                dest = folderOverride,
                skipExisting = true,
            )
            TaskScheduler.enqueue(app, task)
        }
        currentTab = Tab.TUGAS
    }

    private fun startUrl(url: String) {
        lifecycleScope.launch {
            try {
                UrlArchiveDownloader.start(this@MainActivity, url)
                currentTab = Tab.TUGAS
            } catch (e: Exception) {
                // Failure is recorded in the task store and shown in the Tasks tab.
                currentTab = Tab.TUGAS
            }
        }
    }

    private fun resumeTask(app: MochiArcApp, id: String) {
        val old = app.taskStore.get(id) ?: return
        // Resume uses skip-existing so already extracted files are not redone.
        val retry = old.copy(
            id = TaskScheduler.newId(),
            state = com.mochiarc.engine.TaskState.QUEUED,
            skipExisting = true,
            error = null,
            progress = 0,
            finishedAt = null,
        )
        TaskScheduler.enqueue(app, retry)
    }

    private fun shareUri(app: MochiArcApp, path: String) {
        val file = runCatching { File(path) }.getOrNull()?.takeIf { it.exists() } ?: return
        val intent = Intent.createChooser(
            ShareIntents.shareFile(app, file, getString(R.string.snack_shared)),
            getString(R.string.snack_shared),
        )
        startActivity(intent)
    }

    companion object {
        const val EXTRA_TAB = "mochiarc_tab"
        const val TAB_TASKS = "TUGAS"
    }
}
