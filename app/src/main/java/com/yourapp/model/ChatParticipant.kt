package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_participants",
    foreignKeys = [
        ForeignKey(entity = ChatThread::class, parentColumns = ["id"], childColumns = ["threadId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["threadId", "userId"], unique = true)]
)
data class ChatParticipant(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val userId: String,
    val joinedAt: Long
)
