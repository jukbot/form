package app.form.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.form.theme.FormColors

/**
 * In-tree fullscreen scrim used by kiosk modal dialogs and bottom sheets instead of Android's
 * `Dialog()` window so immersive system bars never flicker on RK3566 kiosks.
 */
@Composable
fun FormModalScrim(
    scrimAlpha: Float = 0.42f,
    contentAlignment: Alignment = Alignment.Center,
    onDismiss: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val baseMod = Modifier
        .fillMaxSize()
        .background(FormColors.CharcoalInk.copy(alpha = scrimAlpha))
    val scrimMod = if (onDismiss != null) {
        baseMod.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
        )
    } else {
        baseMod
    }
    Box(
        modifier = scrimMod,
        contentAlignment = contentAlignment,
        content = content,
    )
}
