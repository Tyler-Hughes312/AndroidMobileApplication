package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Centralized repeated map defaults, auth messages, backend function names, Firestore field names, and shared app constants.

object DefaultMapLocation {
    // Neutral map camera only. This is never displayed as a found user location.
    const val LATITUDE = 0.0
    const val LONGITUDE = 0.0
    const val HOME_MAP_ZOOM = 14f
    const val FULL_MAP_ZOOM = 17f
    const val CURRENT_LOCATION_TIMEOUT_MS = 3_000L
    const val LOCATION_UPDATE_INTERVAL_MS = 5_000L
    const val FASTEST_LOCATION_UPDATE_INTERVAL_MS = 2_000L
    const val MIN_LOCATION_UPDATE_DISTANCE_METERS = 10f
}

object VenueCrowdStatuses {
    const val BUSY = "Busy"
    const val VERY_BUSY = "Very Busy"
}

object StripeBackendConfig {
    const val CREATE_SELLER_ONBOARDING_FUNCTION = "createStripeSellerOnboarding"
    const val CREATE_CHECKOUT_SESSION_FUNCTION = "createStripeCheckoutSession"
    const val RELEASE_SELLER_PAYOUT_FUNCTION = "releaseStripeSellerPayout"
    const val FUNCTIONS_REGION = "us-central1"
    const val DEFAULT_SELLER_STATUS = "onboarding_started"
    const val DEFAULT_PAYMENT_STATUS = "checkout_created"
    const val DEFAULT_PAYOUT_STATUS = "released"
    const val SELLER_ONBOARDING_ERROR_MESSAGE = "Could not start Stripe onboarding."
    const val PAYMENT_AUTHORIZATION_ERROR_MESSAGE = "Could not start Stripe checkout."
    const val PAYOUT_RELEASE_ERROR_MESSAGE = "Could not release the seller payout."
}

object HttpContentTypes {
    const val APPLICATION_JSON = "application/json"
}

object MarketplaceReviewDefaults {
    const val MIN_AUTO_APPROVAL_PRICE = 5.0
    const val MAX_AUTO_APPROVAL_PRICE = 2000.0
    const val MIN_MARKET_PRICE_MULTIPLIER = 0.35
    const val MAX_MARKET_PRICE_MULTIPLIER = 2.2
    const val AUTO_VERIFIED_NOTE = "Auto-verified by marketplace checks."
    const val MANUAL_REVIEW_NOTE = "Needs manual verification due to outlier checks."
    const val MANUAL_PAYOUT_RELEASE_REFERENCE = "manual_release"
}

object FirestoreCollections {
    const val USERS = "users"
    const val PHOTOS = "photos"
    const val PROFILE_POSTS = "profile_posts"
    const val TICKETS = "tickets"
    const val TICKET_LISTINGS = "ticketListings"
    const val GOING = "going"
    const val FRIENDSHIPS = "friendships"
    const val FRIEND_REQUESTS = "friend_requests"
    const val CHAT_THREADS = "chat_threads"
    const val CHAT_MEDIA_MESSAGES = "chat_media_messages"
    const val CITY_CACHE = "city_cache"
    const val POST_LIKES = "post_likes"
    const val POST_COMMENTS = "post_comments"
    const val VENUES = "venues"
    const val MESSAGES = "messages"
}

object FirestoreFields {
    const val LOCAL_ID = "localId"
    const val USER_ID = "userId"
    const val OWNER_IDENTITY_IDS = "ownerIdentityIds"
    const val FIREBASE_UID = "firebaseUid"
    const val LOCAL_USER_ID = "localUserId"
    const val EMAIL = "email"
    const val DISPLAY_NAME = "displayName"
    const val BIO = "bio"
    const val AVATAR_URL = "avatarUrl"
    const val IS_PRIVATE = "isPrivate"
    const val USER_TYPE = "userType"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val URL = "url"
    const val THUMBNAIL_URL = "thumbnailUrl"
    const val PROFILE_POST_ID = "profilePostId"
    const val VENUE_ID = "venueId"
    const val TAGGED_VENUE_ID = "taggedVenueId"
    const val TAGGED_VENUE_NAME = "taggedVenueName"
    const val CAPTION = "caption"
    const val EVENT_ID = "eventId"
    const val EVENT_NAME = "eventName"
    const val EVENT_DATE = "eventDate"
    const val VENUE = "venue"
    const val QUANTITY = "qty"
    const val TRANSACTION_ID = "transactionId"
    const val SELLER_ID = "sellerId"
    const val PRICE = "price"
    const val QUANTITY_AVAILABLE = "qtyAvailable"
    const val TICKET_TYPE = "ticketType"
    const val VERIFICATION_STATUS = "verificationStatus"
    const val VERIFICATION_PROOF_URL = "verificationProofUrl"
    const val VERIFICATION_NOTES = "verificationNotes"
    const val PAYMENT_STATUS = "paymentStatus"
    const val PAYOUT_STATUS = "payoutStatus"
    const val BUYER_USER_ID = "buyerUserId"
    const val BUYER_CONFIRMED_AT = "buyerConfirmedAt"
    const val PAYMENT_INTENT_ID = "paymentIntentId"
    const val CHARGE_ID = "chargeId"
    const val PAYOUT_REFERENCE = "payoutReference"
    const val REVIEWED_BY = "reviewedBy"
    const val REVIEWED_AT = "reviewedAt"
    const val FROM_USER_ID = "fromUserId"
    const val TO_USER_ID = "toUserId"
    const val FRIEND_ID = "friendId"
    const val ACCEPTED = "accepted"
    const val PARTICIPANT_IDS = "participantIds"
    const val UNREAD_COUNTS = "unreadCounts"
    const val NEW_THREAD_FOR = "newThreadFor"
    const val LAST_MESSAGE_TYPE = "lastMessageType"
    const val LAST_MESSAGE_PREVIEW = "lastMessagePreview"
    const val SENDER_ID = "senderId"
    const val RECIPIENT_ID = "recipientId"
    const val TEXT = "text"
    const val TYPE = "type"
    const val MEDIA_URL = "mediaUrl"
    const val AUTHOR_NAME = "authorName"
    const val READ_AT = "readAt"
    const val LAST_REFRESHED_AT = "lastRefreshedAt"
    const val VENUE_COUNT = "venueCount"
    const val IS_NIGHTLIFE = "isNightlife"
    const val LATITUDE = "latitude"
    const val LONGITUDE = "longitude"
    const val CITY_NAME = "cityName"
    const val NAME = "name"
    const val ADDRESS = "address"
    const val RATING = "rating"
    const val USER_RATING_COUNT = "userRatingCount"
    const val PRIMARY_TYPE = "primaryType"
    const val TYPES = "types"
}

object FirebaseFunctionsNames {
    const val REFRESH_CITY_VIEWPORT = "refreshCityViewport"
}

object FirebaseFunctionPayloadFields {
    const val CITY_ID = "cityId"
    const val CENTER_LATITUDE = "centerLat"
    const val CENTER_LONGITUDE = "centerLng"
    const val MIN_LATITUDE = "minLat"
    const val MAX_LATITUDE = "maxLat"
    const val MIN_LONGITUDE = "minLng"
    const val MAX_LONGITUDE = "maxLng"
    const val RADIUS_METERS = "radiusMeters"
    const val VIEWPORT_KEY = "viewportKey"
}

object VenueDefaults {
    const val UNKNOWN_NAME = "Unknown"
    const val UNKNOWN_BAR_NAME = "Unknown bar"
    const val UNKNOWN_VENUE_NAME = "Unknown venue"
}

object ActivityDefaults {
    const val CHECK_IN_TIME_NOW = "now"
    const val CHECK_IN_TEXT_PREFIX = "is going to"
}

object ProfilePostDefaults {
    const val COMMENT_AUTHOR_NAME = "User"
    const val STORAGE_FOLDER = "profile_posts"
    const val STORAGE_FILE_PREFIX = "post_"
    const val STORAGE_IMAGE_EXTENSION = ".jpg"
}

object ChatMessageTypes {
    const val TEXT = "text"
    const val VIDEO = "video"
}

object ChatMediaPreviewLabels {
    const val PHOTO = "Photo"
    const val VIDEO = "Video"
}

object ChatSearchStatusMessages {
    const val UNKNOWN_USER = "Unknown"
    const val UNKNOWN_ERROR = "unknown error"
    const val FIREBASE_LOAD_FAILED = "Could not load users from Firebase server."
    const val NO_FIREBASE_USERS = "No users exist in Firebase yet."
    const val NO_OTHER_USERS = "No other users yet. Create another account to test adding friends."
    const val MESSAGE_APPROVED_FRIENDS_OR_PUBLIC_ONLY = "You can only message approved friends or public accounts."
    const val FOLLOW_REQUEST_MISSING = "That follow request no longer exists."
    const val APPROVE_OWN_REQUESTS_ONLY = "You can only approve requests sent to your account."
    const val DENY_OWN_REQUESTS_ONLY = "You can only deny requests sent to your account."
    const val REQUEST_ALREADY_APPROVED = "Request already approved."
    const val REQUEST_MISSING_SENDER = "Request is missing sender identity."
    const val REQUEST_MISSING_RECEIVER = "Request is missing receiver identity."
    const val FRIEND_REQUEST_APPROVED = "Friend request approved."
    const val FRIEND_REQUEST_DENIED = "Friend request denied."
    const val VERIFY_ACCOUNT_FAILED = "Could not verify your account identity."
    const val FIND_ACCOUNT_FAILED = "Could not find that account."
    const val VERIFY_TARGET_ACCOUNT_FAILED = "Could not verify target account identity."
    const val ALREADY_FOLLOWING = "Already following this account."
    const val FOLLOW_REQUEST_ALREADY_SENT = "Follow request already sent."
    const val INCOMING_REQUEST_ALREADY_EXISTS = "This account already requested you. Approve it in requests."
    const val FOLLOW_REQUEST_SENT = "Follow request sent. Waiting for approval."
    const val FOLLOWING_ADDED = "Following added."
}

object AuthDefaults {
    const val FIREBASE_AUTH_PASSWORD_HASH = "firebase_auth"
    const val STANDARD_USER_TYPE = "standard"
    const val MAX_BIO_CHARACTERS = 300
}

object AuthMessages {
    const val GOOGLE_SIGN_IN_CANCELLED = "Google sign-in was cancelled."
    const val NO_GOOGLE_ACCOUNT_SELECTED = "No Google account selected."
    const val MISSING_GOOGLE_SIGN_IN_TOKEN = "Google sign-in token was missing."
    const val NO_FIREBASE_USER_FOUND = "No Firebase user found."
    const val GOOGLE_ACCOUNT_EMAIL_MISSING = "Google account did not provide an email."
    const val GOOGLE_SIGN_IN_FAILED = "Google sign-in failed."
    const val GOOGLE_SIGN_IN_CONFIGURATION_ERROR =
        "Google Sign-In is not set up for this build. In Firebase Console → Project settings → your Android app, add the SHA-1 from your signing key (run ./gradlew signingReport for debug), save, download google-services.json if needed, and rebuild."
    const val ACCOUNT_CREATED_NO_FIREBASE_USER = "Account created but no Firebase user found."
    const val INVALID_EMAIL_ADDRESS = "Enter a valid email address, like name@example.com."
    const val EMAIL_AND_PASSWORD_REQUIRED = "Email and password are required."
    const val NO_ACCOUNT_FOUND = "No account is registered with that email. Create an account first."
    const val ACCOUNT_DISABLED = "This account is disabled."
    const val INCORRECT_EMAIL_OR_PASSWORD = "The password is incorrect for this email."
    const val EMAIL_ALREADY_IN_USE = "An account already exists with this email. Sign in instead."
    const val WEAK_PASSWORD = "Password must be at least 8 characters and include at least 1 number and 1 special character."
    const val PASSWORDS_DO_NOT_MATCH = "Passwords do not match."
    const val SIGN_IN_ACCOUNT_FAILED = "Could not sign in to this account."
    const val CREATE_ACCOUNT_FAILED = "Could not create this account. Check the email and password and try again."
    const val NETWORK_ERROR = "Network error. Check internet and try again."
}

object FirebaseAuthErrorCodes {
    const val USER_NOT_FOUND = "ERROR_USER_NOT_FOUND"
    const val USER_DISABLED = "ERROR_USER_DISABLED"
    const val WRONG_PASSWORD = "ERROR_WRONG_PASSWORD"
    const val INVALID_EMAIL = "ERROR_INVALID_EMAIL"
    const val INVALID_CREDENTIAL = "ERROR_INVALID_CREDENTIAL"
}

object AuthAvatarStorageConfig {
    const val STORAGE_FOLDER = "auth_avatars"
    const val STORAGE_FILE_PREFIX = "avatar_"
    const val STORAGE_IMAGE_EXTENSION = ".jpg"
}

object LogMessages {
    const val PHOTO_METADATA_WRITE_FAILURE = "Photo metadata write failure ->"
    const val PHOTO_METADATA_LOCAL_FALLBACK = "Firestore write failed for photo metadata; keeping local copy."
    const val PROFILE_POST_LOCAL_FALLBACK = "Firestore write failed for profile post; keeping local copy."
}
