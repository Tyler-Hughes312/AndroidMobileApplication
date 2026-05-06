package com.yourapp.payment

// -------- AI usage (prompts) --------
// Prompt: "Help me connect Stripe given my current ticket shop set up"
//         → Added a Stripe payment service that calls Firebase Functions for seller onboarding, buyer checkout, and seller payout release.
// Prompt: "Use Stripe instead of Square so the ticket marketplace can support real seller payouts"
//         → Replaced the app-facing payment calls with Stripe callable function names and Stripe-specific result models.
// Prompt: "Keep Stripe secrets out of the Android app and make the phone call the backend instead"
//         → The Android service only sends listing, buyer, seller, and amount data to Firebase Functions; secret keys stay server-side.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.yourapp.StripeBackendConfig

data class StripeSellerOnboardingResult(
    val sellerAccountId: String,
    val onboardingUrl: String,
    val status: String
)

data class StripeBuyerPaymentResult(
    val paymentId: String,
    val status: String,
    val checkoutUrl: String,
    val sessionId: String?
)

data class StripePayoutReleaseResult(
    val transferId: String,
    val status: String
)

class StripePaymentService(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance(StripeBackendConfig.FUNCTIONS_REGION)
) {
    suspend fun createSellerOnboardingLink(
        sellerUserId: String,
        sellerEmail: String
    ): StripeSellerOnboardingResult {
        val payload = mapOf(
            "sellerUserId" to sellerUserId,
            "sellerEmail" to sellerEmail.trim()
        )
        val data = fetchCallableResult(
            functionName = StripeBackendConfig.CREATE_SELLER_ONBOARDING_FUNCTION,
            payload = payload,
            failureMessage = StripeBackendConfig.SELLER_ONBOARDING_ERROR_MESSAGE
        )
        val accountId = data["accountId"] as? String
            ?: throw IllegalStateException(StripeBackendConfig.SELLER_ONBOARDING_ERROR_MESSAGE)
        val onboardingUrl = data["onboardingUrl"] as? String
            ?: throw IllegalStateException(StripeBackendConfig.SELLER_ONBOARDING_ERROR_MESSAGE)
        return StripeSellerOnboardingResult(
            sellerAccountId = accountId,
            onboardingUrl = onboardingUrl,
            status = data["status"] as? String ?: StripeBackendConfig.DEFAULT_SELLER_STATUS
        )
    }

    suspend fun authorizeBuyerPayment(
        listingId: Long,
        buyerUserId: String,
        amountDollars: Double,
        currency: String = "USD"
    ): StripeBuyerPaymentResult {
        val payload = mapOf(
            "listingId" to listingId,
            "buyerUserId" to buyerUserId,
            "amount" to amountDollars,
            "currency" to currency
        )
        val data = fetchCallableResult(
            functionName = StripeBackendConfig.CREATE_CHECKOUT_SESSION_FUNCTION,
            payload = payload,
            failureMessage = StripeBackendConfig.PAYMENT_AUTHORIZATION_ERROR_MESSAGE
        )
        val checkoutUrl = data["checkoutUrl"] as? String
            ?: throw IllegalStateException(StripeBackendConfig.PAYMENT_AUTHORIZATION_ERROR_MESSAGE)
        val sessionId = data["sessionId"] as? String
        return StripeBuyerPaymentResult(
            paymentId = sessionId ?: "",
            status = data["status"] as? String ?: StripeBackendConfig.DEFAULT_PAYMENT_STATUS,
            checkoutUrl = checkoutUrl,
            sessionId = sessionId
        )
    }

    suspend fun releaseSellerPayout(
        listingId: Long,
        buyerUserId: String
    ): StripePayoutReleaseResult {
        val payload = mapOf(
            "listingId" to listingId,
            "buyerUserId" to buyerUserId
        )
        val data = fetchCallableResult(
            functionName = StripeBackendConfig.RELEASE_SELLER_PAYOUT_FUNCTION,
            payload = payload,
            failureMessage = StripeBackendConfig.PAYOUT_RELEASE_ERROR_MESSAGE
        )
        return StripePayoutReleaseResult(
            transferId = data["transferId"] as? String
                ?: throw IllegalStateException(StripeBackendConfig.PAYOUT_RELEASE_ERROR_MESSAGE),
            status = data["status"] as? String ?: StripeBackendConfig.DEFAULT_PAYOUT_STATUS
        )
    }

    private fun fetchCallableResult(
        functionName: String,
        payload: Map<String, Any>,
        failureMessage: String
    ): Map<*, *> {
        return runCatching {
            val task = functions.getHttpsCallable(functionName).call(payload)
            Tasks.await(task).data as? Map<*, *>
        }.getOrElse { error ->
            if (error is FirebaseFunctionsException && error.code == FirebaseFunctionsException.Code.NOT_FOUND) {
                throw IllegalStateException(
                    "$functionName function not found. Deploy Cloud Functions and ensure region is ${StripeBackendConfig.FUNCTIONS_REGION}.",
                    error
                )
            }
            throw IllegalStateException(failureMessage, error)
        } ?: throw IllegalStateException(failureMessage)
    }
}
