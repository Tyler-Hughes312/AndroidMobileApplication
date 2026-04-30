import * as admin from "firebase-admin";
import {onCall, HttpsError} from "firebase-functions/v2/https";
import {defineSecret} from "firebase-functions/params";
import {isNightlifePlace, nightlifeScore} from "./places";

admin.initializeApp();
const firestoreDatabase = admin.firestore();
const placesApiKey = defineSecret("GOOGLE_PLACES_API_KEY");
const CITY_CACHE_COLLECTION = "city_cache";
const VENUES_COLLECTION = "venues";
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
const INTERNAL_ERROR_CODE = "internal";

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
