package com.yourapp.repository

import com.yourapp.dao.ChatMessageDao
import com.yourapp.model.ChatMessage

class ChatMessageRepository(private val chatMessageDao: ChatMessageDao) {
    suspend fun getById(id: Long): ChatMessage? = chatMessageDao.getById(id)
    suspend fun getAll(): List<ChatMessage> = chatMessageDao.getAll()
    suspend fun getByThreadId(threadId: Long): List<ChatMessage> = chatMessageDao.getByThreadId(threadId)
    suspend fun add(chatMessage: ChatMessage) { chatMessageDao.insert(chatMessage) }
    suspend fun update(chatMessage: ChatMessage) { chatMessageDao.update(chatMessage) }
    suspend fun delete(chatMessage: ChatMessage) { chatMessageDao.delete(chatMessage) }
}
