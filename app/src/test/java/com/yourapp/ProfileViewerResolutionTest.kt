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

    @Test
    fun buildProfileVenueLookupUserIds_prioritizesResolvedProfileId() {
        val ids = buildProfileVenueLookupUserIds(
            profileUserId = "firebase-uid-abc",
            currentUserId = "current-local-id",
            resolvedProfileLocalUserId = "friend-local-id"
        )

        assertEquals(
            listOf("friend-local-id", "firebase-uid-abc", "current-local-id"),
            ids
        )
    }

    @Test
    fun buildProfileVenueLookupUserIds_usesCurrentUserForOwnProfileFirst() {
        val ids = buildProfileVenueLookupUserIds(
            profileUserId = "self-local-id",
            currentUserId = "self-local-id",
            resolvedProfileLocalUserId = "self-local-id"
        )

        assertEquals(listOf("self-local-id"), ids)
    }
}
