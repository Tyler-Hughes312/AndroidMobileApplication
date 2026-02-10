package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.ChatMessage

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE id = :id")
    suspend fun getById(id: Long): ChatMessage?

    @Query("SELECT * FROM chat_messages")
    suspend fun getAll(): List<ChatMessage>

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAt ASC")
    suspend fun getByThreadId(threadId: Long): List<ChatMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(chatMessage: ChatMessage)

    @Update
    suspend fun update(chatMessage: ChatMessage)

    @Delete
    suspend fun delete(chatMessage: ChatMessage)
}
