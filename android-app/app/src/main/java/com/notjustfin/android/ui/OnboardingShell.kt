package com.notjustfin.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigo
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.ExpressiveIndigoGlow
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary

private data class WizardStepMeta(
    val number: Int,
    val title: String,
    val subtitle: String
)

private val OnboardingWizardSteps = listOf(
    WizardStepMeta(1, "Choose Source", "Jellyfin, SMB, or both"),
    WizardStepMeta(2, "Connect Media", "Sign in or link shares"),
    WizardStepMeta(3, "Start Watching", "Posters, sync & playback")
)

/**
 * Shared Material 3 Expressive onboarding wizard container.
 * - On Android TV / Google TV: renders a spacious 2-pane split layout (Left: live step guide & contextual tip; Right: focused action form).
 * - On Phones & Tablets: adapts into a sleek centered single-column Expressive card with compact step indicator and keyboard-safe scrolling.
 */
@Composable
internal fun OnboardingWizardShell(
    currentStep: Int,
    title: String,
    subtitle: String,
    tipTitle: String,
    tipBody: String,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    backFocusRequester: FocusRequester? = null,
    backDownFocusRequester: FocusRequester? = null,
    backRightFocusRequester: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isTv = LocalIsTv.current
    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            ExpressiveIndigoGlow,
            Color(0xFF0C1124),
            ObsidianBg
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (isTv) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 40.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pane: Brand, Title, Live 3-Step Rail, Contextual Tip & Remote Guide
                Surface(
                    color = CarbonSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .weight(0.41f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(26.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                NotJustFinBrandBadge(sizeDp = 42)
                                Text(
                                    text = "NotJustFin",
                                    color = TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp
                                )
                            }

                            if (onBack != null) {
                                val backMod = Modifier
                                    .then(if (backFocusRequester != null) Modifier.focusRequester(backFocusRequester) else Modifier)
                                    .focusProperties {
                                        if (backDownFocusRequester != null) down = backDownFocusRequester
                                        if (backRightFocusRequester != null) right = backRightFocusRequester
                                    }
                                ExpressiveBackPill(
                                    label = backLabel,
                                    onClick = onBack,
                                    modifier = backMod
                                )
                            }
                        }

                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = subtitle,
                            color = TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )

                        Spacer(Modifier.height(22.dp))

                        // Live 3-Step Vertical Wizard Rail
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OnboardingWizardSteps.forEach { step ->
                                WizardStepRow(
                                    step = step,
                                    currentStep = currentStep
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.height(14.dp))

                        // Dynamic Contextual Tip Card (updates live with TV D-pad focus)
                        Surface(
                            color = ExpressiveIndigoGlow.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, ExpressiveIndigo.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Text(
                                    text = tipTitle,
                                    color = ElectricCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tipBody,
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "D-Pad Move   ·   OK Select   ·   Back Return",
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Right Pane: Spacious Interactive Form / Options Container
                Surface(
                    color = CarbonSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .weight(0.59f)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 32.dp, vertical = 28.dp),
                            verticalArrangement = Arrangement.Center,
                            content = content
                        )
                    }
                }
            }
        } else {
            // Phone & Tablet Adaptive Layout
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onBack != null) {
                            val backMod = Modifier
                                .then(if (backFocusRequester != null) Modifier.focusRequester(backFocusRequester) else Modifier)
                                .focusProperties {
                                    if (backDownFocusRequester != null) down = backDownFocusRequester
                                }
                            GlassIconButton(
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = backLabel,
                                onClick = onBack,
                                modifier = backMod
                            )
                        } else {
                            NotJustFinBrandBadge(sizeDp = 42)
                        }

                        CompactStepPill(currentStep = currentStep)
                    }

                    Spacer(Modifier.height(20.dp))

                    if (onBack != null) {
                        NotJustFinBrandBadge(sizeDp = 48)
                        Spacer(Modifier.height(14.dp))
                    }

                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )

                    Spacer(Modifier.height(22.dp))

                    Surface(
                        color = CarbonSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            content = content
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun NotJustFinBrandBadge(sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.32f).dp))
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
            modifier = Modifier.size((sizeDp * 0.58f).dp)
        )
    }
}

@Composable
private fun ExpressiveBackPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .bouncyClickable(
                scaleDown = 0.94f,
                focusShape = shape,
                focusScale = 1.05f,
                onClick = onClick
            )
            .clip(shape)
            .background(CarbonElevated)
            .border(1.dp, HairlineBorder, shape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = label,
                tint = TextPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun WizardStepRow(
    step: WizardStepMeta,
    currentStep: Int
) {
    val isDone = step.number < currentStep
    val isActive = step.number == currentStep

    val rowBg = when {
        isActive -> ExpressiveIndigoContainer
        else -> Color.Transparent
    }
    val rowBorder = when {
        isActive -> BorderStroke(1.dp, ExpressiveIndigo.copy(alpha = 0.55f))
        else -> null
    }

    Surface(
        color = rowBg,
        shape = RoundedCornerShape(16.dp),
        border = rowBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isDone -> ElectricCyan
                            isActive -> ElectricCyan
                            else -> CarbonElevated
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isDone) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = ObsidianBg,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = step.number.toString(),
                        color = if (isActive) ObsidianBg else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.title,
                    color = if (isActive || isDone) TextPrimary else TextMuted,
                    fontSize = 13.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold
                )
                Text(
                    text = step.subtitle,
                    color = if (isActive) TextSecondary else TextMuted,
                    fontSize = 11.sp
                )
            }
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ElectricCyan)
                )
            }
        }
    }
}

@Composable
private fun CompactStepPill(currentStep: Int) {
    Surface(
        color = ExpressiveIndigoContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ExpressiveIndigo.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Step $currentStep of 3",
                color = ElectricCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (index in 1..3) {
                    Box(
                        modifier = Modifier
                            .size(width = if (index == currentStep) 14.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    index <= currentStep -> ElectricCyan
                                    else -> TextMuted.copy(alpha = 0.4f)
                                }
                            )
                    )
                }
            }
        }
    }
}
