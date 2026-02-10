package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reports",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["reporterId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["reportedUserId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Activity::class, parentColumns = ["id"], childColumns = ["reportedActivityId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["reportedUserId"]), Index(value = ["reportedActivityId"])]
)
data class Report(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reporterId: String,
    val reportedUserId: String? = null,
    val reportedActivityId: Long? = null,
    val reason: String? = null,
    val createdAt: Long
)
