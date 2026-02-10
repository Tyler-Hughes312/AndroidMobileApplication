package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tickets",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["eventId"]), Index(value = ["transactionId"])]
)
data class Ticket(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val eventId: Long,
    val eventName: String? = null,
    val venue: String? = null,
    val eventDate: Long? = null,
    val qty: Int = 1,
    val transactionId: Long? = null,
    val createdAt: Long
)
