const NIGHTLIFE_KEYWORDS = [
  "bar",
  "night club",
  "nightclub",
  "cocktail",
  "lounge",
  "live music",
  "music venue",
  "honky tonk",
  "honky-tonk",
  "pub",
  "tavern",
  "saloon",
];
const NIGHTLIFE_TYPE_KEYWORDS = [
  "bar",
  "night_club",
  "nightclub",
  "lounge",
  "pub",
  "tavern",
  "music_venue",
];
const NIGHT_CLUB_TYPE_KEYWORD = "night_club";

export function isNightlifePlace(types: string[], name: string, primaryType?: string): boolean {
  const loweredTypes = types.map((placeType) => placeType.toLowerCase());
  const loweredPrimaryType = (primaryType ?? "").toLowerCase();
  if (NIGHTLIFE_TYPE_KEYWORDS.some((typeKeyword) => loweredPrimaryType.includes(typeKeyword))) {
    return true;
  }
  if (
    loweredTypes.some((placeType) =>
      NIGHTLIFE_TYPE_KEYWORDS.some((typeKeyword) => placeType.includes(typeKeyword))
    )
  ) {
    return true;
  }
  const loweredName = name.toLowerCase();
  return NIGHTLIFE_KEYWORDS.some((keyword) => loweredName.includes(keyword));
}

export function nightlifeScore(types: string[], rating: number | null | undefined): number {
  const base = (rating ?? 0) * 10;
  const typeBoost = types.some((placeType) => placeType.includes(NIGHT_CLUB_TYPE_KEYWORD)) ? 8 : 4;
  return base + typeBoost;
}
