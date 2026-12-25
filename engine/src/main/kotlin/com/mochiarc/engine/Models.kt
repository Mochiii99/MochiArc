package com.mochiarc.engine

import java.io.File

/** Archive container formats MochiArc knows about. */
enum class ArchiveFormat {
    SEVEN_ZIP, ZIP, RAR, RAR5, TAR, GZIP, XZ, BZIP2, CAB, UNKNOWN
}

/**
 * Detects the archive format from the file name (lowercased, last extension wins).
 * Multi-part names are resolved to their base container.
 */
object FormatDetect {

    private val byExt = mapOf(
        ".7z" to ArchiveFormat.SEVEN_ZIP,
        ".zip" to ArchiveFormat.ZIP,
        ".jar" to ArchiveFormat.ZIP,
        ".rar" to ArchiveFormat.RAR,
        ".rar5" to ArchiveFormat.RAR5,
        ".tar" to ArchiveFormat.TAR,
        ".gz" to ArchiveFormat.GZIP,
        ".tgz" to ArchiveFormat.GZIP,
        ".xz" to ArchiveFormat.XZ,
        ".bz2" to ArchiveFormat.BZIP2,
        ".cab" to ArchiveFormat.CAB,
    )

    fun detect(path: String): ArchiveFormat {
        val name = path.substringAfterLast('/').lowercase()
        // Multi-part containers: x.7z.v01, x.part1.rar, x.zip.001 -> base format.
        if (name.matches(Regex(".*\\.\\d{3}$")) || name.matches(Regex(".*\\.v\\d{2}$")) ||
            name.matches(Regex(".*\\.part\\d+$")) || name.contains(".00")
        ) {
            val base = name
                .replace(Regex("\\.\\d{3}$"), "")
                .replace(Regex("\\.v\\d{2}$"), "")
                .replace(Regex("\\.part\\d+$"), "")
            return byExt[base.substringAfterLast('.', "").let { ".$it" }] ?: ArchiveFormat.UNKNOWN
        }
        val ext = name.substringAfterLast('.', missingDelimiterValue = "").let { ".$it" }
        return byExt[ext] ?: ArchiveFormat.UNKNOWN
    }

    /** True when the name looks like the first volume of a split archive. */
    fun isFirstVolume(path: String): Boolean {
        val name = path.substringAfterLast('/').lowercase()
        return name.matches(Regex(".*\\.v01$")) ||
            name.matches(Regex(".*\\.part1\\.(rar|7z|zip)$")) ||
            name.matches(Regex(".*\\.001$"))
    }

    fun isArchive(path: String): Boolean = detect(path) != ArchiveFormat.UNKNOWN
}

/** One file or directory inside an archive. */
data class ArchiveEntry(
    val name: String,
    val size: Long,
    val isDir: Boolean,
    val isSymlink: Boolean = false,
    val encrypted: Boolean = false,
)

/** Result of inspecting an archive. */
data class ArchiveInfo(
    val source: String,
    val format: ArchiveFormat,
    val entries: List<ArchiveEntry>,
    val passwordRequired: Boolean,
    val totalSize: Long,
) {
    val fileCount: Int get() = entries.count { !it.isDir }
}

/** Options for creating an archive. */
data class CreateOptions(
    val format: String = "7z", // "7z" or "zip"
    val level: Int = 5, // 1..9
    val password: String? = null,
    val encryptHeaders: Boolean = true,
    val splitBytes: Long? = null,
) {
    fun splitLabel(): String? = splitBytes?.let {
        if (it >= 1_073_741_824L) "${it / 1_073_741_824L} GB"
        else if (it >= 1_048_576L) "${it / 1_048_576L} MB"
        else "${it / 1024} KB"
    }
}

enum class TaskKind { EXTRACT, CREATE, TEST, REPAIR }

enum class TaskState { QUEUED, RUNNING, DONE, FAILED, CANCELLED }

/** A persisted background task. [id] is stable across process deaths (WorkManager unique work). */
data class TaskRecord(
    val id: String,
    val kind: TaskKind,
    val source: String, // file path, URL, or display label
    val sourceLabel: String,
    val dest: String?,
    val state: TaskState = TaskState.QUEUED,
    val progress: Int = -1, // 0..100, -1 = indeterminate
    val detail: String = "",
    val error: String? = null,
    val password: String? = null,
    val options: CreateOptions? = null,
    val volumes: List<String> = emptyList(),
    val skipExisting: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
)

/** Progress callback; percent is 0..100 or -1 for indeterminate. */
fun interface ProgressListener {
    fun onProgress(percent: Int, detail: String)
}

/** Cooperative cancellation flag checked between files. */
class CancelToken {
    @Volatile
    var cancelled: Boolean = false
}

/** Result of an engine job: null means success, otherwise a human-readable error. */
typealias JobError = String?

/** Helper for human readable sizes. */
fun File.humanSize(): String {
    var v = length().toDouble()
    var unit = "B"
    for (u in arrayOf("KB", "MB", "GB", "TB")) {
        if (v < 1024) break
        v /= 1024
        unit = u
    }
    return if (unit == "B") "${v.toLong()} $unit" else "%.1f %s".format(v, unit)
}
