package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(entity = Venue::class, parentColumns = ["id"], childColumns = ["venueId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["venueId"])]
)
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val venueId: String? = null,
    val venueName: String? = null,
    val eventDate: Long,
    val eventTime: String? = null,
    val createdAt: Long
)
