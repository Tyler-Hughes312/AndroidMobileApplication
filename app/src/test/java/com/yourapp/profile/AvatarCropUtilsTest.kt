package com.yourapp.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarCropUtilsTest {

    @Test
    fun calculateBaseScale_usesLargestAxisRatio() {
        val scale = calculateAvatarBaseScale(
            sourceWidth = 400,
            sourceHeight = 200,
            viewportSize = 300f
        )

        assertEquals(1.5f, scale, 0.0001f)
    }

    @Test
    fun clampOffset_limitsToImageBounds() {
        val clamped = clampAvatarOffset(
            rawOffsetX = 220f,
            rawOffsetY = -250f,
            sourceWidth = 600,
            sourceHeight = 600,
            viewportSize = 300f,
            zoom = 1f
        )

        assertEquals(150f, clamped.first, 0.0001f)
        assertEquals(-150f, clamped.second, 0.0001f)
    }
}
