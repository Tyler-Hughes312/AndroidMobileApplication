package com.yourapp.payment

import com.yourapp.HttpContentTypes
import com.yourapp.SquareBackendConfig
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
    private val baseUrl: String = SquareBackendConfig.DEFAULT_BASE_URL
) {
    suspend fun createSellerOnboardingLink(
        sellerUserId: String,
        sellerEmail: String
    ): SquareSellerOnboardingResult {
        val payload = JSONObject()
            .put("sellerUserId", sellerUserId)
            .put("sellerEmail", sellerEmail)
        val request = Request.Builder()
            .url("$baseUrl${SquareBackendConfig.SELLER_ONBOARDING_PATH}")
            .post(payload.toString().toRequestBody(HttpContentTypes.APPLICATION_JSON.toMediaType()))
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IllegalStateException(SquareBackendConfig.SELLER_ONBOARDING_ERROR_MESSAGE)
        }
        val body = response.body?.string().orEmpty()
        val json = JSONObject(body)
        return SquareSellerOnboardingResult(
            sellerAccountId = json.getString("sellerAccountId"),
            onboardingUrl = json.getString("onboardingUrl"),
            status = json.optString("status", SquareBackendConfig.DEFAULT_SELLER_STATUS)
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
            .url("$baseUrl${SquareBackendConfig.BUYER_PAYMENT_AUTHORIZATION_PATH}")
            .post(payload.toString().toRequestBody(HttpContentTypes.APPLICATION_JSON.toMediaType()))
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IllegalStateException(SquareBackendConfig.PAYMENT_AUTHORIZATION_ERROR_MESSAGE)
        }
        val body = response.body?.string().orEmpty()
        val json = JSONObject(body)
        return SquareBuyerPaymentResult(
            paymentId = json.getString("paymentId"),
            status = json.optString("status", SquareBackendConfig.DEFAULT_PAYMENT_STATUS)
        )
    }
}
