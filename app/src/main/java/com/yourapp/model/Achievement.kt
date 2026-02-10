package com.yourapp.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "achievements")
data class Achievement(
    @PrimaryKey val id: String,
    val name: String,
    val description: String? = null,
    val iconUrl: String? = null,
    val createdAt: Long
)
