package org.gmautostop.hitchlogmp.ui.export.xlsx

import org.gmautostop.hitchlogmp.export.createZipArchive

object XlsxArchiver {
    suspend fun createXlsxBytes(workbook: XlsxWorkbook): ByteArray {
        val xmlFiles = XlsxXmlGenerator.generateXmlFiles(workbook)
        return createZipArchive(xmlFiles)
    }
}
