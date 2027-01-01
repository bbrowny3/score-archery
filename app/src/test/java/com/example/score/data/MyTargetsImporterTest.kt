package com.example.score.data

import java.io.ByteArrayInputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyTargetsImporterTest {
    @Test
    fun ts10_02_recognizesZipWhenStreamReturnsHeaderInShortReads() {
        val input = object : ByteArrayInputStream(byteArrayOf(0x50, 0x4b, 0x03, 0x04)) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, minOf(length, 1))
        }

        assertTrue(MyTargetsImporter.hasZipSignature(input))
    }

    @Test
    fun ts10_02_recognizesEmptyZipSignature() {
        assertTrue(
            MyTargetsImporter.hasZipSignature(
                ByteArrayInputStream(byteArrayOf(0x50, 0x4b, 0x05, 0x06))
            )
        )
    }

    @Test
    fun ts10_02_rejectsNonZipAndTruncatedHeaders() {
        assertFalse(
            MyTargetsImporter.hasZipSignature(
                ByteArrayInputStream("SQLite".toByteArray())
            )
        )
        assertFalse(
            MyTargetsImporter.hasZipSignature(
                ByteArrayInputStream(byteArrayOf(0x50, 0x4b, 0x03))
            )
        )
    }
}
