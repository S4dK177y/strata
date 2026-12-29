import { describe, expect, it } from "vitest";
import {
  isEditableKeyboardTarget,
  matchesCommandQuery,
  normalizeSearchText,
  resolveGoChordRoute,
} from "../src/lib/command-palette/command-matcher";

describe("command-matcher", () => {
  it("normalizes casing, whitespace, and Russian yo/e folding", () => {
    expect(normalizeSearchText("  Платёж  ")).toBe("платеж");
    expect(normalizeSearchText("КофеЁк")).toBe("кофеек");
  });

  it("matches multi-token queries across title, subtitle, and keywords", () => {
    const item = {
      title: "Cashflow forecast",
      subtitle: "Plans → 30/90d projection",
      keywords: ["прогноз", "платёж", "кассовый"],
    };

    expect(matchesCommandQuery(item, "")).toBe(true);
    expect(matchesCommandQuery(item, "cash 90d")).toBe(true);
    expect(matchesCommandQuery(item, "платеж прогноз")).toBe(true);
    expect(matchesCommandQuery(item, "admin secret")).toBe(false);
  });

  it("detects editable keyboard targets cleanly", () => {
    expect(isEditableKeyboardTarget(null)).toBe(false);
    expect(isEditableKeyboardTarget({ tagName: "BUTTON" } as unknown as EventTarget)).toBe(false);
    expect(isEditableKeyboardTarget({ tagName: "INPUT" } as unknown as EventTarget)).toBe(true);
    expect(isEditableKeyboardTarget({ tagName: "textarea" } as unknown as EventTarget)).toBe(true);
    expect(isEditableKeyboardTarget({ tagName: "SELECT" } as unknown as EventTarget)).toBe(true);
    expect(
      isEditableKeyboardTarget({
        tagName: "DIV",
        isContentEditable: true,
      } as unknown as EventTarget)
    ).toBe(true);
  });

  it("resolves G-chord navigation routes by key or physical EN/RU key code", () => {
    expect(resolveGoChordRoute("o")).toBe("/");
    expect(resolveGoChordRoute("L")).toBe("/operations");
    expect(resolveGoChordRoute("д", "KeyL")).toBe("/operations");
    expect(resolveGoChordRoute("а", "KeyF")).toBe("/plans?tab=forecast");
    expect(resolveGoChordRoute("с", "KeyC")).toBe("/capital");
    expect(resolveGoChordRoute("з", "KeyP")).toBe("/plans");
    expect(resolveGoChordRoute("ы", "KeyS")).toBe("/settings");
    expect(resolveGoChordRoute("x", "KeyX")).toBeNull();
  });
});
