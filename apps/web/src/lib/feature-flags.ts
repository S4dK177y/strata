export interface FeatureFlagLike {
  key: string;
  enabled: boolean;
  starts_at: string | null;
  ends_at: string | null;
  admin_preview: boolean;
  config?: Record<string, unknown> | null;
}

export interface FeatureFlagEvaluation {
  active: boolean;
  isAdminPreview: boolean;
}

export function isWithinScheduleWindow(
  startsAt: string | null,
  endsAt: string | null,
  nowMs = Date.now()
): boolean {
  if (startsAt) {
    const startMs = Date.parse(startsAt);
    if (Number.isNaN(startMs) || startMs > nowMs) return false;
  }
  if (endsAt) {
    const endMs = Date.parse(endsAt);
    if (Number.isNaN(endMs) || endMs < nowMs) return false;
  }
  return true;
}

export function evaluateFeatureFlag(
  flag: FeatureFlagLike | null | undefined,
  isAdmin: boolean,
  nowMs = Date.now()
): FeatureFlagEvaluation {
  if (!flag) {
    return { active: false, isAdminPreview: false };
  }

  const inWindow = isWithinScheduleWindow(flag.starts_at, flag.ends_at, nowMs);
  if (flag.enabled && inWindow) {
    return { active: true, isAdminPreview: false };
  }

  if (isAdmin && flag.admin_preview) {
    return { active: true, isAdminPreview: true };
  }

  return { active: false, isAdminPreview: false };
}

export function resolveWrappedDefaultYear(
  flag: FeatureFlagLike | null | undefined,
  fallbackYear = new Date().getUTCFullYear()
): number {
  const rawYear = flag?.config?.year;
  if (typeof rawYear === "number" && Number.isInteger(rawYear) && rawYear >= 2000 && rawYear <= 2100) {
    return rawYear;
  }
  if (typeof rawYear === "string") {
    const parsed = Number.parseInt(rawYear, 10);
    if (Number.isInteger(parsed) && parsed >= 2000 && parsed <= 2100) {
      return parsed;
    }
  }
  if (flag?.key) {
    const match = /wrapped_(\d{4})$/.exec(flag.key);
    if (match?.[1]) {
      const parsed = Number.parseInt(match[1], 10);
      if (Number.isInteger(parsed) && parsed >= 2000 && parsed <= 2100) {
        return parsed;
      }
    }
  }
  return fallbackYear;
}
