package com.yourapp.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class AppStyleTokensTest {

    @Test
    fun homeStyleAccentMatchesDesignSystem() {
        assertEquals(Color(0xFF7C3AED), NightLifeStyle.Accent)
    }

    @Test
    fun homeStyleBackgroundMatchesHomeScreen() {
        assertEquals(Color(0xFFF1F5F9), NightLifeStyle.ScreenBackground)
    }

    @Test
    fun navInactiveTintIsSlateGray() {
        assertEquals(Color(0xFF64748B), NightLifeStyle.NavInactive)
    }
}
