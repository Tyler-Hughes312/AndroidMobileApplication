package com.yourapp.model

data class Bar(
    val id: Int,
    val name: String,
    val imageRes: Int,
    val rating: Double,
    val distance: String,
    val tags: List<String>,
    val status: String
)

data class Friend(
    val id: Int,
    val name: String,
    val avatarRes: Int
)
