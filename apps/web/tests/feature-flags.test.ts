import { describe, expect, it } from "vitest";
import {
  evaluateFeatureFlag,
  isWithinScheduleWindow,
  resolveWrappedDefaultYear,
} from "../src/lib/feature-flags";

const NOW = Date.parse("2026-12-27T12:00:00.000Z");

describe("feature-flags", () => {
  it("returns inactive when flag is missing", () => {
    expect(evaluateFeatureFlag(null, false, NOW)).toEqual({
      active: false,
      isAdminPreview: false,
    });
    expect(evaluateFeatureFlag(undefined, true, NOW)).toEqual({
      active: false,
      isAdminPreview: false,
    });
  });

  it("activates enabled flags within schedule window for all users", () => {
    const flag = {
      key: "stories_feed",
      enabled: true,
      starts_at: "2026-12-01T00:00:00.000Z",
      ends_at: "2027-01-31T23:59:59.000Z",
      admin_preview: false,
    };

    expect(evaluateFeatureFlag(flag, false, NOW)).toEqual({
      active: true,
      isAdminPreview: false,
    });
    expect(evaluateFeatureFlag(flag, true, NOW)).toEqual({
      active: true,
      isAdminPreview: false,
    });
  });

  it("hides disabled admin_preview flags from regular users and enables preview for admins", () => {
    const flag = {
      key: "wrapped_2026",
      enabled: false,
      starts_at: null,
      ends_at: null,
      admin_preview: true,
    };

    expect(evaluateFeatureFlag(flag, false, NOW)).toEqual({
      active: false,
      isAdminPreview: false,
    });
    expect(evaluateFeatureFlag(flag, true, NOW)).toEqual({
      active: true,
      isAdminPreview: true,
    });
  });

  it("treats out-of-window enabled flags as inactive for users and preview for admins if enabled", () => {
    const expired = {
      key: "wrapped_2026",
      enabled: true,
      starts_at: "2025-01-01T00:00:00.000Z",
      ends_at: "2025-12-31T23:59:59.000Z",
      admin_preview: true,
    };

    expect(evaluateFeatureFlag(expired, false, NOW)).toEqual({
      active: false,
      isAdminPreview: false,
    });
    expect(evaluateFeatureFlag(expired, true, NOW)).toEqual({
      active: true,
      isAdminPreview: true,
    });
    expect(isWithinScheduleWindow("2027-01-01T00:00:00.000Z", null, NOW)).toBe(false);
    expect(isWithinScheduleWindow("not-a-date", null, NOW)).toBe(false);
  });

  it("resolves wrapped default year from config, key suffix, or fallback", () => {
    expect(
      resolveWrappedDefaultYear(
        { key: "wrapped_2026", enabled: true, starts_at: null, ends_at: null, admin_preview: false, config: { year: 2025 } },
        2026
      )
    ).toBe(2025);
    expect(
      resolveWrappedDefaultYear(
        { key: "wrapped_2026", enabled: true, starts_at: null, ends_at: null, admin_preview: false, config: {} },
        2027
      )
    ).toBe(2026);
    expect(resolveWrappedDefaultYear(null, 2026)).toBe(2026);
  });
});
