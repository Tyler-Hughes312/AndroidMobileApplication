package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Connect to an SQLite database... using the structure of the user database with MVVM already created."
//         → Repository over UserDao for MVVM (getUserById, getAllUsers, addUser, updateUser, deleteUser).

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

    suspend fun deleteAll() {
        userDao.deleteAll()
    }
}
