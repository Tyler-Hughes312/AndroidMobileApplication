package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "user_achievements",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Achievement::class, parentColumns = ["id"], childColumns = ["achievementId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["userId", "achievementId"], unique = true)]
)
data class UserAchievement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val achievementId: String,
    val unlockedAt: Long
)
