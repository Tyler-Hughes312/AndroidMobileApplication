package com.yourapp.model

// Prompt: Connect to an SQLite database in this repository; create the database using the
// structure of the user database with MVVM already created. 

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "users")
data class User(
    @PrimaryKey
    val id: UUID,
    val email: String,
    val passwordHash: String,
    val displayName: String? = null,
    val isPrivate: Boolean = false,
    val userType: String = "standard",
    val createdAt: Long,
    val updatedAt: Long? = null
)
