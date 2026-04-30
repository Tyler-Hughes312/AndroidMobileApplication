import * as admin from "firebase-admin";
import {onCall, HttpsError} from "firebase-functions/v2/https";
import {defineSecret} from "firebase-functions/params";
import {isNightlifePlace, nightlifeScore} from "./places";

admin.initializeApp();
const firestoreDatabase = admin.firestore();
const placesApiKey = defineSecret("GOOGLE_PLACES_API_KEY");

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
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const data = request.data as Partial<RefreshRequest>;
  if (!data.cityId || data.centerLat == null || data.centerLng == null) {
    throw new HttpsError("invalid-argument", "Missing city and map center fields.");
  }

  const cityCacheDocumentRef = firestoreDatabase.collection("city_cache").doc(data.cityId);
  const now = Date.now();
  const monthMs = 30 * 24 * 60 * 60 * 1000;
  const existingCityCacheSnapshot = await cityCacheDocumentRef.get();
  const lastRefreshedAt = existingCityCacheSnapshot.get("lastRefreshedAt") ?? 0;
  const venueProbeSnapshot = await cityCacheDocumentRef.collection("venues").limit(13).get();
  const lowVenueCount = venueProbeSnapshot.size < 12;
  const viewportKey = (data.viewportKey ?? "").trim();
  const sampledViewportKeys = (existingCityCacheSnapshot.get("sampledViewportKeys") as string[] | undefined) ?? [];
  const viewportAlreadySampled = viewportKey !== "" && sampledViewportKeys.includes(viewportKey);
  if (
    existingCityCacheSnapshot.exists &&
    now - lastRefreshedAt < monthMs &&
    !lowVenueCount &&
    (viewportKey === "" || viewportAlreadySampled)
  ) {
    return {refreshed: false, reason: "fresh_cache"};
  }

  const queryTerms = ["bars", "night clubs", "cocktail bars", "live music bars", "lounges"];
  const radiusMeters = Math.max(2000, Math.min(30000, Math.round(data.radiusMeters ?? 20000)));
  const allPlaces = new Map<string, PlaceResult>();

  for (const textQuery of queryTerms) {
    const results = await searchText(textQuery, data.centerLat, data.centerLng, radiusMeters);
    for (const place of results) {
      const rawPlaceId = place.id;
      if (!rawPlaceId) continue;
      const venueDocumentId = toFirestoreVenueDocId(rawPlaceId);
      allPlaces.set(venueDocumentId, {...place, id: venueDocumentId});
    }
  }

  const writeBatch = firestoreDatabase.batch();
  const cityVenuesCollectionRef = cityCacheDocumentRef.collection("venues");
  let nightlifeVenueCount = 0;

  allPlaces.forEach((place, placeId) => {
    const name = place.displayName?.text ?? "Unknown";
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
        source: "google_places",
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
    cityMetadata.sampledViewportKeys = admin.firestore.FieldValue.arrayUnion(viewportKey);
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
  const response = await fetch("https://places.googleapis.com/v1/places:searchText", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "X-Goog-Api-Key": placesApiKey.value(),
      "X-Goog-FieldMask":
        "places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.primaryType,places.types"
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
    console.error("Places searchText failed", response.status, errBody);
    throw new HttpsError(
      "internal",
      `Places API HTTP ${response.status}: ${errBody.slice(0, 400)}`
    );
  }
  const json = (await response.json()) as {places?: PlaceResult[]};
  return json.places ?? [];
}
