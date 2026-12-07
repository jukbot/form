package app.form.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import app.form.R
import app.form.hal.printer.EscPosBandEncoder
import app.form.model.CanonicalScan
import app.form.model.GuidanceResult
import app.form.model.UnitSystem
import app.form.session.ReportViewMode

/**
 * Renders FORM's crisp 384 px wide 58mm thermal receipt (`mock/index.html` boards 03–05),
 * converted into 1-bit monochrome bands via [EscPosBandEncoder] (with `ESC J` blank-row skipping
 * and 16-row `GS v 0` chunking).
 */
class Thermal58mmReportRenderer(context: Context) {

    private val appContext = context.applicationContext

    private val regularFont: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        // Semibold survives 203-DPI 1-bit monochrome thermal dots cleanly without thin-stem dropout.
        ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_semibold)
            ?: ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_medium)
            ?: Typeface.SANS_SERIF
    }

    private val boldFont: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_bold) ?: Typeface.DEFAULT_BOLD
    }

    private val numBold: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.space_grotesk_bold) ?: boldFont
    }

    fun render(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        options: ReportRenderOptions,
        isGuest: Boolean = phoneNormalized == null,
    ): EscPosBandEncoder.EncodedJob = render(
        scan = scan,
        phoneNormalized = phoneNormalized,
        historyDesc = historyDesc,
        guidance = guidance,
        viewMode = options.viewMode,
        unitSystem = options.unitSystem,
        isEn = options.isEn,
        isGuest = isGuest,
        cloudR2Connected = options.cloudR2Connected,
        gymBranchLabel = options.gymBranchLabel,
        deviceModel = options.deviceModel,
        bmhFirmwareVersion = options.bmhFirmwareVersion,
    )

    fun render(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isEn: Boolean = false,
        isGuest: Boolean = phoneNormalized == null,
        cloudR2Connected: Boolean = false,
        gymBranchLabel: String = "",
        deviceModel: String = "",
        bmhFirmwareVersion: String = "",
    ): EscPosBandEncoder.EncodedJob {
        val rows = renderMonochromeRows(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = historyDesc,
            guidance = guidance,
            viewMode = viewMode,
            unitSystem = unitSystem,
            isEn = isEn,
            isGuest = isGuest,
            cloudR2Connected = cloudR2Connected,
            gymBranchLabel = gymBranchLabel,
            deviceModel = deviceModel,
            bmhFirmwareVersion = bmhFirmwareVersion,
        )
        return EscPosBandEncoder.encodeMonochromeRows(rows, maxBandRows = 16)
    }

    internal fun renderPreviewBitmapAndJob(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isEn: Boolean = false,
        isGuest: Boolean = phoneNormalized == null,
        cloudR2Connected: Boolean = false,
        gymBranchLabel: String = "",
        deviceModel: String = "",
        bmhFirmwareVersion: String = "",
    ): Pair<Bitmap, EscPosBandEncoder.EncodedJob> {
        val rows = renderMonochromeRows(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = historyDesc,
            guidance = guidance,
            viewMode = viewMode,
            unitSystem = unitSystem,
            isEn = isEn,
            isGuest = isGuest,
            cloudR2Connected = cloudR2Connected,
            gymBranchLabel = gymBranchLabel,
            deviceModel = deviceModel,
            bmhFirmwareVersion = bmhFirmwareVersion,
        )
        val job = EscPosBandEncoder.encodeMonochromeRows(rows, maxBandRows = 16)
        val previewBmp = monochromeRowsToBitmap(rows, EscPosBandEncoder.WIDTH_PX)
        return previewBmp to job
    }

    private fun renderMonochromeRows(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode,
        unitSystem: UnitSystem,
        isEn: Boolean,
        isGuest: Boolean,
        cloudR2Connected: Boolean,
        gymBranchLabel: String,
        deviceModel: String,
        bmhFirmwareVersion: String,
    ): List<ByteArray> {
        val m = ThermalSlipModelBuilder.build(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = historyDesc,
            guidance = guidance,
            viewMode = viewMode,
            unitSystem = unitSystem,
            isEn = isEn,
            isGuest = isGuest,
            cloudR2Connected = cloudR2Connected,
            gymBranchLabel = gymBranchLabel,
            deviceModel = deviceModel,
            bmhFirmwareVersion = bmhFirmwareVersion,
        )

        val width = EscPosBandEncoder.WIDTH_PX
        val bitmap = Bitmap.createBitmap(width, MAX_BITMAP_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        try {
            val c = Canvas(bitmap)
            c.drawColor(Color.WHITE)

            var y = 14f
            val badgeRect = RectF(8f, y, 92f, y + 30f)
            c.drawRoundRect(badgeRect, 6f, 6f, solidFillPaint(Color.BLACK))
            c.drawText("FORM", 20f, y + 22f, makePaint(numBold, 18f, Color.WHITE))
            val dtP = makePaint(numBold, 14f, Color.BLACK)
            c.drawText(m.dateTimeText, width - 8f - dtP.measureText(m.dateTimeText), y + 21f, dtP)
            y += 52f

            if (m.gymBranchLabel.isNotBlank()) {
                c.drawText(m.gymBranchLabel, 8f, y - 4f, makePaint(boldFont, 16f, Color.BLACK))
                y += 24f
            }

            c.drawText(m.title, 8f, y, makePaint(boldFont, 22f, Color.BLACK))
            y += 25f
            c.drawText("${m.roleLabel}: ${m.whoText}", 8f, y, makePaint(boldFont, 17f, Color.BLACK))
            y += 22f
            c.drawText(m.demogLine, 8f, y, makePaint(regularFont, 16f, Color.BLACK))
            y += 14f

            drawDivider(c, y, width)
            y += 16f

            if (m.isFullBia && m.bodyScore != null) {
                val boxTop = y
                val boxBot = y + 58f
                c.drawRoundRect(
                    RectF(8f, boxTop, width - 8f, boxBot),
                    8f,
                    8f,
                    crispStrokePaint(2f),
                )
                c.drawText(
                    if (m.isEn) "BODY SCORE" else "คะแนนร่างกาย",
                    18f,
                    boxTop + 26f,
                    makePaint(boldFont, 17f, Color.BLACK),
                )
                c.drawText(
                    if (m.isEn) "out of 100" else "เต็ม 100 คะแนน",
                    18f,
                    boxTop + 46f,
                    makePaint(regularFont, 15f, Color.BLACK),
                )
                val scoreP = makePaint(numBold, 38f, Color.BLACK)
                val scoreStr = "${m.bodyScore}"
                c.drawText(scoreStr, width - 18f - scoreP.measureText(scoreStr), boxTop + 43f, scoreP)
                y = boxBot + 18f
            } else {
                c.drawText(
                    if (m.isEn) "MODE: WEIGHT + BMI ONLY" else "โหมด: ชั่งน้ำหนัก + BMI",
                    8f,
                    y + 14f,
                    makePaint(boldFont, 17f, Color.BLACK),
                )
                y += 28f
            }

            val pillW = 84f
            val pillX = width - 8f - pillW
            val valRightX = pillX - 8f
            val valP = makePaint(numBold, 20f, Color.BLACK)
            m.rows.forEachIndexed { idx, row ->
                if (idx > 0) drawDashedLine(c, y - 9f, width)
                val valW = valP.measureText(row.valueText)
                val maxLabelW = (valRightX - valW - 14f).coerceAtLeast(100f)
                c.drawText(row.label, 8f, y + 18f, fitThermalPaint(row.label, maxLabelW, boldFont, 16.5f, 14f))
                c.drawText(row.valueText, valRightX - valW, y + 19f, valP)
                drawThermalPill(c, pillX, y + 1f, pillW, row.status, m.isEn)
                row.prevDeltaText?.let { delta ->
                    c.drawText(delta, 8f, y + 38f, makePaint(regularFont, 14.5f, Color.BLACK))
                    y += 54f
                } ?: run {
                    y += 40f
                }
            }

            drawDivider(c, y - 2f, width)
            y += 14f

            val halfW = (width - 22f) / 2f
            m.keyTiles.chunked(2).forEach { pair ->
                pair.forEachIndexed { col, tile ->
                    val left = 8f + col * (halfW + 6f)
                    c.drawRoundRect(
                        RectF(left, y, left + halfW, y + 52f),
                        6f,
                        6f,
                        crispStrokePaint(2f),
                    )
                    c.drawText(tile.label, left + 10f, y + 20f, makePaint(boldFont, 15f, Color.BLACK))
                    c.drawText(tile.valueText, left + 10f, y + 43f, makePaint(numBold, 18f, Color.BLACK))
                }
                y += 60f
            }

            // Optional Advanced Segmental L/R Lines
            if (m.advancedLines.isNotEmpty()) {
                m.advancedLines.forEach { line ->
                    c.drawText(line, 8f, y + 16f, makePaint(regularFont, 15f, Color.BLACK))
                    y += 22f
                }
                y += 6f
            }

            val guidTop = y
            var gy = guidTop + 22f
            val tipP = makePaint(regularFont, 15f, Color.BLACK)
            val tipLines = m.guidanceTip?.let { countWrappedLines(it, width - 32f, tipP, 2) } ?: 0
            val deskY = gy + 20f + tipLines * 20f + 4f
            val guidBot = deskY + 14f
            c.drawRoundRect(
                RectF(8f, guidTop, width - 8f, guidBot),
                6f,
                6f,
                crispStrokePaint(2f),
            )
            c.drawText(m.guidanceHeadline, 16f, gy, fitThermalPaint(m.guidanceHeadline, width - 32f, boldFont, 17f, 14.5f))
            gy += 22f
            m.guidanceTip?.let { tip ->
                drawWrapped(c, tip, 16f, gy, width - 32f, tipP, 20f, 2)
            }
            c.drawText(m.deskCue, 16f, deskY, fitThermalPaint(m.deskCue, width - 32f, boldFont, 14.5f, 13f))
            y = guidBot + 14f

            val stTop = y
            val stBot = stTop + 56f
            c.drawRoundRect(
                RectF(8f, stTop, width - 8f, stBot),
                6f,
                6f,
                crispStrokePaint(2f).apply {
                    pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
                },
            )
            c.drawText(m.storageNoticeTitle, 16f, stTop + 23f, fitThermalPaint(m.storageNoticeTitle, width - 32f, boldFont, 16f, 14f))
            c.drawText(m.storageNoticeSub, 16f, stTop + 44f, fitThermalPaint(m.storageNoticeSub, width - 32f, regularFont, 14.5f, 13f))
            y = stBot + 18f

            c.drawText(m.nextRescanText, 8f, y + 15f, makePaint(boldFont, 16f, Color.BLACK))
            y += 26f
            drawThermalLegend(c, 8f, y + 12f, m.isEn)
            y += 24f
            y = drawWrapped(c, m.disclaimerText, 8f, y + 12f, width - 16f, makePaint(regularFont, 14.5f, Color.BLACK), 19f, 2) + 8f
            if (m.hardwareFooterText.isNotBlank()) {
                c.drawText(
                    m.hardwareFooterText,
                    8f,
                    y + 10f,
                    fitThermalPaint(m.hardwareFooterText, width - 16f, boldFont, 14.5f, 12.5f),
                )
                y += 22f
            } else {
                y += 6f
            }

            val finalHeight = y.toInt().coerceIn(220, MAX_BITMAP_HEIGHT_PX)
            return bitmapToMonochromeRows(bitmap, finalHeight)
        } finally {
            bitmap.recycle()
        }
    }

    private fun monochromeRowsToBitmap(rows: List<ByteArray>, width: Int): Bitmap {
        val height = rows.size.coerceAtLeast(1)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width)
        for (y in rows.indices) {
            val row = rows[y]
            for (byteIdx in row.indices) {
                val b = row[byteIdx].toInt() and 0xFF
                val baseX = byteIdx * 8
                for (bit in 0 until 8) {
                    val x = baseX + bit
                    if (x < width) {
                        val isInk = (b and (1 shl (7 - bit))) != 0
                        pixels[x] = if (isInk) Color.BLACK else Color.WHITE
                    }
                }
            }
            out.setPixels(pixels, 0, width, 0, y, width, 1)
        }
        return out
    }

    private fun drawThermalPill(c: Canvas, x: Float, y: Float, pillW: Float, status: ReportStatus, isEn: Boolean) {
        val h = 24f
        val rect = RectF(x, y, x + pillW, y + h)
        val fgColor = if (status == ReportStatus.HIGH) Color.WHITE else Color.BLACK
        when (status) {
            ReportStatus.HIGH -> c.drawRoundRect(rect, 12f, 12f, solidFillPaint(Color.BLACK))
            ReportStatus.LOW -> c.drawRoundRect(
                rect,
                12f,
                12f,
                crispStrokePaint(2f).apply { pathEffect = DashPathEffect(floatArrayOf(5f, 3f), 0f) },
            )
            else -> c.drawRoundRect(rect, 12f, 12f, crispStrokePaint(2f))
        }
        val txt = status.labelText(isEn)
        val p = makePaint(boldFont, 14f, fgColor)
        if (status == ReportStatus.NA) {
            c.drawText(txt, x + (pillW - p.measureText(txt)) / 2f, y + 17f, p)
        } else {
            val iconSize = 13f
            val gap = 4f
            val totalW = iconSize + gap + p.measureText(txt)
            val startX = x + (pillW - totalW) / 2f
            drawThermalStatusIcon(c, status, startX + iconSize / 2f, y + h / 2f, iconSize, fgColor)
            c.drawText(txt, startX + iconSize + gap, y + 17f, p)
        }
    }

    private fun drawThermalLegend(c: Canvas, startX: Float, baseY: Float, isEn: Boolean) {
        val p = makePaint(regularFont, 14f, Color.BLACK)
        val entries = listOf(
            ReportStatus.OK to (if (isEn) "Normal" else "ปกติ"),
            ReportStatus.HIGH to (if (isEn) "High" else "สูงกว่าเกณฑ์"),
            ReportStatus.LOW to (if (isEn) "Low" else "ต่ำกว่าเกณฑ์"),
        )
        var x = startX
        val iconSize = 13f
        val cy = baseY - 5f
        entries.forEach { (st, lbl) ->
            drawThermalStatusIcon(c, st, x + iconSize / 2f, cy, iconSize, Color.BLACK)
            x += iconSize + 4f
            c.drawText(lbl, x, baseY, p)
            x += p.measureText(lbl) + 14f
        }
    }

    /** Crisp 1-bit Material Rounded Checkmark + triangles for 203-DPI thermal printers. */
    private fun drawThermalStatusIcon(c: Canvas, status: ReportStatus, cx: Float, cy: Float, size: Float, colorInt: Int) {
        c.save()
        c.translate(cx - size / 2f, cy - size / 2f)
        val sc = size / 24f
        c.scale(sc, sc)
        when (status) {
            ReportStatus.OK -> {
                val p = Path().apply {
                    moveTo(3.5f, 12.8f)
                    lineTo(9.2f, 18.5f)
                    lineTo(20.6f, 6.0f)
                }
                c.drawPath(
                    p,
                    Paint(0).apply {
                        color = colorInt
                        style = Paint.Style.STROKE
                        strokeWidth = 3.8f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    },
                )
            }
            ReportStatus.HIGH -> {
                val tri = Path().apply {
                    moveTo(12f, 5f)
                    lineTo(20f, 18.5f)
                    lineTo(4f, 18.5f)
                    close()
                }
                c.drawPath(tri, solidFillPaint(colorInt))
            }
            ReportStatus.LOW -> {
                val tri = Path().apply {
                    moveTo(4f, 6f)
                    lineTo(20f, 6f)
                    lineTo(12f, 19.5f)
                    close()
                }
                c.drawPath(tri, solidFillPaint(colorInt))
            }
            ReportStatus.NA -> {
                c.drawLine(6f, 12f, 18f, 12f, crispStrokePaint(3f, colorInt))
            }
        }
        c.restore()
    }

    private fun countWrappedLines(text: String, maxW: Float, p: Paint, maxLines: Int): Int {
        var rem = text
        var lines = 0
        while (rem.isNotEmpty() && lines < maxLines) {
            val cnt = p.breakText(rem, true, maxW, null).coerceAtLeast(1)
            val slice = if (cnt < rem.length && lines + 1 < maxLines) {
                val sp = rem.lastIndexOf(' ', cnt)
                if (sp > cnt / 2) rem.substring(0, sp) else rem.substring(0, cnt)
            } else {
                rem.substring(0, cnt)
            }
            lines++
            rem = rem.substring(slice.length).trimStart()
        }
        return lines.coerceAtLeast(1)
    }

    private fun fitThermalPaint(text: String, maxW: Float, tf: Typeface, startSize: Float, minSize: Float): Paint {
        var sz = startSize
        val p = makePaint(tf, sz, Color.BLACK)
        while (sz > minSize && p.measureText(text) > maxW) {
            sz -= 0.5f
            p.textSize = sz
        }
        return p
    }

    private fun solidFillPaint(colorInt: Int): Paint = Paint(0).apply {
        color = colorInt
        style = Paint.Style.FILL
    }

    private fun crispStrokePaint(widthPx: Float, colorInt: Int = Color.BLACK): Paint = Paint(0).apply {
        color = colorInt
        style = Paint.Style.STROKE
        strokeWidth = widthPx
    }

    private fun drawDivider(c: Canvas, y: Float, width: Int) {
        c.drawLine(8f, y, width - 8f, y, Paint(0).apply { color = Color.BLACK; strokeWidth = 2f })
    }

    private fun drawDashedLine(c: Canvas, y: Float, width: Int) {
        c.drawLine(
            8f,
            y,
            width - 8f,
            y,
            Paint(0).apply {
                color = Color.BLACK; strokeWidth = 1.5f; pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            },
        )
    }

    private fun drawWrapped(
        c: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxW: Float,
        p: Paint,
        lineH: Float,
        maxLines: Int,
    ): Float = A4PdfDraw.drawWrappedText(c, text, x, startY, maxW, p, lineH, maxLines)

    /**
     * Grid-fitted monochrome text paint: disabling anti-aliasing & subpixel positioning with
     * `HINTING_ON` prevents grey AA halos from bloating into jagged blobs on 203-DPI 1-bit heads.
     */
    private fun makePaint(tf: Typeface, size: Float, colorInt: Int): Paint = Paint(0).apply {
        typeface = tf
        textSize = size
        color = colorInt
        hinting = Paint.HINTING_ON
        isSubpixelText = false
        isDither = false
        isFilterBitmap = false
    }

    private fun bitmapToMonochromeRows(bitmap: Bitmap, height: Int): List<ByteArray> {
        val width = EscPosBandEncoder.WIDTH_PX
        val pixels = IntArray(width)
        val rows = ArrayList<ByteArray>(height)
        for (y in 0 until height) {
            bitmap.getPixels(pixels, 0, width, 0, y, width, 1)
            val row = ByteArray(EscPosBandEncoder.BYTES_PER_ROW)
            for (byteIdx in 0 until EscPosBandEncoder.BYTES_PER_ROW) {
                var b = 0
                val baseX = byteIdx * 8
                for (bit in 0 until 8) {
                    val argb = pixels[baseX + bit]
                    val r = (argb shr 16) and 0xFF
                    val g = (argb shr 8) and 0xFF
                    val bl = argb and 0xFF
                    val luma = (r * 30 + g * 59 + bl * 11) / 100
                    if (luma < 128) {
                        b = b or (1 shl (7 - bit))
                    }
                }
                row[byteIdx] = b.toByte()
            }
            rows.add(row)
        }
        return rows
    }

    private companion object {
        const val MAX_BITMAP_HEIGHT_PX = 1600
    }
}
