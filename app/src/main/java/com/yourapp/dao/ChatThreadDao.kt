package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.ChatThread

@Dao
interface ChatThreadDao {
    @Query("SELECT * FROM chat_threads WHERE id = :id")
    suspend fun getById(id: Long): ChatThread?

    @Query("SELECT * FROM chat_threads")
    suspend fun getAll(): List<ChatThread>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(chatThread: ChatThread)

    @Update
    suspend fun update(chatThread: ChatThread)

    @Delete
    suspend fun delete(chatThread: ChatThread)
}
