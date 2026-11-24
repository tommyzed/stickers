package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object BitmapProcessor {

    private const val TARGET_SIZE = 512

    /**
     * Complete 512x512 Image Processing Pipeline
     * Step 1: 4-Corner BFS flood-fill chroma-key background removal & despill
     * Step 2: Dynamic die-cut white outline expansion (0..16 px) with edge-safe padding
     * Step 3: Top/Bottom Impact meme caption overlay
     */
    suspend fun processSticker(
        source: Bitmap,
        chromaTolerance: Float = 35f,
        outlineWidthPx: Int = 8,
        topCaption: String = "",
        bottomCaption: String = ""
    ): Bitmap = withContext(Dispatchers.Default) {
        // Step 0: Ensure 512x512 ARGB_8888 bitmap
        val scaledSrc = if (source.width != TARGET_SIZE || source.height != TARGET_SIZE || source.config != Bitmap.Config.ARGB_8888) {
            Bitmap.createScaledBitmap(source, TARGET_SIZE, TARGET_SIZE, true).copy(Bitmap.Config.ARGB_8888, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        // Step 1: 4-Corner BFS Flood-Fill Chroma-Key Background Removal
        val keyedBitmap = removeBackgroundBfs(scaledSrc, chromaTolerance)

        // Step 2: Dynamic Die-Cut White Outline Expansion
        val outlinedBitmap = applyDieCutBorder(keyedBitmap, outlineWidthPx)

        // Step 3: Top/Bottom Impact Meme Caption Overlay
        if (topCaption.isNotBlank() || bottomCaption.isNotBlank()) {
            drawMemeCaptions(outlinedBitmap, topCaption.trim().uppercase(), bottomCaption.trim().uppercase())
        }

        outlinedBitmap
    }

    private fun removeBackgroundBfs(bitmap: Bitmap, tolerance: Float): Bitmap {
        val width = TARGET_SIZE
        val height = TARGET_SIZE
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // Sample 4x4 patches at the 4 corners to reliably determine background color without noise
        val cornerSamples = mutableListOf<Int>()
        val sampleSize = 4
        for (dy in 0 until sampleSize) {
            for (dx in 0 until sampleSize) {
                cornerSamples.add(pixels[dy * width + dx])
                cornerSamples.add(pixels[dy * width + (width - 1 - dx)])
                cornerSamples.add(pixels[(height - 1 - dy) * width + dx])
                cornerSamples.add(pixels[(height - 1 - dy) * width + (width - 1 - dx)])
            }
        }

        val bgR = cornerSamples.sumOf { Color.red(it) } / cornerSamples.size
        val bgG = cornerSamples.sumOf { Color.green(it) } / cornerSamples.size
        val bgB = cornerSamples.sumOf { Color.blue(it) } / cornerSamples.size

        // Detect if the sampled background is chroma green (e.g. offline instant demo or green screen)
        val isChromaGreen = bgG > 120 && bgG > (bgR + 40) && bgG > (bgB + 40)

        val normalizedTol = tolerance.coerceIn(10f, 100f)
        val tolFraction = (normalizedTol - 10f) / 90f
        val minGreen = (165f - tolFraction * 90f).toInt()
        val dominanceRatio = 1.55f - tolFraction * 0.45f
        val maxEuclideanDist = normalizedTol * 2.2

        fun isBgMatch(color: Int): Boolean {
            val a = Color.alpha(color)
            if (a < 30) return true
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)

            if (isChromaGreen) {
                // Chroma green branch for offline instant demo & green backgrounds
                val isGreen = g >= minGreen && g > (r * dominanceRatio) && g > (b * dominanceRatio)
                if (isGreen) return true
            }

            // Universal Euclidean RGB distance to detected background corner color
            val dr = r - bgR
            val dg = g - bgG
            val db = b - bgB
            val euclideanDist = sqrt((dr * dr + dg * dg + db * db).toDouble())
            return euclideanDist <= maxEuclideanDist
        }

        val visited = BooleanArray(width * height)
        // High-performance flat queue
        val queue = IntArray(width * height)
        var head = 0
        var tail = 0

        fun enqueue(x: Int, y: Int) {
            val idx = y * width + x
            if (!visited[idx] && isBgMatch(pixels[idx])) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        // Initialize queue from 4 corners
        enqueue(0, 0)
        enqueue(width - 1, 0)
        enqueue(0, height - 1)
        enqueue(width - 1, height - 1)

        // Seed outer border edges to ensure all connected background is caught
        for (x in 0 until width step 4) {
            enqueue(x, 0)
            enqueue(x, height - 1)
        }
        for (y in 0 until height step 4) {
            enqueue(0, y)
            enqueue(width - 1, y)
        }

        // BFS traversal: only background pixels connected to the canvas border are removed
        while (head < tail) {
            val currIdx = queue[head++]
            pixels[currIdx] = Color.TRANSPARENT

            val cx = currIdx % width
            val cy = currIdx / width

            // 4-connected neighbors
            if (cx > 0) enqueue(cx - 1, cy)
            if (cx < width - 1) enqueue(cx + 1, cy)
            if (cy > 0) enqueue(cx, cy - 1)
            if (cy < height - 1) enqueue(cx, cy + 1)
        }

        // Edge Refinement & Anti-Aliasing Pass
        val refinedPixels = pixels.clone()
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                val pixel = pixels[idx]
                if (pixel == Color.TRANSPARENT) continue

                var hasTransparentNeighbor = false
                if (x > 0 && pixels[idx - 1] == Color.TRANSPARENT) hasTransparentNeighbor = true
                else if (x < width - 1 && pixels[idx + 1] == Color.TRANSPARENT) hasTransparentNeighbor = true
                else if (y > 0 && pixels[idx - width] == Color.TRANSPARENT) hasTransparentNeighbor = true
                else if (y < height - 1 && pixels[idx + width] == Color.TRANSPARENT) hasTransparentNeighbor = true

                if (hasTransparentNeighbor) {
                    val a = Color.alpha(pixel)
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)

                    if (isChromaGreen) {
                        // Suppress green spill on boundary pixels adjacent to transparent background
                        val maxRb = maxOf(r, b)
                        if (g > maxRb) {
                            val greenSpill = (g - maxRb) / 255f
                            val newAlpha = (a * (1f - greenSpill * 0.75f)).toInt().coerceIn(0, 255)
                            refinedPixels[idx] = Color.argb(newAlpha, r, maxRb, b)
                        }
                    } else {
                        // Anti-aliased alpha roll-off for clean die-cut edges on white/neutral backgrounds
                        val dr = r - bgR
                        val dg = g - bgG
                        val db = b - bgB
                        val dist = sqrt((dr * dr + dg * dg + db * db).toDouble())
                        if (dist <= maxEuclideanDist * 1.25) {
                            val factor = ((dist - maxEuclideanDist * 0.4) / (maxEuclideanDist * 0.85)).coerceIn(0.0, 1.0)
                            val smoothAlpha = (a * factor).toInt().coerceIn(0, 255)
                            refinedPixels[idx] = Color.argb(smoothAlpha, r, g, b)
                        }
                    }
                }
            }
        }

        val resultBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        resultBitmap.setPixels(refinedPixels, 0, width, 0, 0, width, height)
        return resultBitmap
    }

    /**
     * Crops away transparent margins around the keyed subject so stickers fill the
     * 512x512 canvas cleanly instead of shrinking inside excess empty space.
     */
    private fun trimTransparentBounds(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return bitmap

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1

        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                if (Color.alpha(pixels[rowOffset + x]) > 20) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (minX > maxX || minY > maxY) return bitmap
        return Bitmap.createBitmap(bitmap, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    private fun applyDieCutBorder(keyedBitmap: Bitmap, outlineWidthPx: Int): Bitmap {
        val result = Bitmap.createBitmap(TARGET_SIZE, TARGET_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        val trimmed = trimTransparentBounds(keyedBitmap)
        val clampedOutline = outlineWidthPx.coerceIn(0, 16)
        // Edge-safe padding so max outlineWidthPx (16px) never clips at canvas edges
        val padding = 20
        val maxInnerSize = TARGET_SIZE - (padding * 2)

        val scale = minOf(
            maxInnerSize.toFloat() / trimmed.width.coerceAtLeast(1),
            maxInnerSize.toFloat() / trimmed.height.coerceAtLeast(1)
        )
        val dstW = (trimmed.width * scale).toInt().coerceIn(1, maxInnerSize)
        val dstH = (trimmed.height * scale).toInt().coerceIn(1, maxInnerSize)

        val scaledSubject = Bitmap.createScaledBitmap(trimmed, dstW, dstH, true)
        val left = (TARGET_SIZE - dstW) / 2f
        val top = (TARGET_SIZE - dstH) / 2f

        if (clampedOutline > 0) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isFilterBitmap = true
                colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            }

            // Concentric radial dilation rings so thin strokes/whiskers never have hollow gaps
            val radiusStep = 2
            var r = radiusStep.coerceAtMost(clampedOutline)
            while (r <= clampedOutline) {
                val steps = if (r <= 6) 16 else 24
                for (i in 0 until steps) {
                    val angle = (2.0 * Math.PI * i) / steps
                    val dx = (cos(angle) * r).toFloat()
                    val dy = (sin(angle) * r).toFloat()
                    canvas.drawBitmap(scaledSubject, left + dx, top + dy, borderPaint)
                }
                if (r == clampedOutline) break
                r = (r + radiusStep).coerceAtMost(clampedOutline)
            }
        }

        // Draw original subject centered on top
        canvas.drawBitmap(scaledSubject, left, top, null)
        return result
    }

    private fun drawMemeCaptions(bitmap: Bitmap, topCaption: String, bottomCaption: String) {
        val canvas = Canvas(bitmap)

        fun createPaints(fontSize: Float): Pair<Paint, Paint> {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = fontSize * 0.22f
                color = Color.BLACK
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                textSize = fontSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
                textSize = fontSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            return Pair(strokePaint, fillPaint)
        }

        val centerX = TARGET_SIZE / 2f

        if (topCaption.isNotBlank()) {
            val fontSize = calculateFontSize(topCaption, TARGET_SIZE - 48f, 44f)
            val (stroke, fill) = createPaints(fontSize)
            val y = 56f
            canvas.drawText(topCaption, centerX, y, stroke)
            canvas.drawText(topCaption, centerX, y, fill)
        }

        if (bottomCaption.isNotBlank()) {
            val fontSize = calculateFontSize(bottomCaption, TARGET_SIZE - 48f, 44f)
            val (stroke, fill) = createPaints(fontSize)
            val y = 486f
            canvas.drawText(bottomCaption, centerX, y, stroke)
            canvas.drawText(bottomCaption, centerX, y, fill)
        }
    }

    private fun calculateFontSize(text: String, maxWidth: Float, baseSize: Float): Float {
        var size = baseSize
        val paint = Paint().apply {
            textSize = size
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        while (size > 18f && paint.measureText(text) > maxWidth) {
            size -= 2f
            paint.textSize = size
        }
        return size
    }

    /**
     * Procedurally generates a colorful demo sticker on a solid neon green #00FF00
     * background so the user can test the chroma-keying & die-cut pipeline completely offline.
     */
    fun createInstantDemoBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(TARGET_SIZE, TARGET_SIZE, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF00FF00.toInt())
        val canvas = Canvas(bitmap)

        val cx = TARGET_SIZE / 2f
        val cy = TARGET_SIZE / 2f

        // Dark cartoon outline base so die-cut white border slider (0..16px) dynamically controls the white border
        val darkOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            style = Paint.Style.FILL
        }

        // Outer cartoon silhouette (head + ears + sword)
        canvas.drawCircle(cx, cy, 123f, darkOutlinePaint)
        // Left Ear
        canvas.drawOval(cx - 95f, cy - 162f, cx - 25f, cy - 75f, darkOutlinePaint)
        // Right Ear
        canvas.drawOval(cx + 25f, cy - 162f, cx + 95f, cy - 75f, darkOutlinePaint)
        // Sword blade & hilt outline
        canvas.drawRoundRect(cx + 104f, cy - 126f, cx + 136f, cy + 108f, 14f, 14f, darkOutlinePaint)
        canvas.drawRoundRect(cx + 84f, cy + 26f, cx + 156f, cy + 51f, 10f, 10f, darkOutlinePaint)

        // 3. Cat Head (Ginger Orange)
        val gingerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF97316.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 115f, gingerPaint)

        // Ear Inners
        val earInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF43F5E.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawOval(cx - 85f, cy - 150f, cx - 35f, cy - 85f, earInnerPaint)
        canvas.drawOval(cx + 35f, cy - 150f, cx + 85f, cy - 85f, earInnerPaint)

        // 4. Grumpy Cat Eyes (Angled, expressive)
        val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFACC15.toInt() // Golden eyes
            style = Paint.Style.FILL
        }
        val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
        }

        // Left eye & pupil
        canvas.drawOval(cx - 65f, cy - 35f, cx - 20f, cy + 10f, eyeWhitePaint)
        canvas.drawOval(cx - 48f, cy - 30f, cx - 32f, cy + 8f, blackPaint)
        // Right eye & pupil
        canvas.drawOval(cx + 20f, cy - 35f, cx + 65f, cy + 10f, eyeWhitePaint)
        canvas.drawOval(cx + 32f, cy - 30f, cx + 48f, cy + 8f, blackPaint)

        // Grumpy angry eyebrows
        canvas.drawLine(cx - 75f, cy - 50f, cx - 15f, cy - 25f, linePaint)
        canvas.drawLine(cx + 15f, cy - 25f, cx + 75f, cy - 50f, linePaint)

        // Cute pink nose
        val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFB7185.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy + 15f, 12f, nosePaint)

        // Grumpy mouth
        canvas.drawLine(cx, cy + 27f, cx - 18f, cy + 42f, linePaint)
        canvas.drawLine(cx, cy + 27f, cx + 18f, cy + 42f, linePaint)

        // Whiskers
        canvas.drawLine(cx - 45f, cy + 22f, cx - 105f, cy + 12f, linePaint)
        canvas.drawLine(cx - 45f, cy + 32f, cx - 110f, cy + 38f, linePaint)
        canvas.drawLine(cx + 45f, cy + 22f, cx + 105f, cy + 12f, linePaint)
        canvas.drawLine(cx + 45f, cy + 32f, cx + 110f, cy + 38f, linePaint)

        // 5. Sword details
        val steelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2E8F0.toInt()
            style = Paint.Style.FILL
        }
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFEAB308.toInt()
            style = Paint.Style.FILL
        }
        val rubyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFDC2626.toInt()
            style = Paint.Style.FILL
        }
        // Blade
        canvas.drawRoundRect(cx + 110f, cy - 120f, cx + 130f, cy + 30f, 10f, 10f, steelPaint)
        // Guard
        canvas.drawRoundRect(cx + 90f, cy + 32f, cx + 150f, cy + 45f, 6f, 6f, goldPaint)
        // Handle
        canvas.drawRoundRect(cx + 113f, cy + 45f, cx + 127f, cy + 90f, 5f, 5f, rubyPaint)
        // Pommel
        canvas.drawCircle(cx + 120f, cy + 95f, 10f, goldPaint)

        return bitmap
    }
}
