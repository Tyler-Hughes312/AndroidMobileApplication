package com.yourapp.repository

import com.yourapp.dao.ChatThreadDao
import com.yourapp.model.ChatThread

class ChatThreadRepository(private val chatThreadDao: ChatThreadDao) {
    suspend fun getById(id: Long): ChatThread? = chatThreadDao.getById(id)
    suspend fun getAll(): List<ChatThread> = chatThreadDao.getAll()
    suspend fun add(chatThread: ChatThread) { chatThreadDao.insert(chatThread) }
    suspend fun update(chatThread: ChatThread) { chatThreadDao.update(chatThread) }
    suspend fun delete(chatThread: ChatThread) { chatThreadDao.delete(chatThread) }
}
