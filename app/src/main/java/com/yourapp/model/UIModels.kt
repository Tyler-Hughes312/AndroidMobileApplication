package com.yourapp.model

data class Bar(
    val id: Int,
    val venueId: String? = null,
    val name: String,
    val imageRes: Int,
    val taggedPostImageUrl: String? = null,
    val rating: Double,
    val distance: String,
    val tags: List<String>,
    val status: String,
    val friendCheckinSummary: String? = null
)

data class Friend(
    val id: Int,
    val name: String,
    val avatarRes: Int
)
