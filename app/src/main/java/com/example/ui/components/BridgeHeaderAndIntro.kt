package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.config.BridgeConfig
import com.example.ui.theme.LocalBridgeColors

@Composable
fun rememberPrefersReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Seamless Creamy Brown & Warm Oat Ivory ambient backdrop featuring a soft, blended
 * sepia brain watermark illustration in the background (not a framed photo).
 */
@Composable
fun StrawberryCreamBackdrop(
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current
    val reducedMotion = rememberPrefersReducedMotion()
    val dark = isSystemInDarkTheme()

    val drift = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "creamy_brown_bg")
        val value by transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "creamy_brown_drift"
        )
        value
    }

    val topBloom = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
    val caramelHighlight = bridgeColors.glowAccent.copy(alpha = 0.16f)
    val latteWash = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_brain_backdrop),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = if (dark) 0.14f else 0.45f,
            modifier = Modifier
                .fillMaxSize()
                .testTag("brain_background_art")
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(topBloom, Color.Transparent),
                    center = Offset(size.width * (0.18f + drift * 0.16f), size.height * 0.10f),
                    radius = size.maxDimension * 0.56f
                ),
                center = Offset(size.width * (0.18f + drift * 0.16f), size.height * 0.10f),
                radius = size.maxDimension * 0.56f
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(caramelHighlight, Color.Transparent),
                    center = Offset(size.width * (0.86f - drift * 0.12f), size.height * 0.34f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * (0.86f - drift * 0.12f), size.height * 0.34f),
                radius = size.maxDimension * 0.44f
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(latteWash, Color.Transparent),
                    center = Offset(size.width * (0.35f + drift * 0.25f), size.height * 0.88f),
                    radius = size.maxDimension * 0.52f
                ),
                center = Offset(size.width * (0.35f + drift * 0.25f), size.height * 0.88f),
                radius = size.maxDimension * 0.52f
            )
        }
    }
}

/**
 * Minimalist stylized brain & center clarity spark vector mark for ClearMind.
 */
@Composable
fun BridgeLogoMark(
    modifier: Modifier = Modifier,
    brainColor: Color = MaterialTheme.colorScheme.primary,
    sparkColor: Color = LocalBridgeColors.current.glowAccent
) {
    Canvas(
        modifier = modifier.size(34.dp)
    ) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.095f

        val leftLobe = Path().apply {
            moveTo(w * 0.48f, h * 0.20f)
            cubicTo(w * 0.22f, h * 0.16f, w * 0.12f, h * 0.38f, w * 0.18f, h * 0.54f)
            cubicTo(w * 0.12f, h * 0.72f, w * 0.28f, h * 0.86f, w * 0.48f, h * 0.78f)
        }
        val rightLobe = Path().apply {
            moveTo(w * 0.52f, h * 0.20f)
            cubicTo(w * 0.78f, h * 0.16f, w * 0.88f, h * 0.38f, w * 0.82f, h * 0.54f)
            cubicTo(w * 0.88f, h * 0.72f, w * 0.72f, h * 0.86f, w * 0.52f, h * 0.78f)
        }

        drawPath(
            path = leftLobe,
            color = brainColor,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawPath(
            path = rightLobe,
            color = brainColor,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // Inner neural folds
        drawArc(
            color = brainColor,
            startAngle = 140f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.34f),
            size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.22f),
            style = Stroke(width = stroke * 0.75f, cap = StrokeCap.Round)
        )
        drawArc(
            color = brainColor,
            startAngle = -90f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.54f, h * 0.34f),
            size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.22f),
            style = Stroke(width = stroke * 0.75f, cap = StrokeCap.Round)
        )

        // Central clarity spark
        drawLine(
            color = sparkColor,
            start = Offset(w * 0.50f, h * 0.36f),
            end = Offset(w * 0.50f, h * 0.64f),
            strokeWidth = stroke * 0.72f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = sparkColor,
            start = Offset(w * 0.38f, h * 0.50f),
            end = Offset(w * 0.62f, h * 0.50f),
            strokeWidth = stroke * 0.72f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun BridgeHeader(
    userDisplayName: String?,
    onOpenSettings: () -> Unit,
    onLoadSample: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(44.dp)
                    .border(1.dp, bridgeColors.cardBorder, RoundedCornerShape(14.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BridgeLogoMark()
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = BridgeConfig.APP_NAME,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!userDisplayName.isNullOrBlank()) {
                    Text(
                        text = userDisplayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                modifier = Modifier.border(1.dp, bridgeColors.cardBorder, CircleShape)
            ) {
                TextButton(
                    onClick = onLoadSample,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("header_sample_button")
                ) {
                    Text(
                        text = "Sample",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.border(1.dp, bridgeColors.cardBorder, CircleShape)
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun BridgeIntroBanner(
    compactLayout: Boolean,
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current
    val reducedMotion = rememberPrefersReducedMotion()

    val shimmerProgress = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "clearmind_ambient")
        val value by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.75f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "clearmind_ambient_float"
        )
        value
    }

    val primaryGlow = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
    val brightBerryGlow = bridgeColors.glowAccent.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(brush = bridgeColors.softBlushGradient, alpha = 0.86f)
            .border(1.2.dp, bridgeColors.cardBorder, MaterialTheme.shapes.large)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = primaryGlow,
                radius = size.maxDimension * 0.44f,
                center = Offset(size.width * shimmerProgress, size.height * 0.15f)
            )
            drawCircle(
                color = brightBerryGlow,
                radius = size.maxDimension * 0.36f,
                center = Offset(size.width * (1f - shimmerProgress * 0.5f), size.height * 0.92f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactLayout) 18.dp else 24.dp,
                    vertical = if (compactLayout) 16.dp else 20.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (compactLayout) 4.dp else 8.dp)
        ) {
            Text(
                text = BridgeConfig.HERO_HEADLINE,
                style = if (compactLayout) {
                    MaterialTheme.typography.headlineSmall
                } else {
                    MaterialTheme.typography.displaySmall
                },
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = BridgeConfig.HERO_SUBTITLE,
                style = if (compactLayout) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
