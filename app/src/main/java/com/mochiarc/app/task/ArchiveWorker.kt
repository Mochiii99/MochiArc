package com.mochiarc.app.task

import android.app.Notification
import android.content.Context
import com.mochiarc.app.R
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mochiarc.app.MochiArcApp
import com.mochiarc.engine.CancelToken
import com.mochiarc.engine.CreateOptions
import com.mochiarc.engine.ProgressListener
import com.mochiarc.engine.TaskKind
import com.mochiarc.engine.TaskRecord
import com.mochiarc.engine.TaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Central enqueue point for extract, create, test, repair and URL jobs. */
object TaskScheduler {

    fun enqueue(context: Context, task: TaskRecord) {
        val app = context.applicationContext as MochiArcApp
        app.taskStore.upsert(task.copy(state = TaskState.QUEUED))
        val data = workDataOf(
            KEY_ID to task.id,
            KEY_KIND to task.kind.name,
            KEY_SOURCE to task.source,
            KEY_DEST to (task.dest ?: ""),
            KEY_PASSWORD to (task.password ?: ""),
            KEY_SKIP to task.skipExisting,
            KEY_VOLUMES to task.volumes.joinToString("\n"),
            KEY_FORMAT to (task.options?.format ?: ""),
            KEY_LEVEL to (task.options?.level ?: 5),
            KEY_SPLIT to (task.options?.splitBytes ?: 0L),
            KEY_ENCRYPT_HEADERS to (task.options?.encryptHeaders ?: true),
            KEY_DEST_TREE to (app.prefs.defaultDestTree ?: ""),
        )
        val req = OneTimeWorkRequestBuilder<ArchiveWorker>()
            .setInputData(data)
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(task.id, androidx.work.ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(id)
        val app = context.applicationContext as MochiArcApp
        app.taskStore.update(id) {
            it.copy(
                state = TaskState.CANCELLED,
                detail = context.getString(R.string.notif_cancel),
                finishedAt = System.currentTimeMillis(),
            )
        }
    }

    fun newId(): String = "task_" + UUID.randomUUID().toString().take(12)

    const val TAG = "mochiarc_task"
    const val KEY_ID = "id"
    const val KEY_KIND = "kind"
    const val KEY_SOURCE = "source"
    const val KEY_DEST = "dest"
    const val KEY_PASSWORD = "password"
    const val KEY_SKIP = "skip"
    const val KEY_VOLUMES = "volumes"
    const val KEY_FORMAT = "format"
    const val KEY_LEVEL = "level"
    const val KEY_SPLIT = "split"
    const val KEY_ENCRYPT_HEADERS = "encrypt_headers"
    const val KEY_DEST_TREE = "dest_tree"
}

/**
 * Single WorkManager worker for all engine operations. Uses a foreground
 * notification (dataSync) so long extractions survive backgrounding and
 * process death; cancellation is cooperative via [CancelToken].
 */
class ArchiveWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val app get() = applicationContext as MochiArcApp
    private val store get() = app.taskStore
    private val id: String
        get() = inputData.getString(TaskScheduler.KEY_ID) ?: super.toString()
    private val token = CancelToken()

    override suspend fun getForegroundInfo(): ForegroundInfo =
        ForegroundInfo(id.hashCode(), buildProgress())

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val record = store.get(id) ?: return@withContext Result.failure()
        val kind = runCatching { TaskKind.valueOf(inputData.getString(TaskScheduler.KEY_KIND) ?: "") }
            .getOrDefault(TaskKind.EXTRACT)
        val source = inputData.getString(TaskScheduler.KEY_SOURCE).orEmpty()
        val password = inputData.getString(TaskScheduler.KEY_PASSWORD).orEmpty().ifBlank { null }
        val skip = inputData.getBoolean(TaskScheduler.KEY_SKIP, false)
        val dest = inputData.getString(TaskScheduler.KEY_DEST).orEmpty()
        val destTree = inputData.getString(TaskScheduler.KEY_DEST_TREE).orEmpty()

        store.update(id) { it.copy(state = TaskState.RUNNING, progress = 0, error = null) }
        setForeground(getForegroundInfo())

        val listener = ProgressListener { pct, detail ->
            store.update(id) { it.copy(progress = pct, detail = detail) }
        }

        val error: String? = try {
            when (kind) {
                TaskKind.EXTRACT -> {
                    val localFile = resolveSource(source)
                    val target = resolveDest(dest, destTree, record.sourceLabel)
                    if (localFile == null) "Berkas arsip tidak ditemukan"
                    else app.engine.extract(
                        localFile.absolutePath, target, password, null,
                        skip, listener, token,
                    ).orEmpty()
                }
                TaskKind.CREATE -> doCreate(listener)
                TaskKind.TEST -> {
                    val localFile = resolveSource(source)
                    if (localFile == null) "Berkas arsip tidak ditemukan"
                    else {
                        val msg = app.engine.test(localFile.absolutePath, password, listener, token)
                        store.update(id) { it.copy(detail = msg) }
                        null
                    }
                }
                TaskKind.REPAIR -> {
                    val localFile = resolveSource(source)
                    val target = resolveDest(dest, destTree, record.sourceLabel)
                    if (localFile == null) "Berkas arsip tidak ditemukan"
                    else app.engine.repair(
                        localFile.absolutePath, target, password, listener, token,
                    ).orEmpty()
                }
            }
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }

        val cancelled = token.cancelled || isStopped
        val finalState = when {
            cancelled -> TaskState.CANCELLED
            error == null -> TaskState.DONE
            else -> TaskState.FAILED
        }
        val finalRecord = store.get(id)?.copy(
            state = finalState,
            progress = if (finalState == TaskState.DONE) 100 else store.get(id)?.progress ?: -1,
            detail = if (finalState == TaskState.DONE) {
                when (kind) {
                    TaskKind.TEST -> store.get(id)?.detail.orEmpty()
                    TaskKind.CREATE -> applicationContext.getString(R.string.create_result)
                    else -> dest.ifBlank { record.sourceLabel }
                }
            } else error.orEmpty(),
            error = if (finalState == TaskState.FAILED) error else null,
            finishedAt = System.currentTimeMillis(),
        ) ?: return@withContext Result.failure()
        store.upsert(finalRecord)
        notifyResult(finalRecord)

        when (finalState) {
            TaskState.DONE -> Result.success()
            TaskState.CANCELLED -> Result.failure()
            else -> Result.failure()
        }
    }

    private fun doCreate(listener: ProgressListener): String? {
        val out = inputData.getString(TaskScheduler.KEY_DEST).orEmpty()
        val sources = inputData.getString(TaskScheduler.KEY_SOURCE).orEmpty()
            .split('\n').filter { it.isNotBlank() }
        val format = inputData.getString(TaskScheduler.KEY_FORMAT).orEmpty().ifBlank { "7z" }
        val level = inputData.getInt(TaskScheduler.KEY_LEVEL, 5)
        val split = inputData.getLong(TaskScheduler.KEY_SPLIT, 0L).takeIf { it > 0L }
        val password = inputData.getString(TaskScheduler.KEY_PASSWORD).orEmpty().ifBlank { null }
        val headers = inputData.getBoolean(TaskScheduler.KEY_ENCRYPT_HEADERS, true)
        val opts = CreateOptions(format, level, password, headers, split)
        val targetFile = File(out)
        targetFile.parentFile?.mkdirs()
        val err = app.engine.create(targetFile.absolutePath, sources, opts, listener, token)
        if (err == null && split != null) {
            val side = File(app.filesDir, "work/side_${id}")
            side.mkdirs()
            app.engine.copySideVolumes(targetFile.absolutePath, side)
        }
        return err
    }

    /** Copies a content:// source into private workDir so 7zz can read it. */
    private fun resolveSource(source: String): File? {
        if (!source.startsWith("content://")) {
            val f = File(source)
            return f.takeIf { it.exists() }
        }
        val uri = Uri.parse(source)
        val name = DocumentFile.fromSingleUri(applicationContext, uri)?.name
            ?: "archive_${id}"
        val out = File(app.filesDir, "work/input/$id/${name}")
        out.parentFile?.mkdirs()
        return try {
            applicationContext.contentResolver.openInputStream(uri)?.use { ins ->
                out.outputStream().use { fos -> ins.copyTo(fos) }
            }
            out.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Exception) {
            null
        }
    }

    /** Resolves a destination folder, falling back to the user's default tree or Downloads. */
    private fun resolveDest(dest: String, destTree: String, label: String): String {
        val baseTitle = label.substringBeforeLast('.').ifBlank { "MochiArc" }
        if (destTree.startsWith("content://")) {
            val root = DocumentFile.fromTreeUri(applicationContext, Uri.parse(destTree))
            if (root != null && root.canWrite()) {
                val folder = root.createDirectory(baseTitle) ?: root
                return folder.uri.toString()
            }
        }
        val dir = if (dest.isNotBlank()) File(dest)
        else File(android.os.Environment.getExternalStoragePublicDirectory(
            android.os.Environment.DIRECTORY_DOWNLOADS), "MochiArc/$baseTitle")
        dir.mkdirs()
        return dir.absolutePath
    }

    private fun buildProgress(): Notification {
        val rec = store.get(id) ?: TaskRecord(
            id = id, kind = TaskKind.EXTRACT, source = "", sourceLabel = "MochiArc",
            dest = null,
        )
        return TaskNotifications.progress(applicationContext, rec, id)
    }

    private fun notifyResult(record: TaskRecord) {
        val n = TaskNotifications.result(applicationContext, record, store)
        androidx.core.app.NotificationManagerCompat.from(applicationContext).run {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    applicationContext,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                notify("${record.id}_result".hashCode(), n)
            }
        }
    }
}
