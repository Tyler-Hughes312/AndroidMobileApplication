package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "venue_photos",
    foreignKeys = [
        ForeignKey(entity = Venue::class, parentColumns = ["id"], childColumns = ["venueId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Photo::class, parentColumns = ["id"], childColumns = ["photoId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["uploadedById"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["venueId"]), Index(value = ["photoId"])]
)
data class VenuePhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val venueId: String,
    val photoId: Long,
    val uploadedById: String,
    val createdAt: Long
)
