package com.mochiarc.app.task

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.mochiarc.app.MochiArcApp
import com.mochiarc.app.cloud.UrlVolumes
import com.mochiarc.engine.TaskKind
import com.mochiarc.engine.TaskRecord
import com.mochiarc.engine.TaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Downloads an archive URL (and its split volumes) then enqueues extraction. */
object UrlArchiveDownloader {

    suspend fun start(context: Context, url: String, password: String? = null): String =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext as MochiArcApp
            val id = TaskScheduler.newId()
            val label = UrlVolumes.destinationName(url)
            val volumes = UrlVolumes.expand(url)
            val dir = File(app.filesDir, "work/downloads/$id")
            dir.mkdirs()
            val task = TaskRecord(
                id = id,
                kind = TaskKind.EXTRACT,
                source = "",
                sourceLabel = label,
                dest = "",
                password = password,
                state = TaskState.QUEUED,
                detail = "Unduh arsip",
            )
            app.taskStore.upsert(task)
            try {
                val downloaded = mutableListOf<File>()
                for ((i, vol) in volumes.withIndex()) {
                    val out = File(dir, UrlVolumes.safeFileName(vol.name))
                    val ok = download(vol.url, out) { pct ->
                        app.taskStore.update(id) {
                            it.copy(
                                progress = pct,
                                detail = "${vol.name} (${i + 1}/${volumes.size})",
                            )
                        }
                    }
                    if (ok) {
                        downloaded.add(out)
                    } else if (i == 0) {
                        throw IllegalStateException("Gagal mengunduh ${vol.name}")
                    } else {
                        break // Optional later volume unavailable; stop at last present one.
                    }
                }
                val first = downloaded.firstOrNull()
                    ?: throw IllegalStateException("Tidak ada berkas yang berhasil diunduh")
                app.taskStore.update(id) {
                    it.copy(
                        source = first.absolutePath,
                        volumes = downloaded.map { f -> f.absolutePath },
                        detail = "Ekstrak arsip",
                        progress = 0,
                    )
                }
                TaskScheduler.enqueue(context, app.taskStore.get(id)!!)
                id
            } catch (e: Exception) {
                app.taskStore.update(id) {
                    it.copy(
                        state = TaskState.FAILED,
                        error = e.message ?: "Gagal mengunduh arsip",
                        finishedAt = System.currentTimeMillis(),
                    )
                }
                throw e
            }
        }

    private fun download(url: String, out: File, onProgress: (Int) -> Unit): Boolean {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MochiArc/0.1")
        return try {
            if (conn.responseCode !in 200..299) return false
            val contentType = conn.contentType.orEmpty()
            if (contentType.startsWith("text/html")) return false
            val total = conn.contentLengthLong
            conn.inputStream.use { ins ->
                out.outputStream().use { fos ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    var done = 0L
                    while (ins.read(buf).also { read = it } != -1) {
                        fos.write(buf, 0, read)
                        done += read
                        if (total > 0L) onProgress(((done * 100) / total).toInt().coerceIn(0, 100))
                    }
                }
            }
            out.exists() && out.length() > 0L
        } catch (_: Exception) {
            out.delete()
            false
        } finally {
            conn.disconnect()
        }
    }
}
