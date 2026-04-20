package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.ChatThread

@Dao
interface ChatThreadDao {
    @Query("SELECT * FROM chat_threads WHERE id = :id")
    suspend fun getById(id: Long): ChatThread?

    @Query(
        """
        SELECT chat_threads.* FROM chat_threads
        WHERE EXISTS (
            SELECT 1 FROM chat_participants cp1
            WHERE cp1.threadId = chat_threads.id AND cp1.userId = :id1
        )
        AND EXISTS (
            SELECT 1 FROM chat_participants cp2
            WHERE cp2.threadId = chat_threads.id AND cp2.userId = :id2
        )
        LIMIT 1
        """
    )
    suspend fun getByParticipants(id1: String, id2: String): ChatThread?

    @Query("SELECT * FROM chat_threads")
    suspend fun getAll(): List<ChatThread>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(chatThread: ChatThread): Long

    @Update
    suspend fun update(chatThread: ChatThread)

    @Delete
    suspend fun delete(chatThread: ChatThread)
}
