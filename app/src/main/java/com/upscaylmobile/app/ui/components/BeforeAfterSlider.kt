package com.upscaylmobile.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Interactive drag-to-split image comparison slider showing original (left) vs. upscaled (right).
 */
@Composable
fun BeforeAfterSlider(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    val beforeImage = remember(beforeBitmap) { beforeBitmap.asImageBitmap() }
    val afterImage = remember(afterBitmap) { afterBitmap.asImageBitmap() }
    var splitFraction by remember(beforeBitmap, afterBitmap) { mutableFloatStateOf(0.5f) }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF090D14))
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Compute letterboxed destination rect preserving aspect ratio
        val imgAspect = afterBitmap.width.toFloat() / afterBitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = widthPx / heightPx
        val drawW: Int
        val drawH: Int
        val offsetX: Int
        val offsetY: Int
        if (imgAspect > boxAspect) {
            drawW = widthPx.roundToInt()
            drawH = (widthPx / imgAspect).roundToInt()
            offsetX = 0
            offsetY = ((heightPx - drawH) / 2f).roundToInt()
        } else {
            drawH = heightPx.roundToInt()
            drawW = (heightPx * imgAspect).roundToInt()
            offsetX = ((widthPx - drawW) / 2f).roundToInt()
            offsetY = 0
        }

        val dividerX = offsetX + drawW * splitFraction

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(drawW, offsetX) {
                    detectTapGestures { pos ->
                        splitFraction = ((pos.x - offsetX) / drawW.toFloat()).coerceIn(0.02f, 0.98f)
                    }
                }
                .pointerInput(drawW, offsetX) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        splitFraction = ((change.position.x - offsetX) / drawW.toFloat()).coerceIn(0.02f, 0.98f)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dstOffset = IntOffset(offsetX, offsetY)
                val dstSize = IntSize(drawW, drawH)

                // Draw upscaled image across the full viewport
                drawImage(
                    image = afterImage,
                    dstOffset = dstOffset,
                    dstSize = dstSize
                )

                // Clip left side to show the original image
                clipRect(
                    left = 0f,
                    top = 0f,
                    right = dividerX,
                    bottom = size.height
                ) {
                    drawImage(
                        image = beforeImage,
                        dstOffset = dstOffset,
                        dstSize = dstSize
                    )
                }

                // Vertical split line
                drawLine(
                    color = Color.White.copy(alpha = 0.92f),
                    start = Offset(dividerX, offsetY.toFloat()),
                    end = Offset(dividerX, (offsetY + drawH).toFloat()),
                    strokeWidth = 2.5.dp.toPx()
                )
            }

            // Draggable circular handle
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (dividerX - 18.dp.toPx()).roundToInt(),
                            y = (heightPx / 2f - 18.dp.toPx()).roundToInt()
                        )
                    }
                    .size(36.dp)
                    .shadow(6.dp, CircleShape),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = "Drag to compare",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Corner labels
            BadgeLabel(
                text = "Original (${beforeBitmap.width}×${beforeBitmap.height})",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
            BadgeLabel(
                text = "Upscaled (${afterBitmap.width}×${afterBitmap.height})",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            )
        }
    }
}

@Composable
private fun BadgeLabel(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.65f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
