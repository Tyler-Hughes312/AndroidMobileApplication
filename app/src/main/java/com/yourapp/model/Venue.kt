package com.yourapp.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "venues")
data class Venue(
    @PrimaryKey val id: String, // Google place_id
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val rating: Double? = null,
    val userRatingCount: Int? = null,
    val type: String = "Bar", // "Bar" or "Club"
    val types: String? = null, // Comma-separated types from Google
    val lastUpdated: Long = System.currentTimeMillis(),
    val fetchedAtLat: Double? = null,
    val fetchedAtLng: Double? = null
)
