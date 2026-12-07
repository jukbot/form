package app.form.report

import android.graphics.Canvas
import app.form.report.A4PdfDraw.CONTENT_W
import app.form.report.A4PdfDraw.DESIGN_H
import app.form.report.A4PdfDraw.DESIGN_W
import app.form.report.A4PdfDraw.PAD_X
import app.form.report.A4PdfDraw.PAGE_HEIGHT
import app.form.report.A4PdfDraw.PAGE_WIDTH
import app.form.report.A4PdfDraw.RIGHT
import app.form.report.A4PdfDraw.drawBrandMark
import app.form.report.A4PdfDraw.drawCenteredBodyTypeCellText
import app.form.report.A4PdfDraw.drawCompTable
import app.form.report.A4PdfDraw.drawCompactBadge
import app.form.report.A4PdfDraw.drawRoundedRect
import app.form.report.A4PdfDraw.drawSectionHeading
import app.form.report.A4PdfDraw.drawSegmentalPanel
import app.form.report.A4PdfDraw.drawSmallIcon
import app.form.report.A4PdfDraw.drawTextAutoFit
import app.form.report.A4PdfDraw.fitPaint
import app.form.report.A4PdfDraw.paint
import app.form.report.A4PdfDraw.strokePaint

internal object A4Page2Renderer {
    fun drawScaled(c: Canvas, m: A4ReportDocumentModel, pal: A4PdfPalette, fonts: A4PdfFonts) {
        c.save()
        c.scale(PAGE_WIDTH / DESIGN_W, PAGE_HEIGHT / DESIGN_H)
        drawPage2(c, m, pal, fonts)
        c.restore()
    }

    private fun drawPage2(c: Canvas, m: A4ReportDocumentModel, pal: A4PdfPalette, fonts: A4PdfFonts) {
        c.drawColor(pal.pageBg)

        drawBrandMark(c, PAD_X, 34f, 18f, 6f, 18f, m.gymBranchLabel, 13f, pal, fonts)
        drawSmallIcon(c, "monitoring", PAD_X, 64f, 24f, pal.ink)
        c.drawText(m.page2Title, PAD_X + 32f, 86f, paint(fonts.thaiBold, 24.5f, pal.ink))

        val rBold = paint(fonts.thaiBold, 13.2f, pal.ink)
        val rReg = paint(fonts.thaiRegular, 13.2f, pal.ink)
        val demogW = rBold.measureText(m.whoDisplay) + rReg.measureText(" ${m.page2DemogLine}")
        c.drawText(m.whoDisplay, RIGHT - demogW, 65f, rBold)
        c.drawText(" ${m.page2DemogLine}", RIGHT - rReg.measureText(" ${m.page2DemogLine}"), 65f, rReg)
        c.drawText(m.page2DeviceLine, RIGHT - rReg.measureText(m.page2DeviceLine), 85f, rReg)

        var y = 100f
        c.drawLine(PAD_X, y, RIGHT, y, strokePaint(pal.ink, 2.5f))
        y += 14f

        drawSectionHeading(
            c = c,
            x = PAD_X,
            y = y,
            iconKey = "table",
            title = if (m.isEn) "Body composition" else "องค์ประกอบร่างกาย",
            pal = pal,
            fonts = fonts,
            rightNote = if (m.isEn) {
                "Units ${m.weightUnitLabel} · normal ranges from the machine, by sex, age and height"
            } else {
                "หน่วย ${m.weightUnitLabel} · ช่วงปกติจากเครื่องตามเพศ อายุ ส่วนสูง"
            },
        )
        val colGap = 18f
        val halfW = (CONTENT_W - colGap) / 2f
        val leftComp = m.compRows.take(6)
        val rightComp = m.compRows.drop(6).take(6)
        val tblTop = y + 34f
        drawCompTable(c, PAD_X, tblTop, halfW, leftComp, m.isEn, pal, fonts)
        drawCompTable(c, PAD_X + halfW + colGap, tblTop, halfW, rightComp, m.isEn, pal, fonts)

        y = tblTop + 24f + 6 * 24.5f + 16f
        drawSectionHeading(
            c = c,
            x = PAD_X,
            y = y,
            iconKey = "body",
            title = if (m.isEn) "Body segments" else "แยกส่วนร่างกาย",
            pal = pal,
            fonts = fonts,
            rightNote = if (m.isEn) {
                "% of standard (100% = standard) · figure faces the reader"
            } else {
                "% เทียบค่ามาตรฐาน (100% = มาตรฐาน) · ภาพหันหน้าเข้าหาผู้อ่าน"
            },
        )
        val segSubY = y + 34f
        drawSegmentalPanel(c, PAD_X, segSubY, halfW, "muscle", m.musclePanelTitle, m.muscleSegments, pal, fonts)
        drawSegmentalPanel(c, PAD_X + halfW + colGap, segSubY, halfW, "fat", m.fatPanelTitle, m.fatSegments, pal, fonts)

        y = segSubY + 26f + 232f + 14f
        drawSectionHeading(c, PAD_X, y, "flag", if (m.isEn) "Weight plan" else "แผนคุมน้ำหนัก", pal, fonts)
        drawSectionHeading(c, PAD_X + halfW + colGap, y, "monitoring", if (m.isEn) "Fat and muscle indices" else "ดัชนีความอ้วนและกล้ามเนื้อ", pal, fonts)

        val planTop = y + 34f
        val planPitch = 28.5f
        val tRegP = paint(fonts.thaiRegular, 13f, pal.ink)
        val tValP = paint(fonts.numBold, 13.2f, pal.ink)
        m.weightPlan.forEachIndexed { idx, item ->
            val ry = planTop + idx * planPitch
            val valW = tValP.measureText(item.value)
            drawTextAutoFit(c, item.label, PAD_X + 4f, ry + 18f, halfW - valW - 16f, fonts.thaiRegular, 12.8f, 10.2f, pal.ink)
            c.drawText(item.value, PAD_X + halfW - 4f - valW, ry + 18f, tValP)
            c.drawLine(PAD_X, ry + planPitch - 2f, PAD_X + halfW, ry + planPitch - 2f, strokePaint(pal.ink, 1f))
        }

        val idxL = PAD_X + halfW + colGap
        val idxR = RIGHT
        val idxPitch = 24.5f
        m.indices.forEachIndexed { idx, item ->
            val ry = planTop + idx * idxPitch
            val valW = tValP.measureText(item.valueText)
            val maxLblW = (idxR - 46f - valW - 8f) - (idxL + 4f)
            drawTextAutoFit(c, item.label, idxL + 4f, ry + 16f, maxLblW.coerceAtLeast(120f), fonts.thaiRegular, 12.4f, 9.8f, pal.ink)
            c.drawText(item.valueText, idxR - 46f - valW, ry + 16f, tValP)
            drawCompactBadge(c, idxR - 36f, ry + 3f, item.status, pal)
            c.drawLine(idxL, ry + idxPitch - 2f, idxR, ry + idxPitch - 2f, strokePaint(pal.ink, 1f))
        }

        y = planTop + 7 * idxPitch + 14f
        val btW = (CONTENT_W - colGap) * (1.15f / 2.15f)
        val impL = PAD_X + btW + colGap
        val impW = RIGHT - impL

        drawSectionHeading(c, PAD_X, y, "grid", if (m.isEn) "Body type" else "ประเภทรูปร่าง", pal, fonts)
        drawSectionHeading(c, impL, y, "bolt", if (m.isEn) "Impedance (Ω)" else "ค่าความต้านทาน (Ω)", pal, fonts)

        val matTop = y + 32f
        val axisColW = 54f
        val cellGap = 4f
        val cellW = (btW - axisColW - cellGap * 2f) / 3f
        val cellH = 38f

        m.bodyTypeColAxes.take(3).forEachIndexed { col, label ->
            val cx = PAD_X + axisColW + col * (cellW + cellGap) + cellW / 2f
            val p = fitPaint(label, cellW - 2f, fonts.thaiSemiBold, 11.4f, 9.5f, pal.ink)
            c.drawText(label, cx - p.measureText(label) / 2f, matTop + 12f, p)
        }

        val gridTop = matTop + 18f
        for (row in 0 until 3) {
            val cy = gridTop + row * (cellH + cellGap)
            val rowAxis = m.bodyTypeRowAxes.getOrElse(row) { "" }
            drawTextAutoFit(c, rowAxis, PAD_X, cy + cellH / 2f + 4f, axisColW - 4f, fonts.thaiSemiBold, 11.4f, 9.5f, pal.ink)

            for (col in 0 until 3) {
                val cellIdx = row * 3 + col
                val cx = PAD_X + axisColW + col * (cellW + cellGap)
                val isActive = cellIdx == m.bodyTypeActiveIdx
                val cellText = m.bodyTypeLabels.getOrElse(cellIdx) { "" }
                drawRoundedRect(
                    c = c,
                    left = cx,
                    top = cy,
                    right = cx + cellW,
                    bottom = cy + cellH,
                    radius = 8f,
                    fillColor = if (isActive) pal.ink else pal.pageBg,
                    borderColor = pal.ink,
                    borderWidth = if (isActive) 2f else 1f,
                )
                drawCenteredBodyTypeCellText(
                    c = c,
                    text = cellText,
                    boxLeft = cx,
                    boxTop = cy,
                    boxW = cellW,
                    boxH = cellH,
                    tf = if (isActive) fonts.thaiBold else fonts.thaiRegular,
                    colorInt = if (isActive) pal.pageBg else pal.ink,
                )
            }
        }

        val impTop = matTop
        val thP = paint(fonts.thaiBold, 12f, pal.ink)
        val col20X = impL + impW * 0.68f
        val col100X = impL + impW - 4f
        c.drawText(if (m.isEn) "Segment" else "ส่วน", impL + 4f, impTop + 14f, thP)
        c.drawText("20 kHz", col20X - thP.measureText("20 kHz"), impTop + 14f, thP)
        c.drawText("100 kHz", col100X - thP.measureText("100 kHz"), impTop + 14f, thP)
        c.drawLine(impL, impTop + 20f, RIGHT, impTop + 20f, strokePaint(pal.ink, 1.5f))

        val impPitch = 22.5f
        m.impedanceRows.forEachIndexed { idx, row ->
            val ry = impTop + 22f + idx * impPitch
            c.drawText(row.segment, impL + 4f, ry + 15f, tRegP)
            c.drawText(row.hz20Text, col20X - tValP.measureText(row.hz20Text), ry + 15f, tValP)
            c.drawText(row.hz100Text, col100X - tValP.measureText(row.hz100Text), ry + 15f, tValP)
            c.drawLine(impL, ry + impPitch - 1.5f, RIGHT, ry + impPitch - 1.5f, strokePaint(pal.ink, 1f))
        }

        val footY = 1058f
        c.drawLine(PAD_X, footY, RIGHT, footY, strokePaint(pal.ink, 1.5f))
        val footP = paint(fonts.thaiRegular, 11.8f, pal.ink)
        c.drawText(m.footerP2Disclaimer, PAD_X, footY + 18f, footP)
        c.drawText(m.footerP2, RIGHT - footP.measureText(m.footerP2), footY + 18f, footP)
    }
}
