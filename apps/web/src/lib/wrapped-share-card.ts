import type { YearlyWrappedReportDto } from "@strata/api-contract";

export interface WrappedShareCardLabels {
  brandSubtitle: string;
  titleLabel: string;
  titleValue: string;
  incomeLabel: string;
  expenseLabel: string;
  savingsRateLabel: string;
  topCategoryLabel: string;
  passiveLabel: string;
  coffeesUnit: string;
  disciplineLabel: string;
  disciplineValue: string;
  autonomyLabel: string;
  autonomyMonthsUnit: string;
  redactedHint: string;
  footer: string;
}

export interface RenderShareCardParams {
  report: YearlyWrappedReportDto;
  currency: string;
  locale: "ru" | "en";
  privacyBlur: boolean;
  labels: WrappedShareCardLabels;
}

function readCssVar(name: string, fallback: string): string {
  if (typeof window === "undefined") return fallback;
  const val = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return val || fallback;
}

function formatMinorPlain(minor: number, currency: string, locale: "ru" | "en"): string {
  try {
    return new Intl.NumberFormat(locale === "ru" ? "ru-RU" : "en-US", {
      style: "currency",
      currency,
      maximumFractionDigits: 0,
    }).format(minor / 100);
  } catch {
    return `${Math.round(minor / 100)} ${currency}`;
  }
}

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function drawRedactedBar(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  accent: string,
  muted: string
) {
  ctx.save();
  const grad = ctx.createLinearGradient(x, y, x + w, y + h);
  grad.addColorStop(0, muted);
  grad.addColorStop(1, accent);
  ctx.globalAlpha = 0.28;
  drawRoundedRect(ctx, x, y, w, h, h / 2);
  ctx.fillStyle = grad;
  ctx.fill();
  ctx.globalAlpha = 0.55;
  ctx.fillStyle = muted;
  ctx.font = "600 28px system-ui, -apple-system, sans-serif";
  ctx.fillText("••••••••", x + 22, y + h * 0.68);
  ctx.restore();
}

/**
 * Generates a 1080×1920 PNG Blob directly on an HTML5 Canvas using active theme tokens.
 * Privacy Blur is irreversible: when enabled, monetary amounts are never drawn onto pixels.
 */
export async function renderWrappedShareCardBlob(
  params: RenderShareCardParams
): Promise<Blob> {
  const { report, currency, locale, privacyBlur, labels } = params;
  const width = 1080;
  const height = 1920;

  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  if (!ctx) {
    throw new Error("Canvas 2D context unavailable");
  }

  const bgCanvas = readCssVar("--strata-bg-canvas", "#07080B");
  const bgSurface = readCssVar("--strata-bg-surface", "#16171A");
  const bgElevated = readCssVar("--strata-bg-elevated", "#212328");
  const textPrimary = readCssVar("--strata-text-primary", "#F8FAFC");
  const textSecondary = readCssVar("--strata-text-secondary", "#CBD5E1");
  const textMuted = readCssVar("--strata-text-muted", "#94A3B8");
  const borderSubtle = readCssVar("--strata-border-subtle", "rgba(255,255,255,0.12)");
  const accentBrand = readCssVar("--strata-accent-brand", "#10B981");
  const accentSecondary = readCssVar("--strata-accent-secondary", "#06B6D4");
  const moneyIncome = readCssVar("--strata-money-income", "#10B981");
  const moneyExpense = readCssVar("--strata-money-expense", "#F43F5E");

  // Background base
  ctx.fillStyle = bgCanvas;
  ctx.fillRect(0, 0, width, height);

  // Soft Aurora radial glows
  const g1 = ctx.createRadialGradient(180, 220, 40, 180, 220, 760);
  g1.addColorStop(0, accentBrand);
  g1.addColorStop(1, "rgba(0,0,0,0)");
  ctx.save();
  ctx.globalAlpha = 0.28;
  ctx.fillStyle = g1;
  ctx.fillRect(0, 0, width, height);
  ctx.restore();

  const g2 = ctx.createRadialGradient(920, 1520, 40, 920, 1520, 780);
  g2.addColorStop(0, accentSecondary);
  g2.addColorStop(1, "rgba(0,0,0,0)");
  ctx.save();
  ctx.globalAlpha = 0.22;
  ctx.fillStyle = g2;
  ctx.fillRect(0, 0, width, height);
  ctx.restore();

  // Brand mark (3 layered parallelograms)
  ctx.save();
  ctx.translate(88, 96);
  const drawLayer = (offsetY: number, color: string, alpha: number) => {
    ctx.globalAlpha = alpha;
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.moveTo(32, offsetY);
    ctx.lineTo(68, offsetY + 14);
    ctx.lineTo(36, offsetY + 28);
    ctx.lineTo(0, offsetY + 14);
    ctx.closePath();
    ctx.fill();
  };
  drawLayer(22, accentSecondary, 0.75);
  drawLayer(11, accentBrand, 0.9);
  drawLayer(0, textPrimary, 0.95);
  ctx.restore();

  // Header brand text
  ctx.fillStyle = textPrimary;
  ctx.font = "800 42px system-ui, -apple-system, sans-serif";
  ctx.fillText("Strata", 178, 134);
  ctx.fillStyle = textMuted;
  ctx.font = "500 26px system-ui, -apple-system, sans-serif";
  ctx.fillText(labels.brandSubtitle, 178, 170);

  // Year pill
  drawRoundedRect(ctx, width - 252, 98, 164, 68, 34);
  ctx.fillStyle = bgElevated;
  ctx.fill();
  ctx.strokeStyle = borderSubtle;
  ctx.lineWidth = 2;
  ctx.stroke();
  ctx.fillStyle = accentBrand;
  ctx.font = "800 34px system-ui, -apple-system, sans-serif";
  ctx.textAlign = "center";
  ctx.fillText(String(report.year), width - 170, 144);
  ctx.textAlign = "left";

  // Hero Financial Title card
  drawRoundedRect(ctx, 72, 240, width - 144, 290, 44);
  ctx.fillStyle = bgSurface;
  ctx.fill();
  ctx.strokeStyle = borderSubtle;
  ctx.lineWidth = 2;
  ctx.stroke();

  ctx.fillStyle = textMuted;
  ctx.font = "600 26px system-ui, -apple-system, sans-serif";
  ctx.fillText(labels.titleLabel.toUpperCase(), 120, 314);

  ctx.fillStyle = textPrimary;
  ctx.font = "800 68px system-ui, -apple-system, sans-serif";
  ctx.fillText(labels.titleValue, 120, 404);

  const savingsPct = `${Math.round(report.savingsRate * 100)}%`;
  ctx.fillStyle = accentBrand;
  ctx.font = "700 36px system-ui, -apple-system, sans-serif";
  ctx.fillText(`${labels.savingsRateLabel}: ${savingsPct}`, 120, 476);

  // Income / Expense 2-column grid
  const colW = (width - 144 - 28) / 2;
  const drawStatTile = (
    x: number,
    y: number,
    w: number,
    h: number,
    label: string,
    value: string,
    valueColor: string,
    redact: boolean
  ) => {
    drawRoundedRect(ctx, x, y, w, h, 36);
    ctx.fillStyle = bgSurface;
    ctx.fill();
    ctx.strokeStyle = borderSubtle;
    ctx.lineWidth = 2;
    ctx.stroke();

    ctx.fillStyle = textSecondary;
    ctx.font = "600 26px system-ui, -apple-system, sans-serif";
    ctx.fillText(label, x + 40, y + 66);

    if (redact) {
      drawRedactedBar(ctx, x + 40, y + 98, w - 80, 62, accentBrand, textMuted);
    } else {
      ctx.fillStyle = valueColor;
      ctx.font = "800 46px system-ui, -apple-system, sans-serif";
      ctx.fillText(value, x + 40, y + 146);
    }
  };

  drawStatTile(
    72,
    566,
    colW,
    210,
    labels.incomeLabel,
    formatMinorPlain(report.totalIncomeMinor, currency, locale),
    moneyIncome,
    privacyBlur
  );
  drawStatTile(
    72 + colW + 28,
    566,
    colW,
    210,
    labels.expenseLabel,
    formatMinorPlain(report.netExpenseMinor, currency, locale),
    moneyExpense,
    privacyBlur
  );

  // Top Category card
  drawRoundedRect(ctx, 72, 812, width - 144, 210, 36);
  ctx.fillStyle = bgSurface;
  ctx.fill();
  ctx.strokeStyle = borderSubtle;
  ctx.stroke();
  ctx.fillStyle = textSecondary;
  ctx.font = "600 26px system-ui, -apple-system, sans-serif";
  ctx.fillText(labels.topCategoryLabel, 116, 878);

  const topCat = report.topCategories[0];
  if (topCat) {
    ctx.fillStyle = textPrimary;
    ctx.font = "800 48px system-ui, -apple-system, sans-serif";
    ctx.fillText(topCat.categoryName.slice(0, 24), 116, 954);
    ctx.textAlign = "right";
    if (privacyBlur) {
      drawRedactedBar(ctx, width - 350, 906, 230, 56, accentSecondary, textMuted);
    } else {
      ctx.fillStyle = accentSecondary;
      ctx.font = "800 42px system-ui, -apple-system, sans-serif";
      ctx.fillText(formatMinorPlain(topCat.netSpentMinor, currency, locale), width - 116, 954);
    }
    ctx.textAlign = "left";
  } else {
    ctx.fillStyle = textMuted;
    ctx.font = "700 40px system-ui, -apple-system, sans-serif";
    ctx.fillText("—", 116, 954);
  }

  // Passive income + coffees card
  drawStatTile(
    72,
    1058,
    width - 144,
    210,
    labels.passiveLabel,
    `${formatMinorPlain(report.passiveIncomeMinor, currency, locale)} · ${report.freeCoffeesCount} ${labels.coffeesUnit}`,
    accentBrand,
    privacyBlur
  );

  // Discipline Rank + Autonomy Months
  drawStatTile(
    72,
    1304,
    colW,
    210,
    labels.disciplineLabel,
    labels.disciplineValue,
    textPrimary,
    false
  );
  drawStatTile(
    72 + colW + 28,
    1304,
    colW,
    210,
    labels.autonomyLabel,
    report.autonomyMonths !== null ? `${report.autonomyMonths} ${labels.autonomyMonthsUnit}` : "—",
    accentSecondary,
    privacyBlur
  );

  // Privacy notice when redacted
  if (privacyBlur) {
    drawRoundedRect(ctx, 72, 1554, width - 144, 86, 24);
    ctx.fillStyle = bgElevated;
    ctx.fill();
    ctx.fillStyle = textSecondary;
    ctx.font = "600 26px system-ui, -apple-system, sans-serif";
    ctx.textAlign = "center";
    ctx.fillText(labels.redactedHint, width / 2, 1608);
    ctx.textAlign = "left";
  }

  // Footer
  ctx.fillStyle = textMuted;
  ctx.font = "600 26px system-ui, -apple-system, sans-serif";
  ctx.textAlign = "center";
  ctx.fillText(labels.footer, width / 2, 1810);
  ctx.textAlign = "left";

  return new Promise<Blob>((resolve, reject) => {
    canvas.toBlob(
      (blob) => {
        if (blob) resolve(blob);
        else reject(new Error("Failed to export share card PNG"));
      },
      "image/png",
      1
    );
  });
}

export async function shareOrDownloadPng(
  blob: Blob,
  filename: string,
  title: string,
  text: string
): Promise<"shared" | "downloaded"> {
  const file = new File([blob], filename, { type: "image/png" });
  const nav = navigator as Navigator & {
    canShare?: (data?: ShareData) => boolean;
  };
  if (typeof nav.share === "function" && (!nav.canShare || nav.canShare({ files: [file] }))) {
    try {
      await nav.share({ files: [file], title, text });
      return "shared";
    } catch (err) {
      if (err instanceof DOMException && err.name === "AbortError") {
        return "shared";
      }
      // Fall through to download
    }
  }

  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  return "downloaded";
}
