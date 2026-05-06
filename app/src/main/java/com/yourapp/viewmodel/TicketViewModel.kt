package com.yourapp.viewmodel

// -------- AI usage (prompts) --------
// Prompt: "Help me connect Stripe given my current ticket shop set up"
//         → Kept ticket state in TicketViewModel while payment authorization and payout work are delegated to the Stripe-backed service/backend.
// Prompt: "Build the ticket marketplace MVVM so listings, purchases, and seller listings update cleanly"
//         → Added StateFlow-backed active listings, my listings, my purchases, and market average price state for the marketplace UI.
// Prompt: "Add simple listing review logic before tickets appear in the marketplace"
//         → Ticket posting checks proof, quantity, and price range to decide whether a listing is active or pending review.

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yourapp.database.NightlifeApplication
import com.yourapp.MarketplaceReviewDefaults
import com.yourapp.model.TicketListing
import com.yourapp.model.TicketTypes
import com.yourapp.model.VerificationStatuses.ACTIVE
import com.yourapp.model.VerificationStatuses.PENDING_REVIEW
import com.yourapp.model.VerificationStatuses
import com.yourapp.repository.TicketListingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TicketViewModel(
    private val ticketListingRepository: TicketListingRepository
) : ViewModel() {
    private val _activeListings = MutableStateFlow<List<TicketListing>>(emptyList())
    val activeListings: StateFlow<List<TicketListing>> = _activeListings.asStateFlow()

    private val _myListings = MutableStateFlow<List<TicketListing>>(emptyList())
    val myListings: StateFlow<List<TicketListing>> = _myListings.asStateFlow()

    private val _myPurchases = MutableStateFlow<List<TicketListing>>(emptyList())
    val myPurchases: StateFlow<List<TicketListing>> = _myPurchases.asStateFlow()

    private val _marketAveragePrice = MutableStateFlow(0.0)
    val marketAveragePrice: StateFlow<Double> = _marketAveragePrice.asStateFlow()

    fun refreshAll(currentUserId: String?) {
        viewModelScope.launch {
            val active = withContext(Dispatchers.IO) { ticketListingRepository.getActiveListings() }
            _activeListings.value = active
            _marketAveragePrice.value = if (active.isEmpty()) 0.0 else active.map { it.price }.average()
            if (currentUserId.isNullOrBlank()) {
                _myListings.value = emptyList()
                _myPurchases.value = emptyList()
            } else {
                _myListings.value = withContext(Dispatchers.IO) { ticketListingRepository.getBySellerId(currentUserId) }
                _myPurchases.value = withContext(Dispatchers.IO) { ticketListingRepository.getByBuyerUserId(currentUserId) }
            }
        }
    }

    fun postMobileQrListing(
        sellerId: String,
        eventName: String,
        venue: String,
        price: Double,
        qtyAvailable: Int,
        proofUrl: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val existing = ticketListingRepository.getAll()
                    val sameMarket = existing.filter {
                        it.verificationStatus == ACTIVE &&
                            it.ticketType == TicketTypes.MOBILE_QR &&
                            it.eventName.equals(eventName, ignoreCase = true)
                    }
                    val baselineAverage = if (sameMarket.isEmpty()) existing.filter { it.verificationStatus == ACTIVE }.map { it.price }.average() else sameMarket.map { it.price }.average()
                    val hasReasonablePrice = if (baselineAverage.isNaN() || baselineAverage <= 0.0) {
                        price in MarketplaceReviewDefaults.MIN_AUTO_APPROVAL_PRICE..MarketplaceReviewDefaults.MAX_AUTO_APPROVAL_PRICE
                    } else {
                        price in (baselineAverage * MarketplaceReviewDefaults.MIN_MARKET_PRICE_MULTIPLIER)..
                            (baselineAverage * MarketplaceReviewDefaults.MAX_MARKET_PRICE_MULTIPLIER)
                    }
                    val autoApproved = proofUrl.isNotBlank() && qtyAvailable in 1..8 && hasReasonablePrice
                    ticketListingRepository.add(
                        TicketListing(
                            sellerId = sellerId,
                            eventName = eventName,
                            venue = venue,
                            price = price,
                            qtyAvailable = qtyAvailable,
                            createdAt = System.currentTimeMillis(),
                            ticketType = TicketTypes.MOBILE_QR,
                            verificationStatus = if (autoApproved) ACTIVE else PENDING_REVIEW,
                            verificationProofUrl = proofUrl,
                            verificationNotes = if (autoApproved) {
                                MarketplaceReviewDefaults.AUTO_VERIFIED_NOTE
                            } else {
                                MarketplaceReviewDefaults.MANUAL_REVIEW_NOTE
                            }
                        )
                    )
                }
                Unit
            }.onSuccess {
                refreshAll(sellerId)
                onResult(Result.success(Unit))
            }.onFailure { throwable ->
                onResult(Result.failure(throwable))
            }
        }
    }

    fun approveListing(listingId: Long, reviewerId: String, currentUserId: String?) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ticketListingRepository.approveListing(listingId, reviewerId) }
            refreshAll(currentUserId)
        }
    }

    fun rejectListing(listingId: Long, reviewerId: String, notes: String, currentUserId: String?) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ticketListingRepository.rejectListing(listingId, reviewerId, notes) }
            refreshAll(currentUserId)
        }
    }

    fun markPaidHeld(listingId: Long, buyerUserId: String, paymentReferenceId: String, chargeId: String?) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                ticketListingRepository.markPaidHeld(listingId, buyerUserId, paymentReferenceId, chargeId)
            }
            refreshAll(buyerUserId)
        }
    }

    fun confirmReceived(listingId: Long, currentUserId: String?) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                ticketListingRepository.markBuyerConfirmed(listingId)
                ticketListingRepository.markPayoutReleased(
                    listingId,
                    payoutReference = MarketplaceReviewDefaults.MANUAL_PAYOUT_RELEASE_REFERENCE
                )
            }
            refreshAll(currentUserId)
        }
    }
}

class TicketViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val nightlifeApplication = application as? NightlifeApplication
            ?: throw IllegalArgumentException("Application must be NightlifeApplication")
        return TicketViewModel(nightlifeApplication.ticketListingRepository) as T
    }
}
