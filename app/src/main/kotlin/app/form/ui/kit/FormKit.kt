package app.form.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography

enum class MetricStatus {
    NORMAL,
    HIGH,
    LOW,
    NA,
}

enum class KeypadMode {
    PHONE,
    PIN,
    IME,
}

/**
 * Tactile Neo-Brutalist primary CTA with zero blurred shadow cost (uses solid drawBehind offset).
 */
@Composable
fun FormPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    minHeight: Dp = 80.dp,
    cornerRadius: Dp = 24.dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    fontSize: TextUnit = 23.sp,
    iconSize: Dp = 30.dp,
    iconGap: Dp = 10.dp,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    val interactive = enabled && !loading
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressProgressState = animateFloatAsState(
        targetValue = if (pressed && interactive) 1f else 0f,
        animationSpec = FormMotion.pressSpec(reduceMotion, pressed),
        label = "primary_btn_press",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val shadowModifier = if (interactive) {
        modifier
            .padding(bottom = shadowOffset)
            .drawBehind {
                val radius = cornerRadius.toPx()
                drawRoundRect(
                    color = FormColors.CharcoalInk,
                    topLeft = Offset(0f, shadowOffset.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            .graphicsLayer {
                translationY = (shadowOffset - 0.5.dp).coerceAtLeast(0.dp).toPx() * pressProgressState.value
            }
    } else {
        modifier.padding(bottom = shadowOffset)
    }

    Button(
        onClick = {
            sound.playButtonTap()
            onClick()
        },
        enabled = interactive,
        interactionSource = interactionSource,
        modifier = shadowModifier
            .fillMaxWidth()
            .height(minHeight),
        shape = shape,
        border = BorderStroke(
            width = borderWidth,
            color = if (interactive || loading) FormColors.CharcoalInk else FormColors.DisabledBorder,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = FormColors.YellowPrimary,
            contentColor = FormColors.CharcoalInk,
            disabledContainerColor = if (loading) FormColors.YellowSoft else FormColors.DisabledBg,
            disabledContentColor = if (loading) FormColors.CharcoalInk else FormColors.InkMuted,
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
    ) {
        if (loading) {
            FormCircularWavyProgress(
                modifier = Modifier.size(24.dp),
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
        if (!loading && trailingIcon != null) {
            Spacer(Modifier.width(iconGap))
            Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
fun FormSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    dashedBorder: Boolean = false,
    darkArmed: Boolean = false,
    minHeight: Dp = 64.dp,
    cornerRadius: Dp = 22.dp,
    fontSize: TextUnit = 19.sp,
    iconSize: Dp = 24.dp,
    iconGap: Dp = 8.dp,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = FormMotion.pressSpec(reduceMotion, pressed),
        label = "secondary_btn_press",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = if (darkArmed) FormColors.CharcoalInk else FormColors.SurfaceWhite
    val fgColor = if (darkArmed) FormColors.SurfaceWhite else FormColors.CharcoalInk
    val borderMod = if (dashedBorder && !darkArmed) {
        modifier.drawDashedRoundBorder(cornerRadius, FormColors.CharcoalInk, 2.dp)
    } else {
        modifier
    }

    OutlinedButton(
        onClick = {
            sound.playButtonTap()
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = borderMod
            .graphicsLayer {
                val scale = pressScaleState.value
                scaleX = scale
                scaleY = scale
            }
            .height(minHeight),
        shape = shape,
        border = if (dashedBorder && !darkArmed) null else BorderStroke(2.dp, FormColors.CharcoalInk),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bgColor,
            contentColor = fgColor,
            disabledContainerColor = FormColors.SurfaceWhite.copy(alpha = 0.6f),
            disabledContentColor = FormColors.InkMuted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
            Spacer(Modifier.width(iconGap))
        }
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FormSurfaceCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = FormColors.SurfaceWhite,
    cornerRadius: Dp = 24.dp,
    padding: PaddingValues = PaddingValues(18.dp),
    borderStroke: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
        border = borderStroke,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun FormWarningBanner(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = FormIcons.Info,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FormColors.SurfaceWhite)
            .drawDashedRoundBorder(14.dp, FormColors.CharcoalInk, 2.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = FormColors.CharcoalInk)
    }
}

@Composable
fun FormCautionBanner(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(FormColors.SurfaceWhite)
            .border(2.5.dp, FormColors.CharcoalInk, RoundedCornerShape(18.dp))
            .padding(horizontal = 15.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = FormIcons.WarningFilled,
            contentDescription = null,
            tint = FormColors.CharcoalInk,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(28.dp),
        )
        Text(
            text = text,
            fontSize = 16.5.sp,
            lineHeight = 23.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = FormColors.CharcoalInk,
        )
    }
}

/**
 * Accessible status pill that stays distinguishable even without color (border style + prefix symbol).
 */
@Composable
fun FormStatusPill(
    label: String,
    status: MetricStatus,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(999.dp)
    val bg = if (status == MetricStatus.HIGH) FormColors.CharcoalInk else FormColors.SurfaceWhite
    val fg = when (status) {
        MetricStatus.HIGH -> FormColors.SurfaceWhite
        MetricStatus.NA -> FormColors.InkMuted
        else -> FormColors.CharcoalInk
    }
    val borderColor = if (status == MetricStatus.NA) FormColors.DisabledBorder else FormColors.CharcoalInk
    val shapeMod = modifier
        .clip(shape)
        .background(bg)
    val borderedMod = when (status) {
        MetricStatus.LOW -> shapeMod.drawDashedRoundBorder(20.dp, borderColor, 2.dp)
        MetricStatus.HIGH -> shapeMod
        else -> shapeMod.border(2.dp, borderColor, shape)
    }

    Box(
        modifier = borderedMod
            .padding(horizontal = 10.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun FormSegmentedControl(
    options: List<Pair<String, ImageVector?>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = FormColors.SurfaceWhite,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEachIndexed { idx, (label, icon) ->
            val selected = idx == selectedIndex
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val pressScaleState = animateFloatAsState(
                targetValue = if (pressed) 0.96f else 1f,
                animationSpec = FormMotion.pressSpec(reduceMotion, pressed),
                label = "segment_press_$idx",
            )
            val bg = if (selected) FormColors.YellowPrimary else Color.Transparent
            val innerShape = RoundedCornerShape(14.dp)
            val borderMod = if (selected) {
                Modifier.border(2.dp, FormColors.CharcoalInk, innerShape)
            } else {
                Modifier
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .graphicsLayer {
                        val scale = pressScaleState.value
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(innerShape)
                    .background(bg)
                    .then(borderMod)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Tab,
                    ) {
                        sound.playButtonTap()
                        onSelect(idx)
                    }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = FormColors.CharcoalInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun FormNumericKeypad(
    mode: KeypadMode,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    onClearOrConfirm: () -> Unit = {},
    clearLabel: String = "ล้าง",
    backspaceActive: Boolean = false,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("FN", "0", "DEL"),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { key ->
                    if (key == "FN" && mode == KeypadMode.PHONE) {
                        // Phone keypad leaves bottom-left intentionally blank so users cannot accidentally clear 10 digits.
                        Spacer(Modifier.weight(1f).height(68.dp))
                    } else {
                        val isDel = key == "DEL"
                        val isFn = key == "FN"
                        val highlightDel = isDel && (mode == KeypadMode.IME || backspaceActive)
                        val baseBg = when {
                            highlightDel -> FormColors.YellowPrimary
                            isDel -> FormColors.YellowSoft
                            isFn && mode == KeypadMode.IME -> FormColors.ImeTrayBg
                            isFn -> FormColors.YellowSoft
                            else -> FormColors.SurfaceWhite
                        }
                        val keyInteraction = remember { MutableInteractionSource() }
                        val keyPressed by keyInteraction.collectIsPressedAsState()
                        val keyPressProgressState = animateFloatAsState(
                            targetValue = if (keyPressed) 1f else 0f,
                            animationSpec = if (reduceMotion) snap() else tween(100, easing = FormMotion.EaseOutStrong),
                            label = "keypad_press_$key",
                        )
                        val bg = if (keyPressed) FormColors.YellowSoft else baseBg
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .drawBehind {
                                    val r = 18.dp.toPx()
                                    val shadowCol = if (highlightDel) FormColors.CharcoalInk else FormColors.KeyShadow
                                    drawRoundRect(
                                        color = shadowCol,
                                        topLeft = Offset(0f, 3.dp.toPx()),
                                        size = size,
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                }
                                .graphicsLayer {
                                    translationY = 2.dp.toPx() * keyPressProgressState.value
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(bg)
                                .clickable(
                                    interactionSource = keyInteraction,
                                    indication = LocalIndication.current,
                                ) {
                                    sound.playButtonTap()
                                    when {
                                        isDel && mode == KeypadMode.IME -> onClearOrConfirm()
                                        isDel -> onBackspace()
                                        isFn && mode == KeypadMode.IME -> onBackspace()
                                        isFn -> onClearOrConfirm()
                                        else -> onDigit(key[0])
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                (isDel && mode != KeypadMode.IME) || (isFn && mode == KeypadMode.IME) ->
                                    Icon(FormIcons.Backspace, contentDescription = "Delete", tint = FormColors.CharcoalInk, modifier = Modifier.size(28.dp))
                                isDel && mode == KeypadMode.IME ->
                                    Icon(FormIcons.Check, contentDescription = "Confirm", tint = FormColors.CharcoalInk, modifier = Modifier.size(30.dp))
                                isFn ->
                                    Text(clearLabel, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                                else ->
                                    Text(key, style = FormNumericTypography.keypadDigit, color = FormColors.CharcoalInk)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FormToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    val trackColorState = animateColorAsState(
        targetValue = if (checked) FormColors.YellowPrimary else FormColors.SurfaceWhite,
        animationSpec = if (reduceMotion) snap() else tween(150),
        label = "switch_track_color",
    )
    val thumbProgressState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(FormMotion.DURATION_TOGGLE_MS, easing = FormMotion.EaseOutStrong),
        label = "switch_thumb_pos",
    )
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 62.dp, minHeight = 52.dp)
            .clickable(role = Role.Switch) {
                sound.playButtonTap()
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 62.dp, height = 36.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(trackColorState.value) }
                .border(2.dp, FormColors.CharcoalInk, CircleShape)
                .padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = thumbProgressState.value * 28.dp.toPx()
                    }
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(FormColors.CharcoalInk),
            )
        }
    }
}

@Composable
fun formOutlinedFieldColors(): TextFieldColors {
    val ink = MaterialTheme.colorScheme.onSurface
    val border = MaterialTheme.colorScheme.outlineVariant
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = ink,
        unfocusedTextColor = ink,
        focusedLabelColor = ink,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedBorderColor = ink,
        unfocusedBorderColor = border,
        cursorColor = ink,
    )
}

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
                    onDismissRequest = { menuExpanded = false },
                    offset = DpOffset(x = 0.dp, y = 6.dp),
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

/**
 * Material 3 1.5.0 [LinearWavyProgressIndicator] styled for FORM with automatic reduced-motion
 * flattening (`amplitude = 0f`, `waveSpeed = 0.dp` when reduced motion is active).
 */
@Composable
fun FormWavyProgressBar(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    color: Color = FormColors.CharcoalInk,
    trackColor: Color = FormColors.YellowSoft,
    strokeWidth: Dp = 4.dp,
    wavelength: Dp = 28.dp,
    amplitude: Float = 1f,
) {
    val reduceMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val stroke = remember(strokeWidth, density) {
        Stroke(width = with(density) { strokeWidth.toPx() }, cap = StrokeCap.Round)
    }
    val effectiveAmplitude = if (reduceMotion) 0f else amplitude.coerceIn(0f, 1f)

    if (progress != null) {
        if (reduceMotion || effectiveAmplitude == 0f) {
            LinearWavyProgressIndicator(
                progress = progress,
                modifier = modifier,
                color = color,
                trackColor = trackColor,
                stroke = stroke,
                trackStroke = stroke,
                amplitude = { 0f },
                wavelength = wavelength,
                waveSpeed = 0.dp,
            )
        } else {
            LinearWavyProgressIndicator(
                progress = progress,
                modifier = modifier,
                color = color,
                trackColor = trackColor,
                stroke = stroke,
                trackStroke = stroke,
                amplitude = { effectiveAmplitude },
                wavelength = wavelength,
            )
        }
    } else {
        if (reduceMotion || effectiveAmplitude == 0f) {
            LinearWavyProgressIndicator(
                modifier = modifier,
                color = color,
                trackColor = trackColor,
                stroke = stroke,
                trackStroke = stroke,
                amplitude = 0f,
                wavelength = wavelength,
                waveSpeed = 0.dp,
            )
        } else {
            LinearWavyProgressIndicator(
                modifier = modifier,
                color = color,
                trackColor = trackColor,
                stroke = stroke,
                trackStroke = stroke,
                amplitude = effectiveAmplitude,
                wavelength = wavelength,
            )
        }
    }
}

/**
 * Material 3 1.5.0 [CircularWavyProgressIndicator] styled for FORM with automatic reduced-motion
 * flattening. Never place on Standby screens.
 */
@Composable
fun FormCircularWavyProgress(
    modifier: Modifier = Modifier,
    color: Color = FormColors.CharcoalInk,
    trackColor: Color = FormColors.YellowSoft,
    strokeWidth: Dp = 4.dp,
    wavelength: Dp = 22.dp,
    amplitude: Float = 1f,
) {
    val reduceMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val stroke = remember(strokeWidth, density) {
        Stroke(width = with(density) { strokeWidth.toPx() }, cap = StrokeCap.Round)
    }
    if (reduceMotion) {
        CircularWavyProgressIndicator(
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            stroke = stroke,
            trackStroke = stroke,
            amplitude = 0f,
            wavelength = wavelength,
            waveSpeed = 0.dp,
        )
    } else {
        CircularWavyProgressIndicator(
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            stroke = stroke,
            trackStroke = stroke,
            amplitude = amplitude.coerceIn(0f, 1f),
            wavelength = wavelength,
        )
    }
}

private val DASH_BORDER_EFFECT = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)

fun Modifier.drawDashedRoundBorder(
    cornerRadius: Dp,
    color: Color,
    strokeWidth: Dp,
): Modifier = drawWithContent {
    drawContent()
    val px = strokeWidth.toPx()
    val inset = px / 2f
    val rad = (cornerRadius.toPx() - inset).coerceAtLeast(0f)
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size((size.width - px).coerceAtLeast(0f), (size.height - px).coerceAtLeast(0f)),
        style = Stroke(
            width = px,
            pathEffect = DASH_BORDER_EFFECT,
        ),
        cornerRadius = CornerRadius(rad, rad),
    )
}
