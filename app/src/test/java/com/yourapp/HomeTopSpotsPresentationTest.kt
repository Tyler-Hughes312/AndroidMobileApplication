package com.yourapp

import com.yourapp.model.Bar
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTopSpotsPresentationTest {

    @Test
    fun topSpotsForDisplay_limitsListToTenItems() {
        val bars = (1..15).map { index ->
            Bar(
                id = index,
                name = "Bar $index",
                imageRes = 0,
                rating = 4.0,
                distance = "1 mi",
                tags = listOf("popular"),
                status = "Busy"
            )
        }

        val result = topSpotsForDisplay(bars)

        assertEquals(10, result.size)
        assertEquals("Bar 1", result.first().name)
        assertEquals("Bar 10", result.last().name)
    }

    @Test
    fun topSpotEnterDelayMs_increasesByRowIndex() {
        assertEquals(0, topSpotEnterDelayMs(index = 0))
        assertEquals(55, topSpotEnterDelayMs(index = 1))
        assertEquals(220, topSpotEnterDelayMs(index = 4))
    }
}
