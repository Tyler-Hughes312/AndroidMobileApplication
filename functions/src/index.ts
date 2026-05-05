import * as admin from "firebase-admin";
import {createHmac, timingSafeEqual} from "crypto";
import {onCall, onRequest, HttpsError} from "firebase-functions/v2/https";
import {defineSecret} from "firebase-functions/params";
import {isNightlifePlace, nightlifeScore} from "./places";

admin.initializeApp();
const firestoreDatabase = admin.firestore();
const placesApiKey = defineSecret("GOOGLE_PLACES_API_KEY");
const squareAccessToken = defineSecret("SQUARE_ACCESS_TOKEN");
const squareLocationId = defineSecret("SQUARE_LOCATION_ID");
const squareWebhookSignatureKey = defineSecret("SQUARE_WEBHOOK_SIGNATURE_KEY");
const squareWebhookNotificationUrl = defineSecret("SQUARE_WEBHOOK_NOTIFICATION_URL");
const stripeSecretKey = defineSecret("STRIPE_SECRET_KEY");
const stripeWebhookSecret = defineSecret("STRIPE_WEBHOOK_SECRET");
const stripeReturnBaseUrl = defineSecret("STRIPE_RETURN_BASE_URL");
const CITY_CACHE_COLLECTION = "city_cache";
const VENUES_COLLECTION = "venues";
const TICKET_LISTINGS_COLLECTION = "ticketListings";
const SQUARE_CHECKOUTS_COLLECTION = "squareCheckouts";
const STRIPE_CHECKOUTS_COLLECTION = "stripeCheckouts";
const USERS_COLLECTION = "users";
const LAST_REFRESHED_AT_FIELD = "lastRefreshedAt";
const SAMPLED_VIEWPORT_KEYS_FIELD = "sampledViewportKeys";
const GOOGLE_PLACES_SOURCE = "google_places";
const UNKNOWN_PLACE_NAME = "Unknown";
const FRESH_CACHE_REASON = "fresh_cache";
const PLACES_SEARCH_URL = "https://places.googleapis.com/v1/places:searchText";
const PLACES_SEARCH_METHOD = "POST";
const CONTENT_TYPE_HEADER = "Content-Type";
const JSON_CONTENT_TYPE = "application/json";
const GOOGLE_API_KEY_HEADER = "X-Goog-Api-Key";
const GOOGLE_FIELD_MASK_HEADER = "X-Goog-FieldMask";
const PLACES_FIELD_MASK =
  "places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.primaryType,places.types";
const NIGHTLIFE_QUERY_TERMS = ["bars", "night clubs", "cocktail bars", "live music bars", "lounges"];
const AUTHENTICATION_REQUIRED_MESSAGE = "Authentication required.";
const MISSING_CITY_CENTER_MESSAGE = "Missing city and map center fields.";
const PLACES_SEARCH_FAILURE_MESSAGE = "Places searchText failed";
const UNAUTHENTICATED_ERROR_CODE = "unauthenticated";
const INVALID_ARGUMENT_ERROR_CODE = "invalid-argument";
const FAILED_PRECONDITION_ERROR_CODE = "failed-precondition";
const INTERNAL_ERROR_CODE = "internal";
const SQUARE_API_VERSION = "2026-01-22";
const SQUARE_PAYMENT_LINKS_URL = "https://connect.squareup.com/v2/online-checkout/payment-links";
const SQUARE_API_FAILURE_MESSAGE = "Square checkout creation failed";
const STRIPE_API_BASE_URL = "https://api.stripe.com/v1";
const STRIPE_CONNECT_ACCOUNTS_URL = `${STRIPE_API_BASE_URL}/accounts`;
const STRIPE_ACCOUNT_LINKS_URL = `${STRIPE_API_BASE_URL}/account_links`;
const STRIPE_CHECKOUT_SESSIONS_URL = `${STRIPE_API_BASE_URL}/checkout/sessions`;
const STRIPE_PAYMENT_INTENTS_URL = `${STRIPE_API_BASE_URL}/payment_intents`;
const STRIPE_TRANSFERS_URL = `${STRIPE_API_BASE_URL}/transfers`;
const STRIPE_API_FAILURE_MESSAGE = "Stripe request failed";
const STRIPE_CHECKOUT_SESSION_COMPLETED = "checkout.session.completed";
const STRIPE_SIGNATURE_HEADER = "stripe-signature";
const MISSING_LISTING_MESSAGE = "Missing ticket listing.";
const LISTING_NOT_AVAILABLE_MESSAGE = "This ticket is not available for checkout.";
const SELLER_STRIPE_ACCOUNT_REQUIRED_MESSAGE = "Seller must finish Stripe onboarding before listing tickets.";
const PAYOUT_NOT_READY_MESSAGE = "This payout is not ready to release.";
const PAYMENT_LINK_CREATED_STATUS = "checkout_created";
const PAYOUT_RELEASED_STATUS = "released";
const PAYMENT_COMPLETED_STATUS = "COMPLETED";
const PAYMENT_APPROVED_STATUS = "APPROVED";
const ACTIVE_VERIFICATION_STATUS = "active";
const UNPAID_PAYMENT_STATUS = "unpaid";
const PAID_HELD_PAYMENT_STATUS = "paid_held";
const HELD_PAYOUT_STATUS = "held";
const RELEASED_PAYOUT_STATUS = "released";
const SQUARE_SIGNATURE_HEADER = "x-square-hmacsha256-signature";
const AUTHORIZATION_HEADER = "Authorization";
const FORM_CONTENT_TYPE = "application/x-www-form-urlencoded";
const DEFAULT_STRIPE_COUNTRY = "US";
const DEFAULT_STRIPE_CURRENCY = "USD";
const STRIPE_ONBOARDING_STARTED_STATUS = "onboarding_started";

type RefreshRequest = {
  cityId: string;
  centerLat: number;
  centerLng: number;
  minLat: number;
  maxLat: number;
  minLng: number;
  maxLng: number;
  radiusMeters?: number;
  viewportKey?: string;
};

type PlaceResult = {
  id: string;
  displayName?: { text?: string };
  formattedAddress?: string;
  location?: { latitude?: number; longitude?: number };
  rating?: number;
  userRatingCount?: number;
  primaryType?: string;
  types?: string[];
};

type SquareCheckoutRequest = {
  listingId: number;
  buyerUserId?: string;
  currency?: string;
};

type SquarePaymentLinkResponse = {
  payment_link?: {
    id?: string;
    order_id?: string;
    url?: string;
    long_url?: string;
  };
  errors?: Array<{detail?: string}>;
};

type SquarePaymentWebhook = {
  type?: string;
  data?: {
    object?: {
      payment?: {
        id?: string;
        order_id?: string;
        status?: string;
      };
    };
  };
};

type StripeSellerOnboardingRequest = {
  sellerUserId?: string;
  sellerEmail?: string;
  country?: string;
};

type StripeCheckoutRequest = {
  listingId: number;
  buyerUserId?: string;
  currency?: string;
};

type StripePayoutReleaseRequest = {
  listingId: number;
  buyerUserId?: string;
};

type StripeAccountResponse = {
  id?: string;
  error?: {message?: string};
};

type StripeAccountLinkResponse = {
  url?: string;
  error?: {message?: string};
};

type StripeCheckoutSessionResponse = {
  id?: string;
  url?: string;
  payment_intent?: string;
  error?: {message?: string};
};

type StripePaymentIntentResponse = {
  id?: string;
  latest_charge?: string;
  error?: {message?: string};
};

type StripeTransferResponse = {
  id?: string;
  error?: {message?: string};
};

type StripeWebhookEvent = {
  type?: string;
  data?: {
    object?: {
      id?: string;
      payment_intent?: string;
      metadata?: Record<string, string | undefined>;
    };
  };
};

/** Places API (New) returns ids like "places/ChIJ...". Firestore doc ids cannot contain "/". */
function toFirestoreVenueDocId(placeId: string): string {
  const trimmed = placeId.trim();
  const base = trimmed.includes("/") ? trimmed.slice(trimmed.lastIndexOf("/") + 1) : trimmed;
  return base.replace(/[/\\.#$[\]]/g, "_");
}

export const refreshCityViewport = onCall({secrets: [placesApiKey]}, async (request) => {
  if (!request.auth) {
    throw new HttpsError(UNAUTHENTICATED_ERROR_CODE, AUTHENTICATION_REQUIRED_MESSAGE);
  }

  const data = request.data as Partial<RefreshRequest>;
  if (!data.cityId || data.centerLat == null || data.centerLng == null) {
    throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_CITY_CENTER_MESSAGE);
  }

  const cityCacheDocumentRef = firestoreDatabase.collection(CITY_CACHE_COLLECTION).doc(data.cityId);
  const now = Date.now();
  const monthMs = 30 * 24 * 60 * 60 * 1000;
  const existingCityCacheSnapshot = await cityCacheDocumentRef.get();
  const lastRefreshedAt = existingCityCacheSnapshot.get(LAST_REFRESHED_AT_FIELD) ?? 0;
  const venueProbeSnapshot = await cityCacheDocumentRef.collection(VENUES_COLLECTION).limit(13).get();
  const lowVenueCount = venueProbeSnapshot.size < 12;
  const viewportKey = (data.viewportKey ?? "").trim();
  const sampledViewportKeys = (existingCityCacheSnapshot.get(SAMPLED_VIEWPORT_KEYS_FIELD) as string[] | undefined) ?? [];
  const viewportAlreadySampled = viewportKey !== "" && sampledViewportKeys.includes(viewportKey);
  if (
    existingCityCacheSnapshot.exists &&
    now - lastRefreshedAt < monthMs &&
    !lowVenueCount &&
    (viewportKey === "" || viewportAlreadySampled)
  ) {
    return {refreshed: false, reason: FRESH_CACHE_REASON};
  }

  const radiusMeters = Math.max(2000, Math.min(30000, Math.round(data.radiusMeters ?? 20000)));
  const allPlaces = new Map<string, PlaceResult>();

  for (const textQuery of NIGHTLIFE_QUERY_TERMS) {
    const results = await searchText(textQuery, data.centerLat, data.centerLng, radiusMeters);
    for (const place of results) {
      const rawPlaceId = place.id;
      if (!rawPlaceId) continue;
      const venueDocumentId = toFirestoreVenueDocId(rawPlaceId);
      allPlaces.set(venueDocumentId, {...place, id: venueDocumentId});
    }
  }

  const writeBatch = firestoreDatabase.batch();
  const cityVenuesCollectionRef = cityCacheDocumentRef.collection(VENUES_COLLECTION);
  let nightlifeVenueCount = 0;

  allPlaces.forEach((place, placeId) => {
    const name = place.displayName?.text ?? UNKNOWN_PLACE_NAME;
    const types = place.types ?? [];
    if (!isNightlifePlace(types, name, place.primaryType)) return;

    const latitude = place.location?.latitude;
    const longitude = place.location?.longitude;
    if (latitude == null || longitude == null) return;
    nightlifeVenueCount += 1;

    writeBatch.set(
      cityVenuesCollectionRef.doc(placeId),
      {
        cityId: data.cityId,
        cityName: data.cityId,
        name,
        latitude,
        longitude,
        address: place.formattedAddress ?? "",
        rating: place.rating ?? null,
        userRatingCount: place.userRatingCount ?? 0,
        primaryType: place.primaryType ?? null,
        types,
        nightlifeScore: nightlifeScore(types, place.rating),
        isNightlife: true,
        source: GOOGLE_PLACES_SOURCE,
        updatedAt: now,
        firstSeenAt: admin.firestore.FieldValue.serverTimestamp()
      },
      {merge: true}
    );
  });

  const cityMetadata: Record<string, unknown> = {
    cityId: data.cityId,
    centerLat: data.centerLat,
    centerLng: data.centerLng,
    refreshIntervalDays: 30,
    lastRefreshedAt: now,
    venueCount: nightlifeVenueCount
  };
  if (viewportKey !== "") {
    cityMetadata[SAMPLED_VIEWPORT_KEYS_FIELD] = admin.firestore.FieldValue.arrayUnion(viewportKey);
  }

  writeBatch.set(cityCacheDocumentRef, cityMetadata, {merge: true});

  await writeBatch.commit();
  return {refreshed: true, cityId: data.cityId, upserted: nightlifeVenueCount};
});

export const createSquareCheckout = onCall(
  {secrets: [squareAccessToken, squareLocationId]},
  async (request) => {
    if (!request.auth) {
      throw new HttpsError(UNAUTHENTICATED_ERROR_CODE, AUTHENTICATION_REQUIRED_MESSAGE);
    }

    const data = request.data as Partial<SquareCheckoutRequest>;
    const listingId = Number(data.listingId);
    if (!Number.isFinite(listingId) || listingId <= 0) {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_LISTING_MESSAGE);
    }

    const listingSnapshot = await firestoreDatabase
      .collection(TICKET_LISTINGS_COLLECTION)
      .where("localId", "==", listingId)
      .limit(1)
      .get();
    const listingDocument = listingSnapshot.docs[0];
    if (!listingDocument) {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_LISTING_MESSAGE);
    }

    const listing = listingDocument.data();
    if (
      listing.verificationStatus !== ACTIVE_VERIFICATION_STATUS ||
      listing.paymentStatus !== UNPAID_PAYMENT_STATUS ||
      (listing.qtyAvailable ?? 0) <= 0
    ) {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, LISTING_NOT_AVAILABLE_MESSAGE);
    }

    const buyerUserId = String(data.buyerUserId ?? request.auth.uid).trim();
    const existingCheckout = await firestoreDatabase
      .collection(SQUARE_CHECKOUTS_COLLECTION)
      .where("listingId", "==", listingId)
      .where("buyerUserId", "==", buyerUserId)
      .where("completed", "==", false)
      .limit(1)
      .get();
    if (!existingCheckout.empty) {
      const existingCheckoutData = existingCheckout.docs[0].data();
      return {
        paymentLinkId: existingCheckoutData.squarePaymentLinkId,
        orderId: existingCheckoutData.squareOrderId,
        checkoutUrl: existingCheckoutData.checkoutUrl,
        status: PAYMENT_LINK_CREATED_STATUS
      };
    }

    const checkoutDocument = firestoreDatabase.collection(SQUARE_CHECKOUTS_COLLECTION).doc();
    const amountCents = Math.round(Number(listing.price ?? 0) * 100);
    if (amountCents <= 0) {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, LISTING_NOT_AVAILABLE_MESSAGE);
    }

    const squareResponse = await fetch(SQUARE_PAYMENT_LINKS_URL, {
      method: "POST",
      headers: {
        [AUTHORIZATION_HEADER]: `Bearer ${squareAccessToken.value()}`,
        "Square-Version": SQUARE_API_VERSION,
        "Content-Type": JSON_CONTENT_TYPE
      },
      body: JSON.stringify({
        idempotency_key: checkoutDocument.id,
        quick_pay: {
          name: String(listing.eventName ?? "NightLifeSocial ticket"),
          price_money: {
            amount: amountCents,
            currency: String(data.currency ?? "USD")
          },
          location_id: squareLocationId.value()
        },
        payment_note: `NightLifeSocial listing ${listingId}`
      })
    });

    const squareJson = (await squareResponse.json()) as SquarePaymentLinkResponse;
    if (!squareResponse.ok || !squareJson.payment_link?.id || !squareJson.payment_link?.url) {
      console.error(SQUARE_API_FAILURE_MESSAGE, squareResponse.status, squareJson.errors);
      throw new HttpsError(INTERNAL_ERROR_CODE, SQUARE_API_FAILURE_MESSAGE);
    }

    await checkoutDocument.set({
      listingId,
      listingDocumentId: listingDocument.id,
      buyerUserId,
      sellerId: listing.sellerId ?? null,
      amountCents,
      currency: String(data.currency ?? "USD"),
      squarePaymentLinkId: squareJson.payment_link.id,
      squareOrderId: squareJson.payment_link.order_id ?? null,
      checkoutUrl: squareJson.payment_link.url,
      completed: false,
      createdAt: admin.firestore.FieldValue.serverTimestamp()
    });

    return {
      paymentLinkId: squareJson.payment_link.id,
      orderId: squareJson.payment_link.order_id ?? null,
      checkoutUrl: squareJson.payment_link.url,
      status: PAYMENT_LINK_CREATED_STATUS
    };
  }
);

export const squareWebhook = onRequest(
  {secrets: [squareWebhookSignatureKey, squareWebhookNotificationUrl]},
  async (request, response) => {
    if (request.method !== "POST") {
      response.status(405).send("Method not allowed");
      return;
    }

    const rawBody = request.rawBody;
    const signature = request.header(SQUARE_SIGNATURE_HEADER) ?? "";
    if (!isValidSquareWebhookSignature(signature, rawBody)) {
      response.status(401).send("Invalid signature");
      return;
    }

    const event = request.body as SquarePaymentWebhook;
    const payment = event.data?.object?.payment;
    if (!payment?.order_id || !payment.id) {
      response.status(200).send("Ignored");
      return;
    }

    if (payment.status !== PAYMENT_COMPLETED_STATUS && payment.status !== PAYMENT_APPROVED_STATUS) {
      response.status(200).send("Payment not complete");
      return;
    }

    const checkoutSnapshot = await firestoreDatabase
      .collection(SQUARE_CHECKOUTS_COLLECTION)
      .where("squareOrderId", "==", payment.order_id)
      .limit(1)
      .get();
    const checkoutDocument = checkoutSnapshot.docs[0];
    if (!checkoutDocument) {
      response.status(200).send("Checkout not found");
      return;
    }

    const checkout = checkoutDocument.data();
    const listingDocumentId = String(checkout.listingDocumentId ?? "");
    if (listingDocumentId === "") {
      response.status(200).send("Listing document missing");
      return;
    }

    await firestoreDatabase.runTransaction(async (transaction) => {
      const listingRef = firestoreDatabase.collection(TICKET_LISTINGS_COLLECTION).doc(listingDocumentId);
      const listingSnapshot = await transaction.get(listingRef);
      if (!listingSnapshot.exists) return;
      const listing = listingSnapshot.data() ?? {};
      if (listing.paymentStatus === PAID_HELD_PAYMENT_STATUS) return;
      transaction.update(listingRef, {
        paymentStatus: PAID_HELD_PAYMENT_STATUS,
        payoutStatus: HELD_PAYOUT_STATUS,
        buyerUserId: checkout.buyerUserId,
        paymentIntentId: payment.id,
        chargeId: payment.id,
        updatedAt: Date.now()
      });
      transaction.update(checkoutDocument.ref, {
        squarePaymentId: payment.id,
        completed: true,
        completedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    });

    response.status(200).send("OK");
  }
);

export const createStripeSellerOnboarding = onCall(
  {secrets: [stripeSecretKey, stripeReturnBaseUrl]},
  async (request) => {
    if (!request.auth) {
      throw new HttpsError(UNAUTHENTICATED_ERROR_CODE, AUTHENTICATION_REQUIRED_MESSAGE);
    }

    const data = request.data as Partial<StripeSellerOnboardingRequest>;
    const sellerUserId = String(data.sellerUserId ?? "").trim();
    const sellerEmail = String(data.sellerEmail ?? request.auth.token.email ?? "").trim();
    if (sellerUserId === "" || sellerEmail === "") {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, "Seller user ID and email are required.");
    }

    const userDocument = await findUserDocumentByLocalUserId(sellerUserId);
    const existingStripeAccountId = userDocument?.get("stripeAccountId") as string | undefined;
    const accountId = existingStripeAccountId && existingStripeAccountId.trim() !== "" ?
      existingStripeAccountId :
      await createStripeConnectedAccount(sellerEmail, String(data.country ?? DEFAULT_STRIPE_COUNTRY));

    await writeStripeSellerAccount(sellerUserId, request.auth.uid, sellerEmail, accountId);

    const onboardingUrl = await createStripeAccountLink(accountId, sellerUserId);
    return {
      accountId,
      onboardingUrl,
      status: STRIPE_ONBOARDING_STARTED_STATUS
    };
  }
);

export const createStripeCheckoutSession = onCall(
  {secrets: [stripeSecretKey, stripeReturnBaseUrl]},
  async (request) => {
    if (!request.auth) {
      throw new HttpsError(UNAUTHENTICATED_ERROR_CODE, AUTHENTICATION_REQUIRED_MESSAGE);
    }

    const data = request.data as Partial<StripeCheckoutRequest>;
    const listingId = Number(data.listingId);
    if (!Number.isFinite(listingId) || listingId <= 0) {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_LISTING_MESSAGE);
    }

    const listingDocument = await findListingDocumentByLocalId(listingId);
    if (!listingDocument) {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_LISTING_MESSAGE);
    }

    const listing = listingDocument.data();
    if (
      listing.verificationStatus !== ACTIVE_VERIFICATION_STATUS ||
      listing.paymentStatus !== UNPAID_PAYMENT_STATUS ||
      (listing.qtyAvailable ?? 0) <= 0
    ) {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, LISTING_NOT_AVAILABLE_MESSAGE);
    }

    const sellerId = String(listing.sellerId ?? "").trim();
    const sellerUserDocument = await findUserDocumentByLocalUserId(sellerId);
    const sellerStripeAccountId = sellerUserDocument?.get("stripeAccountId") as string | undefined;
    if (!sellerStripeAccountId || sellerStripeAccountId.trim() === "") {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, SELLER_STRIPE_ACCOUNT_REQUIRED_MESSAGE);
    }

    const buyerUserId = String(data.buyerUserId ?? request.auth.uid).trim();
    const existingCheckout = await firestoreDatabase
      .collection(STRIPE_CHECKOUTS_COLLECTION)
      .where("listingId", "==", listingId)
      .where("buyerUserId", "==", buyerUserId)
      .where("completed", "==", false)
      .limit(1)
      .get();
    if (!existingCheckout.empty) {
      const existingCheckoutData = existingCheckout.docs[0].data();
      return {
        sessionId: existingCheckoutData.stripeSessionId,
        checkoutUrl: existingCheckoutData.checkoutUrl,
        status: PAYMENT_LINK_CREATED_STATUS
      };
    }

    const checkoutDocument = firestoreDatabase.collection(STRIPE_CHECKOUTS_COLLECTION).doc();
    const amountCents = Math.round(Number(listing.price ?? 0) * 100);
    if (amountCents <= 0) {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, LISTING_NOT_AVAILABLE_MESSAGE);
    }

    const currency = String(data.currency ?? DEFAULT_STRIPE_CURRENCY).toLowerCase();
    const session = await createStripeCheckout(
      checkoutDocument.id,
      listingId,
      listingDocument.id,
      listing,
      buyerUserId,
      sellerStripeAccountId,
      amountCents,
      currency
    );

    await checkoutDocument.set({
      listingId,
      listingDocumentId: listingDocument.id,
      buyerUserId,
      sellerId,
      sellerStripeAccountId,
      amountCents,
      currency,
      stripeSessionId: session.id,
      stripePaymentIntentId: session.payment_intent ?? null,
      checkoutUrl: session.url,
      completed: false,
      createdAt: admin.firestore.FieldValue.serverTimestamp()
    });

    return {
      sessionId: session.id,
      checkoutUrl: session.url,
      status: PAYMENT_LINK_CREATED_STATUS
    };
  }
);

export const releaseStripeSellerPayout = onCall(
  {secrets: [stripeSecretKey]},
  async (request) => {
    if (!request.auth) {
      throw new HttpsError(UNAUTHENTICATED_ERROR_CODE, AUTHENTICATION_REQUIRED_MESSAGE);
    }

    const data = request.data as Partial<StripePayoutReleaseRequest>;
    const listingId = Number(data.listingId);
    if (!Number.isFinite(listingId) || listingId <= 0) {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_LISTING_MESSAGE);
    }

    const listingDocument = await findListingDocumentByLocalId(listingId);
    if (!listingDocument) {
      throw new HttpsError(INVALID_ARGUMENT_ERROR_CODE, MISSING_LISTING_MESSAGE);
    }

    const listing = listingDocument.data();
    const buyerUserId = String(data.buyerUserId ?? request.auth.uid).trim();
    if (
      listing.paymentStatus !== PAID_HELD_PAYMENT_STATUS ||
      listing.payoutStatus !== HELD_PAYOUT_STATUS ||
      String(listing.buyerUserId ?? "") !== buyerUserId
    ) {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, PAYOUT_NOT_READY_MESSAGE);
    }

    const sellerUserDocument = await findUserDocumentByLocalUserId(String(listing.sellerId ?? ""));
    const sellerStripeAccountId = sellerUserDocument?.get("stripeAccountId") as string | undefined;
    if (!sellerStripeAccountId || sellerStripeAccountId.trim() === "") {
      throw new HttpsError(FAILED_PRECONDITION_ERROR_CODE, SELLER_STRIPE_ACCOUNT_REQUIRED_MESSAGE);
    }

    const amountCents = Math.round(Number(listing.price ?? 0) * 100);
    const transfer = await createStripeTransfer(
      listingId,
      amountCents,
      String(listing.currency ?? DEFAULT_STRIPE_CURRENCY).toLowerCase(),
      sellerStripeAccountId,
      listing.chargeId ? String(listing.chargeId) : undefined
    );

    await firestoreDatabase.collection(TICKET_LISTINGS_COLLECTION).doc(listingDocument.id).update({
      buyerConfirmedAt: Date.now(),
      payoutStatus: RELEASED_PAYOUT_STATUS,
      payoutReference: transfer.id,
      updatedAt: Date.now()
    });

    return {
      transferId: transfer.id,
      status: PAYOUT_RELEASED_STATUS
    };
  }
);

export const stripeWebhook = onRequest(
  {secrets: [stripeWebhookSecret, stripeSecretKey]},
  async (request, response) => {
    if (request.method !== "POST") {
      response.status(405).send("Method not allowed");
      return;
    }

    const rawBody = request.rawBody;
    const signature = request.header(STRIPE_SIGNATURE_HEADER) ?? "";
    if (!isValidStripeWebhookSignature(signature, rawBody)) {
      response.status(401).send("Invalid signature");
      return;
    }

    const event = request.body as StripeWebhookEvent;
    if (event.type !== STRIPE_CHECKOUT_SESSION_COMPLETED) {
      response.status(200).send("Ignored");
      return;
    }

    const session = event.data?.object;
    const sessionId = session?.id;
    if (!sessionId) {
      response.status(200).send("Missing session");
      return;
    }

    const checkoutSnapshot = await firestoreDatabase
      .collection(STRIPE_CHECKOUTS_COLLECTION)
      .where("stripeSessionId", "==", sessionId)
      .limit(1)
      .get();
    const checkoutDocument = checkoutSnapshot.docs[0];
    if (!checkoutDocument) {
      response.status(200).send("Checkout not found");
      return;
    }

    const checkout = checkoutDocument.data();
    const listingDocumentId = String(checkout.listingDocumentId ?? "");
    if (listingDocumentId === "") {
      response.status(200).send("Listing document missing");
      return;
    }

    const paymentIntentId = session.payment_intent ? String(session.payment_intent) : null;
    const paymentIntent = paymentIntentId ? await retrieveStripePaymentIntent(paymentIntentId) : null;
    const chargeId = paymentIntent?.latest_charge ?? paymentIntentId ?? sessionId;

    await firestoreDatabase.runTransaction(async (transaction) => {
      const listingRef = firestoreDatabase.collection(TICKET_LISTINGS_COLLECTION).doc(listingDocumentId);
      const listingSnapshot = await transaction.get(listingRef);
      if (!listingSnapshot.exists) return;
      const listing = listingSnapshot.data() ?? {};
      if (listing.paymentStatus === PAID_HELD_PAYMENT_STATUS) return;
      transaction.update(listingRef, {
        paymentStatus: PAID_HELD_PAYMENT_STATUS,
        payoutStatus: HELD_PAYOUT_STATUS,
        buyerUserId: checkout.buyerUserId,
        paymentIntentId: paymentIntentId ?? checkout.stripePaymentIntentId ?? sessionId,
        chargeId,
        updatedAt: Date.now()
      });
      transaction.update(checkoutDocument.ref, {
        stripePaymentIntentId: paymentIntentId,
        stripeChargeId: chargeId,
        completed: true,
        completedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    });

    response.status(200).send("OK");
  }
);

async function searchText(
  query: string,
  latitude: number,
  longitude: number,
  radiusMeters: number
): Promise<PlaceResult[]> {
  const response = await fetch(PLACES_SEARCH_URL, {
    method: PLACES_SEARCH_METHOD,
    headers: {
      [CONTENT_TYPE_HEADER]: JSON_CONTENT_TYPE,
      [GOOGLE_API_KEY_HEADER]: placesApiKey.value(),
      [GOOGLE_FIELD_MASK_HEADER]: PLACES_FIELD_MASK
    },
    body: JSON.stringify({
      textQuery: query,
      pageSize: 20,
      locationBias: {
        circle: {
          center: {latitude, longitude},
          radius: radiusMeters
        }
      }
    })
  });

  if (!response.ok) {
    const errBody = await response.text();
    console.error(PLACES_SEARCH_FAILURE_MESSAGE, response.status, errBody);
    throw new HttpsError(
      INTERNAL_ERROR_CODE,
      `Places API HTTP ${response.status}: ${errBody.slice(0, 400)}`
    );
  }
  const json = (await response.json()) as {places?: PlaceResult[]};
  return json.places ?? [];
}

function isValidSquareWebhookSignature(signature: string, rawBody: Buffer): boolean {
  if (signature === "") return false;
  const payload = squareWebhookNotificationUrl.value() + rawBody.toString("utf8");
  const expected = createHmac("sha256", squareWebhookSignatureKey.value()).update(payload).digest("base64");
  const signatureBuffer = Buffer.from(signature, "base64");
  const expectedBuffer = Buffer.from(expected, "base64");
  if (signatureBuffer.length !== expectedBuffer.length) return false;
  return timingSafeEqual(signatureBuffer, expectedBuffer);
}

async function findListingDocumentByLocalId(listingId: number): Promise<admin.firestore.QueryDocumentSnapshot | null> {
  const listingSnapshot = await firestoreDatabase
    .collection(TICKET_LISTINGS_COLLECTION)
    .where("localId", "==", listingId)
    .limit(1)
    .get();
  return listingSnapshot.docs[0] ?? null;
}

async function findUserDocumentByLocalUserId(
  localUserId: string
): Promise<admin.firestore.QueryDocumentSnapshot | null> {
  const trimmedLocalUserId = localUserId.trim();
  if (trimmedLocalUserId === "") return null;
  const userSnapshot = await firestoreDatabase
    .collection(USERS_COLLECTION)
    .where("localUserId", "==", trimmedLocalUserId)
    .limit(1)
    .get();
  return userSnapshot.docs[0] ?? null;
}

async function writeStripeSellerAccount(
  sellerUserId: string,
  firebaseUid: string,
  sellerEmail: string,
  stripeAccountId: string
): Promise<void> {
  const existingUserDocument = await findUserDocumentByLocalUserId(sellerUserId);
  const update = {
    localUserId: sellerUserId,
    firebaseUid,
    email: sellerEmail,
    stripeAccountId,
    stripeOnboardingStatus: STRIPE_ONBOARDING_STARTED_STATUS,
    updatedAt: Date.now()
  };
  if (existingUserDocument) {
    await existingUserDocument.ref.set(update, {merge: true});
    return;
  }
  await firestoreDatabase.collection(USERS_COLLECTION).doc(firebaseUid).set(
    {
      ...update,
      createdAt: Date.now()
    },
    {merge: true}
  );
}

async function createStripeConnectedAccount(email: string, country: string): Promise<string> {
  const form = new URLSearchParams();
  form.append("type", "express");
  form.append("country", country.trim().toUpperCase());
  form.append("email", email);
  form.append("capabilities[transfers][requested]", "true");
  form.append("capabilities[card_payments][requested]", "true");

  const response = await postStripeForm<StripeAccountResponse>(STRIPE_CONNECT_ACCOUNTS_URL, form);
  if (!response.id) {
    throw new HttpsError(INTERNAL_ERROR_CODE, response.error?.message ?? STRIPE_API_FAILURE_MESSAGE);
  }
  return response.id;
}

async function createStripeAccountLink(accountId: string, sellerUserId: string): Promise<string> {
  const returnBaseUrl = stripeReturnBaseUrl.value().replace(/\/$/, "");
  const form = new URLSearchParams();
  form.append("account", accountId);
  form.append("refresh_url", `${returnBaseUrl}/stripe/onboarding/refresh?seller=${encodeURIComponent(sellerUserId)}`);
  form.append("return_url", `${returnBaseUrl}/stripe/onboarding/return?seller=${encodeURIComponent(sellerUserId)}`);
  form.append("type", "account_onboarding");

  const response = await postStripeForm<StripeAccountLinkResponse>(STRIPE_ACCOUNT_LINKS_URL, form);
  if (!response.url) {
    throw new HttpsError(INTERNAL_ERROR_CODE, response.error?.message ?? STRIPE_API_FAILURE_MESSAGE);
  }
  return response.url;
}

async function createStripeCheckout(
  idempotencyKey: string,
  listingId: number,
  listingDocumentId: string,
  listing: admin.firestore.DocumentData,
  buyerUserId: string,
  sellerStripeAccountId: string,
  amountCents: number,
  currency: string
): Promise<Required<Pick<StripeCheckoutSessionResponse, "id" | "url">> & StripeCheckoutSessionResponse> {
  const returnBaseUrl = stripeReturnBaseUrl.value().replace(/\/$/, "");
  const form = new URLSearchParams();
  form.append("mode", "payment");
  form.append("success_url", `${returnBaseUrl}/stripe/success?session_id={CHECKOUT_SESSION_ID}`);
  form.append("cancel_url", `${returnBaseUrl}/stripe/cancel`);
  form.append("line_items[0][quantity]", "1");
  form.append("line_items[0][price_data][currency]", currency);
  form.append("line_items[0][price_data][unit_amount]", amountCents.toString());
  form.append("line_items[0][price_data][product_data][name]", String(listing.eventName ?? "NightLifeSocial ticket"));
  form.append("line_items[0][price_data][product_data][description]", String(listing.venue ?? "Mobile ticket"));
  form.append("metadata[listingId]", listingId.toString());
  form.append("metadata[listingDocumentId]", listingDocumentId);
  form.append("metadata[buyerUserId]", buyerUserId);
  form.append("metadata[sellerId]", String(listing.sellerId ?? ""));
  form.append("metadata[sellerStripeAccountId]", sellerStripeAccountId);
  form.append("payment_intent_data[transfer_group]", `listing_${listingId}`);
  form.append("payment_intent_data[metadata][listingId]", listingId.toString());
  form.append("payment_intent_data[metadata][buyerUserId]", buyerUserId);
  form.append("payment_intent_data[metadata][sellerStripeAccountId]", sellerStripeAccountId);

  const response = await postStripeForm<StripeCheckoutSessionResponse>(
    STRIPE_CHECKOUT_SESSIONS_URL,
    form,
    idempotencyKey
  );
  if (!response.id || !response.url) {
    throw new HttpsError(INTERNAL_ERROR_CODE, response.error?.message ?? STRIPE_API_FAILURE_MESSAGE);
  }
  return response as Required<Pick<StripeCheckoutSessionResponse, "id" | "url">> & StripeCheckoutSessionResponse;
}

async function createStripeTransfer(
  listingId: number,
  amountCents: number,
  currency: string,
  sellerStripeAccountId: string,
  sourceTransactionId?: string
): Promise<Required<Pick<StripeTransferResponse, "id">> & StripeTransferResponse> {
  const form = new URLSearchParams();
  form.append("amount", amountCents.toString());
  form.append("currency", currency);
  form.append("destination", sellerStripeAccountId);
  form.append("transfer_group", `listing_${listingId}`);
  form.append("metadata[listingId]", listingId.toString());
  if (sourceTransactionId) {
    form.append("source_transaction", sourceTransactionId);
  }

  const response = await postStripeForm<StripeTransferResponse>(
    STRIPE_TRANSFERS_URL,
    form,
    `release_${listingId}`
  );
  if (!response.id) {
    throw new HttpsError(INTERNAL_ERROR_CODE, response.error?.message ?? STRIPE_API_FAILURE_MESSAGE);
  }
  return response as Required<Pick<StripeTransferResponse, "id">> & StripeTransferResponse;
}

async function retrieveStripePaymentIntent(paymentIntentId: string): Promise<StripePaymentIntentResponse | null> {
  const response = await fetch(`${STRIPE_PAYMENT_INTENTS_URL}/${encodeURIComponent(paymentIntentId)}`, {
    method: "GET",
    headers: {
      [AUTHORIZATION_HEADER]: `Bearer ${stripeSecretKey.value()}`
    }
  });
  const json = (await response.json()) as StripePaymentIntentResponse;
  if (!response.ok) {
    console.error(STRIPE_API_FAILURE_MESSAGE, response.status, json.error?.message);
    return null;
  }
  return json;
}

async function postStripeForm<T>(
  url: string,
  form: URLSearchParams,
  idempotencyKey?: string
): Promise<T> {
  const headers: Record<string, string> = {
    [AUTHORIZATION_HEADER]: `Bearer ${stripeSecretKey.value()}`,
    [CONTENT_TYPE_HEADER]: FORM_CONTENT_TYPE
  };
  if (idempotencyKey) {
    headers["Idempotency-Key"] = idempotencyKey;
  }

  const response = await fetch(url, {
    method: "POST",
    headers,
    body: form.toString()
  });
  const json = (await response.json()) as T & {error?: {message?: string}};
  if (!response.ok) {
    console.error(STRIPE_API_FAILURE_MESSAGE, response.status, json.error?.message);
    throw new HttpsError(INTERNAL_ERROR_CODE, json.error?.message ?? STRIPE_API_FAILURE_MESSAGE);
  }
  return json;
}

function isValidStripeWebhookSignature(signatureHeader: string, rawBody: Buffer): boolean {
  if (signatureHeader === "") return false;
  const parts = signatureHeader.split(",").map((part) => part.trim());
  const timestampPart = parts.find((part) => part.startsWith("t="));
  const signaturePart = parts.find((part) => part.startsWith("v1="));
  const timestamp = timestampPart?.slice(2);
  const signature = signaturePart?.slice(3);
  if (!timestamp || !signature) return false;

  const payload = `${timestamp}.${rawBody.toString("utf8")}`;
  const expected = createHmac("sha256", stripeWebhookSecret.value()).update(payload).digest("hex");
  const signatureBuffer = Buffer.from(signature, "hex");
  const expectedBuffer = Buffer.from(expected, "hex");
  if (signatureBuffer.length !== expectedBuffer.length) return false;
  return timingSafeEqual(signatureBuffer, expectedBuffer);
}
