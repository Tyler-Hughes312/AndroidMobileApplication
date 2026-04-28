package com.yourapp.model

data class FirestoreVenue(
    val id: String,
    val cityId: String,
    val cityName: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val rating: Double?,
    val userRatingCount: Int?,
    val primaryType: String?,
    val types: List<String>,
    val updatedAt: Long,
    val isNightlife: Boolean
) {
    fun toVenue(): Venue {
        val mappedType = when {
            primaryType?.contains("night_club", ignoreCase = true) == true -> "Club"
            types.any { it.contains("night_club", ignoreCase = true) } -> "Club"
            else -> "Bar"
        }
        return Venue(
            id = id,
            name = name,
            latitude = latitude,
            longitude = longitude,
            address = address,
            rating = rating,
            userRatingCount = userRatingCount,
            type = mappedType,
            types = types.joinToString(","),
            lastUpdated = updatedAt
        )
    }
}
