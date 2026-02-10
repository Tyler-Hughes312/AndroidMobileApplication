package com.yourapp.repository

import com.yourapp.dao.TransactionDao
import com.yourapp.model.Transaction

class TransactionRepository(private val transactionDao: TransactionDao) {
    suspend fun getById(id: Long): Transaction? = transactionDao.getById(id)
    suspend fun getAll(): List<Transaction> = transactionDao.getAll()
    suspend fun getByUserId(userId: String): List<Transaction> = transactionDao.getByUserId(userId)
    suspend fun add(transaction: Transaction) { transactionDao.insert(transaction) }
    suspend fun update(transaction: Transaction) { transactionDao.update(transaction) }
    suspend fun delete(transaction: Transaction) { transactionDao.delete(transaction) }
}
