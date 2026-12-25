package com.mochiarc.engine

import java.io.File

/**
 * Top-level facade routing archive operations to the right backend.
 *
 * - ZIP -> [ZipEngine] (zip4j, pure JVM, AES-256)
 * - TAR / GZIP -> [TarGzip] (pure Kotlin reader)
 * - 7Z / RAR / XZ / BZIP2 / CAB -> [SevenZBackend] (bundled 7zz binary)
 *
 * [sevenZ] may be null on devices where the 7zz binary is unavailable
 * (non-64-bit ABI, missing asset); ZIP and TAR keep working in that case.
 */
class ArchiveEngine(
    private val sevenZ: SevenZBackend?,
    private val workDir: File,
) {
    val sevenZAvailable: Boolean get() = sevenZ?.isAvailable() == true

    fun inspect(path: String, password: String?, token: CancelToken? = null): ArchiveInfo {
        return when (FormatDetect.detect(path)) {
            ArchiveFormat.ZIP -> ZipEngine.list(path, password)
            ArchiveFormat.TAR, ArchiveFormat.GZIP -> TarGzip.list(path)
            else -> requireSevenZ().list(path, password, token)
        }
    }

    /** @return null on success, otherwise a human readable error. */
    fun extract(
        path: String,
        dest: String,
        password: String?,
        subset: List<String>?,
        skipExisting: Boolean,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        when (FormatDetect.detect(path)) {
            ArchiveFormat.ZIP ->
                return ZipEngine.extract(path, dest, password, subset, skipExisting, listener, token)
            ArchiveFormat.TAR, ArchiveFormat.GZIP ->
                return if (path.endsWith(".gz") && !path.endsWith(".tar.gz") && !path.endsWith(".tgz")) {
                    TarGzip.extractGzip(path, dest, listener, token)
                } else TarGzip.extract(path, dest, skipExisting, listener, token)
            else -> return requireSevenZ().extract(path, dest, password, subset, skipExisting, listener, token)
        }
    }

    /** Creates a 7z or zip container from [sources]. @return null on success. */
    fun create(
        outPath: String,
        sources: List<String>,
        opts: CreateOptions,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        return when (opts.format.lowercase()) {
            "zip" -> ZipEngine.create(outPath, sources, opts, listener, token)
            else -> {
                val sevenZ = requireSevenZ()
                // 7zz writes multi-volume sets next to the output file.
                val r = sevenZ.create(outPath, sources, opts, listener, token)
                if (r == null && opts.splitBytes != null) copySideVolumes(outPath, File(outPath).parentFile ?: workDir)
                r
            }
        }
    }

    /** Copies generated multi-volume siblings (.v02..., .z01...) to [targetDir]. */
    fun copySideVolumes(baseArchive: String, targetDir: File) {
        val dir = File(baseArchive).parentFile ?: return
        val base = File(baseArchive).name
        for (f in dir.listFiles() ?: emptyArray()) {
            val n = f.name.lowercase()
            if (f.isFile && f.name != base &&
                ((n.contains(".v") && n != base.lowercase()) ||
                    n.endsWith(".z01") || n.contains(".part"))
            ) {
                f.copyTo(File(targetDir, f.name), overwrite = true)
            }
        }
    }

    fun test(path: String, password: String?, listener: ProgressListener?, token: CancelToken?): String {
        return when (FormatDetect.detect(path)) {
            ArchiveFormat.ZIP -> ZipEngine.test(path, password)
            ArchiveFormat.TAR, ArchiveFormat.GZIP ->
                "Tar/GZIP: baca ulang berhasil" .let {
                    try {
                        TarGzip.list(path)
                        it
                    } catch (e: Exception) {
                        "Gagal memvalidasi: ${e.message}"
                    }
                }
            else -> requireSevenZ().test(path, password, listener, token)
        }
    }

    /** Best-effort recovery: extract readable parts into [dest] (7zz only). */
    fun repair(path: String, dest: String, password: String?, listener: ProgressListener?, token: CancelToken?): String? {
        return requireSevenZ().repair(path, dest, password, listener, token)
    }

    private fun requireSevenZ(): SevenZBackend {
        sevenZ?.let { if (it.isAvailable()) return it }
        throw ArchiveException("Engine 7z tidak tersedia di perangkat ini (ZIP & TAR tetap dapat digunakan).")
    }
}
