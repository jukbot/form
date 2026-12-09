package app.form.ui.kit

import android.os.SystemClock
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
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
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = if (menuExpanded) FormMotion.DURATION_ENTER_MS else FormMotion.DURATION_EXIT_MS,
                easing = FormMotion.EaseOutStrong,
            )
        },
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

                FormSplitDropdownMenu(
                    expanded = menuExpanded,
                    menuItems = menuItems,
                    reduceMotion = reduceMotion,
                    onDismissRequest = {
                        menuExpanded = false
                        lastMenuDismissedAtMs = SystemClock.uptimeMillis()
                    },
                    onItemClick = { item ->
                        sound.playButtonTap()
                        menuExpanded = false
                        item.onClick()
                    },
                )
            }
        },
    )
}

private val MENU_OUTER_RADIUS = 22.dp
private val MENU_CONTAINER_PADDING = 8.dp
private val MENU_ITEM_RADIUS = 14.dp
private val MENU_TRAVEL_DP = 8.dp
private val MENU_GAP_DP = 10.dp
private val MENU_SCREEN_MARGIN_DP = 16.dp
private val MENU_MIN_WIDTH_DP = 260.dp
private val MENU_MAX_WIDTH_DP = 396.dp

@Immutable
private data class SplitMenuPlacement(
    val transformOrigin: TransformOrigin,
    val opensAbove: Boolean,
)

private class SplitMenuPositionProvider(
    private val desiredGapPx: Int,
    private val travelBufferPx: Int,
    private val screenMarginPx: Int,
    private val onPlacementCalculated: (SplitMenuPlacement) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - screenMarginPx).coerceAtLeast(screenMarginPx)
        val preferredX = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val x = preferredX.coerceIn(screenMarginPx, maxX)

        val visibleCardHeight = (popupContentSize.height - travelBufferPx * 2).coerceAtLeast(0)
        val gapAdjustment = desiredGapPx - travelBufferPx

        val fitsBelow = anchorBounds.bottom + desiredGapPx + visibleCardHeight <= windowSize.height - screenMarginPx
        val fitsAbove = anchorBounds.top - desiredGapPx - visibleCardHeight >= screenMarginPx

        val opensAbove = when {
            fitsBelow -> false
            fitsAbove -> true
            else -> anchorBounds.top > (windowSize.height - anchorBounds.bottom)
        }

        val rawY = if (opensAbove) {
            anchorBounds.top - popupContentSize.height - gapAdjustment
        } else {
            anchorBounds.bottom + gapAdjustment
        }
        val minY = screenMarginPx - travelBufferPx
        val maxY = (windowSize.height - popupContentSize.height - screenMarginPx + travelBufferPx)
            .coerceAtLeast(minY)
        val y = rawY.coerceIn(minY, maxY)

        val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2f
        val pivotX = if (popupContentSize.width > 0) {
            ((anchorCenterX - x) / popupContentSize.width.toFloat()).coerceIn(0.08f, 0.92f)
        } else {
            0.9f
        }
        val pivotY = if (opensAbove) 1f else 0f
        onPlacementCalculated(
            SplitMenuPlacement(
                transformOrigin = TransformOrigin(pivotX, pivotY),
                opensAbove = opensAbove,
            ),
        )

        return IntOffset(x, y)
    }
}

@Composable
private fun FormSplitDropdownMenu(
    expanded: Boolean,
    menuItems: List<FormSplitMenuItem>,
    reduceMotion: Boolean,
    onDismissRequest: () -> Unit,
    onItemClick: (FormSplitMenuItem) -> Unit,
) {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded

    if (!expandedState.currentState && !expandedState.targetState) return

    val density = LocalDensity.current
    val placementState = remember {
        mutableStateOf(
            SplitMenuPlacement(
                transformOrigin = TransformOrigin(0.9f, 1f),
                opensAbove = true,
            ),
        )
    }
    val positionProvider = remember(density) {
        with(density) {
            SplitMenuPositionProvider(
                desiredGapPx = MENU_GAP_DP.roundToPx(),
                travelBufferPx = MENU_TRAVEL_DP.roundToPx(),
                screenMarginPx = MENU_SCREEN_MARGIN_DP.roundToPx(),
                onPlacementCalculated = { placement ->
                    if (placementState.value != placement) {
                        placementState.value = placement
                    }
                },
            )
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        val transition = rememberTransition(expandedState, label = "split_menu_transition")

        val alphaState = transition.animateFloat(
            transitionSpec = {
                if (targetState) {
                    tween(
                        durationMillis = if (reduceMotion) 120 else FormMotion.DURATION_ENTER_MS,
                        easing = FormMotion.EaseOutStrong,
                    )
                } else {
                    tween(
                        durationMillis = if (reduceMotion) 100 else FormMotion.DURATION_EXIT_MS,
                        easing = FormMotion.EaseOutStrong,
                    )
                }
            },
            label = "split_menu_alpha",
        ) { isOpen -> if (isOpen) 1f else 0f }

        val scaleState = transition.animateFloat(
            transitionSpec = {
                if (reduceMotion) {
                    snap()
                } else if (targetState) {
                    tween(FormMotion.DURATION_ENTER_MS, easing = FormMotion.EaseOutStrong)
                } else {
                    tween(FormMotion.DURATION_EXIT_MS, easing = FormMotion.EaseOutStrong)
                }
            },
            label = "split_menu_scale",
        ) { isOpen -> if (isOpen || reduceMotion) 1f else 0.95f }

        val travelProgressState = transition.animateFloat(
            transitionSpec = {
                if (reduceMotion) {
                    snap()
                } else if (targetState) {
                    tween(FormMotion.DURATION_ENTER_MS, easing = FormMotion.EaseOutStrong)
                } else {
                    tween(FormMotion.DURATION_EXIT_MS, easing = FormMotion.EaseOutStrong)
                }
            },
            label = "split_menu_travel",
        ) { isOpen -> if (isOpen || reduceMotion) 0f else 1f }

        val travelPx = with(density) { MENU_TRAVEL_DP.toPx() }

        Box(modifier = Modifier.padding(vertical = MENU_TRAVEL_DP)) {
            Surface(
                shape = RoundedCornerShape(MENU_OUTER_RADIUS),
                color = FormColors.SurfaceWhite,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(2.dp, FormColors.CharcoalInk),
                modifier = Modifier
                    .widthIn(min = MENU_MIN_WIDTH_DP, max = MENU_MAX_WIDTH_DP)
                    .graphicsLayer {
                        val placement = placementState.value
                        val directionSign = if (placement.opensAbove) 1f else -1f
                        alpha = alphaState.value
                        scaleX = scaleState.value
                        scaleY = scaleState.value
                        translationY = directionSign * travelPx * travelProgressState.value
                        transformOrigin = placement.transformOrigin
                    },
            ) {
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .padding(MENU_CONTAINER_PADDING),
                ) {
                    menuItems.forEachIndexed { index, item ->
                        FormSplitMenuRow(
                            item = item,
                            menuOpen = expanded,
                            reduceMotion = reduceMotion,
                            onItemSelected = { onItemClick(item) },
                        )
                        if (index < menuItems.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                thickness = 1.dp,
                                color = FormColors.DividerWarm,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormSplitMenuRow(
    item: FormSplitMenuItem,
    menuOpen: Boolean,
    reduceMotion: Boolean,
    onItemSelected: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = item.enabled && menuOpen
    val pressProgressState = animateFloatAsState(
        targetValue = if (pressed && interactive) 1f else 0f,
        animationSpec = FormMotion.pressSpec(reduceMotion, pressed),
        label = "split_menu_item_press",
    )
    val highlightColor = if (item.destructive) FormColors.DangerSoft else FormColors.CreamBg
    val itemShape = RoundedCornerShape(MENU_ITEM_RADIUS)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = 1f - 0.02f * pressProgressState.value
                scaleX = scale
                scaleY = scale
            }
            .clip(itemShape)
            .drawBehind {
                val p = pressProgressState.value
                if (p > 0.001f) {
                    drawRect(color = highlightColor.copy(alpha = p))
                }
            }
            .clickable(
                enabled = interactive,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onItemSelected,
            )
            .heightIn(min = 58.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = if (item.subtitle != null) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item.icon?.let { itemIcon ->
            Icon(
                imageVector = itemIcon,
                contentDescription = null,
                tint = when {
                    !item.enabled -> FormColors.InkMuted
                    item.destructive -> FormColors.Danger
                    else -> FormColors.CharcoalInk
                },
                modifier = Modifier
                    .padding(top = if (item.subtitle != null) 2.dp else 0.dp)
                    .size(24.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.label,
                fontSize = 17.sp,
                lineHeight = 23.sp,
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
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = if (item.enabled) FormColors.InkSecondary else FormColors.InkMuted,
                )
            }
        }
    }
}
