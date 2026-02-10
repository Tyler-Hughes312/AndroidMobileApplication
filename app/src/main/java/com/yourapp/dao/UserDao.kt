// dao/UserDao.kt
// Prompt: Connect to an SQLite database in this repository; create the database using the
// structure of the user database with MVVM already created. DAO for the users table (CRUD + get by email).

package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.User

@Dao
interface UserDao {

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun getUserById(id: String): User?

    @Query("SELECT * FROM users")
    suspend fun getAllUsers(): List<User>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: User)

    @Update
    suspend fun updateUser(user: User)

    @Delete
    suspend fun deleteUser(user: User)

    @Query("SELECT * FROM users WHERE email = :email")
    suspend fun getUserByEmail(email: String): User?
}
