package com.yourapp

import org.junit.Assert.assertEquals
import org.junit.Test

class MainActivityFriendIdentityMergeTest {
    @Test
    fun mergeFriendIdentityIds_includesOutgoingIncomingAndAcceptedDirections() {
        val merged = mergeFriendIdentityIds(
            outgoingFriendIds = listOf("friend-a", "friend-b"),
            incomingFriendIds = listOf("friend-c"),
            acceptedRequestTargets = listOf("friend-d"),
            acceptedRequestSources = listOf("friend-e")
        )

        assertEquals(
            listOf("friend-a", "friend-b", "friend-c", "friend-d", "friend-e"),
            merged
        )
    }

    @Test
    fun mergeFriendIdentityIds_trimsBlankValuesAndDeduplicates() {
        val merged = mergeFriendIdentityIds(
            outgoingFriendIds = listOf(" friend-a ", "", "friend-a"),
            incomingFriendIds = listOf("friend-b", " "),
            acceptedRequestTargets = listOf("friend-a", "friend-c"),
            acceptedRequestSources = listOf("friend-b")
        )

        assertEquals(
            listOf("friend-a", "friend-b", "friend-c"),
            merged
        )
    }
}
