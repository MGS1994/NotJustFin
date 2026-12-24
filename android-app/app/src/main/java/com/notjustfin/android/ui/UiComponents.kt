package com.notjustfin.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigo
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.FocusHaloWhite
import com.notjustfin.android.ui.theme.GlassSurface
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary

/**
 * Tactile spring press scale + high-contrast Luminous White Android TV / Google TV D-pad focus halo.
 * Using pure luminous white strictly for TV focus ensures the remote cursor never blends into cyan or indigo fills.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bouncyClickable(
    scaleDown: Float = 0.955f,
    focusShape: Shape = RoundedCornerShape(16.dp),
    focusScale: Float = 1.045f,
    enabled: Boolean = true,
    onFocused: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) {
        if (focused) onFocused?.invoke()
    }

    val targetScale = when {
        !enabled -> 1f
        pressed -> scaleDown
        focused && isTv -> focusScale
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bouncyScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (focused) {
                val outline = focusShape.createOutline(size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = FocusHaloWhite.copy(alpha = 0.08f)
                )
                drawOutline(
                    outline = outline,
                    color = FocusHaloWhite,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
        .then(
            if (onLongClick != null) {
                Modifier
                    .onPreviewKeyEvent { ev ->
                        if (enabled && ev.type == KeyEventType.KeyDown && ev.key == Key.Menu) {
                            onLongClick()
                            true
                        } else false
                    }
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        onLongClick = onLongClick,
                        onClick = onClick
                    )
            } else {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick
                )
            }
        )
}

/**
 * Modern Material 3 Expressive pill button with unmistakable Luminous White TV remote focus halo.
 */
@Composable
fun ExpressiveFocusButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    primary: Boolean = true,
    onFocused: (() -> Unit)? = null
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) {
        if (focused) onFocused?.invoke()
    }

    val scale by animateFloatAsState(
        targetValue = when {
            !enabled -> 1f
            pressed -> 0.96f
            focused && isTv -> 1.04f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "expressiveBtnScale"
    )

    val shape = RoundedCornerShape(18.dp)
    val bgColor = when {
        !enabled -> CarbonElevated.copy(alpha = 0.55f)
        primary && focused -> ElectricCyan
        primary -> ElectricCyan.copy(alpha = 0.92f)
        focused -> ExpressiveIndigoContainer
        else -> CarbonElevated
    }
    val contentColor = when {
        !enabled -> TextMuted
        primary -> ObsidianBg
        else -> TextPrimary
    }

    Box(
        modifier = modifier
            .height(if (isTv) 54.dp else 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = when {
                    focused -> FocusHaloWhite
                    primary -> ElectricCyan
                    else -> HairlineBorder
                },
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CinemaArtwork(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    showShimmer: Boolean = true
) {
    if (url.isBlank()) {
        if (!showShimmer) {
            Box(modifier = modifier)
            return
        }
        Box(
            modifier = modifier.background(
                Brush.linearGradient(
                    colors = listOf(CarbonElevated, CarbonSurface)
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = contentDescription.take(2).uppercase(),
                color = TextMuted,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .crossfade(240)
            .build()
    }
    if (!showShimmer) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
        return
    }
    var isLoading by remember(url) { mutableStateOf(true) }
    Box(modifier = modifier.background(CarbonSurface)) {
        if (isLoading) {
            ShimmerBox(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp)
            )
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            onState = { state ->
                isLoading = state is AsyncImagePainter.State.Loading ||
                    state is AsyncImagePainter.State.Empty
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp)
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val brush = Brush.linearGradient(
        colors = listOf(CarbonSurface, CarbonElevated, CarbonSurface),
        start = Offset(offset, 0f),
        end = Offset(offset + 300f, 220f)
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun HomeSkeletonLoader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 96.dp)
    ) {
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(410.dp),
            shape = RoundedCornerShape(0.dp)
        )
        Spacer(Modifier.height(22.dp))
        ShimmerBox(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .width(160.dp)
                .height(20.dp),
            shape = RoundedCornerShape(6.dp)
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            repeat(3) {
                ShimmerBox(
                    modifier = Modifier
                        .width(126.dp)
                        .aspectRatio(2f / 3f),
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
}

data class DockDestination(
    val id: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Modern floating translucent Expressive glass bottom dock for phones & tablets.
 */
@Composable
fun FloatingGlassDock(
    destinations: List<DockDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, HairlineBorder),
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEach { dest ->
                    val selected = dest.id == selectedId
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) ExpressiveIndigoContainer else Color.Transparent,
                        animationSpec = tween(180),
                        label = "dockPill"
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) ElectricCyan else TextMuted,
                        animationSpec = tween(180),
                        label = "dockTint"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .clickable { onSelect(dest.id) }
                            .padding(vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = dest.label,
                            color = if (selected) TextPrimary else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 10-foot Android TV & Google TV left navigation rail with Expressive Indigo styling and Luminous White focus halos.
 */
/**
 * Auto-collapsing Android TV / Google TV navigation rail.
 * Shrinks to a sleek 74dp icon-only dock while browsing movies/shows, and smoothly expands to 224dp with labels when focused.
 */
@Composable
fun TvNavigationRail(
    destinations: List<DockDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenAccount: () -> Unit,
    activeRailFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    val railWidth by animateDpAsState(
        targetValue = if (isExpanded) 224.dp else 74.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tvRailWidth"
    )

    val itemRequesters = remember(destinations.size) { List(destinations.size) { FocusRequester() } }
    val refreshFocus = remember { FocusRequester() }
    val sourcesFocus = remember { FocusRequester() }

    fun requesterFor(index: Int): FocusRequester {
        val dest = destinations[index]
        return if (dest.id == selectedId && activeRailFocusRequester != null) {
            activeRailFocusRequester
        } else {
            itemRequesters[index]
        }
    }

    Row(
        modifier = modifier
            .fillMaxHeight()
            .width(railWidth)
            .background(Color(0xFF0B1020))
            .onFocusChanged { state -> isExpanded = state.hasFocus }
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // NotJustFin TV Brand Mark
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isExpanded) Arrangement.Start else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isExpanded) 8.dp else 0.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(ExpressiveIndigo, ElectricCyan)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = ObsidianBg,
                        modifier = Modifier.size(22.dp)
                    )
                }
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(130)),
                    exit = fadeOut(tween(70))
                ) {
                    Row {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "NotJustFin",
                            color = TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            destinations.forEachIndexed { index, dest ->
                val selected = dest.id == selectedId
                val rowBg by animateColorAsState(
                    targetValue = if (selected) ExpressiveIndigoContainer else Color.Transparent,
                    animationSpec = tween(160),
                    label = "tvRailBg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) ElectricCyan else TextMuted,
                    animationSpec = tween(160),
                    label = "tvRailTint"
                )
                val rowShape = RoundedCornerShape(16.dp)
                val upTarget = if (index > 0) requesterFor(index - 1) else FocusRequester.Default
                val downTarget = if (index < destinations.lastIndex) requesterFor(index + 1) else refreshFocus

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isExpanded) Arrangement.Start else Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(requesterFor(index))
                        .focusProperties {
                            up = upTarget
                            down = downTarget
                            if (contentFocusRequester != null) right = contentFocusRequester
                        }
                        .bouncyClickable(
                            scaleDown = 0.96f,
                            focusShape = rowShape,
                            focusScale = 1.03f,
                            onClick = { onSelect(dest.id) }
                        )
                        .clip(rowShape)
                        .background(rowBg)
                        .padding(horizontal = if (isExpanded) 13.dp else 0.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = fadeIn(tween(130)),
                        exit = fadeOut(tween(70))
                    ) {
                        Row {
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = dest.label,
                                color = if (selected) TextPrimary else TextMuted,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HairlineBorder)
            )
            Spacer(Modifier.height(4.dp))

            val lastDestRequester = if (destinations.isNotEmpty()) requesterFor(destinations.lastIndex) else FocusRequester.Default

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isExpanded) Arrangement.Start else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(refreshFocus)
                    .focusProperties {
                        up = lastDestRequester
                        down = sourcesFocus
                        if (contentFocusRequester != null) right = contentFocusRequester
                    }
                    .bouncyClickable(
                        scaleDown = 0.96f,
                        focusShape = RoundedCornerShape(16.dp),
                        focusScale = 1.03f,
                        onClick = onRefresh
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .padding(horizontal = if (isExpanded) 13.dp else 0.dp, vertical = 11.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh library",
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp)
                )
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(130)),
                    exit = fadeOut(tween(70))
                ) {
                    Row {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Refresh",
                            color = TextMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isExpanded) Arrangement.Start else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(sourcesFocus)
                    .focusProperties {
                        up = refreshFocus
                        if (contentFocusRequester != null) right = contentFocusRequester
                    }
                    .bouncyClickable(
                        scaleDown = 0.96f,
                        focusShape = RoundedCornerShape(16.dp),
                        focusScale = 1.03f,
                        onClick = onOpenAccount
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .padding(horizontal = if (isExpanded) 13.dp else 0.dp, vertical = 11.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = "Sources and account",
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(130)),
                    exit = fadeOut(tween(70))
                ) {
                    Row {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Sources",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(HairlineBorder)
        )
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .bouncyClickable(
                scaleDown = 0.9f,
                focusShape = CircleShape,
                focusScale = 1.1f,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(CarbonElevated.copy(alpha = 0.78f))
            .border(1.dp, HairlineBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}
