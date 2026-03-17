package com.yourapp.model

// -------- AI usage (prompts) --------
// Prompt: "Connect to an SQLite database... using the structure of the user database with MVVM already created."
//         → User = Room entity for "users" table (id UUID, email, passwordHash, displayName, etc.).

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
    val bio: String? = null,
    val avatarUrl: String? = null,
    val isPrivate: Boolean = false,
    val userType: String = "standard",
    val createdAt: Long,
    val updatedAt: Long? = null
)
