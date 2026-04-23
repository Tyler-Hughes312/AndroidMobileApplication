package com.yourapp.viewmodel

import com.yourapp.model.User
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileVisibilityRulesTest {

    private val privateUser = User(
        id = "target",
        email = "target@example.com",
        passwordHash = "hash",
        isPrivate = true,
        createdAt = 1L
    )

    private val publicUser = privateUser.copy(isPrivate = false)

    @Test
    fun canViewerSeePrivateContent_allowsOwnProfile() {
        assertTrue(
            canViewerSeePrivateContent(
                viewerUserId = "u1",
                profileUserId = "u1",
                profileUser = privateUser,
                isFollowingProfile = false
            )
        )
    }

    @Test
    fun canViewerSeePrivateContent_blocksBlankViewer() {
        assertFalse(
            canViewerSeePrivateContent(
                viewerUserId = " ",
                profileUserId = "u2",
                profileUser = privateUser,
                isFollowingProfile = true
            )
        )
    }

    @Test
    fun canViewerSeePrivateContent_allowsPublicUser() {
        assertTrue(
            canViewerSeePrivateContent(
                viewerUserId = "viewer",
                profileUserId = "target",
                profileUser = publicUser,
                isFollowingProfile = false
            )
        )
    }
}
