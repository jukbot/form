package app.form.report

import java.io.File

/**
 * Manages atomic local PDF persistence (`reports/<scan_uuid>.pdf`), guest temp cleanup
 * (`guest_tmp/<scan_uuid>.pdf`), and LRU disk cap eviction when usable space drops < 2 GB.
 */
class ReportFileManager(
    private val reportsDir: File,
    private val guestTmpDir: File,
    private val minFreeBytes: Long = DEFAULT_MIN_FREE_BYTES,
    private val freeSpaceProvider: (File) -> Long = { it.usableSpace },
) {
    fun writeReportPdf(
        scanUuid: String,
        pdfBytes: ByteArray,
        isGuest: Boolean,
    ): File {
        val targetDir = if (isGuest) guestTmpDir else reportsDir
        if (!targetDir.exists()) targetDir.mkdirs()

        val tmpFile = File(targetDir, "$scanUuid.pdf.tmp")
        val finalFile = File(targetDir, "$scanUuid.pdf")
        tmpFile.writeBytes(pdfBytes)
        if (!tmpFile.renameTo(finalFile)) {
            finalFile.writeBytes(pdfBytes)
            tmpFile.delete()
        }

        if (!isGuest) {
            evictLruIfBelowCap(excludeFileName = finalFile.name)
        }
        return finalFile
    }

    fun findReportFile(scanUuid: String): File? =
        File(reportsDir, "$scanUuid.pdf").takeIf { it.exists() }

    fun deleteReports(scanUuids: Collection<String>): Int {
        var deleted = 0
        for (scanUuid in scanUuids) {
            val saved = File(reportsDir, "$scanUuid.pdf")
            if (saved.isFile && saved.delete()) deleted++
            val guestTmp = File(guestTmpDir, "$scanUuid.pdf")
            if (guestTmp.isFile && guestTmp.delete()) deleted++
        }
        return deleted
    }

    fun cleanupGuestTmp(): Int = clearDir(guestTmpDir)

    fun deleteAllReports(): Int = clearDir(reportsDir) + clearDir(guestTmpDir)

    private fun clearDir(dir: File): Int {
        if (!dir.exists()) return 0
        var deleted = 0
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.delete()) deleted++
        }
        return deleted
    }

    fun evictLruIfBelowCap(
        maxFilesToEvict: Int = 50,
        excludeFileName: String? = null,
    ): Int {
        if (!reportsDir.exists() || freeSpaceProvider(reportsDir) >= minFreeBytes) return 0
        var evicted = 0
        val oldestFirst = reportsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".pdf") && it.name != excludeFileName }
            ?.sortedBy { it.lastModified() }
            ?: return 0

        for (file in oldestFirst) {
            if (freeSpaceProvider(reportsDir) >= minFreeBytes || evicted >= maxFilesToEvict) {
                break
            }
            if (file.delete()) {
                evicted++
            }
        }
        return evicted
    }

    companion object {
        const val DEFAULT_MIN_FREE_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB
    }
}
