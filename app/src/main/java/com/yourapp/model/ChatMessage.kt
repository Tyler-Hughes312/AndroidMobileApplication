package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(entity = ChatThread::class, parentColumns = ["id"], childColumns = ["threadId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["senderId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["threadId"])]
)
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val senderId: String,
    val recipientId: String,
    val text: String = "",
    val type: String = "text",
    val mediaUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    val createdAt: Long,
    val readAt: Long? = null
)
