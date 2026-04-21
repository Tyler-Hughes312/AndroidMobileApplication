package com.yourapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileViewerResolutionTest {
    @Test
    fun resolveProfileViewerId_returnsCurrentUserWhenPresent() {
        val viewerId = resolveProfileViewerId("viewer-123")
        assertEquals("viewer-123", viewerId)
    }

    @Test
    fun resolveProfileViewerId_returnsNullForBlankViewer() {
        val viewerId = resolveProfileViewerId("   ")
        assertNull(viewerId)
    }
}
