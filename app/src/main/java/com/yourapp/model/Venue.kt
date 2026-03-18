package com.yourapp.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "venues")
data class Venue(
    @PrimaryKey val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val type: String = "Bar", // "Bar" or "Club"
    val fetchedAtLat: Double? = null,
    val fetchedAtLng: Double? = null
)
