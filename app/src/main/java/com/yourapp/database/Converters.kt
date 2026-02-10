package com.yourapp.database

// -------- AI usage (prompts) --------
// Prompt: "Connect to an SQLite database... using the structure of the user database with MVVM already created."
//         → TypeConverters for UUID (User.id) stored as TEXT in SQLite.

import androidx.room.TypeConverter
import java.util.UUID

class Converters {

    @TypeConverter
    fun fromUuid(value: UUID): String = value.toString()

    @TypeConverter
    fun toUuid(value: String): UUID = UUID.fromString(value)
}
