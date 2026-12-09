package app.form.ui.kit

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonShapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import app.form.audio.LocalFormSound
import app.form.theme.FormColors

data class FormSplitMenuItem(
    val label: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * Material 3 1.5.0 [SplitButtonLayout] wrapped in FORM's tactile Neo-Brutalist style
 * (solid offset shadow on primary, crisp charcoal ink border, GPU-only press/chevron motion).
 */
@Composable
fun FormSplitButton(
    text: String,
    onPrimaryClick: () -> Unit,
    menuItems: List<FormSplitMenuItem>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = true,
    darkArmed: Boolean = false,
    enabled: Boolean = true,
    leadingEnabled: Boolean = enabled,
    trailingEnabled: Boolean = enabled && menuItems.any { it.enabled },
    loading: Boolean = false,
    trailingContentDescription: String = "More options",
    minHeight: Dp = 76.dp,
    trailingWidth: Dp = 64.dp,
    cornerRadius: Dp = 24.dp,
    innerCornerRadius: Dp = 8.dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    fontSize: TextUnit = 22.sp,
    iconSize: Dp = 28.dp,
    iconGap: Dp = 10.dp,
    spacing: Dp = 4.dp,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    var menuExpanded by remember { mutableStateOf(false) }
    var lastMenuDismissedAtMs by remember { mutableLongStateOf(0L) }

    val leadingInteractive = leadingEnabled && !loading
    val trailingInteractive = trailingEnabled && !loading

    val leadingInteraction = remember { MutableInteractionSource() }
    val trailingInteraction = remember { MutableInteractionSource() }
    val leadingPressed by leadingInteraction.collectIsPressedAsState()
    val trailingPressed by trailingInteraction.collectIsPressedAsState()

    val leadingPressState = animateFloatAsState(
        targetValue = if (leadingPressed && leadingInteractive) 1f else 0f,
        animationSpec = FormMotion.pressSpec(reduceMotion, leadingPressed),
        label = "split_leading_press",
    )
    val trailingPressState = animateFloatAsState(
        targetValue = if (trailingPressed && trailingInteractive) 1f else 0f,
        animationSpec = FormMotion.pressSpec(reduceMotion, trailingPressed),
        label = "split_trailing_press",
    )
    val chevronRotationState = animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(FormMotion.DURATION_TOGGLE_MS, easing = FormMotion.EaseOutStrong),
        label = "split_chevron_rotation",
    )

    val pressedInner = (innerCornerRadius + 4.dp).coerceAtMost(cornerRadius)
    val cornerAnimSpec = if (reduceMotion) {
        snap<Dp>()
    } else {
        tween(FormMotion.DURATION_TOGGLE_MS, easing = FormMotion.EaseOutStrong)
    }
    val leadingShadowInnerState = animateDpAsState(
        targetValue = if (leadingPressed && leadingInteractive) pressedInner else innerCornerRadius,
        animationSpec = cornerAnimSpec,
        label = "split_leading_shadow_corner",
    )
    val trailingShadowInnerState = animateDpAsState(
        targetValue = when {
            menuExpanded -> cornerRadius
            trailingPressed && trailingInteractive -> pressedInner
            else -> innerCornerRadius
        },
        animationSpec = cornerAnimSpec,
        label = "split_trailing_shadow_corner",
    )

    val leadingShape = RoundedCornerShape(
        topStart = cornerRadius,
        bottomStart = cornerRadius,
        topEnd = innerCornerRadius,
        bottomEnd = innerCornerRadius,
    )
    val leadingPressedShape = RoundedCornerShape(
        topStart = cornerRadius,
        bottomStart = cornerRadius,
        topEnd = pressedInner,
        bottomEnd = pressedInner,
    )
    val trailingShape = RoundedCornerShape(
        topStart = innerCornerRadius,
        bottomStart = innerCornerRadius,
        topEnd = cornerRadius,
        bottomEnd = cornerRadius,
    )
    val trailingPressedShape = RoundedCornerShape(
        topStart = pressedInner,
        bottomStart = pressedInner,
        topEnd = cornerRadius,
        bottomEnd = cornerRadius,
    )
    val trailingCheckedShape = RoundedCornerShape(cornerRadius)

    val leadingShapes = SplitButtonShapes(
        shape = leadingShape,
        pressedShape = leadingPressedShape,
        checkedShape = leadingShape,
    )
    val trailingShapes = SplitButtonShapes(
        shape = trailingShape,
        pressedShape = trailingPressedShape,
        checkedShape = trailingCheckedShape,
    )

    val colors = if (isPrimary) {
        ButtonDefaults.buttonColors(
            containerColor = FormColors.YellowPrimary,
            contentColor = FormColors.CharcoalInk,
            disabledContainerColor = if (loading) FormColors.YellowSoft else FormColors.DisabledBg,
            disabledContentColor = if (loading) FormColors.CharcoalInk else FormColors.InkMuted,
        )
    } else {
        val bgColor = if (darkArmed) FormColors.CharcoalInk else FormColors.SurfaceWhite
        val fgColor = if (darkArmed) FormColors.SurfaceWhite else FormColors.CharcoalInk
        ButtonDefaults.buttonColors(
            containerColor = bgColor,
            contentColor = fgColor,
            disabledContainerColor = FormColors.SurfaceWhite.copy(alpha = 0.6f),
            disabledContentColor = FormColors.InkMuted,
        )
    }
    val zeroElevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)

    fun Modifier.neoSplitModifier(
        isLeading: Boolean,
        shadowInnerState: State<Dp>,
        interactive: Boolean,
        pressProgressState: State<Float>,
    ): Modifier = if (isPrimary) {
        this
            .padding(bottom = shadowOffset)
            .then(
                if (interactive) {
                    Modifier.drawBehind {
                        val inner = shadowInnerState.value
                        val shadowShape = if (isLeading) {
                            RoundedCornerShape(
                                topStart = cornerRadius,
                                bottomStart = cornerRadius,
                                topEnd = inner,
                                bottomEnd = inner,
                            )
                        } else {
                            RoundedCornerShape(
                                topStart = inner,
                                bottomStart = inner,
                                topEnd = cornerRadius,
                                bottomEnd = cornerRadius,
                            )
                        }
                        val outline = shadowShape.createOutline(size, layoutDirection, this)
                        translate(top = shadowOffset.toPx()) {
                            drawOutline(outline = outline, color = FormColors.CharcoalInk)
                        }
                    }
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                if (interactive) {
                    translationY = (shadowOffset - 0.5.dp).coerceAtLeast(0.dp).toPx() * pressProgressState.value
                }
            }
    } else {
        this.graphicsLayer {
            val scale = 1f - 0.03f * pressProgressState.value
            scaleX = scale
            scaleY = scale
        }
    }

    SplitButtonLayout(
        modifier = modifier.fillMaxWidth(),
        spacing = spacing,
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = {
                    sound.playButtonTap()
                    onPrimaryClick()
                },
                enabled = leadingInteractive,
                shapes = leadingShapes,
                colors = colors,
                elevation = zeroElevation,
                border = BorderStroke(
                    width = borderWidth,
                    color = if (leadingInteractive || loading || !isPrimary) {
                        if (leadingInteractive || loading) FormColors.CharcoalInk else FormColors.DisabledBorder
                    } else {
                        FormColors.DisabledBorder
                    },
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                interactionSource = leadingInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .neoSplitModifier(
                        isLeading = true,
                        shadowInnerState = leadingShadowInnerState,
                        interactive = leadingInteractive,
                        pressProgressState = leadingPressState,
                    )
                    .height(minHeight),
            ) {
                if (loading) {
                    FormCircularWavyProgress(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        wavelength = 10.dp,
                        color = FormColors.CharcoalInk,
                        trackColor = FormColors.YellowBorder,
                    )
                    Spacer(Modifier.width(iconGap))
                } else if (icon != null) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
                    Spacer(Modifier.width(iconGap))
                }
                Text(
                    text = text,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingButton = {
            Box {
                SplitButtonDefaults.TrailingButton(
                    checked = menuExpanded,
                    onCheckedChange = { open ->
                        if (open && SystemClock.uptimeMillis() - lastMenuDismissedAtMs < 250L) {
                            return@TrailingButton
                        }
                        sound.playButtonTap()
                        menuExpanded = open
                    },
                    enabled = trailingInteractive,
                    shapes = trailingShapes,
                    colors = colors,
                    elevation = zeroElevation,
                    border = BorderStroke(
                        width = borderWidth,
                        color = if (trailingInteractive) FormColors.CharcoalInk else FormColors.DisabledBorder,
                    ),
                    contentPadding = PaddingValues(0.dp),
                    interactionSource = trailingInteraction,
                    modifier = Modifier
                        .width(trailingWidth)
                        .neoSplitModifier(
                            isLeading = false,
                            shadowInnerState = trailingShadowInnerState,
                            interactive = trailingInteractive,
                            pressProgressState = trailingPressState,
                        )
                        .height(minHeight)
                        .semantics { contentDescription = trailingContentDescription },
                ) {
                    Icon(
                        imageVector = FormIcons.ChevronDown,
                        contentDescription = null,
                        modifier = Modifier
                            .size(iconSize.coerceAtMost(28.dp))
                            .graphicsLayer { rotationZ = chevronRotationState.value },
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = {
                        menuExpanded = false
                        lastMenuDismissedAtMs = SystemClock.uptimeMillis()
                    },
                    offset = DpOffset(x = 0.dp, y = 6.dp),
                    properties = PopupProperties(
                        focusable = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = true,
                    ),
                    shape = RoundedCornerShape(20.dp),
                    containerColor = FormColors.SurfaceWhite,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border = BorderStroke(2.dp, FormColors.CharcoalInk),
                ) {
                    menuItems.forEach { item ->
                        DropdownMenuItem(
                            enabled = item.enabled,
                            onClick = {
                                sound.playButtonTap()
                                menuExpanded = false
                                item.onClick()
                            },
                            leadingIcon = item.icon?.let { itemIcon ->
                                {
                                    Icon(
                                        imageVector = itemIcon,
                                        contentDescription = null,
                                        tint = when {
                                            !item.enabled -> FormColors.InkMuted
                                            item.destructive -> FormColors.Danger
                                            else -> FormColors.CharcoalInk
                                        },
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            },
                            text = {
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = item.label,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            !item.enabled -> FormColors.InkMuted
                                            item.destructive -> FormColors.Danger
                                            else -> FormColors.CharcoalInk
                                        },
                                    )
                                    item.subtitle?.let { sub ->
                                        Text(
                                            text = sub,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            color = FormColors.InkSecondary,
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.heightIn(min = 56.dp),
                        )
                    }
                }
            }
        },
    )
}
