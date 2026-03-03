package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "delete thread functionality" / "backend and MVVM for the chats" → add(thread) returns Long; deleteById(threadId) for cascade delete.

import com.yourapp.dao.ChatThreadDao
import com.yourapp.model.ChatThread

class ChatThreadRepository(private val chatThreadDao: ChatThreadDao) {
    suspend fun getById(id: Long): ChatThread? = chatThreadDao.getById(id)
    suspend fun getAll(): List<ChatThread> = chatThreadDao.getAll()
    suspend fun add(chatThread: ChatThread): Long = chatThreadDao.insert(chatThread)
    suspend fun update(chatThread: ChatThread) { chatThreadDao.update(chatThread) }
    suspend fun delete(chatThread: ChatThread) { chatThreadDao.delete(chatThread) }

    suspend fun deleteById(threadId: Long) {
        chatThreadDao.getById(threadId)?.let { chatThreadDao.delete(it) }
    }
}
