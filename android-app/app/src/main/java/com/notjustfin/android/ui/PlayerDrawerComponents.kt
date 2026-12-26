@file:OptIn(ExperimentalComposeUiApi::class)

package com.notjustfin.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.AbLoopState
import com.notjustfin.android.data.ChapterInfo
import com.notjustfin.android.data.JellyfinItem
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.player.ActivePlayerEngine
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.HdmiAudioCapabilitySummary
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.FocusHaloWhite
import com.notjustfin.android.ui.theme.GlassSurface
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
internal fun DrawerSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        color = TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
internal fun MediaInfoRow(label: String, value: String) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isTv) {
                    Modifier
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        }
                        .focusable(interactionSource = interactionSource)
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (focused && isTv) FocusHaloWhite else CarbonElevated.copy(alpha = 0.55f)
            )
            .border(
                width = if (focused && isTv) 2.dp else 0.dp,
                color = if (focused && isTv) FocusHaloWhite else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 14.dp, vertical = if (isTv) 11.dp else 10.dp)
    ) {
        Text(
            text = label,
            color = if (focused && isTv) ObsidianBg.copy(alpha = 0.72f) else TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = if (focused && isTv) ObsidianBg else TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (focused && isTv) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DrawerChapterRow(
    title: String,
    timeLabel: String,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            focused && isTv -> 1.025f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chapterRowScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused && isTv) FocusHaloWhite else CarbonElevated.copy(alpha = 0.65f),
        label = "chapterRowBg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isTv) {
                    Modifier.focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = if (focused && isTv) 2.dp else 0.dp,
                color = if (focused && isTv) FocusHaloWhite else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = if (isTv) 13.dp else 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = if (focused && isTv) ObsidianBg else TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (focused && isTv) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = timeLabel,
            color = if (focused && isTv) ObsidianBg else CinemaAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun DrawerOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            focused && isTv -> 1.025f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "drawerRowScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            selected -> CinemaAmber.copy(alpha = 0.18f)
            else -> CarbonElevated.copy(alpha = 0.55f)
        },
        label = "drawerRowBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> ObsidianBg
            selected -> CinemaAmber
            else -> TextPrimary
        },
        label = "drawerRowFg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused && isTv && selected -> CinemaAmber
            focused && isTv -> FocusHaloWhite
            selected -> CinemaAmber.copy(alpha = 0.50f)
            else -> Color.Transparent
        },
        label = "drawerRowBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isTv) {
                    Modifier.focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = if (focused && isTv) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = if (isTv) 14.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isTv) 14.sp else 13.sp,
            fontWeight = if (selected || (focused && isTv)) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Default.Check,
                contentDescription = "Selected",
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun DrawerMiniPill(
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            focused && isTv -> 1.07f
            else -> 1f
        },
        label = "drawerMiniScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            highlight -> CinemaAmber.copy(alpha = 0.22f)
            else -> CarbonSurface
        },
        label = "drawerMiniBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> ObsidianBg
            highlight -> CinemaAmber
            else -> TextPrimary
        },
        label = "drawerMiniFg"
    )

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (focused && isTv) 2.dp else 1.dp,
            color = when {
                focused && isTv -> FocusHaloWhite
                highlight -> CinemaAmber.copy(alpha = 0.6f)
                else -> HairlineBorder
            }
        ),
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isTv) 12.sp else 11.sp,
            fontWeight = if (focused && isTv) FontWeight.Bold else FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = if (isTv) 8.dp else 6.dp)
        )
    }
}

@Composable
internal fun DrawerChipButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.95f
            focused && isTv -> 1.06f
            else -> 1f
        },
        label = "drawerChipScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            selected -> CinemaAmber
            else -> CarbonElevated.copy(alpha = 0.65f)
        },
        label = "drawerChipBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> ObsidianBg
            selected -> ObsidianBg
            else -> TextPrimary
        },
        label = "drawerChipFg"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (focused && isTv) 2.dp else 1.dp,
                color = when {
                    focused && isTv && selected -> CinemaAmber
                    focused && isTv -> FocusHaloWhite
                    selected -> CinemaAmber
                    else -> HairlineBorder
                },
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = if (isTv) 10.dp else 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isTv) 12.sp else 11.sp,
            fontWeight = if (selected || (focused && isTv)) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
