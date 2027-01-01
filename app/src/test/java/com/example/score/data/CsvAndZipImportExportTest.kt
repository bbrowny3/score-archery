package com.example.score.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CsvAndZipImportExportTest {

    @Test
    fun ts10_02_hasZipSignatureDetectsStandardZipHeader() {
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00)
        assertTrue(MyTargetsImporter.hasZipSignature(ByteArrayInputStream(zipHeader)))

        val nonZipHeader = "session_id,date_millis,date_str".toByteArray(Charsets.UTF_8)
        assertFalse(MyTargetsImporter.hasZipSignature(ByteArrayInputStream(nonZipHeader)))
    }

    @Test
    fun ts10_02_sanitizeZipBytesRemovesLeadingSlashesInZipHeader() {
        val rawInput = byteArrayOf(
            0x50, 0x4B, 0x03, 0x04, // LFH sig
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            8, 0, // fnLen = 8
            0, 0,
            '/'.code.toByte(), 'd'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(),
            'a'.code.toByte(), '.'.code.toByte(), 'd'.code.toByte(), 'b'.code.toByte()
        )

        val sanitized = MyTargetsImporter.sanitizeZipBytes(rawInput)

        // The leading '/' at offset 30 must be converted to '_'
        assertEquals('_'.code.toByte(), sanitized[30])
    }
}
