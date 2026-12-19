package io.nekoclient.app.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.nekoclient.app.model.DesignSystem
import io.nekoclient.app.model.EffectIntensity
import io.nekoclient.app.model.VpnState
import io.nekoclient.app.ui.theme.LiquidGlassShaders
import io.nekoclient.app.ui.theme.LocalVisualConfig

/**
 * Full-screen adaptive root backdrop:
 * - Liquid Glass: Live AGSL monochrome caustic light mesh (API 33+) or subtle radial silk fallback.
 * - Material You: Clean Material 3 background surface.
 */
@Composable
fun NekoBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val visual = LocalVisualConfig.current
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        if (visual.designSystem == DesignSystem.LIQUID_GLASS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                visual.effectIntensity != EffectIntensity.LOW
            ) {
                val shader = remember { RuntimeShader(LiquidGlassShaders.LIQUID_BACKDROP_MESH_AGSL) }
                val infinite = rememberInfiniteTransition(label = "backdrop_time")
                val time by if (visual.animationsEnabled) {
                    infinite.animateFloat(
                        initialValue = 0f,
                        targetValue = 62.8318f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(42000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "mesh_t"
                    )
                } else {
                    remember { mutableFloatStateOf(1.2f) }
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    shader.setFloatUniform("resolution", size.width, size.height)
                    shader.setFloatUniform("time", time)
                    shader.setFloatUniform("isDark", if (visual.isDark) 1f else 0f)
                    shader.setFloatUniform("winterGlow", if (visual.seasonalWinterEnabled) 1f else 0f)
                    drawRect(brush = ShaderBrush(shader))
                }
            } else {
                // Lightweight monochrome radial silk fallback for API 26-32 or Low GPU mode
                val glow = if (visual.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glow, Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.25f),
                            radius = size.maxDimension * 0.72f
                        )
                    )
                }
            }
        }
        content()
    }
}

/**
 * Dual-System Surface Card:
 * - Material You: Expressive M3 tonal card with 26.dp corners and hairline border.
 * - Liquid Glass: Multi-layer optical translucent glass with directional specular rim,
 *   inner reflection sheen, winter frost top accent, and optional AGSL refraction on API 33+.
 */
@Composable
fun NekoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    useAgslRefraction: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val visual = LocalVisualConfig.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && visual.animationsEnabled && onClick != null) 0.982f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "card_scale"
    )

    if (visual.designSystem == DesignSystem.MATERIAL_YOU) {
        Surface(
            modifier = modifier
                .scale(scale)
                .then(
                    if (onClick != null) {
                        Modifier.clip(shape).clickable(interactionSource = interactionSource, indication = ripple(), onClick = onClick)
                    } else Modifier
                ),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        // LIQUID GLASS SURFACE
        val isDark = visual.isDark
        val glassFill = Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color(0x36FFFFFF),
                    Color(0x16FFFFFF),
                    Color(0x22FFFFFF)
                )
            } else {
                listOf(
                    Color(0xD9FFFFFF),
                    Color(0xA8F4F4F6),
                    Color(0xCCFFFFFF)
                )
            }
        )
        val rimBrush = Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = if (visual.seasonalWinterEnabled) 0.42f else 0.34f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.22f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color.Black.copy(alpha = 0.08f),
                    Color.Black.copy(alpha = 0.14f)
                )
            }
        )

        var boxSize by remember { mutableStateOf(IntSize.Zero) }
        val agslShader = remember(useAgslRefraction) {
            if (useAgslRefraction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                RuntimeShader(LiquidGlassShaders.GLASS_PANEL_REFRACTION_AGSL)
            } else null
        }

        val effectModifier = if (
            useAgslRefraction &&
            agslShader != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            visual.effectIntensity == EffectIntensity.HIGH &&
            boxSize.width > 0 && boxSize.height > 0
        ) {
            Modifier.graphicsLayer {
                agslShader.setFloatUniform("resolution", boxSize.width.toFloat(), boxSize.height.toFloat())
                agslShader.setFloatUniform("time", 0.5f)
                agslShader.setFloatUniform("intensity", 0.7f)
                agslShader.setFloatUniform("isDark", if (isDark) 1f else 0f)
                renderEffect = LiquidGlassShaders.createGlassPanelRenderEffect(1.5f, agslShader).asComposeRenderEffect()
            }
        } else {
            Modifier
        }

        Box(
            modifier = modifier
                .scale(scale)
                .onSizeChanged { boxSize = it }
                .clip(shape)
                .background(if (isDark) Color(0x990E0E12) else Color(0x99FFFFFF))
                .background(glassFill)
                .border(width = 1.dp, brush = rimBrush, shape = shape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(interactionSource = interactionSource, indication = ripple(), onClick = onClick)
                    } else Modifier
                )
        ) {
            // Subtle inner top specular reflection strip (frost/glass edge highlight)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (isDark) 0.45f else 0.9f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(
                modifier = effectModifier.padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Central Hero VPN Connect Button:
 * - Liquid Glass: Volumetric 3D AGSL glass orb (API 33+) / layered specular glass lens (API 26-32).
 * - Material You: Expressive morphing pill/circle surface with tactile elevation & animated stroke.
 */
@Composable
fun NekoConnectOrb(
    vpnState: VpnState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visual = LocalVisualConfig.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orb_scale"
    )
    val pressDepth by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(160),
        label = "orb_depth"
    )

    val infinite = rememberInfiniteTransition(label = "orb_anim")
    val shaderTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_time"
    )
    val sweepAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "connect_spin"
    )

    val orbSize = 186.dp
    val isActive = vpnState == VpnState.CONNECTED
    val isBusy = vpnState == VpnState.CONNECTING || vpnState == VpnState.DISCONNECTING
    val stateCode = when (vpnState) {
        VpnState.DISCONNECTED -> 0f
        VpnState.CONNECTING, VpnState.DISCONNECTING -> 1f
        VpnState.CONNECTED -> 2f
        VpnState.ERROR -> 3f
    }

    Box(
        modifier = modifier
            .size(orbSize + 24.dp)
            .scale(pressScale)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (visual.designSystem == DesignSystem.LIQUID_GLASS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                visual.effectIntensity != EffectIntensity.LOW
            ) {
                val orbShader = remember { RuntimeShader(LiquidGlassShaders.LIQUID_POWER_ORB_AGSL) }
                Canvas(modifier = Modifier.size(orbSize)) {
                    orbShader.setFloatUniform("resolution", size.width, size.height)
                    orbShader.setFloatUniform("time", if (visual.animationsEnabled) shaderTime else 0f)
                    orbShader.setFloatUniform("stateCode", stateCode)
                    orbShader.setFloatUniform("pressDepth", pressDepth)
                    orbShader.setFloatUniform("isDark", if (visual.isDark) 1f else 0f)
                    drawCircle(brush = ShaderBrush(orbShader), radius = size.minDimension / 2f)
                }
            } else {
                // High-craft glass lens fallback for API 26-32 / Low GPU mode
                val fg = if (visual.isDark) Color.White else Color.Black
                Canvas(modifier = Modifier.size(orbSize)) {
                    val r = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                fg.copy(alpha = if (isActive) 0.28f else 0.12f),
                                fg.copy(alpha = 0.04f)
                            ),
                            center = Offset(center.x - r * 0.25f, center.y - r * 0.25f),
                            radius = r * 1.25f
                        ),
                        radius = r
                    )
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = listOf(fg.copy(alpha = 0.65f), fg.copy(alpha = 0.1f), fg.copy(alpha = 0.4f))
                        ),
                        radius = r - 2f,
                        style = Stroke(width = if (isActive) 3.5f else 2f)
                    )
                    if (isBusy) {
                        drawArc(
                            color = fg,
                            startAngle = sweepAngle,
                            sweepAngle = 95f,
                            useCenter = false,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = "Toggle VPN",
                modifier = Modifier.size(56.dp),
                tint = if (visual.isDark) {
                    Color.White.copy(alpha = if (isActive) 1f else 0.84f)
                } else {
                    if (isActive) Color.White else Color(0xFF09090B)
                }
            )
        } else {
            // MATERIAL YOU EXPRESSIVE MORPH BUTTON
            val cornerPercent by animateIntAsState(
                targetValue = if (isActive) 50 else 32,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "m3_morph"
            )
            val containerColor by animateColorAsState(
                targetValue = when (vpnState) {
                    VpnState.CONNECTED -> MaterialTheme.colorScheme.primary
                    VpnState.ERROR -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                animationSpec = tween(320),
                label = "m3_btn_bg"
            )
            val iconColor by animateColorAsState(
                targetValue = when (vpnState) {
                    VpnState.CONNECTED -> MaterialTheme.colorScheme.onPrimary
                    VpnState.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                animationSpec = tween(320),
                label = "m3_btn_fg"
            )

            Box(contentAlignment = Alignment.Center) {
                if (isBusy) {
                    val strokeColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.size(orbSize + 14.dp)) {
                        drawArc(
                            color = strokeColor,
                            startAngle = sweepAngle,
                            sweepAngle = 110f,
                            useCenter = false,
                            style = Stroke(width = 6f, cap = StrokeCap.Round)
                        )
                    }
                }
                Surface(
                    modifier = Modifier.size(orbSize - 10.dp),
                    shape = RoundedCornerShape(percent = cornerPercent),
                    color = containerColor,
                    tonalElevation = if (isActive) 8.dp else 2.dp,
                    shadowElevation = if (isActive) 10.dp else 0.dp,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Toggle VPN",
                            modifier = Modifier.size(56.dp),
                            tint = iconColor
                        )
                    }
                }
            }
        }
    }
}

data class NekoNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Dual-System Bottom Navigation:
 * - Liquid Glass: Floating sculpted glass pill capsule with luminous active tab indicator.
 * - Material You: Expressive M3 NavigationBar.
 */
@Composable
fun NekoBottomNavigation(
    items: List<NekoNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit
) {
    val visual = LocalVisualConfig.current
    if (visual.designSystem == DesignSystem.MATERIAL_YOU) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            items.forEach { item ->
                val selected = item.route == selectedRoute
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(item.route) },
                    icon = { Icon(item.icon, contentDescription = item.label) },
                    label = {
                        Text(
                            text = item.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }
    } else {
        // Floating Liquid Glass Capsule Navigation
        val isDark = visual.isDark
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(if (isDark) Color(0xCC111116) else Color(0xE6FFFFFF))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(Color(0x2EFFFFFF), Color(0x0DFFFFFF))
                            } else {
                                listOf(Color(0xCCFFFFFF), Color(0x99EAEAF0))
                            }
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = if (isDark) {
                                listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.24f))
                            } else {
                                listOf(Color.White, Color.Black.copy(alpha = 0.12f))
                            }
                        ),
                        shape = RoundedCornerShape(32.dp)
                    )
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                items.forEach { item ->
                    val selected = item.route == selectedRoute
                    val pillBg by animateColorAsState(
                        targetValue = when {
                            selected && isDark -> Color.White.copy(alpha = 0.18f)
                            selected && !isDark -> Color.Black.copy(alpha = 0.10f)
                            else -> Color.Transparent
                        },
                        animationSpec = tween(220),
                        label = "nav_pill"
                    )
                    val contentColor = when {
                        selected -> MaterialTheme.colorScheme.onBackground
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(pillBg)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        0.75.dp,
                                        contentColor.copy(alpha = 0.25f),
                                        RoundedCornerShape(26.dp)
                                    )
                                } else Modifier
                            )
                            .clickable { onSelect(item.route) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NekoPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    val bg = if (emphasized) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val fg = if (emphasized) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(100))
            .background(bg)
            .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(100))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun NekoSegmentedRow(
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, (label, selected) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .clickable { onSelect(idx) }
                    .padding(vertical = 9.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun NekoSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 6.dp)
    )
}
