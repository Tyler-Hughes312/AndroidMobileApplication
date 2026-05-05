package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "going",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Venue::class, parentColumns = ["id"], childColumns = ["venueId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["userId", "venueId"], unique = true)]
)
data class Going(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val venueId: String,
    val venueName: String? = null,
    val createdAt: Long
)
