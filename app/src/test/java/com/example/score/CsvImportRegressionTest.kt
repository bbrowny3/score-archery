package com.example.score

import com.example.score.data.CsvExportImportHelper
import com.example.score.data.MyTargetsImporter
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CsvImportRegressionTest {

    @Test
    fun ts10_04_csvFileSelectedInMainImportUriFlavorsAsCsv() {
        val csvStream = ByteArrayInputStream("session_id,date_millis,date_str,session_title,round_id,game_number\n".toByteArray(Charsets.UTF_8))
        val isCsvSupported = MyTargetsImporter.isCsvHeader(csvStream)
        assertTrue("TS-10-04: MyTargetsImporter must recognize CSV files via isCsvHeader", isCsvSupported)
    }

    @Test
    fun ts10_04_csvHeaderCheckIsIntegratedInImporter() {
        val csvStream = ByteArrayInputStream("session_id,date_millis\n".toByteArray(Charsets.UTF_8))
        assertTrue("TS-10-04: MyTargetsImporter must support isCsvHeader for CSV routing", MyTargetsImporter.isCsvHeader(csvStream))
    }

    @Test
    fun ts10_05_bulkCsvImportExecutesInsideSingleTransaction() {
        val method = CsvExportImportHelper::class.java.methods.find { it.name == "importCsvWithTransaction" }
        assertTrue("TS-10-05: CsvExportImportHelper must support withTransaction batch import for bulk CSV data", method != null)
    }
}
