package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.ChatParticipant

@Dao
interface ChatParticipantDao {
    @Query("SELECT * FROM chat_participants WHERE id = :id")
    suspend fun getById(id: Long): ChatParticipant?

    @Query("SELECT * FROM chat_participants")
    suspend fun getAll(): List<ChatParticipant>

    @Query("SELECT * FROM chat_participants WHERE threadId = :threadId")
    suspend fun getByThreadId(threadId: Long): List<ChatParticipant>

    @Query("SELECT * FROM chat_participants WHERE userId = :userId")
    suspend fun getByUserId(userId: String): List<ChatParticipant>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(chatParticipant: ChatParticipant)

    @Update
    suspend fun update(chatParticipant: ChatParticipant)

    @Delete
    suspend fun delete(chatParticipant: ChatParticipant)
}
