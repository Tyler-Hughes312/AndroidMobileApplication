package com.yourapp.repository

import java.nio.file.Files
import java.nio.file.Paths
import org.junit.Assert.assertTrue
import org.junit.Test

class VenueCacheRepositoryCallableContractTest {

    private fun repositorySource(): String {
        val path = Paths.get(
            "src/main/java/com/yourapp/repository/VenueCacheRepository.kt"
        )
        return String(Files.readAllBytes(path))
    }

    @Test
    fun callsRefreshCityViewportCallable() {
        val source = repositorySource()
        assertTrue(
            "VenueCacheRepository should call refreshCityViewport callable.",
            source.contains("getHttpsCallable(\"refreshCityViewport\")")
        )
    }

    @Test
    fun sendsRequiredPayloadFieldsToCallable() {
        val source = repositorySource()
        val requiredFields = listOf(
            "\"cityId\" to cityId",
            "\"centerLat\" to centerLat",
            "\"centerLng\" to centerLng",
            "\"minLat\" to minLat",
            "\"maxLat\" to maxLat",
            "\"minLng\" to minLng",
            "\"maxLng\" to maxLng"
        )

        requiredFields.forEach { field ->
            assertTrue(
                "Callable payload should include field mapping: $field",
                source.contains(field)
            )
        }
    }
}
