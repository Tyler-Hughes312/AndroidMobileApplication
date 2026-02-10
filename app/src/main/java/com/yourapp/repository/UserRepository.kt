package com.yourapp.repository

// Prompt: Connect to an SQLite database in this repository; create the database using the
// structure of the user database with MVVM already created.

import com.yourapp.dao.UserDao
import com.yourapp.model.User

class UserRepository(private val userDao: UserDao) {

    suspend fun getUserById(id: String): User? = userDao.getUserById(id)

    suspend fun getUserByEmail(email: String): User? = userDao.getUserByEmail(email)

    suspend fun getAllUsers(): List<User> = userDao.getAllUsers()

    suspend fun addUser(user: User) {
        userDao.insertUser(user)
    }

    suspend fun updateUser(user: User) {
        userDao.updateUser(user)
    }

    suspend fun deleteUser(user: User) {
        userDao.deleteUser(user)
    }
}
