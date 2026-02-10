package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "friendships",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["friendId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["userId", "friendId"], unique = true)]
)
data class Friendship(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val friendId: String,
    val createdAt: Long
)
