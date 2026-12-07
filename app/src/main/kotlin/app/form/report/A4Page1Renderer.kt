package app.form.report

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import app.form.model.UnitFormatter
import app.form.report.A4PdfDraw.CONTENT_W
import app.form.report.A4PdfDraw.DESIGN_H
import app.form.report.A4PdfDraw.DESIGN_W
import app.form.report.A4PdfDraw.PAD_X
import app.form.report.A4PdfDraw.PAGE_HEIGHT
import app.form.report.A4PdfDraw.PAGE_WIDTH
import app.form.report.A4PdfDraw.RIGHT
import app.form.report.A4PdfDraw.countPrefixBoldWrappedLines
import app.form.report.A4PdfDraw.dashForShape
import app.form.report.A4PdfDraw.drawBalanceRightAligned
import app.form.report.A4PdfDraw.drawBrandMark
import app.form.report.A4PdfDraw.drawPrefixBoldWrapped
import app.form.report.A4PdfDraw.drawQrPreview
import app.form.report.A4PdfDraw.drawRangeLegend
import app.form.report.A4PdfDraw.drawRoundedRect
import app.form.report.A4PdfDraw.drawSectionHeading
import app.form.report.A4PdfDraw.drawSmallIcon
import app.form.report.A4PdfDraw.drawSolidShapeMarker
import app.form.report.A4PdfDraw.drawStatusPill
import app.form.report.A4PdfDraw.drawTextAutoFit
import app.form.report.A4PdfDraw.drawThreeZoneBar
import app.form.report.A4PdfDraw.drawWrappedText
import app.form.report.A4PdfDraw.hasThai
import app.form.report.A4PdfDraw.measureStatusPillWidth
import app.form.report.A4PdfDraw.paint
import app.form.report.A4PdfDraw.strokePaint

internal object A4Page1Renderer {
    fun drawScaled(c: Canvas, m: A4ReportDocumentModel, pal: A4PdfPalette, fonts: A4PdfFonts) {
        c.save()
        c.scale(PAGE_WIDTH / DESIGN_W, PAGE_HEIGHT / DESIGN_H)
        drawPage1(c, m, pal, fonts)
        c.restore()
    }

    private fun drawPage1(c: Canvas, m: A4ReportDocumentModel, pal: A4PdfPalette, fonts: A4PdfFonts) {
        c.drawColor(pal.pageBg)

        drawBrandMark(c, PAD_X, 41f, 22f, 7f, 22f, m.gymBranchLabel, 14f, pal, fonts)
        c.drawText(m.reportTitle, PAD_X, 98f, paint(fonts.thaiBold, 29f, pal.ink))

        val metaRegular = paint(fonts.thaiRegular, 14.5f, pal.ink)
        val metaBold = paint(fonts.thaiBold, 14.5f, pal.ink)
        var mx = PAD_X
        val metaY1 = 123f
        drawSmallIcon(c, "user", mx, metaY1 - 13f, 16f, pal.ink)
        mx += 20f
        c.drawText("${m.roleLabel} ", mx, metaY1, metaRegular)
        mx += metaRegular.measureText("${m.roleLabel} ")
        c.drawText(m.whoDisplay, mx, metaY1, metaBold)
        mx += metaBold.measureText(m.whoDisplay) + 18f

        drawSmallIcon(c, if (m.isMale) "male" else "female", mx, metaY1 - 13f, 16f, pal.ink)
        mx += 20f
        c.drawText(m.sexAgeHeightLine, mx, metaY1, metaRegular)

        val metaY2 = 146f
        drawSmallIcon(c, "calendar", PAD_X, metaY2 - 13f, 16f, pal.ink)
        c.drawText(m.dateTimeText, PAD_X + 20f, metaY2, metaRegular)
        c.drawText(m.rangeSourceNote, PAD_X, 164f, paint(fonts.thaiRegular, 12f, pal.inkMuted))

        val cardL = RIGHT - 228f
        val cardT = 40f
        val cardB = 156f
        if (m.showCloudQr) {
            drawRoundedRect(c, cardL, cardT, RIGHT, cardB, 16f, pal.yellowSoft, null, 0f)
            drawQrPreview(c, cardL + 8f, cardT + 10f, 96f, pal)
            val tx = cardL + 112f
            drawSmallIcon(c, "qr", tx, cardT + 14f, 16f, pal.ink)
            c.drawText(m.storageStatusTitle, tx + 20f, cardT + 27f, paint(fonts.thaiBold, 14.5f, pal.ink))
            drawWrappedText(c, m.storageStatusSub, tx, cardT + 46f, RIGHT - tx - 8f, paint(fonts.thaiRegular, 12.2f, pal.ink), 16.5f, 3)
        } else {
            val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.ink
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
            }
            c.drawRoundRect(RectF(cardL, cardT, RIGHT, cardB), 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.pageBg })
            c.drawRoundRect(RectF(cardL, cardT, RIGHT, cardB), 16f, 16f, dashed)
            val tx = cardL + 13f
            drawSmallIcon(c, "cloud_off", tx, cardT + 20f, 17f, pal.ink)
            c.drawText(m.storageStatusTitle, tx + 22f, cardT + 34f, paint(fonts.thaiBold, 13.0f, pal.ink))
            drawWrappedText(c, m.storageStatusSub, tx, cardT + 56f, 202f, paint(fonts.thaiRegular, 12.2f, pal.inkMuted), 17f, 3)
        }

        var y = 178f
        c.drawLine(PAD_X, y, RIGHT, y, strokePaint(pal.ink, 2.5f))
        y += 14f

        val heroH = 122f
        val heroB = y + heroH
        val scoreW = 146f
        drawRoundedRect(c, PAD_X, y, PAD_X + scoreW, heroB, 16f, pal.yellow, pal.ink, 1.5f)
        val scoreCx = PAD_X + scoreW / 2f
        if (m.isFullBia) {
            val lbl = if (m.isEn) "Body score" else "คะแนนร่างกาย"
            val lblP = paint(fonts.thaiSemiBold, 13.5f, pal.ink)
            val totalW = 17f + lblP.measureText(lbl)
            val startX = scoreCx - totalW / 2f
            drawSmallIcon(c, "heart", startX, y + 12f, 14f, pal.ink)
            c.drawText(lbl, startX + 18f, y + 24f, lblP)

            val scStr = m.bodyScore?.toString() ?: "—"
            val scP = paint(fonts.numBold, 54f, pal.ink)
            c.drawText(scStr, scoreCx - scP.measureText(scStr) / 2f, y + 78f, scP)

            val sub1 = if (m.isEn) "out of 100" else "จาก 100"
            val subP = paint(fonts.thaiRegular, 12.5f, pal.ink)
            c.drawText(sub1, scoreCx - subP.measureText(sub1) / 2f, y + 97f, subP)
            m.bodyAgeText?.let { ageLine ->
                c.drawText(ageLine, scoreCx - subP.measureText(ageLine) / 2f, y + 113f, subP)
            }
        } else {
            val wtLbl = if (m.isEn) "Weight Mode" else "โหมดน้ำหนัก"
            val wtP = paint(fonts.thaiBold, 16f, pal.ink)
            c.drawText(wtLbl, scoreCx - wtP.measureText(wtLbl) / 2f, y + 54f, wtP)
            val sub = if (m.isEn) "Weight + BMI" else "น้ำหนัก + BMI"
            val subP = paint(fonts.thaiRegular, 13f, pal.ink)
            c.drawText(sub, scoreCx - subP.measureText(sub) / 2f, y + 78f, subP)
        }

        val tilesL = PAD_X + scoreW + 10f
        val tileGap = 8f
        val count = m.coreCards.size.coerceAtLeast(1)
        val tileW = ((RIGHT - tilesL) - tileGap * (count - 1)) / count
        m.coreCards.forEachIndexed { idx, card ->
            val tl = tilesL + idx * (tileW + tileGap)
            drawRoundedRect(c, tl, y, tl + tileW, heroB, 16f, pal.pageBg, pal.ink, 1.5f)
            drawSmallIcon(c, card.iconKey, tl + 9f, y + 11f, 15f, pal.ink)
            drawTextAutoFit(c, card.label, tl + 27f, y + 23.5f, tileW - 33f, fonts.thaiSemiBold, 13.5f, 10.2f, pal.ink)

            val maxValW = tileW - 18f
            var numSize = 29f
            val valP = paint(fonts.numBold, numSize, pal.ink)
            val unitP = paint(fonts.thaiSemiBold, 13.5f, pal.ink)
            val unitGap = 3.5f
            while (numSize > 20f && valP.measureText(card.valueText) + unitGap + unitP.measureText(card.unitText) > maxValW) {
                numSize -= 1.5f
                valP.textSize = numSize
            }
            val valY = y + 68f
            c.drawText(card.valueText, tl + 9f, valY, valP)
            c.drawText(card.unitText, tl + 9f + valP.measureText(card.valueText) + unitGap, valY, unitP)

            drawStatusPill(c, tl + 10f, y + 84f, card.status, m.isEn, pal, fonts)
        }

        y = heroB + 14f
        val bodyP = paint(fonts.thaiRegular, 15f, pal.ink)
        val bodyBoldP = paint(fonts.thaiBold, 15f, pal.ink)
        val meanTextMaxW = CONTENT_W - 32f
        val summaryRest = m.guidanceTips.firstOrNull()?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        val p1LineH = 21f
        val p1Lines = countPrefixBoldWrappedLines(
            boldPrefix = m.guidanceHeadline,
            rest = summaryRest,
            maxW = meanTextMaxW,
            boldP = bodyBoldP,
            regP = bodyP,
            maxLines = 2,
        )
        val p1StartY = y + 59f
        val p1LastBaseline = p1StartY + (p1Lines - 1) * p1LineH
        val goalBaseline = if (m.targetLine != null) p1LastBaseline + 26f else p1LastBaseline
        val meanB = goalBaseline + 17f

        drawRoundedRect(c, PAD_X, y, RIGHT, meanB, 16f, pal.creamBg, null, 0f)
        drawSectionHeading(c, PAD_X + 16f, y + 13f, "lightbulb", m.guidanceHeading, pal, fonts)
        drawPrefixBoldWrapped(
            c = c,
            boldPrefix = m.guidanceHeadline,
            rest = summaryRest,
            x = PAD_X + 16f,
            startY = p1StartY,
            maxW = meanTextMaxW,
            boldP = bodyBoldP,
            regP = bodyP,
            lineH = p1LineH,
            maxLines = 2,
        )
        m.targetLine?.let { goal ->
            val colonIdx = goal.indexOf(':')
            val prefix = if (colonIdx > 0) goal.substring(0, colonIdx + 1) else ""
            val rest = if (colonIdx > 0) goal.substring(colonIdx + 1) else goal
            drawPrefixBoldWrapped(
                c = c,
                boldPrefix = prefix,
                rest = rest,
                x = PAD_X + 16f,
                startY = goalBaseline,
                maxW = meanTextMaxW,
                boldP = bodyBoldP,
                regP = bodyP,
                lineH = 20f,
                maxLines = 1,
            )
        }

        y = meanB + 14f
        drawSectionHeading(c, PAD_X, y, "ruler", if (m.isEn) "Compared with the normal range" else "เทียบกับเกณฑ์", pal, fonts)
        drawRangeLegend(c, RIGHT, y + 7f, m.isEn, pal, fonts)

        var by = y + 38f
        val rowPitch = 49.5f
        val trackL = PAD_X + 198f
        val trackR = RIGHT - 122f
        val trackW = trackR - trackL

        m.rangeBars.forEach { bar ->
            drawTextAutoFit(c, bar.label, PAD_X, by + 16f, 190f, fonts.thaiBold, 15.2f, 11.2f, pal.ink)
            drawTextAutoFit(c, bar.subtitle, PAD_X, by + 33f, 190f, fonts.thaiRegular, 12.2f, 10.5f, pal.inkMuted)

            val trTop = by + 6f
            val trBot = trTop + 20f
            val span = (bar.maxScale - bar.minScale).coerceAtLeast(0.1)
            val fLow = ((bar.lowNorm - bar.minScale) / span).toFloat().coerceIn(0f, 0.85f)
            val fHigh = ((bar.highNorm - bar.minScale) / span).toFloat().coerceIn(fLow + 0.08f, 0.96f)
            val fVal = ((bar.value - bar.minScale) / span).toFloat().coerceIn(0.02f, 0.98f)
            val lowX = trackL + fLow * trackW
            val highX = trackL + fHigh * trackW
            val valX = trackL + fVal * trackW

            drawThreeZoneBar(c, trackL, trTop, trackR, trBot, lowX, highX, pal)

            c.drawRect(valX - 1.5f, trTop - 3f, valX + 1.5f, trBot + 3f, Paint().apply { color = pal.ink })
            val tri = Path().apply {
                moveTo(valX - 8f, trTop - 9f)
                lineTo(valX + 8f, trTop - 9f)
                lineTo(valX, trTop + 3f)
                close()
            }
            c.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.ink; style = Paint.Style.FILL })

            val axisP = paint(fonts.thaiRegular, 12f, pal.inkMuted)
            val axisY = trBot + 14f
            c.drawText(bar.minText, trackL, axisY, axisP)
            c.drawText(bar.rangeText, (trackL + trackR) / 2f - axisP.measureText(bar.rangeText) / 2f, axisY, axisP)
            c.drawText(bar.maxText, trackR - axisP.measureText(bar.maxText), axisY, axisP)

            val valP = paint(fonts.numBold, 18.5f, pal.ink)
            c.drawText(bar.valueText, RIGHT - valP.measureText(bar.valueText), by + 14f, valP)
            val pillW = measureStatusPillWidth(bar.status, m.isEn, fonts)
            drawStatusPill(c, RIGHT - pillW, by + 20f, bar.status, m.isEn, pal, fonts)

            by += rowPitch
        }

        y = by + 10f
        val leftColW = 396f
        val leftColR = PAD_X + leftColW
        val rightColL = leftColR + 16f
        val rightColW = RIGHT - rightColL

        drawSectionHeading(c, PAD_X, y, "chart", if (m.isEn) "Body composition history" else "ประวัติมวลร่างกาย", pal, fonts)
        var hy = y + 36f
        if (m.historyDates.size >= 2 && m.historySeries.isNotEmpty()) {
            val plotL = PAD_X + 106f
            val plotW = leftColW - 106f
            val plotH = 54f
            val rowH = 60f
            val slotW = plotW / 5f
            val nPts = m.historyDates.size.coerceAtMost(5)
            val startSlot = 5 - nPts
            val pointXs = (0 until nPts).map { i -> plotL + (startSlot + i + 0.5f) * slotW }

            val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.ink
                strokeWidth = 2f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val fillInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.ink; style = Paint.Style.FILL }

            m.historySeries.forEach { series ->
                c.drawLine(PAD_X, hy, leftColR, hy, strokePaint(pal.ink, 1f))
                drawTextAutoFit(c, series.label, PAD_X, hy + 23f, 100f, fonts.thaiBold, 12.8f, 10.2f, pal.ink)

                val legY = hy + 38f
                lineP.pathEffect = dashForShape(series.markerShape)
                c.drawLine(PAD_X + 1f, legY, PAD_X + 31f, legY, lineP)
                drawSolidShapeMarker(c, series.markerShape, PAD_X + 16f, legY, fillInk)
                c.drawText(series.unit, PAD_X + 38f, legY + 4f, paint(fonts.thaiRegular, 12f, pal.inkMuted))

                val plotTopY = hy + 2f
                c.drawRect(plotL + 4 * slotW, plotTopY, plotL + plotW, plotTopY + plotH, Paint().apply { color = pal.yellowSoft })

                val vals = series.values.takeLast(nPts)
                val mn = vals.minOrNull() ?: 0.0
                val mx = vals.maxOrNull() ?: mn
                val span = (mx - mn).coerceAtLeast(0.4)
                val pts = vals.mapIndexed { idx, v ->
                    val norm = ((v - mn) / span).toFloat()
                    val py = plotTopY + 45f - norm * 22f
                    pointXs[idx] to py
                }

                val path = Path().apply {
                    moveTo(pts.first().first, pts.first().second)
                    for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
                }
                c.drawPath(path, lineP)

                val valNumP = paint(fonts.numBold, 11.8f, pal.ink)
                pts.forEachIndexed { idx, (px, py) ->
                    drawSolidShapeMarker(c, series.markerShape, px, py, fillInk)
                    val t = UnitFormatter.formatOneDecimal(vals[idx])
                    c.drawText(t, px - valNumP.measureText(t) / 2f, py - 9f, valNumP)
                }
                hy += rowH
            }

            c.drawLine(PAD_X, hy, leftColR, hy, strokePaint(pal.ink, 1.5f))
            c.drawText(if (m.isEn) "Date measured" else "วันที่วัด", PAD_X, hy + 18f, paint(fonts.thaiRegular, 11.5f, pal.inkMuted))
            val dateRegP = paint(fonts.thaiRegular, 11.2f, pal.ink)
            val dateBoldP = paint(fonts.thaiBold, 11.2f, pal.ink)
            m.historyDates.takeLast(nPts).forEachIndexed { idx, dStr ->
                val p = if (idx == nPts - 1) dateBoldP else dateRegP
                c.drawText(dStr, pointXs[idx] - p.measureText(dStr) / 2f, hy + 18f, p)
            }
        } else {
            drawWrappedText(c, m.historyEmptyNote, PAD_X, hy + 18f, leftColW - 8f, paint(fonts.thaiRegular, 14.5f, pal.ink), 22f, 4)
        }

        drawSectionHeading(c, rightColL, y, "monitoring", if (m.isEn) "In-Depth Body Metrics" else "ข้อมูลร่างกายเชิงลึก", pal, fonts)
        var ky = y + 34f
        val kvPitch = 25.5f
        val kvNumP = paint(fonts.numBold, 12.6f, pal.ink)
        val kvThaiBoldP = paint(fonts.thaiBold, 12.4f, pal.ink)
        m.trainerStrip.forEachIndexed { idx, row ->
            val baseY = ky + 16.5f
            val isBalanceRow = idx == m.trainerStrip.lastIndex && m.hasSegmentalBalance
            if (isBalanceRow) {
                val balW = drawBalanceRightAligned(c, RIGHT, baseY, m.isEn, m.armBalanced, m.legBalanced, kvThaiBoldP, pal)
                drawTextAutoFit(c, row.label, rightColL, baseY, (rightColW - balW - 10f).coerceAtLeast(80f), fonts.thaiRegular, 12.2f, 9.8f, pal.ink)
            } else {
                val vp = if (hasThai(row.value)) kvThaiBoldP else kvNumP
                val valW = vp.measureText(row.value)
                drawTextAutoFit(c, row.label, rightColL, baseY, (rightColW - valW - 10f).coerceAtLeast(80f), fonts.thaiRegular, 12.2f, 9.8f, pal.ink)
                c.drawText(row.value, RIGHT - valW, baseY, vp)
            }
            c.drawLine(rightColL, ky + kvPitch - 2f, RIGHT, ky + kvPitch - 2f, strokePaint(pal.ink, 1f))
            ky += kvPitch
        }

        val footY = 1048f
        c.drawLine(PAD_X, footY, RIGHT, footY, strokePaint(pal.ink, 1.5f))
        val footP = paint(fonts.thaiRegular, 11.8f, pal.ink)
        val footRightW = footP.measureText(m.footerP1)
        drawWrappedText(c, m.disclaimer, PAD_X, footY + 18f, CONTENT_W - footRightW - 20f, footP, 16f, 2)
        c.drawText(m.footerP1, RIGHT - footRightW, footY + 18f, footP)
    }
}
