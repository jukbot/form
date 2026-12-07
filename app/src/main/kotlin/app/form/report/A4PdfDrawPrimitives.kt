package app.form.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import app.form.R

internal class A4PdfFonts(context: Context) {
    private val appContext = context.applicationContext

    val thaiRegular: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_regular) ?: Typeface.SANS_SERIF
    }

    val thaiMedium: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_medium) ?: thaiRegular
    }

    val thaiSemiBold: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_semibold) ?: thaiBold
    }

    val thaiBold: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.ibm_plex_sans_thai_bold) ?: Typeface.DEFAULT_BOLD
    }

    val numBold: Typeface by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ResourcesCompat.getFont(appContext, R.font.space_grotesk_bold) ?: thaiBold
    }
}

internal class A4PdfPalette(val isBw: Boolean) {
    val pageBg: Int = Color.WHITE
    val ink: Int = if (isBw) Color.rgb(0x11, 0x11, 0x11) else Color.rgb(0x1F, 0x1D, 0x17)
    val inkMuted: Int = if (isBw) Color.rgb(0x33, 0x33, 0x33) else Color.rgb(0x3A, 0x37, 0x2C)
    val yellow: Int = if (isBw) Color.rgb(0xDC, 0xDC, 0xDC) else Color.rgb(0xFF, 0xD4, 0x3B)
    val yellowSoft: Int = if (isBw) Color.rgb(0xEA, 0xEA, 0xEA) else Color.rgb(0xFF, 0xF0, 0xA6)
    val yellowSilhouette: Int = if (isBw) Color.rgb(0xE4, 0xE4, 0xE4) else Color.rgb(0xFF, 0xE9, 0x8A)
    val creamBg: Int = if (isBw) Color.rgb(0xF3, 0xF3, 0xF3) else Color.rgb(0xFF, 0xF7, 0xD1)
    val okFill: Int = if (isBw) Color.WHITE else Color.rgb(0xE8, 0xF5, 0xE9)
    val okStroke: Int = if (isBw) ink else Color.rgb(0x1B, 0x7A, 0x3D)
    val okText: Int = if (isBw) ink else Color.rgb(0x14, 0x5A, 0x2D)
}

internal object A4PdfDraw {
    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842
    const val DESIGN_W = 794f
    const val DESIGN_H = 1123f
    const val PAD_X = 44f
    const val RIGHT = DESIGN_W - PAD_X
    const val CONTENT_W = RIGHT - PAD_X

    fun drawBrandMark(
        c: Canvas,
        x: Float,
        y: Float,
        sq: Float,
        r: Float,
        textSize: Float,
        gymBranchLabel: String,
        subSize: Float,
        pal: A4PdfPalette,
        fonts: A4PdfFonts,
    ) {
        drawRoundedRect(c, x, y, x + sq, y + sq, r, pal.yellow, pal.ink, 2f)
        val p = paint(fonts.numBold, textSize, pal.ink).apply { letterSpacing = 0.08f }
        val baseY = y + sq - 2f
        c.drawText("FORM", x + sq + 10f, baseY, p)
        if (gymBranchLabel.isNotBlank()) {
            val subX = x + sq + 10f + p.measureText("FORM") + 10f
            val subP = paint(fonts.thaiMedium, subSize, pal.ink)
            c.drawText("· $gymBranchLabel", subX, baseY - 1f, subP)
        }
    }

    fun drawSectionHeading(
        c: Canvas,
        x: Float,
        y: Float,
        iconKey: String,
        title: String,
        pal: A4PdfPalette,
        fonts: A4PdfFonts,
        rightNote: String? = null,
    ) {
        drawRoundedRect(c, x, y, x + 26f, y + 26f, 8f, pal.yellow, null, 0f)
        drawSmallIcon(c, iconKey, x + 5f, y + 5f, 16f, pal.ink)
        c.drawText(title, x + 34f, y + 19f, paint(fonts.thaiBold, 17.5f, pal.ink))
        rightNote?.let { note ->
            val np = paint(fonts.thaiMedium, 11.8f, pal.inkMuted)
            c.drawText(note, RIGHT - np.measureText(note), y + 18f, np)
        }
    }

    fun drawRangeLegend(c: Canvas, rightX: Float, topY: Float, isEn: Boolean, pal: A4PdfPalette, fonts: A4PdfFonts) {
        val lblP = paint(fonts.thaiRegular, 12.5f, pal.ink)
        val items = listOf(
            "lo" to (if (isEn) "Low" else "ต่ำ"),
            "ok" to (if (isEn) "Normal" else "ปกติ"),
            "hi" to (if (isEn) "High" else "สูง"),
        )
        val swW = 22f
        val swH = 12f
        val gap = 14f
        var totalW = 0f
        items.forEachIndexed { idx, (_, lbl) ->
            totalW += swW + 6f + lblP.measureText(lbl)
            if (idx > 0) totalW += gap
        }
        var x = rightX - totalW
        items.forEach { (kind, lbl) ->
            val rect = RectF(x, topY, x + swW, topY + swH)
            c.save()
            c.clipRect(rect)
            when (kind) {
                "lo" -> drawDotPattern(c, rect.left, rect.top, rect.right, rect.bottom, pal.ink)
                "ok" -> c.drawRect(rect, Paint().apply { color = pal.yellowSoft })
                "hi" -> drawHatchPattern(c, rect.left, rect.top, rect.right, rect.bottom, pal.ink)
            }
            c.restore()
            c.drawRect(rect, strokePaint(pal.ink, 1f))
            c.drawText(lbl, x + swW + 6f, topY + 10.5f, lblP)
            x += swW + 6f + lblP.measureText(lbl) + gap
        }
    }

    fun drawThreeZoneBar(
        c: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        lowX: Float,
        highX: Float,
        pal: A4PdfPalette,
    ) {
        val rect = RectF(left, top, right, bottom)
        val clipPath = Path().apply { addRoundRect(rect, 4f, 4f, Path.Direction.CW) }
        c.save()
        c.clipPath(clipPath)
        c.drawRect(rect, Paint().apply { color = pal.pageBg })
        if (lowX > left + 1f) {
            c.save()
            c.clipRect(left, top, lowX, bottom)
            drawDotPattern(c, left, top, lowX, bottom, pal.ink)
            c.restore()
        }
        c.drawRect(lowX, top, highX, bottom, Paint().apply { color = pal.yellowSoft })
        if (right > highX + 1f) {
            c.save()
            c.clipRect(highX, top, right, bottom)
            drawHatchPattern(c, highX, top, right, bottom, pal.ink)
            c.restore()
        }
        if (lowX > left + 1f) c.drawLine(lowX, top, lowX, bottom, strokePaint(pal.ink, 1.5f))
        if (highX < right - 1f) c.drawLine(highX, top, highX, bottom, strokePaint(pal.ink, 1.5f))
        c.restore()
        c.drawRoundRect(rect, 4f, 4f, strokePaint(pal.ink, 1.5f))
    }

    private fun drawDotPattern(c: Canvas, left: Float, top: Float, right: Float, bottom: Float, colorInt: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt; style = Paint.Style.FILL }
        var x = left + 3f
        while (x < right - 0.5f) {
            var y = top + 3f
            while (y < bottom - 0.5f) {
                c.drawCircle(x, y, 1.05f, p)
                y += 6f
            }
            x += 6f
        }
    }

    private fun drawHatchPattern(c: Canvas, left: Float, top: Float, right: Float, bottom: Float, colorInt: Int) {
        val p = strokePaint(colorInt, 1.15f)
        val h = bottom - top
        var x = left - h
        while (x < right + h) {
            c.drawLine(x, top, x + h, bottom, p)
            x += 6.2f
        }
    }

    fun drawCompTable(
        c: Canvas,
        left: Float,
        top: Float,
        width: Float,
        rows: List<A4CompRow>,
        isEn: Boolean,
        pal: A4PdfPalette,
        fonts: A4PdfFonts,
    ) {
        val thP = paint(fonts.thaiBold, 12f, pal.ink)
        val valX = left + width * 0.61f
        val rngX = left + width * 0.86f
        val stCx = left + width - 17f

        c.drawText(if (isEn) "Item" else "รายการ", left + 4f, top + 14f, thP)
        val vLbl = if (isEn) "Value" else "ค่า"
        val rLbl = if (isEn) "Normal" else "ปกติ"
        val sLbl = if (isEn) "Result" else "ผล"
        c.drawText(vLbl, valX - thP.measureText(vLbl), top + 14f, thP)
        c.drawText(rLbl, rngX - thP.measureText(rLbl), top + 14f, thP)
        c.drawText(sLbl, stCx - thP.measureText(sLbl) / 2f, top + 14f, thP)
        c.drawLine(left, top + 20f, left + width, top + 20f, strokePaint(pal.ink, 1.5f))

        val pitch = 24.5f
        val numP = paint(fonts.numBold, 12.8f, pal.ink)
        val rngP = paint(fonts.thaiRegular, 11.8f, pal.ink)
        rows.forEachIndexed { idx, row ->
            val ry = top + 22f + idx * pitch
            val valW = numP.measureText(row.valueText)
            val maxLblW = (valX - valW - 8f) - (left + 4f)
            drawTextAutoFit(c, row.label, left + 4f, ry + 16f, maxLblW.coerceAtLeast(100f), fonts.thaiRegular, 12.4f, 10.0f, pal.ink)
            c.drawText(row.valueText, valX - valW, ry + 16f, numP)
            c.drawText(row.rangeText, rngX - rngP.measureText(row.rangeText), ry + 16f, rngP)
            drawCompactBadge(c, stCx - 17f, ry + 3f, row.status, pal)
            c.drawLine(left, ry + pitch - 2f, left + width, ry + pitch - 2f, strokePaint(pal.ink, 1f))
        }
    }

    fun drawSegmentalPanel(
        c: Canvas,
        left: Float,
        top: Float,
        width: Float,
        iconKey: String,
        title: String,
        segments: List<A4SegmentItem>,
        pal: A4PdfPalette,
        fonts: A4PdfFonts,
    ) {
        drawSmallIcon(c, iconKey, left, top + 1f, 17f, pal.ink)
        c.drawText(title, left + 22f, top + 14f, paint(fonts.thaiBold, 14.2f, pal.ink))

        val boxTop = top + 22f
        val boxH = 232f
        drawRoundedRect(c, left, boxTop, left + width, boxTop + boxH, 16f, pal.creamBg, null, 0f)

        val figScale = 0.9f
        val figLeft = left + (width - 120f * figScale) / 2f
        val figTop = boxTop + 8f
        drawPrototypeSilhouette(c, figLeft, figTop, figScale, pal)

        val cardW = 96f
        val cardH = 62f
        val positions = listOf(
            (left + 8f) to (boxTop + 22f),
            (left + width - cardW - 8f) to (boxTop + 22f),
            (left + (width - cardW) / 2f) to (boxTop + 88f),
            (left + 8f) to (boxTop + 158f),
            (left + width - cardW - 8f) to (boxTop + 158f),
        )
        segments.take(5).forEachIndexed { idx, seg ->
            val (bx, by) = positions[idx]
            drawRoundedRect(c, bx, by, bx + cardW, by + cardH, 12f, pal.pageBg, pal.ink, 1.5f)
            c.drawText(seg.label, bx + 8f, by + 17f, paint(fonts.thaiRegular, 12f, pal.ink))
            c.drawText(seg.kgText, bx + 8f, by + 37f, paint(fonts.numBold, 16f, pal.ink))
            val iconColor = if (seg.status == ReportStatus.OK) pal.okStroke else pal.ink
            val pctColor = if (seg.status == ReportStatus.OK) pal.okText else pal.ink
            drawStatusIcon(c, seg.status, bx + 14.5f, by + 49.5f, 12.5f, iconColor)
            c.drawText(seg.pctNumberText, bx + 24f, by + 54f, paint(fonts.thaiSemiBold, 12f, pctColor))
        }
    }

    private fun drawPrototypeSilhouette(c: Canvas, x: Float, y: Float, scale: Float, pal: A4PdfPalette) {
        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.yellowSilhouette; style = Paint.Style.FILL }
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.ink
            style = Paint.Style.STROKE
            strokeWidth = 2f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        c.save()
        c.translate(x, y)
        c.scale(scale, scale)

        c.drawCircle(60f, 22f, 17f, fillP)
        c.drawCircle(60f, 22f, 17f, strokeP)

        val leftArm = Path().apply {
            moveTo(38f, 50f); lineTo(16f, 118f); lineTo(26f, 121f); lineTo(44f, 65f)
        }
        val rightArm = Path().apply {
            moveTo(82f, 50f); lineTo(104f, 118f); lineTo(94f, 121f); lineTo(76f, 65f)
        }
        c.drawPath(leftArm, fillP); c.drawPath(leftArm, strokeP)
        c.drawPath(rightArm, fillP); c.drawPath(rightArm, strokeP)

        val legs = Path().apply {
            moveTo(40f, 116f); lineTo(80f, 116f); lineTo(76f, 232f); lineTo(64f, 232f)
            lineTo(60f, 152f); lineTo(56f, 232f); lineTo(44f, 232f); close()
        }
        c.drawPath(legs, fillP); c.drawPath(legs, strokeP)

        val torso = Path().apply {
            moveTo(38f, 46f); lineTo(82f, 46f); lineTo(88f, 116f); lineTo(32f, 116f); close()
        }
        c.drawPath(torso, fillP); c.drawPath(torso, strokeP)

        c.restore()
    }

    fun measureStatusPillWidth(status: ReportStatus, isEn: Boolean, fonts: A4PdfFonts): Float {
        if (status == ReportStatus.NA) return 54f
        val txt = status.labelText(isEn)
        val p = paint(fonts.thaiBold, 13f, Color.BLACK)
        return (13f + 4.5f + p.measureText(txt) + 20f).coerceAtLeast(62f)
    }

    fun drawStatusPill(c: Canvas, x: Float, y: Float, status: ReportStatus, isEn: Boolean, pal: A4PdfPalette, fonts: A4PdfFonts) {
        val txt = status.labelText(isEn)
        val textColor = when (status) {
            ReportStatus.HIGH -> pal.pageBg
            ReportStatus.OK -> pal.okText
            else -> pal.ink
        }
        val iconColor = when (status) {
            ReportStatus.HIGH -> pal.pageBg
            ReportStatus.OK -> pal.okStroke
            else -> pal.ink
        }
        val p = paint(fonts.thaiBold, 13f, textColor)
        val w = measureStatusPillWidth(status, isEn, fonts)
        val h = 23f
        val r = RectF(x, y, x + w, y + h)
        when (status) {
            ReportStatus.HIGH -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.ink })
            }
            ReportStatus.LOW -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.pageBg })
                c.drawRoundRect(
                    r,
                    h / 2f,
                    h / 2f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = pal.ink; style = Paint.Style.STROKE; strokeWidth = 1.5f
                        pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
                    },
                )
            }
            ReportStatus.OK -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.okFill })
                c.drawRoundRect(r, h / 2f, h / 2f, strokePaint(pal.okStroke, 1.5f))
            }
            ReportStatus.NA -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.pageBg })
                c.drawRoundRect(r, h / 2f, h / 2f, strokePaint(pal.ink, 1.5f))
            }
        }
        if (status == ReportStatus.NA) {
            c.drawText(txt, x + (w - p.measureText(txt)) / 2f, y + 16f, p)
        } else {
            val iconSize = 13f
            val gap = 4.5f
            val contentW = iconSize + gap + p.measureText(txt)
            val startX = x + (w - contentW) / 2f
            drawStatusIcon(c, status, startX + iconSize / 2f, y + h / 2f, iconSize, iconColor)
            c.drawText(txt, startX + iconSize + gap, y + 16f, p)
        }
    }

    fun drawCompactBadge(c: Canvas, x: Float, y: Float, status: ReportStatus, pal: A4PdfPalette) {
        val w = 34f
        val h = 18.5f
        val r = RectF(x, y, x + w, y + h)
        when (status) {
            ReportStatus.HIGH -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.ink })
                drawStatusIcon(c, status, x + w / 2f, y + h / 2f, 12.5f, pal.pageBg)
            }
            ReportStatus.LOW -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.pageBg })
                c.drawRoundRect(
                    r,
                    h / 2f,
                    h / 2f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = pal.ink; style = Paint.Style.STROKE; strokeWidth = 1.25f
                        pathEffect = DashPathEffect(floatArrayOf(3.5f, 2.5f), 0f)
                    },
                )
                drawStatusIcon(c, status, x + w / 2f, y + h / 2f, 12.5f, pal.ink)
            }
            ReportStatus.OK -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.okFill })
                c.drawRoundRect(r, h / 2f, h / 2f, strokePaint(pal.okStroke, 1.3f))
                drawStatusIcon(c, status, x + w / 2f, y + h / 2f, 14f, pal.okStroke)
            }
            ReportStatus.NA -> {
                c.drawRoundRect(r, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.pageBg })
                c.drawRoundRect(r, h / 2f, h / 2f, strokePaint(pal.ink, 1.2f))
                drawStatusIcon(c, status, x + w / 2f, y + h / 2f, 12f, pal.ink)
            }
        }
    }

    private fun drawStatusIcon(c: Canvas, status: ReportStatus, cx: Float, cy: Float, size: Float, colorInt: Int) {
        c.save()
        c.translate(cx - size / 2f, cy - size / 2f)
        val sc = size / 24f
        c.scale(sc, sc)
        when (status) {
            ReportStatus.OK -> {
                val p = Path().apply {
                    moveTo(3.8f, 12.8f)
                    lineTo(9.3f, 18.2f)
                    lineTo(20.4f, 6.2f)
                }
                c.drawPath(
                    p,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorInt
                        style = Paint.Style.STROKE
                        strokeWidth = 3.3f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    },
                )
            }
            ReportStatus.HIGH -> {
                val tri = Path().apply {
                    moveTo(12f, 5.2f)
                    lineTo(19.6f, 18.2f)
                    lineTo(4.4f, 18.2f)
                    close()
                }
                c.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt; style = Paint.Style.FILL })
            }
            ReportStatus.LOW -> {
                val tri = Path().apply {
                    moveTo(4.4f, 6.2f)
                    lineTo(19.6f, 6.2f)
                    lineTo(12f, 19.2f)
                    close()
                }
                c.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt; style = Paint.Style.FILL })
            }
            ReportStatus.NA -> {
                c.drawLine(
                    6f,
                    12f,
                    18f,
                    12f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorInt
                        style = Paint.Style.STROKE
                        strokeWidth = 2.6f
                        strokeCap = Paint.Cap.ROUND
                    },
                )
            }
        }
        c.restore()
    }

    fun drawBalanceRightAligned(
        c: Canvas,
        rightX: Float,
        baseY: Float,
        isEn: Boolean,
        armBalanced: Boolean,
        legBalanced: Boolean,
        p: Paint,
        pal: A4PdfPalette,
    ): Float {
        val armLbl = if (isEn) "Arms" else "แขน"
        val legLbl = if (isEn) "Legs" else "ขา"
        val iconW = 13f
        val iconGap = 3.5f
        val pairGap = 9f
        val totalW = p.measureText(armLbl) + iconGap + iconW + pairGap + p.measureText(legLbl) + iconGap + iconW
        var x = rightX - totalW
        val iconCy = baseY - 4.2f

        c.drawText(armLbl, x, baseY, p)
        x += p.measureText(armLbl) + iconGap
        if (armBalanced) {
            drawStatusIcon(c, ReportStatus.OK, x + iconW / 2f, iconCy, iconW, pal.okStroke)
        } else {
            c.drawText("!", x + 3f, baseY, p)
        }
        x += iconW + pairGap

        c.drawText(legLbl, x, baseY, p)
        x += p.measureText(legLbl) + iconGap
        if (legBalanced) {
            drawStatusIcon(c, ReportStatus.OK, x + iconW / 2f, iconCy, iconW, pal.okStroke)
        } else {
            c.drawText("!", x + 3f, baseY, p)
        }
        return totalW
    }

    fun drawSolidShapeMarker(c: Canvas, shape: ReportMarkerShape, x: Float, y: Float, fillP: Paint) {
        when (shape) {
            ReportMarkerShape.SQUARE -> c.drawRect(x - 4f, y - 4f, x + 4f, y + 4f, fillP)
            ReportMarkerShape.TRIANGLE -> {
                val p = Path().apply {
                    moveTo(x, y - 5.5f)
                    lineTo(x + 5.5f, y + 4f)
                    lineTo(x - 5.5f, y + 4f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            ReportMarkerShape.CIRCLE -> c.drawCircle(x, y, 4.5f, fillP)
        }
    }

    fun dashForShape(shape: ReportMarkerShape): DashPathEffect? = when (shape) {
        ReportMarkerShape.SQUARE -> DashPathEffect(floatArrayOf(6f, 4f), 0f)
        ReportMarkerShape.TRIANGLE -> DashPathEffect(floatArrayOf(1.5f, 4f), 0f)
        ReportMarkerShape.CIRCLE -> null
    }

    fun drawSmallIcon(c: Canvas, key: String, x: Float, y: Float, size: Float, colorInt: Int) {
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            style = Paint.Style.STROKE
            strokeWidth = 1.7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt; style = Paint.Style.FILL }
        c.save()
        c.translate(x, y)
        val sc = size / 24f
        c.scale(sc, sc)
        when (key) {
            "user" -> {
                c.drawCircle(12f, 12f, 9.5f, sp)
                c.drawCircle(12f, 9.2f, 3.2f, sp)
                c.drawArc(RectF(6.5f, 14.5f, 17.5f, 22f), 200f, 140f, false, sp)
            }
            "male" -> {
                c.drawCircle(10f, 14f, 5.5f, sp)
                c.drawLine(14f, 10f, 20f, 4f, sp)
                c.drawLine(15f, 4f, 20f, 4f, sp)
                c.drawLine(20f, 4f, 20f, 9f, sp)
            }
            "female" -> {
                c.drawCircle(12f, 9.5f, 5.5f, sp)
                c.drawLine(12f, 15f, 12f, 21.5f, sp)
                c.drawLine(8.5f, 18.5f, 15.5f, 18.5f, sp)
            }
            "calendar" -> {
                c.drawRoundRect(RectF(3f, 5f, 21f, 21f), 3f, 3f, sp)
                c.drawLine(3f, 10f, 21f, 10f, sp)
                c.drawLine(8f, 3f, 8f, 6.5f, sp)
                c.drawLine(16f, 3f, 16f, 6.5f, sp)
            }
            "cloud_off" -> {
                c.drawArc(RectF(5f, 7f, 17f, 18f), 190f, 160f, false, sp)
                c.drawLine(5f, 18f, 19f, 18f, sp)
                c.drawLine(3f, 4f, 21f, 21f, sp)
            }
            "qr" -> {
                c.drawRect(3f, 3f, 10f, 10f, sp)
                c.drawRect(14f, 3f, 21f, 10f, sp)
                c.drawRect(3f, 14f, 10f, 21f, sp)
                c.drawRect(14f, 14f, 17f, 17f, fp)
                c.drawRect(18f, 18f, 21f, 21f, fp)
            }
            "heart" -> {
                val p = Path().apply {
                    moveTo(12f, 20.5f)
                    cubicTo(4f, 15f, 2.5f, 10f, 5.5f, 6.5f)
                    cubicTo(8f, 3.8f, 11.2f, 5.5f, 12f, 7.8f)
                    cubicTo(12.8f, 5.5f, 16f, 3.8f, 18.5f, 6.5f)
                    cubicTo(21.5f, 10f, 20f, 15f, 12f, 20.5f)
                    close()
                }
                c.drawPath(p, sp)
            }
            "weight" -> {
                c.drawRoundRect(RectF(3f, 3f, 21f, 21f), 4f, 4f, sp)
                c.drawArc(RectF(7f, 6f, 17f, 14f), 195f, 150f, false, sp)
                c.drawLine(12f, 11f, 14.5f, 8f, sp)
            }
            "fat" -> {
                val p = Path().apply {
                    moveTo(12f, 3f)
                    cubicTo(17f, 10f, 19f, 13.5f, 19f, 16f)
                    cubicTo(19f, 19.8f, 15.8f, 21.5f, 12f, 21.5f)
                    cubicTo(8.2f, 21.5f, 5f, 19.8f, 5f, 16f)
                    cubicTo(5f, 13.5f, 7f, 10f, 12f, 3f)
                    close()
                }
                c.drawPath(p, sp)
            }
            "muscle" -> {
                c.drawLine(6f, 18f, 18f, 6f, sp)
                c.drawLine(4f, 14f, 10f, 20f, sp)
                c.drawLine(14f, 4f, 20f, 10f, sp)
                c.drawLine(2.5f, 16.5f, 7.5f, 21.5f, sp)
                c.drawLine(16.5f, 2.5f, 21.5f, 7.5f, sp)
            }
            "visceral" -> {
                val p = Path().apply {
                    moveTo(10f, 4f)
                    cubicTo(16f, 4f, 20f, 8f, 19f, 13.5f)
                    cubicTo(18f, 18.5f, 12f, 20.5f, 8f, 18.5f)
                    cubicTo(5.5f, 17f, 6f, 13f, 9f, 12.5f)
                }
                c.drawPath(p, sp)
            }
            "lightbulb" -> {
                c.drawCircle(12f, 9.5f, 5.5f, sp)
                c.drawLine(9.5f, 17.5f, 14.5f, 17.5f, sp)
                c.drawLine(10.2f, 20.5f, 13.8f, 20.5f, sp)
            }
            "ruler" -> {
                c.drawRoundRect(RectF(2.5f, 7.5f, 21.5f, 16.5f), 2f, 2f, sp)
                for (rx in listOf(7f, 11f, 15f, 19f)) c.drawLine(rx, 7.5f, rx, 11.5f, sp)
            }
            "chart" -> {
                val p = Path().apply {
                    moveTo(3f, 17f); lineTo(9f, 11f); lineTo(13.5f, 15f); lineTo(21f, 6.5f)
                }
                c.drawPath(p, sp)
            }
            "sports" -> {
                c.drawCircle(9.5f, 13.5f, 5.5f, sp)
                c.drawLine(13.5f, 9.5f, 21f, 9.5f, sp)
                c.drawLine(21f, 9.5f, 19f, 14f, sp)
                c.drawCircle(9.5f, 13.5f, 1.8f, fp)
            }
            "table" -> {
                c.drawRoundRect(RectF(3f, 4f, 21f, 20f), 2.5f, 2.5f, sp)
                c.drawLine(3f, 9.5f, 21f, 9.5f, sp)
                c.drawLine(10f, 9.5f, 10f, 20f, sp)
                c.drawLine(16f, 9.5f, 16f, 20f, sp)
            }
            "body" -> {
                c.drawCircle(12f, 5f, 2.2f, fp)
                c.drawLine(5f, 9.5f, 19f, 9.5f, sp)
                c.drawLine(12f, 9.5f, 12f, 15.5f, sp)
                c.drawLine(12f, 15.5f, 9f, 21f, sp)
                c.drawLine(12f, 15.5f, 15f, 21f, sp)
            }
            "flag" -> {
                c.drawLine(6f, 4f, 6f, 21f, sp)
                val p = Path().apply {
                    moveTo(6f, 4.5f); lineTo(19f, 4.5f); lineTo(16.5f, 9f); lineTo(19f, 13.5f); lineTo(6f, 13.5f)
                }
                c.drawPath(p, sp)
            }
            "monitoring" -> {
                c.drawLine(4f, 19f, 4f, 14f, sp)
                c.drawLine(9.5f, 19f, 9.5f, 11f, sp)
                c.drawLine(15f, 19f, 15f, 13f, sp)
                c.drawLine(20f, 19f, 20f, 7f, sp)
            }
            "grid" -> {
                c.drawRoundRect(RectF(3.5f, 3.5f, 10.5f, 10.5f), 2f, 2f, sp)
                c.drawRoundRect(RectF(13.5f, 3.5f, 20.5f, 10.5f), 2f, 2f, sp)
                c.drawRoundRect(RectF(3.5f, 13.5f, 10.5f, 20.5f), 2f, 2f, sp)
                c.drawRoundRect(RectF(13.5f, 13.5f, 20.5f, 20.5f), 2f, 2f, sp)
            }
            "bolt" -> {
                val p = Path().apply {
                    moveTo(13.5f, 3f); lineTo(6f, 13.5f); lineTo(12f, 13.5f); lineTo(10.5f, 21f); lineTo(18f, 10.5f); lineTo(12f, 10.5f); close()
                }
                c.drawPath(p, fp)
            }
        }
        c.restore()
    }

    // Phase II: Replace deterministic preview grid with real ZXing QR matrix once Cloudflare R2 share URLs are active.
    fun drawQrPreview(c: Canvas, x: Float, y: Float, size: Float, pal: A4PdfPalette) {
        c.drawRect(x, y, x + size, y + size, Paint().apply { color = Color.WHITE })
        val cell = size / 21f
        val fp = Paint().apply { color = pal.ink }
        fun finder(cx: Int, cy: Int) {
            c.drawRect(x + cx * cell, y + cy * cell, x + (cx + 7) * cell, y + (cy + 7) * cell, fp)
            c.drawRect(x + (cx + 1) * cell, y + (cy + 1) * cell, x + (cx + 6) * cell, y + (cy + 6) * cell, Paint().apply { color = Color.WHITE })
            c.drawRect(x + (cx + 2) * cell, y + (cy + 2) * cell, x + (cx + 5) * cell, y + (cy + 5) * cell, fp)
        }
        finder(0, 0); finder(14, 0); finder(0, 14)
        for (row in 8..19) {
            for (col in 8..19) {
                if ((row * 7 + col * 11) % 3 == 0) {
                    c.drawRect(x + col * cell, y + row * cell, x + (col + 1) * cell, y + (row + 1) * cell, fp)
                }
            }
        }
    }

    fun drawRoundedRect(
        c: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        fillColor: Int,
        borderColor: Int?,
        borderWidth: Float,
    ) {
        val r = RectF(left, top, right, bottom)
        c.drawRoundRect(r, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor; style = Paint.Style.FILL })
        if (borderColor != null && borderWidth > 0f) {
            c.drawRoundRect(r, radius, radius, strokePaint(borderColor, borderWidth))
        }
    }

    fun drawPrefixBoldWrapped(
        c: Canvas,
        boldPrefix: String,
        rest: String,
        x: Float,
        startY: Float,
        maxW: Float,
        boldP: Paint,
        regP: Paint,
        lineH: Float,
        maxLines: Int,
    ): Float {
        if (boldPrefix.isEmpty()) {
            return drawWrappedText(c, rest.trimStart(), x, startY, maxW, regP, lineH, maxLines)
        }
        val prefixW = boldP.measureText(boldPrefix)
        if (prefixW >= maxW * 0.85f) {
            return drawWrappedText(c, boldPrefix + rest, x, startY, maxW, regP, lineH, maxLines)
        }
        c.drawText(boldPrefix, x, startY, boldP)
        val firstRemW = maxW - prefixW
        if (rest.isEmpty()) return startY + lineH

        val cnt1 = regP.breakText(rest, true, firstRemW, null).coerceAtLeast(1)
        val line1 = if (cnt1 < rest.length && maxLines > 1) {
            val sp = rest.lastIndexOf(' ', cnt1)
            if (sp > cnt1 / 2) rest.substring(0, sp) else rest.substring(0, cnt1)
        } else if (cnt1 < rest.length) {
            rest.substring(0, (cnt1 - 1).coerceAtLeast(1)) + "…"
        } else {
            rest
        }
        c.drawText(line1, x + prefixW, startY, regP)
        val tail = rest.substring(line1.length).trimStart()
        return if (tail.isNotEmpty() && maxLines > 1) {
            drawWrappedText(c, tail, x, startY + lineH, maxW, regP, lineH, maxLines - 1)
        } else {
            startY + lineH
        }
    }

    fun countPrefixBoldWrappedLines(
        boldPrefix: String,
        rest: String,
        maxW: Float,
        boldP: Paint,
        regP: Paint,
        maxLines: Int,
    ): Int {
        if (maxLines <= 1) return 1
        val prefixW = boldP.measureText(boldPrefix)
        if (boldPrefix.isEmpty() || prefixW >= maxW * 0.85f) {
            val full = boldPrefix + rest
            val cnt = regP.breakText(full, true, maxW, null).coerceAtLeast(1)
            return if (cnt < full.length) 2 else 1
        }
        if (rest.isEmpty()) return 1
        val cnt1 = regP.breakText(rest, true, maxW - prefixW, null).coerceAtLeast(1)
        return if (cnt1 < rest.length) 2 else 1
    }

    fun drawCenteredBodyTypeCellText(
        c: Canvas,
        text: String,
        boxLeft: Float,
        boxTop: Float,
        boxW: Float,
        boxH: Float,
        tf: Typeface,
        colorInt: Int,
    ) {
        val innerW = boxW - 10f
        val lines = splitBodyTypeLines(text, innerW, paint(tf, 11.2f, colorInt))
        val p = fitMultilinePaint(lines, innerW, tf, 11.2f, 9.4f, colorInt)
        val fm = p.fontMetrics
        val centerOffset = -(fm.ascent + fm.descent) / 2f
        val cx = boxLeft + boxW / 2f
        val cy = boxTop + boxH / 2f
        if (lines.size == 1) {
            c.drawText(lines[0], cx - p.measureText(lines[0]) / 2f, cy + centerOffset, p)
        } else {
            val lineGap = (p.textSize * 1.24f).coerceIn(11.5f, 14.2f)
            val base1 = cy - lineGap / 2f + centerOffset
            val base2 = cy + lineGap / 2f + centerOffset
            c.drawText(lines[0], cx - p.measureText(lines[0]) / 2f, base1, p)
            c.drawText(lines[1], cx - p.measureText(lines[1]) / 2f, base2, p)
        }
    }

    private fun splitBodyTypeLines(text: String, maxW: Float, p: Paint): List<String> {
        if (p.measureText(text) <= maxW) return listOf(text)
        if (text == "ขาดการออกกำลังกาย") return listOf("ขาดการ", "ออกกำลังกาย")
        if (text == "มาตรฐานมีกล้าม") return listOf("มาตรฐาน", "มีกล้าม")
        if (text == "อ้วนกล้ามน้อย") return listOf("อ้วน", "กล้ามน้อย")
        val commaIdx = text.indexOf(',')
        if (commaIdx in 1 until text.lastIndex) {
            return listOf(text.substring(0, commaIdx + 1).trim(), text.substring(commaIdx + 1).trim())
        }
        val dashIdx = text.indexOf('-')
        if (dashIdx in 1 until text.lastIndex && !text.contains(' ')) {
            return listOf(text.substring(0, dashIdx + 1), text.substring(dashIdx + 1))
        }
        val spaceIdx = text.indexOf(' ')
        if (spaceIdx in 1 until text.lastIndex) {
            return listOf(text.substring(0, spaceIdx), text.substring(spaceIdx + 1).trim())
        }
        val splitAt = (text.length / 2).coerceAtLeast(1)
        return listOf(text.substring(0, splitAt), text.substring(splitAt))
    }

    private fun fitMultilinePaint(
        lines: List<String>,
        maxW: Float,
        tf: Typeface,
        startSize: Float,
        minSize: Float,
        colorInt: Int,
    ): Paint {
        var size = startSize
        val p = paint(tf, size, colorInt)
        while (size > minSize && lines.any { p.measureText(it) > maxW }) {
            size -= 0.4f
            p.textSize = size
        }
        return p
    }

    fun fitPaint(
        text: String,
        maxW: Float,
        tf: Typeface,
        startSize: Float,
        minSize: Float,
        colorInt: Int,
    ): Paint {
        var size = startSize
        val p = paint(tf, size, colorInt)
        while (size > minSize && p.measureText(text) > maxW) {
            size -= 0.4f
            p.textSize = size
        }
        return p
    }

    fun drawTextAutoFit(
        c: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxW: Float,
        tf: Typeface,
        startSize: Float,
        minSize: Float,
        colorInt: Int,
    ) {
        val p = fitPaint(text, maxW, tf, startSize, minSize, colorInt)
        c.drawText(text, x, y, p)
    }

    fun drawWrappedText(
        c: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxW: Float,
        p: Paint,
        lineH: Float,
        maxLines: Int,
    ): Float {
        var y = startY
        var remaining = text
        var linesDrawn = 0
        while (remaining.isNotEmpty() && linesDrawn < maxLines) {
            val count = p.breakText(remaining, true, maxW, null).coerceAtLeast(1)
            val slice = if (count < remaining.length && linesDrawn + 1 < maxLines) {
                val spaceIdx = remaining.lastIndexOf(' ', count)
                if (spaceIdx > count / 2) remaining.substring(0, spaceIdx) else remaining.substring(0, count)
            } else if (count < remaining.length) {
                remaining.substring(0, (count - 1).coerceAtLeast(1)) + "…"
            } else {
                remaining
            }
            c.drawText(slice, x, y, p)
            y += lineH
            linesDrawn++
            remaining = remaining.substring(slice.length).trimStart()
        }
        return y
    }

    fun hasThai(text: String): Boolean = text.any { it in '\u0E00'..'\u0E7F' }

    fun strokePaint(colorInt: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    fun paint(tf: Typeface, size: Float, colorInt: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf
        textSize = size
        color = colorInt
    }
}
