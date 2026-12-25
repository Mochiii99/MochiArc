package com.mochiarc.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SevenZArgsTest {

    private val backend = SevenZBackend(java.io.File("/nonexistent/7zz"))

    @Test
    fun listArgs() {
        assertEquals(
            listOf("l", "-slt", "-mmt1", "a.7z"),
            backend.buildListArgs("a.7z", null),
        )
        assertEquals(
            listOf("l", "-slt", "-mmt1", "-ppass", "a.7z"),
            backend.buildListArgs("a.7z", "pass"),
        )
    }

    @Test
    fun extractArgsWithSubsetAndSkip() {
        val args = backend.buildExtractArgs("a.7z", "/tmp/out", "pw", listOf("dir/file.txt", "a*b.png"), skipExisting = true)
        assertEquals(
            listOf("x", "-y", "-o/tmp/out", "-mmt2", "-aos", "-ppw", "a.7z", "dir/file.txt", "a\\*b.png"),
            args,
        )
        val plain = backend.buildExtractArgs("a.7z", "/tmp/out", null, null, skipExisting = false)
        assertEquals(listOf("x", "-y", "-o/tmp/out", "-mmt2", "a.7z"), plain)
    }

    @Test
    fun escapeWildcardIsLiteral() {
        assertEquals("a\\*b", backend.escapeWildcard("a*b"))
        assertEquals("a\\{1\\}", backend.escapeWildcard("a{1}"))
        assertEquals("q\\?.png", backend.escapeWildcard("q?.png"))
    }

    @Test
    fun createArgsWithPasswordAndSplit() {
        val opts = CreateOptions(
            format = "7z",
            level = 9,
            password = "rahasia",
            encryptHeaders = true,
            splitBytes = 10_485_760,
        )
        val args = backend.buildCreateArgs("/tmp/out.7z", listOf("/src/a", "/src/b"), opts)
        assertEquals(
            listOf("a", "-t7z", "-mx9", "-mmt2", "-prahasia", "-mhe=on", "-v10485760", "/tmp/out.7z", "/src/a", "/src/b"),
            args,
        )
    }

    @Test
    fun createArgsPlain() {
        val args = backend.buildCreateArgs("/tmp/out.7z", listOf("/src/a"), CreateOptions(level = 3))
        assertEquals(listOf("a", "-t7z", "-mx3", "-mmt2", "/tmp/out.7z", "/src/a"), args)
    }

    @Test
    fun parseSltBasic() {
        val sample = """
            Path = docs/readme.txt
            Size = 1234
            Packed Size = 100
            Attributes = R...
            Date Modified = 2026-01-01T00:00:00
            Type = File

            Path = docs
            Size = 0
            Attributes = d...
            Type = Folder

            Path = docs/big.bin
            Size = 999
            Encrypted = yes
            Type = File
        """.trimIndent()
        val info = backend.parseSlt(sample, "test.7z")
        assertEquals(3, info.entries.size)
        assertEquals("docs/readme.txt", info.entries[0].name)
        assertEquals(1234L, info.entries[0].size)
        assertTrue(info.entries[1].isDir)
        assertTrue(info.entries[2].encrypted)
        assertTrue(info.passwordRequired)
        assertEquals(2233L, info.totalSize) // 1234 + 0 (folder) + 999
    }

    @Test
    fun parseSltIgnoresNoiseLines() {
        val sample = "Scanning the archive for compressed data...\nEverything is Ok\n"
        val info = backend.parseSlt(sample, "x.7z")
        assertTrue(info.entries.isEmpty())
    }
}
