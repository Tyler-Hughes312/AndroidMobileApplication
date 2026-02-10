package com.yourapp.database

// Prompt: Connect to an SQLite database in this repository; create the database using the
// structure of the user database with MVVM already created. Room needs TypeConverters to
// persist UUID (User.id) as TEXT in SQLite.

import androidx.room.TypeConverter
import java.util.UUID

class Converters {

    @TypeConverter
    fun fromUuid(value: UUID): String = value.toString()

    @TypeConverter
    fun toUuid(value: String): UUID = UUID.fromString(value)
}
