package com.yourapp.payment

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class PaymentIntentResult(
    val clientSecret: String,
    val paymentIntentId: String
)

class StripePaymentService(
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = "https://your-backend.example.com"
) {
    suspend fun createPaymentIntent(
        listingId: Long,
        buyerUserId: String,
        amountDollars: Double,
        currency: String = "usd"
    ): PaymentIntentResult {
        val payload = JSONObject()
            .put("listingId", listingId)
            .put("buyerUserId", buyerUserId)
            .put("amount", amountDollars)
            .put("currency", currency)
        val request = Request.Builder()
            .url("$baseUrl/payments/create-intent")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IllegalStateException("Could not create payment intent.")
        }
        val body = response.body?.string().orEmpty()
        val json = JSONObject(body)
        return PaymentIntentResult(
            clientSecret = json.getString("clientSecret"),
            paymentIntentId = json.getString("paymentIntentId")
        )
    }
}
