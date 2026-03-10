package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "build me a test file which calls the foursquare api and print the json result in the test folder I will manually input the api"

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Test

/**
 * Calls the Foursquare Places API and prints the JSON result.
 *
 * Set your API key in one of these ways:
 * 1. Replace FOURSQUARE_API_KEY below with your key.
 * 2. Run with: -DFOURSQUARE_API_KEY=your_key_here
 */
class FoursquareApiTest {

    companion object {
        /** Set your Foursquare API key here, or pass -DFOURSQUARE_API_KEY=xxx when running tests. */
        private const val FOURSQUARE_API_KEY = "YOUR_API_KEY_HERE"

        private fun apiKey(): String =
            System.getProperty("FOURSQUARE_API_KEY", FOURSQUARE_API_KEY) ?: FOURSQUARE_API_KEY
    }

    @Test
    fun callFoursquareSearch_andPrintJson() {
        val key = apiKey()
        require(key != "YOUR_API_KEY_HERE") {
            "Set FOURSQUARE_API_KEY: edit FoursquareApiTest.kt or run with -DFOURSQUARE_API_KEY=your_key"
        }

        val client = OkHttpClient()
        val request = Request.Builder()
            .url("https://api.foursquare.com/v3/places/search?ll=40.7128,-74.0060&limit=5")
            .addHeader("Authorization", "Bearer $key")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string() ?: ""
            println("Status: ${response.code}")
            println("Response body (JSON):")
            println(body)
        }
    }
}
