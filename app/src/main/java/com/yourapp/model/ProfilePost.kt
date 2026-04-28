package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "profile_posts",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["userId"])]
)
data class ProfilePost(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val caption: String? = null,
    val taggedVenueId: String? = null,
    val taggedVenueName: String? = null,
    val createdAt: Long
)
