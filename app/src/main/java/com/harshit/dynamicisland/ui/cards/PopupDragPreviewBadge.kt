package com.harshit.dynamicisland.ui.cards

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.harshit.dynamicisland.feature.switcher.FreeformPopupLauncher
import com.harshit.dynamicisland.feature.switcher.SwitchAppInfo
import com.harshit.dynamicisland.ui.components.rememberSafeImageBitmap

@Immutable
data class PopupDragState(
    val app: SwitchAppInfo? = null,
    val fingerInRootPx: Offset = Offset.Zero,
    val dragDeltaYDp: Float = 0f,
    val thresholdReached: Boolean = false
)

/**
 * Translucent floating pill badge rendered outside the clipped island capsule while the user
 * drags an App Arc icon downward toward the home screen area for Pop-up View.
 */
@Composable
fun PopupDragPreviewBadge(
    state: PopupDragState,
    modifier: Modifier = Modifier
) {
    val app = state.app ?: return
    val visible = state.dragDeltaYDp >= FreeformPopupLauncher.DRAG_PREVIEW_START_DP
    val density = LocalDensity.current.density
    val maxWidthPx = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * density
    var badgeSize by remember { mutableStateOf(IntSize.Zero) }

    val scale by animateFloatAsState(
        targetValue = when {
            !visible -> 0.72f
            state.thresholdReached -> 1.06f
            else -> 0.96f
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "popupBadgeScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f),
        label = "popupBadgeAlpha"
    )
    val borderColor by animateColorAsState(
        targetValue = if (state.thresholdReached) Color(0xCC7DD3FC) else Color.White.copy(alpha = 0.24f),
        label = "popupBadgeBorder"
    )
    val accentTint = if (state.thresholdReached) Color(0xFF7DD3FC) else Color(0xFFE2E8F0)
    val iconBmp = rememberSafeImageBitmap(app.icon)

    Box(
        modifier = modifier
            .onSizeChanged { badgeSize = it }
            .graphicsLayer {
                val halfW = badgeSize.width / 2f
                val badgeOffsetY = 28f * density
                val minX = 8f * density
                val maxX = (maxWidthPx - badgeSize.width - 8f * density).coerceAtLeast(minX)
                translationX = (state.fingerInRootPx.x - halfW).coerceIn(minX, maxX)
                translationY = (state.fingerInRootPx.y + badgeOffsetY).coerceAtLeast(36f * density)
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(999.dp))
            .background(
                Brush.verticalGradient(
                    colors = if (state.thresholdReached) {
                        listOf(Color(0xE0132438), Color(0xD80A1422))
                    } else {
                        listOf(Color(0xD8151922), Color(0xCC0B0E14))
                    }
                )
            )
            .border(width = if (state.thresholdReached) 1.15.dp else 0.75.dp, color = borderColor, shape = RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (iconBmp != null) {
                Image(
                    bitmap = iconBmp,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(app.accentColorArgb).copy(alpha = 0.30f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.label.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(7.dp))
            Icon(
                imageVector = Icons.Rounded.OpenInFull,
                contentDescription = null,
                tint = accentTint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = if (state.thresholdReached) "Release for Pop-up View" else "Pull down for Pop-up View",
                color = if (state.thresholdReached) Color(0xFFE0F2FE) else Color(0xFFF1F5F9),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
