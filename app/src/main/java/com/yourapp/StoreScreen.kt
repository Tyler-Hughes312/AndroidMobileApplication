package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "Help me connect Stripe given my current ticket shop set up"
//         → Wired marketplace buy, seller onboarding, checkout launch, and buyer confirmation actions to the Stripe payment service.
// Prompt: "Make the ticket marketplace page show available tickets, my listings, purchases, and a clean sell ticket flow"
//         → Built the Compose marketplace screen with active listings, seller listing status, buyer purchase status, and a multi-step post-ticket form.
// Prompt: "Add a safer ticket transaction flow where funds are held until the buyer confirms the ticket"
//         → Buyer checkout opens Stripe, paid listings move into held status, and confirming receipt calls the backend payout release flow.

// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Replaced marketplace copy with string resources and reused shared form styling/helpers for repeated ticket UI controls.

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import com.yourapp.model.Friend
import com.yourapp.model.PayoutStatuses
import com.yourapp.model.Ticket
import com.yourapp.model.TicketListing
import com.yourapp.model.TicketTypes
import com.yourapp.model.VerificationStatuses
import com.yourapp.payment.StripePaymentService
import com.yourapp.ui.theme.NightLifeStyle
import com.yourapp.viewmodel.TicketViewModel
import com.yourapp.viewmodel.TicketViewModelFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeStoreScreen(
    currentUserId: String?,
    ticketListings: List<TicketListing>,
    myTickets: List<Ticket>,
    mockFriends: List<Friend>,
    currentPage: Int = 3,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val androidApplication = context.applicationContext as Application
    val viewModel: TicketViewModel = viewModel(factory = TicketViewModelFactory(androidApplication))
    val activeListings by viewModel.activeListings.collectAsState(initial = emptyList())
    val myListings by viewModel.myListings.collectAsState(initial = emptyList())
    val myPurchases by viewModel.myPurchases.collectAsState(initial = emptyList())
    val marketAveragePrice by viewModel.marketAveragePrice.collectAsState(initial = 0.0)
    val appData = LocalAppData.current
    val isReviewer = appData.currentUser?.userType == "admin"
    val signInToPostTicketsMessage = stringResource(R.string.store_sign_in_post_tickets)
    val signInToBuyTicketsMessage = stringResource(R.string.store_sign_in_buy_tickets)
    val stripePaymentHeldMessageFormat = stringResource(R.string.store_stripe_payment_held_format)
    val stripePayoutReleasedMessageFormat = stringResource(R.string.store_stripe_payout_released_format)
    val paymentFailedMessageFormat = stringResource(R.string.store_payment_failed_format)
    val unknownErrorMessage = stringResource(R.string.store_unknown_error)
    val submitFailedMessageFormat = stringResource(R.string.store_submit_failed_format)
    val reviewerDefaultId = stringResource(R.string.store_reviewer_default_id)
    val rejectedByReviewerNote = stringResource(R.string.store_rejected_by_reviewer)

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val paymentService = remember { StripePaymentService() }
    var showPostPage by remember { mutableStateOf(false) }
    var rejectNotes by remember { mutableStateOf("") }

    LaunchedEffect(currentUserId, ticketListings) {
        viewModel.refreshAll(currentUserId)
    }

    DisposableEffect(lifecycleOwner, currentUserId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAll(currentUserId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.store_marketplace_title), fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                actions = {
                    TextButton(
                        onClick = {
                            if (currentUserId.isNullOrBlank()) {
                                scope.launch { snackbarHostState.showSnackbar(signInToPostTicketsMessage) }
                            } else {
                                showPostPage = true
                            }
                        }
                    ) {
                        Text(stringResource(R.string.store_post_ticket), color = NightLifeStyle.Cyan)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings), tint = NightLifeStyle.TextSecondary)
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = NightLifeStyle.Surface) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(Icons.Filled.Home, stringResource(R.string.nav_home), tint = if (currentPage == 0) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToChats) {
                        Icon(Icons.Filled.Email, stringResource(R.string.nav_chats), tint = if (currentPage == 1) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(Icons.Filled.Place, stringResource(R.string.nav_map), tint = if (currentPage == 2) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(Icons.Filled.ShoppingCart, stringResource(R.string.nav_store), tint = if (currentPage == 3) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Filled.Person, stringResource(R.string.nav_profile), tint = if (currentPage == 4) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            if (!currentUserId.isNullOrBlank()) {
                Button(
                    onClick = { showPostPage = true },
                    colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.store_post_ticket))
                }
            }

            Text(
                text = stringResource(R.string.store_available_tickets_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(16.dp),
                color = NightLifeStyle.TextPrimary
            )
            if (activeListings.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.store_marketplace_average), fontWeight = FontWeight.SemiBold, color = NightLifeStyle.TextPrimary)
                        Text(
                            stringResource(R.string.store_marketplace_average_format, marketAveragePrice),
                            fontWeight = FontWeight.Bold,
                            color = NightLifeStyle.Cyan
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (myListings.isNotEmpty() && !currentUserId.isNullOrBlank()) {
                val escrowHeldTotal = myListings
                    .filter { it.payoutStatus == PayoutStatuses.HELD || it.payoutStatus == PayoutStatuses.RELEASING }
                    .sumOf { it.price * it.qtyAvailable }
                val escrowReleasedTotal = myListings
                    .filter { it.payoutStatus == PayoutStatuses.RELEASED }
                    .sumOf { it.price * it.qtyAvailable }
                Text(
                    text = stringResource(R.string.store_my_listings_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = NightLifeStyle.TextPrimary
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.store_escrow_funds), fontWeight = FontWeight.SemiBold, color = NightLifeStyle.TextPrimary)
                        Text(
                            stringResource(R.string.store_held_funds_format, escrowHeldTotal),
                            color = NightLifeStyle.Cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.store_released_funds_format, escrowReleasedTotal),
                            color = NightLifeStyle.Success,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(myListings) { listing ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(listing.eventName, fontWeight = FontWeight.SemiBold, color = NightLifeStyle.TextPrimary)
                                Text(
                                    stringResource(R.string.store_verification_format, listing.verificationStatus),
                                    fontSize = 12.sp,
                                    color = NightLifeStyle.TextSecondary
                                )
                                Text(
                                    stringResource(R.string.store_payout_format, listing.payoutStatus),
                                    fontSize = 12.sp,
                                    color = NightLifeStyle.TextSecondary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (myPurchases.isNotEmpty() && !currentUserId.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.store_my_purchases_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = NightLifeStyle.TextPrimary
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(myPurchases) { listing ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(listing.eventName, fontWeight = FontWeight.SemiBold, color = NightLifeStyle.TextPrimary)
                                Text(
                                    stringResource(R.string.store_payment_format, listing.paymentStatus),
                                    fontSize = 12.sp,
                                    color = NightLifeStyle.TextSecondary
                                )
                                if (listing.payoutStatus == PayoutStatuses.HELD && listing.buyerConfirmedAt == null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    withContext(Dispatchers.IO) {
                                                        paymentService.releaseSellerPayout(
                                                            listingId = listing.id,
                                                            buyerUserId = currentUserId
                                                        )
                                                    }
                                                }.onSuccess { payout ->
                                                    viewModel.refreshAll(currentUserId)
                                                    snackbarHostState.showSnackbar(
                                                        stripePayoutReleasedMessageFormat.format(payout.status)
                                                    )
                                                }.onFailure {
                                                    snackbarHostState.showSnackbar(
                                                        paymentFailedMessageFormat.format(it.message ?: unknownErrorMessage)
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Text(stringResource(R.string.store_confirm_received_ticket))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (myTickets.isNotEmpty() && !currentUserId.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.store_my_tickets_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = NightLifeStyle.TextPrimary
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 180.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(myTickets) { ticket ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ticket.eventName ?: stringResource(R.string.store_event_ticket_fallback),
                                        fontWeight = FontWeight.SemiBold,
                                        color = NightLifeStyle.TextPrimary
                                    )
                                    Text(
                                        text = ticket.venue ?: stringResource(R.string.store_unknown_venue),
                                        fontSize = 12.sp,
                                        color = NightLifeStyle.TextSecondary
                                    )
                                }
                                Text(
                                    text = "x${ticket.qty}",
                                    fontWeight = FontWeight.Bold,
                                    color = NightLifeStyle.Cyan
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (isReviewer) {
                val pending = myListings.filter { it.verificationStatus == VerificationStatuses.PENDING_REVIEW } +
                    activeListings.filter { it.verificationStatus == VerificationStatuses.PENDING_REVIEW }
                if (pending.isNotEmpty()) {
                    Text(
                    text = stringResource(R.string.store_pending_review_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = NightLifeStyle.TextPrimary
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 220.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(pending.distinctBy { it.id }) { listing ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(listing.eventName, fontWeight = FontWeight.SemiBold, color = NightLifeStyle.TextPrimary)
                                    Text(
                                        listing.verificationProofUrl ?: stringResource(R.string.store_no_proof_url),
                                        fontSize = 12.sp,
                                        color = NightLifeStyle.TextSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            viewModel.approveListing(
                                                listing.id,
                                                appData.currentUser?.id?.toString() ?: reviewerDefaultId,
                                                currentUserId
                                            )
                                        }) { Text(stringResource(R.string.action_approve)) }
                                        Button(onClick = {
                                            val notes = rejectNotes.ifBlank { rejectedByReviewerNote }
                                            viewModel.rejectListing(
                                                listing.id,
                                                appData.currentUser?.id?.toString() ?: reviewerDefaultId,
                                                notes,
                                                currentUserId
                                            )
                                            rejectNotes = ""
                                        }) { Text(stringResource(R.string.store_reject)) }
                                    }
                                    OutlinedTextField(
                                        value = rejectNotes,
                                        onValueChange = { rejectNotes = it },
                                        label = { Text(stringResource(R.string.store_rejection_note_label)) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
            ) {
                if (activeListings.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.store_no_tickets), color = NightLifeStyle.TextSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(activeListings) { listing ->
                            TicketListingCard(listing) {
                                scope.launch {
                                    if (currentUserId.isNullOrBlank()) {
                                        snackbarHostState.showSnackbar(signInToBuyTicketsMessage)
                                        return@launch
                                    }
                                    runCatching {
                                        val payment = withContext(Dispatchers.IO) {
                                            paymentService.authorizeBuyerPayment(
                                                listingId = listing.id,
                                                buyerUserId = currentUserId,
                                                amountDollars = listing.price
                                            )
                                        }
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(payment.checkoutUrl)))
                                        snackbarHostState.showSnackbar(stripePaymentHeldMessageFormat.format(payment.status))
                                    }.onFailure {
                                        snackbarHostState.showSnackbar(paymentFailedMessageFormat.format(it.message ?: unknownErrorMessage))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPostPage && !currentUserId.isNullOrBlank()) {
        PostTicketListingPage(
            sellerUserId = currentUserId,
            onBack = { showPostPage = false },
            onSubmit = { eventName, venue, price, qty, proofUri ->
                viewModel.postMobileQrListing(
                    sellerId = currentUserId,
                    eventName = eventName,
                    venue = venue,
                    price = price,
                    qtyAvailable = qty,
                    proofUrl = proofUri
                ) { result ->
                    result.onSuccess {
                        showPostPage = false
                    }.onFailure { throwable ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                submitFailedMessageFormat.format(throwable.message ?: unknownErrorMessage)
                            )
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun TicketListingCard(listing: TicketListing, onBuyClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.eventName,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NightLifeStyle.TextPrimary
                )
                Text(
                    text = listing.venue ?: stringResource(R.string.store_unknown_venue),
                    fontSize = 14.sp,
                    color = NightLifeStyle.TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.store_quantity_left_format, listing.qtyAvailable),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NightLifeStyle.Cyan
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.store_price_amount_format, listing.price),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NightLifeStyle.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onBuyClick,
                    colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.action_buy), fontSize = 14.sp)
                }
            }
        }
    }
}

private enum class ListingStep(@StringRes val titleRes: Int) {
    EVENT(R.string.store_step_event),
    TICKET(R.string.store_step_ticket),
    DELIVERY(R.string.store_step_delivery),
    PAYMENT(R.string.store_step_payment),
    REVIEW(R.string.store_step_review)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostTicketListingPage(
    sellerUserId: String,
    onBack: () -> Unit,
    onSubmit: (eventName: String, venue: String, price: Double, qty: Int, proofUri: String) -> Unit
) {
    var eventName by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var ticketSection by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var receiverMethod by remember { mutableStateOf("") }
    var sellerStripeEmail by remember { mutableStateOf("") }
    var sellerStripeAccountId by remember { mutableStateOf("") }
    var stripeOnboardingUrl by remember { mutableStateOf("") }
    var stripeStatusText by remember { mutableStateOf("") }
    var isConnectingStripe by remember { mutableStateOf(false) }
    var currentStep by remember { mutableStateOf(ListingStep.EVENT) }
    var proofUri by remember { mutableStateOf<Uri?>(null) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val stripePaymentService = remember { StripePaymentService() }
    val unknownErrorMessage = stringResource(R.string.store_unknown_error)
    val defaultReceiverMethod = stringResource(R.string.store_default_receiver_method)
    val stripeAccountLinkedMessageFormat = stringResource(R.string.store_stripe_account_linked_format)
    val stripeConnectFailedMessageFormat = stringResource(R.string.store_stripe_connect_failed_format)
    LaunchedEffect(defaultReceiverMethod) {
        if (receiverMethod.isBlank()) {
            receiverMethod = defaultReceiverMethod
        }
    }
    val proofLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        proofUri = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.store_create_listing_title),
                        fontWeight = FontWeight.Bold,
                        color = NightLifeStyle.TextPrimary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = NightLifeStyle.TextSecondary
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.action_cancel), color = NightLifeStyle.Cyan)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .background(NightLifeStyle.ScreenBackground)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                stringResource(R.string.store_sell_ticket_title),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = NightLifeStyle.TextPrimary
            )
            Text(
                stringResource(R.string.store_listing_flow_description),
                color = NightLifeStyle.TextSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                stringResource(
                    R.string.store_step_format,
                    currentStep.ordinal + 1,
                    ListingStep.entries.size,
                    stringResource(currentStep.titleRes)
                ),
                color = NightLifeStyle.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(12.dp))
            if (currentStep == ListingStep.EVENT) {
                Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.store_event_details_section),
                            fontWeight = FontWeight.SemiBold,
                            color = NightLifeStyle.TextPrimary
                        )
                        OutlinedTextField(
                            value = eventName,
                            onValueChange = { eventName = it },
                            label = { Text(stringResource(R.string.store_event_name_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                        OutlinedTextField(
                            value = venue,
                            onValueChange = { venue = it },
                            label = { Text(stringResource(R.string.store_venue_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                        OutlinedTextField(
                            value = ticketSection,
                            onValueChange = { ticketSection = it },
                            label = { Text(stringResource(R.string.store_section_notes_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                    }
                }
            }
            if (currentStep == ListingStep.TICKET) {
                Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.store_ticket_price_section),
                            fontWeight = FontWeight.SemiBold,
                            color = NightLifeStyle.TextPrimary
                        )
                        Text(
                            stringResource(R.string.store_ticket_type_format, TicketTypes.MOBILE_QR),
                            color = NightLifeStyle.TextSecondary,
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = price,
                            onValueChange = { price = it },
                            label = { Text(stringResource(R.string.store_price_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                        OutlinedTextField(
                            value = qty,
                            onValueChange = { qty = it },
                            label = { Text(stringResource(R.string.store_quantity_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                    }
                }
            }
            if (currentStep == ListingStep.DELIVERY) {
                Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.store_receiver_method_section),
                            fontWeight = FontWeight.SemiBold,
                            color = NightLifeStyle.TextPrimary
                        )
                        OutlinedTextField(
                            value = receiverMethod,
                            onValueChange = { receiverMethod = it },
                            label = { Text(stringResource(R.string.store_transfer_method_label)) },
                            supportingText = { Text(stringResource(R.string.store_transfer_method_example)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                        Button(
                            onClick = {
                                proofLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (proofUri == null) stringResource(R.string.store_upload_ticket_proof) else stringResource(R.string.store_proof_selected))
                        }
                    }
                }
            }
            if (currentStep == ListingStep.PAYMENT) {
                Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.store_stripe_setup_section),
                            fontWeight = FontWeight.SemiBold,
                            color = NightLifeStyle.TextPrimary
                        )
                        OutlinedTextField(
                            value = sellerStripeEmail,
                            onValueChange = { sellerStripeEmail = it },
                            label = { Text(stringResource(R.string.store_seller_payout_email_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = storeOutlinedFieldColors()
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    isConnectingStripe = true
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            stripePaymentService.createSellerOnboardingLink(
                                                sellerUserId = sellerUserId,
                                                sellerEmail = sellerStripeEmail.trim()
                                            )
                                        }
                                    }.onSuccess { result ->
                                        sellerStripeAccountId = result.sellerAccountId
                                        stripeOnboardingUrl = result.onboardingUrl
                                        stripeStatusText = stripeAccountLinkedMessageFormat.format(result.status)
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.onboardingUrl)))
                                    }.onFailure {
                                        stripeStatusText = stripeConnectFailedMessageFormat.format(it.message ?: unknownErrorMessage)
                                    }
                                    isConnectingStripe = false
                                }
                            },
                            enabled = sellerStripeEmail.isNotBlank() && !isConnectingStripe,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isConnectingStripe) stringResource(R.string.store_stripe_connecting) else stringResource(R.string.store_connect_stripe_account))
                        }
                        if (stripeStatusText.isNotBlank()) {
                            Text(stripeStatusText, color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
                        }
                        if (stripeOnboardingUrl.isNotBlank()) {
                            Text(
                                stringResource(R.string.store_onboarding_link_format, stripeOnboardingUrl),
                                color = NightLifeStyle.Cyan,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            if (currentStep == ListingStep.REVIEW) {
                Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.store_review_listing_section),
                            fontWeight = FontWeight.SemiBold,
                            color = NightLifeStyle.TextPrimary
                        )
                        Text(stringResource(R.string.store_review_event_format, eventName), color = NightLifeStyle.TextPrimary)
                        Text(stringResource(R.string.store_review_venue_format, venue), color = NightLifeStyle.TextPrimary)
                        Text(stringResource(R.string.store_review_price_format, price), color = NightLifeStyle.TextPrimary)
                        Text(stringResource(R.string.store_review_quantity_format, qty), color = NightLifeStyle.TextPrimary)
                        Text(stringResource(R.string.store_review_receiver_method_format, receiverMethod), color = NightLifeStyle.TextPrimary)
                        Text(
                            if (sellerStripeAccountId.isBlank()) stringResource(R.string.store_stripe_account_not_connected) else stringResource(R.string.store_stripe_account_format, sellerStripeAccountId),
                            color = if (sellerStripeAccountId.isBlank()) Color(0xFFEF4444) else NightLifeStyle.Success
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        currentStep = ListingStep.entries[(currentStep.ordinal - 1).coerceAtLeast(0)]
                    },
                    enabled = currentStep != ListingStep.EVENT,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_back))
                }
                if (currentStep != ListingStep.REVIEW) {
                    Button(
                        onClick = {
                            currentStep = ListingStep.entries[(currentStep.ordinal + 1).coerceAtMost(ListingStep.entries.lastIndex)]
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_next))
                    }
                } else {
                    Button(
                        onClick = {
                            val parsedPrice = price.toDoubleOrNull() ?: return@Button
                            val parsedQty = qty.toIntOrNull() ?: return@Button
                            val proof = proofUri?.toString() ?: return@Button
                            if (!isPostTicketListingReady(
                                    eventName = eventName,
                                    venue = venue,
                                    price = price,
                                    qty = qty,
                                    receiverMethod = receiverMethod,
                                    proofSelected = proofUri != null,
                                    stripeSellerAccountId = sellerStripeAccountId
                                )
                            ) return@Button
                            onSubmit(eventName.trim(), venue.trim(), parsedPrice, parsedQty, proof)
                        },
                        modifier = Modifier.weight(1f),
                        enabled = isPostTicketListingReady(
                            eventName = eventName,
                            venue = venue,
                            price = price,
                            qty = qty,
                            receiverMethod = receiverMethod,
                            proofSelected = proofUri != null,
                            stripeSellerAccountId = sellerStripeAccountId
                        )
                    ) {
                        Text(stringResource(R.string.store_submit_listing))
                    }
                }
            }
        }
    }
}

@Composable
private fun storeOutlinedFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NightLifeStyle.ElevatedSurface,
    unfocusedContainerColor = NightLifeStyle.ElevatedSurface,
    disabledContainerColor = NightLifeStyle.ElevatedSurface,
    focusedBorderColor = NightLifeStyle.Cyan,
    unfocusedBorderColor = NightLifeStyle.MutedSurface,
    focusedTextColor = NightLifeStyle.TextPrimary,
    unfocusedTextColor = NightLifeStyle.TextPrimary,
    focusedLabelColor = NightLifeStyle.Cyan,
    unfocusedLabelColor = NightLifeStyle.TextSecondary,
    focusedPlaceholderColor = NightLifeStyle.TextSecondary,
    unfocusedPlaceholderColor = NightLifeStyle.TextSecondary,
    focusedSupportingTextColor = NightLifeStyle.TextSecondary,
    unfocusedSupportingTextColor = NightLifeStyle.TextSecondary
)

internal fun isPostTicketListingReady(
    eventName: String,
    venue: String,
    price: String,
    qty: String,
    receiverMethod: String,
    proofSelected: Boolean,
    stripeSellerAccountId: String
): Boolean {
    val parsedPrice = price.toDoubleOrNull()
    val parsedQty = qty.toIntOrNull()
    return eventName.isNotBlank() &&
        venue.isNotBlank() &&
        receiverMethod.isNotBlank() &&
        proofSelected &&
        stripeSellerAccountId.isNotBlank() &&
        parsedPrice != null &&
        parsedPrice > 0.0 &&
        parsedQty != null &&
        parsedQty > 0
}
