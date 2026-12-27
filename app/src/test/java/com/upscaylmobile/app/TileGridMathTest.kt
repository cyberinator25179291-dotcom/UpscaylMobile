package com.upscaylmobile.app

import com.upscaylmobile.app.nativeengine.TileGridMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileGridMathTest {

    @Test
    fun singleTileSmallImageHasZeroPaddingOverflow() {
        val grid = TileGridMath.computeTileGrid(width = 128, height = 96, tileSize = 256, pad = 16)
        assertEquals(1, grid.size)
        val tile = grid[0]
        assertEquals(0, tile.x0)
        assertEquals(0, tile.y0)
        assertEquals(128, tile.x1)
        assertEquals(96, tile.y1)
        assertEquals(0, tile.padX0)
        assertEquals(0, tile.padY0)
        assertEquals(128, tile.padX1)
        assertEquals(96, tile.padY1)
    }

    @Test
    fun multiTileGridCoversFullImageWithoutGapsAndAppliesOverlapPadding() {
        val width = 600
        val height = 500
        val grid = TileGridMath.computeTileGrid(width = width, height = height, tileSize = 256, pad = 16)

        // ceil(600/256) = 3, ceil(500/256) = 2 => 6 tiles
        assertEquals(6, grid.size)

        val totalValidArea = grid.sumOf { it.validWidth * it.validHeight }
        assertEquals(width * height, totalValidArea)

        // Middle tile (xi=1, yi=0): x in [256, 512), padded x in [240, 528)
        val middleTop = grid[1]
        assertEquals(256, middleTop.x0)
        assertEquals(512, middleTop.x1)
        assertEquals(240, middleTop.padX0)
        assertEquals(528, middleTop.padX1)
        assertEquals(0, middleTop.padY0)
        assertEquals(272, middleTop.padY1)

        // All padded bounds stay strictly within image bounds
        assertTrue(grid.all { it.padX0 >= 0 && it.padY0 >= 0 && it.padX1 <= width && it.padY1 <= height })
    }

    @Test
    fun inferScaleFromModelName() {
        assertEquals(4, TileGridMath.inferScaleFromName("realesr-animevideov3-x4"))
        assertEquals(2, TileGridMath.inferScaleFromName("realesr-animevideov3-x2"))
        assertEquals(3, TileGridMath.inferScaleFromName("realesr-animevideov3-x3"))
        assertEquals(4, TileGridMath.inferScaleFromName("4x-UltraSharp"))
    }
}
