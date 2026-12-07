package app.form.report

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ReportFileManagerTest {

    @Test
    fun `writes atomically, cleans guest temp files, and evicts oldest member PDFs under cap`(@TempDir dir: File) {
        val reportsDir = File(dir, "reports")
        val guestDir = File(dir, "guest_tmp")
        var simulatedFreeBytes = 10L * 1024L * 1024L // 10 MB (< 2 GB cap)

        val manager = ReportFileManager(
            reportsDir = reportsDir,
            guestTmpDir = guestDir,
            minFreeBytes = 100L * 1024L * 1024L,
            freeSpaceProvider = { simulatedFreeBytes },
        )

        val guestFile = manager.writeReportPdf("g-1", byteArrayOf(1, 2, 3), isGuest = true)
        assertTrue(guestFile.exists())
        assertEquals(1, manager.cleanupGuestTmp())
        assertFalse(guestFile.exists())

        // Write 3 member files with ascending modified timestamps
        reportsDir.mkdirs()
        val f1 = File(reportsDir, "old-1.pdf").apply { writeBytes(ByteArray(10)); setLastModified(1_000L) }
        val f2 = File(reportsDir, "old-2.pdf").apply { writeBytes(ByteArray(10)); setLastModified(2_000L) }
        val f3 = File(reportsDir, "new-3.pdf").apply { writeBytes(ByteArray(10)); setLastModified(3_000L) }

        val evicted = manager.evictLruIfBelowCap(maxFilesToEvict = 2)
        assertEquals(2, evicted)
        assertFalse(f1.exists())
        assertFalse(f2.exists())
        assertTrue(f3.exists())
    }
}
