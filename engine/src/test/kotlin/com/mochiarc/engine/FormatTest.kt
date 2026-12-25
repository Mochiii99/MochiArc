package com.mochiarc.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {

    @Test
    fun detectsCommonExtensions() {
        assertEquals(ArchiveFormat.SEVEN_ZIP, FormatDetect.detect("/a/b/file.7z"))
        assertEquals(ArchiveFormat.ZIP, FormatDetect.detect("file.zip"))
        assertEquals(ArchiveFormat.ZIP, FormatDetect.detect("file.jar"))
        assertEquals(ArchiveFormat.RAR, FormatDetect.detect("file.rar"))
        assertEquals(ArchiveFormat.RAR5, FormatDetect.detect("file.rar5"))
        assertEquals(ArchiveFormat.TAR, FormatDetect.detect("data.tar"))
        assertEquals(ArchiveFormat.GZIP, FormatDetect.detect("data.gz"))
        assertEquals(ArchiveFormat.GZIP, FormatDetect.detect("data.tgz"))
        assertEquals(ArchiveFormat.XZ, FormatDetect.detect("data.xz"))
        assertEquals(ArchiveFormat.BZIP2, FormatDetect.detect("data.bz2"))
        assertEquals(ArchiveFormat.CAB, FormatDetect.detect("data.cab"))
        assertEquals(ArchiveFormat.UNKNOWN, FormatDetect.detect("notes.txt"))
    }

    @Test
    fun multiPartResolvesToBaseFormat() {
        assertEquals(ArchiveFormat.SEVEN_ZIP, FormatDetect.detect("movie.7z.v01"))
        assertEquals(ArchiveFormat.RAR, FormatDetect.detect("movie.part1.rar"))
        assertEquals(ArchiveFormat.ZIP, FormatDetect.detect("movie.zip.001"))
    }

    @Test
    fun firstVolumeDetection() {
        assertTrue(FormatDetect.isFirstVolume("movie.7z.v01"))
        assertTrue(FormatDetect.isFirstVolume("movie.part1.rar"))
        assertTrue(FormatDetect.isFirstVolume("movie.zip.001"))
        assertTrue(!FormatDetect.isFirstVolume("movie.7z.v02"))
        assertTrue(!FormatDetect.isFirstVolume("movie.zip"))
    }

    @Test
    fun archiveFilter() {
        assertTrue(FormatDetect.isArchive("a.7z"))
        assertTrue(!FormatDetect.isArchive("a.mp4"))
    }
}
