package app.form.ui.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.BuildConfig
import app.form.audio.LocalFormSound
import app.form.model.ScanMode
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormCautionBanner
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard

/**
 * Kiosk Home / Standby screen (`K-01-A..D`).
 * Strictly ZERO infinite Compose animations so RK3566 GPU remains idle in Active/Dim standby.
 */
@Composable
fun KioskStandbyScreen(
    isEn: Boolean,
    onStartScan: (ScanMode) -> Unit,
    onOpenHistory: () -> Unit,
) {
    val sound = LocalFormSound.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FormSurfaceCard(
            backgroundColor = FormColors.YellowPrimary,
            cornerRadius = 28.dp,
            padding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = KioskCopy.standbyHeadline(isEn),
                        fontSize = 36.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = KioskCopy.standbySub(isEn),
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                        color = FormColors.CharcoalInk,
                    )
                }
                Icon(
                    imageVector = FormIcons.Accessibility,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(84.dp),
                )
            }
        }

        InstructionCard(
            stepNumber = "1",
            icon = FormIcons.Barefoot,
            title = KioskCopy.standbyStep1(isEn),
            subtitle = null,
        )

        InstructionCard(
            stepNumber = "2",
            icon = FormIcons.Accessibility,
            title = KioskCopy.standbyStep2Title(isEn),
            subtitle = KioskCopy.standbyStep2Sub(isEn),
        )

        Spacer(Modifier.weight(1f))

        FormPrimaryButton(
            text = KioskCopy.standbyStartBtn(isEn),
            onClick = { onStartScan(ScanMode.FULL_BIA) },
            icon = FormIcons.TouchApp,
        )

        FormSecondaryButton(
            text = KioskCopy.standbyHistoryBtn(isEn),
            onClick = onOpenHistory,
            icon = FormIcons.History,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = KioskCopy.standbyWeightOnlyBtn(isEn),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = FormColors.InkSecondary,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .defaultMinSize(minHeight = 56.dp)
                .clickable {
                    sound.playButtonTap()
                    onStartScan(ScanMode.WEIGHT_ONLY)
                }
                .padding(horizontal = 16.dp)
                .wrapContentHeight(Alignment.CenterVertically),
        )

        FormCautionBanner(text = KioskCopy.cautionText(isEn))

        Text(
            text = "FORM v${BuildConfig.VERSION_NAME}",
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = FormColors.InkMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun InstructionCard(
    stepNumber: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
) {
    FormSurfaceCard(
        cornerRadius = 24.dp,
        padding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FormColors.YellowSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(44.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stepNumber,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = title,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.CharcoalInk,
                    )
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        fontSize = 17.sp,
                        color = FormColors.InkSecondary,
                    )
                }
            }
        }
    }
}
