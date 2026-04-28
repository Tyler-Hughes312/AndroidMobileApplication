package com.yourapp.payment

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class SquareSellerOnboardingResult(
    val sellerAccountId: String,
    val onboardingUrl: String,
    val status: String
)

data class SquareBuyerPaymentResult(
    val paymentId: String,
    val status: String
)

class SquarePaymentService(
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = "https://your-backend.example.com"
) {
    suspend fun createSellerOnboardingLink(
        sellerUserId: String,
        sellerEmail: String
    ): SquareSellerOnboardingResult {
        val payload = JSONObject()
            .put("sellerUserId", sellerUserId)
            .put("sellerEmail", sellerEmail)
        val request = Request.Builder()
            .url("$baseUrl/square/sellers/onboarding-link")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IllegalStateException("Could not start Square onboarding.")
        }
        val body = response.body?.string().orEmpty()
        val json = JSONObject(body)
        return SquareSellerOnboardingResult(
            sellerAccountId = json.getString("sellerAccountId"),
            onboardingUrl = json.getString("onboardingUrl"),
            status = json.optString("status", "pending")
        )
    }

    suspend fun authorizeBuyerPayment(
        listingId: Long,
        buyerUserId: String,
        amountDollars: Double,
        currency: String = "USD"
    ): SquareBuyerPaymentResult {
        val payload = JSONObject()
            .put("listingId", listingId)
            .put("buyerUserId", buyerUserId)
            .put("amount", amountDollars)
            .put("currency", currency)
        val request = Request.Builder()
            .url("$baseUrl/square/payments/authorize")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IllegalStateException("Could not authorize Square payment.")
        }
        val body = response.body?.string().orEmpty()
        val json = JSONObject(body)
        return SquareBuyerPaymentResult(
            paymentId = json.getString("paymentId"),
            status = json.optString("status", "authorized")
        )
    }
}
