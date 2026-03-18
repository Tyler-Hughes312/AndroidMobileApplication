package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.ChatThread

@Dao
interface ChatThreadDao {
    @Query("SELECT * FROM chat_threads WHERE id = :id")
    suspend fun getById(id: Long): ChatThread?

    @Query("SELECT * FROM chat_threads JOIN chat_participants ON chat_threads.id = chat_participants.threadId WHERE chat_participants.userId = :id1 AND chat_participants.userId = :id2")
    suspend fun getByParticipants(id1: Long, id2: Long): ChatThread?

    @Query("SELECT * FROM chat_threads")
    suspend fun getAll(): List<ChatThread>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(chatThread: ChatThread): Long

    @Update
    suspend fun update(chatThread: ChatThread)

    @Delete
    suspend fun delete(chatThread: ChatThread)
}
