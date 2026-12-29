export interface SearchableCommandItem {
  title: string;
  subtitle?: string;
  keywords?: string[];
}

export function normalizeSearchText(value: string): string {
  return value.trim().toLowerCase().replaceAll("ё", "е");
}

export function matchesCommandQuery(item: SearchableCommandItem, rawQuery: string): boolean {
  const normalizedQuery = normalizeSearchText(rawQuery);
  if (!normalizedQuery) return true;
  const tokens = normalizedQuery.split(/\s+/).filter(Boolean);
  if (tokens.length === 0) return true;

  const haystack = normalizeSearchText(
    [item.title, item.subtitle ?? "", ...(item.keywords ?? [])].join(" ")
  );
  return tokens.every((token) => haystack.includes(token));
}

export function isEditableKeyboardTarget(target: EventTarget | null): boolean {
  if (!target || typeof target !== "object") return false;
  const el = target as { tagName?: string; isContentEditable?: boolean };
  const tag = (el.tagName ?? "").toUpperCase();
  if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") {
    return true;
  }
  return Boolean(el.isContentEditable);
}

const GO_CHORD_BY_KEY: Record<string, string> = {
  o: "/",
  l: "/operations",
  c: "/capital",
  p: "/plans",
  f: "/plans?tab=forecast",
  s: "/settings",
};

const GO_CHORD_BY_CODE: Record<string, string> = {
  KeyO: "/",
  KeyL: "/operations",
  KeyC: "/capital",
  KeyP: "/plans",
  KeyF: "/plans?tab=forecast",
  KeyS: "/settings",
};

export function resolveGoChordRoute(key: string, code?: string): string | null {
  const lower = key.toLowerCase();
  if (GO_CHORD_BY_KEY[lower]) {
    return GO_CHORD_BY_KEY[lower] ?? null;
  }
  if (code && GO_CHORD_BY_CODE[code]) {
    return GO_CHORD_BY_CODE[code] ?? null;
  }
  return null;
}
