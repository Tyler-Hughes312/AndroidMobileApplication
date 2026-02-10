package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "photos",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ProfilePost::class, parentColumns = ["id"], childColumns = ["profilePostId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Venue::class, parentColumns = ["id"], childColumns = ["venueId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["profilePostId"]), Index(value = ["venueId"])]
)
data class Photo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val profilePostId: Long? = null,
    val venueId: String? = null,
    val createdAt: Long
)
