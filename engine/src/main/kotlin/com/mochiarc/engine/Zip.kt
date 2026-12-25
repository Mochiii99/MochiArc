package com.mochiarc.engine

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.EncryptionMethod
import net.lingala.zip4j.progress.ProgressMonitor
import java.io.File

/**
 * ZIP backend built on zip4j 2.x. Handles read, write, WinZip AES-256 encryption,
 * progress (via runInThread + ProgressMonitor), cooperative cancellation, and
 * split-zip output (`.z01`, `.z02`...). Reading split ZIPs works by opening the
 * first part (`.zip`).
 */
object ZipEngine {

    /** @return null on success, otherwise a human readable error. */
    fun extract(
        zipPath: String,
        dest: String,
        password: String?,
        subset: List<String>?,
        skipExisting: Boolean,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        val zf = open(zipPath, password)
        val target = File(dest)
        target.mkdirs()
        return runMonitored(zf, listener, token) {
            when {
                subset != null -> for (name in subset) {
                    if (token?.cancelled == true) break
                    zf.extractFile(name, target.absolutePath)
                }
                skipExisting -> for (h in zf.fileHeaders) {
                    if (token?.cancelled == true) break
                    if (h.isDirectory) continue
                    if (File(target, h.fileName).exists()) continue
                    zf.extractFile(h.fileName, target.absolutePath)
                }
                else -> zf.extractAll(target.absolutePath)
            }
        }
    }

    /**
     * Creates a zip at [outZip]. AES-256 when [CreateOptions.password] is set.
     * Multi-part split via [CreateOptions.splitBytes] (minimum 64 KB enforced by zip4j).
     * @return null on success, otherwise a human readable error.
     */
    fun create(
        outZip: String,
        sources: List<String>,
        opts: CreateOptions,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        val files = sources.map { File(it) }.filter { it.exists() }
        if (files.isEmpty()) return "Tidak ada berkas sumber yang ditemukan"
        val zf = open(outZip, opts.password)
        val params = ZipParameters().apply {
            compressionLevel = levelFor(opts.level)
            isEncryptFiles = !opts.password.isNullOrEmpty()
            if (isEncryptFiles) {
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }
        return runMonitored(zf, listener, token) {
            val split = opts.splitBytes
            if (split != null && split >= 65_536L) {
                zf.createSplitZipFile(files, params, true, split)
            } else {
                for (f in files) {
                    if (token?.cancelled == true) break
                    if (f.isDirectory) zf.addFolder(f, params) else zf.addFile(f, params)
                }
            }
        }
    }

    fun list(zipPath: String, password: String?): ArchiveInfo {
        val zf = open(zipPath, password)
        val entries = zf.fileHeaders.map { h ->
            ArchiveEntry(
                name = h.fileName,
                size = h.uncompressedSize,
                isDir = h.isDirectory,
                encrypted = h.isEncrypted,
            )
        }
        return ArchiveInfo(
            source = zipPath,
            format = ArchiveFormat.ZIP,
            entries = entries,
            passwordRequired = entries.any { it.encrypted },
            totalSize = entries.sumOf { it.size },
        )
    }

    /** @return "Semua berkas lolos uji integritas" on success, otherwise an error. */
    fun test(zipPath: String, password: String?): String {
        val zf = open(zipPath, password)
        if (!zf.isValidZipFile) return "Uji integritas gagal: header ZIP tidak valid"
        return try {
            val tmp = File(System.getProperty("java.io.tmpdir"), "mochiarc_verify_${System.nanoTime()}")
            try {
                zf.extractAll(tmp.absolutePath)
                "Semua berkas lolos uji integritas"
            } finally {
                tmp.deleteRecursively()
            }
        } catch (e: ZipException) {
            "Uji integritas gagal: ${firstLine(e)}"
        }
    }

    private fun open(path: String, password: String?): ZipFile =
        if (password.isNullOrEmpty()) ZipFile(path) else ZipFile(path, password.toCharArray())

    private fun levelFor(level: Int): CompressionLevel = when (level.coerceIn(1, 9)) {
        1, 2 -> CompressionLevel.FASTEST
        3, 4, 5, 6 -> CompressionLevel.NORMAL
        7, 8 -> CompressionLevel.MAXIMUM
        else -> CompressionLevel.ULTRA
    }

    /**
     * Runs a zip4j operation in its worker thread so the built-in ProgressMonitor
     * can report percent/file name and honour cooperative cancellation.
     */
    private inline fun runMonitored(
        zf: ZipFile,
        listener: ProgressListener?,
        token: CancelToken?,
        crossinline action: (ProgressMonitor) -> Unit,
    ): String? {
        val useMonitor = listener != null || token != null
        zf.isRunInThread = useMonitor
        try {
            if (useMonitor) {
                val watcher = Thread {
                    var last = -1
                    while (!Thread.currentThread().isInterrupted) {
                        val pm = zf.progressMonitor
                        if (token?.cancelled == true) pm.isCancelAllTasks = true
                        val pct = pm.percentDone
                        if (pct != last) {
                            last = pct
                            listener?.onProgress(pct, pm.fileName.orEmpty())
                        }
                        if (pm.state == ProgressMonitor.State.READY) break
                        try {
                            Thread.sleep(120)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }
                watcher.isDaemon = true
                watcher.start()
                try {
                    action(zf.progressMonitor)
                } finally {
                    watcher.interrupt()
                }
                // Surface failures raised on the zip4j worker thread.
                when (zf.progressMonitor.result) {
                    ProgressMonitor.Result.CANCELLED -> return "Dibatalkan"
                    ProgressMonitor.Result.ERROR -> {
                        val ex = zf.progressMonitor.exception
                        if (ex != null) return "zip4j: ${firstLine(ex)}"
                    }
                    else -> Unit
                }
            } else {
                action(zf.progressMonitor)
            }
            return if (token?.cancelled == true) "Dibatalkan" else null
        } catch (e: ZipException) {
            if (token?.cancelled == true || e.type == ZipException.Type.TASK_CANCELLED_EXCEPTION) {
                return "Dibatalkan"
            }
            return "zip4j: ${firstLine(e)}"
        } catch (e: Exception) {
            if (token?.cancelled == true) return "Dibatalkan"
            return "zip4j: ${firstLine(e)}"
        }
    }

    private fun firstLine(e: Exception): String =
        (e.message ?: e.javaClass.simpleName).lineSequence().first()
}
