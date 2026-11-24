package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian950

/**
 * Minimal dark dot-grid canvas backdrop (Figma/Linear style) so die-cut white
 * sticker contours pop without noisy checkerboard contrast.
 */
@Composable
fun CheckerboardBackground(
    modifier: Modifier = Modifier,
    spacingPx: Float = 22f,
    dotRadiusPx: Float = 1.6f,
    backgroundColor: Color = Obsidian950,
    dotColor: Color = Obsidian700.copy(alpha = 0.75f)
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = backgroundColor, size = size)

        val step = spacingPx.coerceAtLeast(8f)
        val cols = (size.width / step).toInt()
        val rows = (size.height / step).toInt()
        val offsetX = (size.width - cols * step) / 2f
        val offsetY = (size.height - rows * step) / 2f

        for (row in 0..rows) {
            val y = offsetY + row * step
            for (col in 0..cols) {
                val x = offsetX + col * step
                drawCircle(
                    color = dotColor,
                    radius = dotRadiusPx,
                    center = Offset(x, y)
                )
            }
        }
    }
}
