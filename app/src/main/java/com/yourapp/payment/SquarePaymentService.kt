package com.yourapp.payment

import com.google.android.gms.tasks.Tasks
import com.google.firebase.functions.FirebaseFunctions
import com.yourapp.SquareBackendConfig

data class SquareSellerOnboardingResult(
    val sellerAccountId: String,
    val onboardingUrl: String,
    val status: String
)

data class SquareBuyerPaymentResult(
    val paymentId: String,
    val status: String,
    val checkoutUrl: String,
    val orderId: String?
)

class SquarePaymentService(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {
    suspend fun createSellerOnboardingLink(
        sellerUserId: String,
        sellerEmail: String
    ): SquareSellerOnboardingResult {
        return SquareSellerOnboardingResult(
            sellerAccountId = "manual:${sellerUserId}:${sellerEmail.trim()}",
            onboardingUrl = "",
            status = sellerEmail.trim()
        )
    }

    suspend fun authorizeBuyerPayment(
        listingId: Long,
        buyerUserId: String,
        amountDollars: Double,
        currency: String = "USD"
    ): SquareBuyerPaymentResult {
        val payload = mapOf(
            "listingId" to listingId,
            "buyerUserId" to buyerUserId,
            "amount" to amountDollars,
            "currency" to currency
        )
        val task = functions
            .getHttpsCallable(SquareBackendConfig.CREATE_CHECKOUT_FUNCTION)
            .call(payload)
        val data = Tasks.await(task).data as? Map<*, *>
            ?: throw IllegalStateException(SquareBackendConfig.PAYMENT_AUTHORIZATION_ERROR_MESSAGE)
        val paymentLinkId = data["paymentLinkId"] as? String
            ?: throw IllegalStateException(SquareBackendConfig.PAYMENT_AUTHORIZATION_ERROR_MESSAGE)
        val checkoutUrl = data["checkoutUrl"] as? String
            ?: throw IllegalStateException(SquareBackendConfig.PAYMENT_AUTHORIZATION_ERROR_MESSAGE)
        return SquareBuyerPaymentResult(
            paymentId = paymentLinkId,
            status = data["status"] as? String ?: SquareBackendConfig.DEFAULT_PAYMENT_STATUS,
            checkoutUrl = checkoutUrl,
            orderId = data["orderId"] as? String
        )
    }
}
