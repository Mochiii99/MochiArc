package com.mochiarc.engine

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.GZIPInputStream

/**
 * Pure-Kotlin reader for `.tar`, `.tar.gz`/`.tgz` and single-file `.gz`.
 * Covers the USTAR + GNU/PAX subset common in practice (regular files,
 * directories, symlinks, GNU long names, PAX long paths). Read-only:
 * creation routes through 7zz.
 */
object TarGzip {

    private const val BLOCK = 512

    fun list(path: String): ArchiveInfo {
        open(path).use { input ->
            val reader = TarReader(input)
            val entries = mutableListOf<ArchiveEntry>()
            while (true) {
                val e = reader.next() ?: break
                entries.add(e)
                reader.skipData()
            }
            val isGz = path.endsWith(".gz") || path.endsWith(".tgz")
            return ArchiveInfo(
                source = path,
                format = if (isGz) ArchiveFormat.GZIP else ArchiveFormat.TAR,
                entries = entries,
                passwordRequired = false,
                totalSize = entries.sumOf { it.size },
            )
        }
    }

    fun extract(
        path: String,
        dest: String,
        skipExisting: Boolean,
        listener: ProgressListener?,
        token: CancelToken?,
    ): String? {
        val target = File(dest)
        target.mkdirs()
        return try {
            open(path).use { input ->
                val reader = TarReader(input)
                while (true) {
                    if (token?.cancelled == true) return "Dibatalkan"
                    val e = reader.next() ?: break
                    val out = File(target, e.name)
                    when {
                        e.isDir -> out.mkdirs()
                        e.isSymlink -> {
                            val targetPath = reader.symlinkTarget()
                            out.delete()
                            if (targetPath != null) {
                                val resolved = if (File(targetPath).isAbsolute) targetPath.toPath()
                                else out.toPath().parent?.resolve(targetPath) ?: targetPath.toPath()
                                try {
                                    Files.createSymbolicLink(out.toPath(), resolved)
                                } catch (_: Exception) {
                                    // Simbolik link tidak didukung oleh sistem berkas ini.
                                }
                            }
                        }
                        else -> {
                            if (skipExisting && out.exists()) {
                                reader.skipData()
                            } else {
                                out.parentFile?.mkdirs()
                                reader.writeDataTo(out)
                            }
                        }
                    }
                    listener?.onProgress(-1, e.name)
                }
                null
            }
        } catch (e: InterruptedException) {
            "Dibatalkan"
        } catch (e: Exception) {
            "Gagal mengekstrak tar: ${e.message}"
        }
    }

    /** Single-file `.gz`: decompresses to [dest]/<basename without .gz>. */
    fun extractGzip(path: String, dest: String, listener: ProgressListener?, token: CancelToken?): String? {
        return try {
            val out = File(dest, File(path).name.removeSuffix(".gz"))
            out.parentFile?.mkdirs()
            GZIPInputStream(FileInputStream(path)).use { ins ->
                FileOutputStream(out).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    var read: Int
                    while (true) {
                        if (token?.cancelled == true) return "Dibatalkan"
                        read = ins.read(buf)
                        if (read == -1) break
                        fos.write(buf, 0, read)
                        total += read
                        listener?.onProgress(-1, "${out.name} ($total B)")
                    }
                }
            }
            null
        } catch (e: Exception) {
            "Gagal mengekstrak gzip: ${e.message}"
        }
    }

    private fun open(path: String): InputStream {
        val ins = FileInputStream(path)
        return if (path.endsWith(".gz") || path.endsWith(".tgz")) {
            BufferedInputStream(GZIPInputStream(ins))
        } else ins
    }
}

/**
 * Sequential USTAR/GNU/PAX subset tar parser.
 * Usage loop: `val e = reader.next() ?: break` then [writeDataTo] for files,
 * [skipData] otherwise, before the next [next] call. Data is always consumed
 * in 64 KB chunks so large members do not end up in memory.
 */
class TarReader(input: InputStream) {

    private val dis = DataInputStream(input)
    private val head = ByteArray(BLOCK)
    private val scratch = ByteArray(64 * 1024)

    private class CurEntry(val entry: ArchiveEntry, var size: Long, val symlinkTarget: String?)

    private lateinit var cur: CurEntry

    /** Reads the next entry header. Returns null at end of archive. */
    fun next(): ArchiveEntry? {
        var pendingLongName: String? = null
        var pendingPax: Map<String, String> = emptyMap()
        while (true) {
            if (!readBlock(head)) return null
            if (isAllZero(head)) return null

            val name = cstr(head, 0, 100)
            val prefix = cstr(head, 345, 155)
            val type = head[156].toInt() and 0xFF
            val size = octal(head, 124, 12)

            when (type) {
                'L'.code -> { // GNU long name: entry data holds the real name
                    pendingLongName = readEntryData(size).decodeToString().trimEnd('\u0000')
                    continue
                }
                'x'.code -> { // PAX extended header: long path / linkname records
                    pendingPax = parsePax(readEntryData(size))
                    continue
                }
                'g'.code -> { // PAX global header: whole-archive metadata
                    readEntryData(size)
                    continue
                }
            }

            var target: String? = null
            if (type == '2'.code) target = pendingPax["linkname"] ?: cstr(head, 157, 100)

            val finalName = pendingPax["path"]
                ?: pendingLongName
                ?: buildString {
                    if (prefix.isNotEmpty()) append(prefix).append('/')
                    append(name)
                }
            pendingLongName = null
            pendingPax = emptyMap()

            val isDir = type == '5'.code || type == '7'.code
            val isSym = type == '2'.code
            cur = CurEntry(
                entry = ArchiveEntry(
                    name = finalName,
                    size = if (isDir || isSym) 0 else size,
                    isDir = isDir,
                    isSymlink = isSym,
                ),
                size = if (isSym) 0 else size, // symlink data is the target; already captured
                symlinkTarget = if (isSym) target else null,
            )
            return cur.entry
        }
    }

    /** Target path of the pending symlink entry (null for regular entries). */
    fun symlinkTarget(): String? = cur.symlinkTarget

    /** Streams the pending entry data into [out]; call for regular files only. */
    fun writeDataTo(out: File) {
        val size = cur.size
        if (size == 0L) {
            out.parentFile?.mkdirs()
            out.createNewFile()
            return
        }
        out.parentFile?.mkdirs()
        FileOutputStream(out).use { fos ->
            var remaining = size
            while (remaining > 0) {
                val n = minOf(scratch.size.toLong(), remaining).toInt()
                val r = dis.read(scratch, 0, n)
                if (r == -1) throw IllegalStateException("Data terpotong: ${out.name}")
                fos.write(scratch, 0, r)
                remaining -= r
            }
        }
        skipPadding(size)
        cur.size = 0L
    }

    /** Consumes the pending entry data without keeping it in memory. */
    fun skipData() {
        var remaining = cur.size
        while (remaining > 0) {
            val n = minOf(scratch.size.toLong(), remaining).toInt()
            val r = dis.read(scratch, 0, n)
            if (r == -1) throw IllegalStateException("Akhir data tak terduga")
            remaining -= r
        }
        skipPadding(cur.size)
        cur.size = 0L
    }

    // ------------------------------------------------------------------
    // Block / record plumbing
    // ------------------------------------------------------------------

    private fun readBlock(dst: ByteArray): Boolean {
        var read = 0
        while (read < BLOCK) {
            val n = dis.read(dst, read, BLOCK - read)
            if (n == -1) return false
            read += n
        }
        return true
    }

    private fun isAllZero(b: ByteArray): Boolean {
        for (x in b) if (x != 0.toByte()) return false
        return true
    }

    /**
     * Reads exactly [dataLen] bytes of entry data and skips the 512-byte block
     * padding that follows. Returns the data (empty array when it exceeds
     * [Int] range, i.e. only the padding is skipped).
     */
    private fun readEntryData(dataLen: Long): ByteArray {
        if (dataLen < 0L) throw IllegalStateException("Ukuran entri tar tidak valid")
        val out = if (dataLen <= Int.MAX_VALUE) ByteArray(dataLen.toInt()) else ByteArray(0)
        var consumed = 0L
        while (consumed < dataLen) {
            val n = minOf(scratch.size.toLong(), dataLen - consumed).toInt()
            var off = 0
            while (off < n) {
                val r = dis.read(scratch, off, n - off)
                if (r == -1) throw IllegalStateException("Akhir data tak terduga")
                off += r
            }
            if (out.isNotEmpty()) System.arraycopy(scratch, 0, out, consumed.toInt(), n)
            consumed += n
        }
        skipPadding(dataLen)
        return out
    }

    private fun skipPadding(dataLen: Long) {
        var pad = ((BLOCK - (dataLen % BLOCK).toInt()) % BLOCK).toLong()
        while (pad > 0) {
            val n = minOf(scratch.size.toLong(), pad).toInt()
            val r = dis.read(scratch, 0, n)
            if (r == -1) throw IllegalStateException("Akhir data tak terduga")
            pad -= r
        }
    }

    private fun cstr(b: ByteArray, off: Int, len: Int): String =
        String(b, off, len, Charsets.UTF_8).trimEnd('\u0000')

    private fun octal(b: ByteArray, off: Int, len: Int): Long {
        var v = 0L
        for (i in 0 until len) {
            val c = b[off + i].toInt() and 0xFF
            if (c == 0 || c == ' '.code) break
            val digit = c - '0'.code
            if (digit < 0 || digit > 7) break
            v = v * 8 + digit
        }
        return v
    }

    /**
     * Parses PAX records of the form `<len> <char> name=value\n`.
     * Only `path` and `linkname` matter here; the rest is ignored.
     */
    private fun parsePax(data: ByteArray): Map<String, String> {
        val text = String(data, Charsets.UTF_8)
        val result = LinkedHashMap<String, String>()
        var i = 0
        while (i < text.length) {
            val sp = text.indexOf(' ', i)
            if (sp <= i || sp >= text.length) break
            val recLen = text.substring(i, sp).toIntOrNull() ?: break
            val end = sp + recLen
            if (end > text.length) break
            val rec = text.substring(sp + 1, end)
            val eq = rec.indexOf('=')
            if (eq in 1 until rec.length) {
                result[rec.substring(0, eq)] = rec.substring(eq + 1).removeSuffix("\n")
            }
            i = end + 1 // skip the record's trailing newline
        }
        return result
    }
}
