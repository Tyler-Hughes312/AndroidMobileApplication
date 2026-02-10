package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["listingId"]), Index(value = ["ticketId"])]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val type: String,
    val amount: Double,
    val currency: String = "USD",
    val listingId: Long? = null,
    val ticketId: Long? = null,
    val status: String,
    val externalPaymentId: String? = null,
    val createdAt: Long
)
