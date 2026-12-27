package com.upscaylmobile.app.nativeengine

import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin tile grid geometry matching `upscaler_jni.cpp` (used for UI estimates & JVM tests).
 */
data class TileRegion(
    val x0: Int,
    val y0: Int,
    val x1: Int,
    val y1: Int,
    val padX0: Int,
    val padY0: Int,
    val padX1: Int,
    val padY1: Int
) {
    val validWidth: Int get() = x1 - x0
    val validHeight: Int get() = y1 - y0
    val paddedWidth: Int get() = padX1 - padX0
    val paddedHeight: Int get() = padY1 - padY0
}

object TileGridMath {
    const val DEFAULT_TILE_SIZE = 256
    const val DEFAULT_TILE_PAD = 16

    fun computeTileGrid(
        width: Int,
        height: Int,
        tileSize: Int = DEFAULT_TILE_SIZE,
        pad: Int = DEFAULT_TILE_PAD
    ): List<TileRegion> {
        require(width > 0 && height > 0) { "Image dimensions must be positive" }
        val clampedTile = tileSize.coerceIn(64, 1024)
        val xTiles = (width + clampedTile - 1) / clampedTile
        val yTiles = (height + clampedTile - 1) / clampedTile
        val regions = ArrayList<TileRegion>(xTiles * yTiles)

        for (yi in 0 until yTiles) {
            val y0 = yi * clampedTile
            val y1 = min(y0 + clampedTile, height)
            val padY0 = max(y0 - pad, 0)
            val padY1 = min(y1 + pad, height)

            for (xi in 0 until xTiles) {
                val x0 = xi * clampedTile
                val x1 = min(x0 + clampedTile, width)
                val padX0 = max(x0 - pad, 0)
                val padX1 = min(x1 + pad, width)

                regions.add(TileRegion(x0, y0, x1, y1, padX0, padY0, padX1, padY1))
            }
        }
        return regions
    }

    fun inferScaleFromName(modelName: String): Int {
        val lower = modelName.lowercase()
        return when {
            lower.contains("x2") || lower.contains("2x") -> 2
            lower.contains("x3") || lower.contains("3x") -> 3
            else -> 4
        }
    }
}
