package app.form.hal.printer

/**
 * Encodes a 384 px wide (48 bytes/row) 1-bit monochrome bitmap into chunked ESC/POS commands
 * tuned for 4800 baud 58mm thermal printers:
 * - Skips blank rows via `ESC J <n>` (1B 4A <n>) to cut print time ~30–40%.
 * - Chunks `GS v 0` raster bands to [maxBandRows] (16–24 rows) to prevent 4–16 KB buffer overrun.
 */
object EscPosBandEncoder {
    const val WIDTH_PX = 384
    const val BYTES_PER_ROW = WIDTH_PX / 8 // 48 bytes

    val CMD_INIT: ByteArray = byteArrayOf(0x1B, 0x40)
    val CMD_FEED_4_LINES: ByteArray = byteArrayOf(0x1B, 0x64, 0x04)
    val CMD_PARTIAL_CUT: ByteArray = byteArrayOf(0x1D, 0x56, 0x42, 0x00)

    data class EncodedJob(
        val chunks: List<ByteArray>,
        val totalBytes: Int,
        val skippedBlankRows: Int,
        val rasterBands: Int,
    )

    fun encodeMonochromeRows(
        rows: List<ByteArray>,
        maxBandRows: Int = 16,
    ): EncodedJob {
        require(maxBandRows in 1..64) { "maxBandRows must be in 1..64" }
        rows.forEachIndexed { idx, row ->
            require(row.size == BYTES_PER_ROW) {
                "Row $idx must be $BYTES_PER_ROW bytes, got ${row.size}"
            }
        }

        val chunks = mutableListOf<ByteArray>()
        chunks.add(CMD_INIT)

        var skippedBlankRows = 0
        var rasterBands = 0
        var i = 0

        while (i < rows.size) {
            if (isBlankRow(rows[i])) {
                var blankCount = 0
                while (i < rows.size && isBlankRow(rows[i]) && blankCount < 255) {
                    blankCount++
                    i++
                }
                skippedBlankRows += blankCount
                chunks.add(byteArrayOf(0x1B, 0x4A, blankCount.toByte()))
            } else {
                val bandStart = i
                var bandCount = 0
                while (i < rows.size && !isBlankRow(rows[i]) && bandCount < maxBandRows) {
                    bandCount++
                    i++
                }
                chunks.add(buildRasterBand(rows, bandStart, bandCount))
                rasterBands++
            }
        }

        chunks.add(CMD_FEED_4_LINES)
        chunks.add(CMD_PARTIAL_CUT)

        return EncodedJob(
            chunks = chunks,
            totalBytes = chunks.sumOf { it.size },
            skippedBlankRows = skippedBlankRows,
            rasterBands = rasterBands,
        )
    }

    /**
     * Generates a simple 384x160 diagnostic test pattern (border + horizontal stripes + blank gap)
     * for Gate 1A-3 timing and buffer-overrun verification.
     */
    fun buildDiagnosticTestRows(): List<ByteArray> {
        val rows = ArrayList<ByteArray>(160)
        // 24 rows solid top bar with border
        repeat(24) { y ->
            val row = ByteArray(BYTES_PER_ROW)
            if (y < 4 || y >= 20) {
                row.fill(0xFF.toByte())
            } else {
                row[0] = 0xFF.toByte()
                row[BYTES_PER_ROW - 1] = 0xFF.toByte()
                if (y % 4 == 0) {
                    for (x in 4 until BYTES_PER_ROW - 4) row[x] = 0xAA.toByte()
                }
            }
            rows.add(row)
        }
        // 48 blank rows (verifies ESC J whitespace skip)
        repeat(48) { rows.add(ByteArray(BYTES_PER_ROW)) }
        // 40 rows checker band (verifies 16-row GS v 0 chunking)
        repeat(40) { y ->
            val row = ByteArray(BYTES_PER_ROW)
            val pattern: Byte = if ((y / 4) % 2 == 0) 0xF0.toByte() else 0x0F.toByte()
            row.fill(pattern)
            rows.add(row)
        }
        // 32 blank rows
        repeat(32) { rows.add(ByteArray(BYTES_PER_ROW)) }
        // 16 rows bottom bar
        repeat(16) {
            rows.add(ByteArray(BYTES_PER_ROW) { 0xFF.toByte() })
        }
        return rows
    }

    private fun isBlankRow(row: ByteArray): Boolean {
        for (b in row) {
            if (b != 0.toByte()) return false
        }
        return true
    }

    private fun buildRasterBand(rows: List<ByteArray>, start: Int, count: Int): ByteArray {
        val out = ByteArray(8 + count * BYTES_PER_ROW)
        // GS v 0 m xL xH yL yH
        out[0] = 0x1D
        out[1] = 0x76
        out[2] = 0x30
        out[3] = 0x00 // normal mode
        out[4] = (BYTES_PER_ROW and 0xFF).toByte()
        out[5] = ((BYTES_PER_ROW shr 8) and 0xFF).toByte()
        out[6] = (count and 0xFF).toByte()
        out[7] = ((count shr 8) and 0xFF).toByte()
        var offset = 8
        for (idx in start until start + count) {
            System.arraycopy(rows[idx], 0, out, offset, BYTES_PER_ROW)
            offset += BYTES_PER_ROW
        }
        return out
    }
}
