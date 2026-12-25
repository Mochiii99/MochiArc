package com.mochiarc.engine

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Backend that executes the bundled 7-Zip console binary (7zz) for 7z / RAR /
 * XZ / BZ2 / CAB containers. All CLI argument building is pure and unit
 * testable; process execution is isolated in [runCommand].
 */
class SevenZBackend(private val binary: File) {

    /** Probes the binary; false when missing, not executable, or aborting. */
    fun isAvailable(): Boolean = try {
        runCommand(listOf("i"), null, null, 8_000).code == 0
    } catch (e: Exception) {
        false
    }

    fun version(): String? = try {
        val r = runCommand(listOf("i"), null, null, 8_000)
        if (r.code != 0) return null
        r.out.lineSequence().firstOrNull()?.substringAfter("7-Zip ", "7-Zip")?.trim()
    } catch (e: Exception) {
        null
    }

    /** Lists entries via `l -slt` (machine readable key=value blocks). */
    fun list(archive: String, password: String?, token: CancelToken?): ArchiveInfo {
        val r = runCommand(buildListArgs(archive, password), null, token)
        // Exit 7 = data error (corrupt archive): still parse the partial listing.
        if (r.code != 0 && r.code != 1 && r.code != 7) {
            throw ArchiveException("7zz gagal membuka arsip: ${tail(r.out)}")
        }
        return parseSlt(r.out, archive) // merged stdout+stderr; -slt listing lands in here
    }

    /** @return null on success, otherwise a human readable error. */
    fun extract(
        archive: String,
        dest: String,
        password: String?,
        subset: List<String>?,
        skipExisting: Boolean,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        val args = buildExtractArgs(archive, dest, password, subset, skipExisting)
        val r = runCommand(args, listener, token)
        if (r.code == 0) return null
        if (r.cancelled) return "Dibatalkan"
        return when (r.code) {
            2 -> "Integritas data rusak (kode 7zz: 2)"
            3 -> "Kesalahan internal (7zz: 3)"
            5 -> "Berkas tujuan tidak ditemukan (7zz: 5)"
            6 -> "Kata sandi salah"
            8 -> "Tidak cukup memori"
            else -> "7zz berakhir dengan kode ${r.code}: ${tail(r.out)}"
        }
    }

    /** Creates a 7z container (AES-256 when password set; optional multi-volume). */
    fun create(
        outArchive: String,
        sources: List<String>,
        opts: CreateOptions,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        val args = buildCreateArgs(outArchive, sources, opts)
        val r = runCommand(args, listener, token)
        if (r.code == 0) return null
        if (r.cancelled) return "Dibatalkan"
        return "7zz berakhir dengan kode ${r.code}: ${tail(r.out)}"
    }

    fun test(archive: String, password: String?, listener: ProgressListener?, token: CancelToken?): String {
        val r = runCommand(buildTestArgs(archive, password), listener, token)
        return if (r.code == 0) "Semua berkas lolos uji integritas"
        else "Uji integritas gagal (kode ${r.code}): ${tail(r.out)}"
    }

    /**
     * Best effort recovery: extract everything that is still readable; the caller
     * re-archives the healthy output afterwards.
     */
    fun repair(
        archive: String,
        dest: String,
        password: String?,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        val r = runCommand(buildExtractArgs(archive, dest, password, null, true), listener, token)
        return if (r.code == 0) null
        else "Sebagian data tidak dapat dipulihkan (kode ${r.code})"
    }

    // ------------------------------------------------------------------
    // Pure argument builders (unit tested)
    // ------------------------------------------------------------------

    fun buildListArgs(archive: String, password: String?): List<String> =
        listOf("l", "-slt", "-mmt1") + passwordArg(password) + listOf(archive)

    fun buildExtractArgs(
        archive: String,
        dest: String,
        password: String?,
        subset: List<String>?,
        skipExisting: Boolean,
    ): List<String> {
        val base = mutableListOf("x", "-y", "-o$dest", "-mmt2")
        if (skipExisting) base.add("-aos") // skip files that already exist (resume)
        base += passwordArg(password)
        base.add(archive)
        // Remaining entries are passed as literal include filters.
        subset?.let { base += it.map { e -> escapeWildcard(e) } }
        return base
    }

    fun buildCreateArgs(outArchive: String, sources: List<String>, opts: CreateOptions): List<String> {
        val a = mutableListOf("a", "-t7z", "-mx${opts.level.coerceIn(1, 9)}", "-mmt2")
        if (opts.password != null) {
            a.add("-p${opts.password}")
            if (opts.encryptHeaders) a.add("-mhe=on")
        }
        opts.splitBytes?.let { a.add("-v$it") }
        a.add(outArchive)
        a += sources
        return a
    }

    fun buildTestArgs(archive: String, password: String?): List<String> =
        listOf("t", "-mmt2") + passwordArg(password) + listOf(archive)

    internal fun passwordArg(password: String?): List<String> =
        if (password.isNullOrEmpty()) emptyList() else listOf("-p$password")

    /** Escape 7-zip wildcards so entry names are treated literally. */
    internal fun escapeWildcard(name: String): String =
        name.replace("{", "\\{").replace("}", "\\}").replace("*", "\\*").replace("?", "\\?")

    /** Parses `7zz l -slt` output into entries. */
    fun parseSlt(output: String, source: String): ArchiveInfo {
        val entries = mutableListOf<ArchiveEntry>()
        var cur: MutableMap<String, String>? = null
        for (line in output.lineSequence()) {
            val eq = line.indexOf(" = ")
            if (eq <= 0) continue
            val key = line.substring(0, eq)
            val value = line.substring(eq + 3)
            when (key) {
                "Path" -> {
                    cur?.let { entries.add(entryFrom(it)) }
                    cur = mutableMapOf("Path" to value)
                }
                "Next file" -> continue
                else -> if (cur != null) cur[key] = value
            }
        }
        cur?.let { entries.add(entryFrom(it)) }
        val cleaned = entries
            .map { e -> e.copy(name = e.name.removePrefix("./")) }
            .filter { it.name.isNotBlank() }
        return ArchiveInfo(
            source = source,
            format = ArchiveFormat.SEVEN_ZIP,
            entries = cleaned,
            passwordRequired = cleaned.any { it.encrypted },
            totalSize = cleaned.sumOf { it.size },
        )
    }

    private fun entryFrom(m: Map<String, String>): ArchiveEntry {
        val isDir = m["Type"]?.equals("Folder", ignoreCase = true) == true ||
            m["IsFolder"]?.equals("1", ignoreCase = true) == true
        return ArchiveEntry(
            name = m["Path"] ?: "",
            size = m["Size"]?.toLongOrNull() ?: 0L,
            isDir = isDir,
            encrypted = m["Encrypted"]?.equals("yes", ignoreCase = true) == true,
        )
    }

    // ------------------------------------------------------------------
    // Process execution
    // ------------------------------------------------------------------

    private class ExecResult(val code: Int, val out: String, val cancelled: Boolean)

    /**
     * Runs 7zz with [args]. 7zz writes both listing output and progress/diagnostic
     * lines to stdout (progress uses carriage returns); everything is merged into
     * [ExecResult.out] and parsed on demand.
     */
    private fun runCommand(
        args: List<String>,
        listener: ProgressListener?,
        token: CancelToken?,
        timeoutMs: Long = 0L, // 0 = no timeout
    ): ExecResult {
        val cmd = mutableListOf(binary.absolutePath)
        cmd += args
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        p.outputStream.close() // 7zz does not read stdin for these commands

        val outBuf = StringBuilder()
        val lastLines = ArrayDeque<String>(12)
        val outThread = Thread {
            for (l in p.inputStream.bufferedReader().lineSequence()) {
                synchronized(outBuf) {
                    outBuf.appendLine(l)
                    lastLines.addLast(l)
                    if (lastLines.size > 12) lastLines.removeFirst()
                }
                parseProgressLine(l, listener, token)
            }
        }
        outThread.start()

        val start = System.nanoTime()
        var timedOut = false
        while (p.isAlive) {
            if (token?.cancelled == true) break
            if (timeoutMs > 0 && System.nanoTime() - start > TimeUnit.MILLISECONDS.toNanos(timeoutMs)) {
                timedOut = true
                break
            }
            Thread.sleep(150)
        }
        var cancelled = token?.cancelled == true
        if (cancelled || timedOut) {
            p.destroy()
            if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroyForcibly()
        }
        val code = if (cancelled) 9 else if (timedOut) -1 else p.waitFor()
        outThread.join(3_000)
        if (listener != null && !cancelled) listener.onProgress(100, "Selesai")
        return ExecResult(code, outBuf.toString().trim(), cancelled)
    }

    private val percentLine = Regex("""\s*(\d{1,3})%""")
    private var lastPercent = -1

    private fun parseProgressLine(line: String, listener: ProgressListener?, token: CancelToken?) {
        listener ?: return
        val pct = percentLine.find(line)?.groupValues?.get(1)?.toIntOrNull()
        if (pct != null && pct != lastPercent) {
            lastPercent = pct
            listener.onProgress(pct, "Memproses…")
            return
        }
        if (line.startsWith("Extracting") || line.startsWith("Compressing") ||
            line.startsWith("Updating") || line.startsWith("Testing")
        ) {
            val name = line.trim().substringAfter(' ')
            if (name.isNotBlank()) listener.onProgress(lastPercent, name)
        }
    }

    private fun tail(out: String, max: Int = 400): String {
        val lines = out.lines().filter { it.isNotBlank() }
        val t = lines.takeLast(4).joinToString(" | ")
        return if (t.length <= max) t else "…" + t.takeLast(max)
    }
}

/** Thrown when an archive cannot be opened or read at all. */
class ArchiveException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
