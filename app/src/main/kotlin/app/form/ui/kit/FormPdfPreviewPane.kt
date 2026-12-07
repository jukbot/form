package app.form.ui.kit

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.form.theme.FormColors

/**
 * Shared A4 PDF preview pane (Page 1/2 switcher + framed bitmap viewport) used by both
 * Kiosk A4 Preview and Admin PDF Preview without temp-file I/O inside Compose UI.
 */
@Composable
fun FormPdfPreviewPane(
    isEn: Boolean,
    pageCount: Int,
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    bitmap: Bitmap?,
    errorMessage: String?,
    modifier: Modifier = Modifier,
    page1Label: String = if (isEn) "Page 1 · Summary" else "หน้า 1 · สรุปผล",
    page2Label: String = if (isEn) "Page 2 · In-Depth Detail" else "หน้า 2 · รายละเอียดเชิงลึก",
    loadingText: String = if (isEn) "Rendering A4 preview..." else "กำลังสร้างภาพตัวอย่าง A4...",
    previewBoxModifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (pageCount >= 2) {
            FormSegmentedControl(
                options = listOf(page1Label to null, page2Label to null),
                selectedIndex = selectedPage.coerceIn(0, 1),
                onSelect = onSelectPage,
            )
        }

        Box(
            modifier = previewBoxModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(FormColors.SurfaceWhite)
                .border(2.dp, FormColors.CharcoalInk, RoundedCornerShape(20.dp))
                .padding(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                errorMessage != null -> Text(errorMessage, color = FormColors.Danger)
                bitmap != null -> Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "A4 report preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat()),
                )
                else -> Text(loadingText, color = FormColors.InkMuted)
            }
        }
    }
}
