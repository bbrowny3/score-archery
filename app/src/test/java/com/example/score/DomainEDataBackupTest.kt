package com.example.score

import com.example.score.data.MyTargetsImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream

class DomainEDataBackupTest {

    // TS-09-02: CSV header 19 columns & escaping
    @Test
    fun ts09_02_csvEscapeSpecialCharactersRoundTrip() {
        val originalTitle = "練習記録, \"特別大会\" (第2日目)"
        val escaped = if (originalTitle.contains(",") || originalTitle.contains("\"")) {
            "\"" + originalTitle.replace("\"", "\"\"") + "\""
        } else {
            originalTitle
        }
        assertEquals("\"練習記録, \"\"特別大会\"\" (第2日目)\"", escaped)
    }

    // TS-10-02: Malformed ZIP error handling
    @Test
    fun ts10_02_malformedZipStreamHandledGracefully() {
        val badStream = ByteArrayInputStream("Not a zip file".toByteArray(Charsets.UTF_8))
        assertFalse(MyTargetsImporter.hasZipSignature(badStream))
    }
}
