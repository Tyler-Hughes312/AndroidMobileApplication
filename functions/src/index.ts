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
const CITY_CACHE_COLLECTION = "city_cache";
const VENUES_COLLECTION = "venues";
const TICKET_LISTINGS_COLLECTION = "ticketListings";
const SQUARE_CHECKOUTS_COLLECTION = "squareCheckouts";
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
const MISSING_LISTING_MESSAGE = "Missing ticket listing.";
const LISTING_NOT_AVAILABLE_MESSAGE = "This ticket is not available for checkout.";
const PAYMENT_LINK_CREATED_STATUS = "checkout_created";
const PAYMENT_COMPLETED_STATUS = "COMPLETED";
const PAYMENT_APPROVED_STATUS = "APPROVED";
const ACTIVE_VERIFICATION_STATUS = "active";
const UNPAID_PAYMENT_STATUS = "unpaid";
const PAID_HELD_PAYMENT_STATUS = "paid_held";
const HELD_PAYOUT_STATUS = "held";
const SQUARE_SIGNATURE_HEADER = "x-square-hmacsha256-signature";
const AUTHORIZATION_HEADER = "Authorization";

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
