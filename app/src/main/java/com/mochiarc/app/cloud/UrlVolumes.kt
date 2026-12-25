package com.mochiarc.app.cloud

import com.mochiarc.engine.ArchiveFormat
import com.mochiarc.engine.FormatDetect
import java.io.File
import java.util.Locale

/**
 * Expands a remote archive URL into all volume URLs of a split set before
 * downloading. Handles the common naming schemes:
 *   - `movie.7z.v01` .. `.v02`
 *   - `movie.zip.001` .. `.002`
 *   - `movie.part1.rar` .. `.part2.rar`
 *   - `movie.z01` + `movie.zip`
 */
object UrlVolumes {

    data class Volume(val name: String, val url: String)

    fun expand(url: String): List<Volume> {
        val clean = url.substringBefore('#')
        val base = clean.substringBeforeLast('/', "")
        val fileName = clean.substringAfterLast('/')
        val name = fileName.substringBefore('?')
        val query = if (fileName.contains('?')) "?" + fileName.substringAfter('?') else ""
        val single = listOf(Volume(name, clean))

        val first = Regex("(?i)^(.*\\.v)0?1(\\.[^.]+)?$").find(name)
        if (first != null) {
            val prefix = first.groupValues[1]
            val suffix = first.groupValues[2]
            return (1..99).map { i ->
                Volume(
                    "${prefix}0$i$suffix",
                    "$base/${prefix}0$i$suffix$query",
                )
            }
        }

        val part = Regex("(?i)^(.*?)(\\.part)0?1(\\.(rar|7z|zip))$").find(name)
        if (part != null) {
            val prefix = part.groupValues[1]
            val sep = part.groupValues[2]
            val ext = part.groupValues[3]
            return (1..99).map { i ->
                Volume(
                    "$prefix${sep}$i$ext",
                    "$base/$prefix${sep}$i$ext$query",
                )
            }
        }

        val numbered = Regex("(?i)^(.*\\.)(0*1)$").find(name)
        if (numbered != null && FormatDetect.isArchive(name)) {
            val pad = numbered.groupValues[2].length.coerceAtLeast(3)
            val prefix = numbered.groupValues[1]
            return (1..99).map { i ->
                val n = i.toString().padStart(pad, '0')
                Volume("$prefix$n", "$base/$prefix$n$query")
            }
        }

        val z01 = Regex("(?i)^(.*)\\.z0?1$").find(name)
        if (z01 != null) {
            val stem = z01.groupValues[1]
            val out = mutableListOf<Volume>()
            for (i in 1..99) {
                val n = i.toString().padStart(2, '0')
                out.add(Volume("$stem.z$n", "$base/$stem.z$n$query"))
            }
            out.add(Volume("$stem.zip", "$base/$stem.zip$query"))
            return out
        }
        return single
    }

    /** Removes volumes that return non-success or HTML error pages during probing. */
    fun volumeNameFor(url: String): String = url.substringBefore('#').substringBefore('?')
        .substringAfterLast('/')

    fun isLikelyArchiveName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return FormatDetect.detect(lower) != ArchiveFormat.UNKNOWN
    }

    fun safeFileName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "archive" }

    fun destinationName(url: String): String {
        val name = volumeNameFor(url)
        val base = name
            .replace(Regex("(?i)\\.v\\d{2}$"), "")
            .replace(Regex("(?i)\\.z\\d{2}$"), "")
            .replace(Regex("(?i)\\.part\\d+(\\.[^.]+)?$"), "")
            .replace(Regex("(?i)\\.\\d{3}$"), "")
        return safeFileName(base.removeSuffix(".zip").ifBlank { "unduhan" })
    }

    fun localVolumes(firstFile: File): List<File> {
        val name = firstFile.name
        val dir = firstFile.parentFile ?: return listOf(firstFile)
        val out = mutableListOf(firstFile)
        val v = Regex("(?i)^(.*\\.v)0?(\\d{2})(\\.[^.]+)?$").find(name)
        if (v != null) {
            val prefix = v.groupValues[1]
            val suffix = v.groupValues[3]
            for (i in v.groupValues[2].toInt() + 1..99) {
                val f = File(dir, "${prefix}0$i$suffix")
                if (f.exists()) out.add(f) else break
            }
            return out
        }
        val p = Regex("(?i)^(.*?\\.part)0?(\\d+)(\\.[^.]+)$").find(name)
        if (p != null) {
            for (i in p.groupValues[2].toInt() + 1..99) {
                val f = File(dir, "${p.groupValues[1]}$i${p.groupValues[3]}")
                if (f.exists()) out.add(f) else break
            }
            return out
        }
        val n = Regex("(?i)^(.*\\.)0*(\\d{3})$").find(name)
        if (n != null && FormatDetect.isArchive(name)) {
            for (i in n.groupValues[2].toInt() + 1..999) {
                val f = File(dir, "${n.groupValues[1]}${i.toString().padStart(3, '0')}")
                if (f.exists()) out.add(f) else break
            }
            return out
        }
        return out
    }
}
