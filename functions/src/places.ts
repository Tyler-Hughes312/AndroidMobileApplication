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

export function isNightlifePlace(types: string[], name: string, primaryType?: string): boolean {
  const loweredTypes = types.map((t) => t.toLowerCase());
  const pt = (primaryType ?? "").toLowerCase();
  if (
    pt.includes("bar") ||
    pt.includes("night_club") ||
    pt.includes("nightclub") ||
    pt.includes("lounge") ||
    pt.includes("pub") ||
    pt.includes("tavern") ||
    pt.includes("music_venue")
  ) {
    return true;
  }
  if (
    loweredTypes.some((t) =>
      t.includes("bar") ||
      t.includes("night_club") ||
      t.includes("nightclub") ||
      t.includes("pub") ||
      t.includes("tavern") ||
      t.includes("music_venue")
    )
  ) {
    return true;
  }
  const loweredName = name.toLowerCase();
  return NIGHTLIFE_KEYWORDS.some((keyword) => loweredName.includes(keyword));
}

export function nightlifeScore(types: string[], rating: number | null | undefined): number {
  const base = (rating ?? 0) * 10;
  const typeBoost = types.some((t) => t.includes("night_club")) ? 8 : 4;
  return base + typeBoost;
}
