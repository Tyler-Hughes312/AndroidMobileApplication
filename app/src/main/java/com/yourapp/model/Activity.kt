package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "activity",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["authorId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Venue::class, parentColumns = ["id"], childColumns = ["venueId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["venueId"])]
)
data class Activity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val authorId: String,
    val text: String,
    val venueName: String? = null,
    val venueId: String? = null,
    val timeAgo: String? = null,
    val createdAt: Long
)
