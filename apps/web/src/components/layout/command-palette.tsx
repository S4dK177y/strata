"use client";

import {
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from "react";
import { useRouter } from "next/navigation";
import {
  ArrowLeftRight,
  CalendarClock,
  Compass,
  Download,
  Eye,
  EyeOff,
  FileSpreadsheet,
  Globe,
  Handshake,
  LayoutDashboard,
  Moon,
  Plus,
  Search,
  Settings,
  Shield,
  Sparkles,
  Sun,
  Tag,
  Target,
  Wallet,
  X,
} from "lucide-react";
import type { Profile, Transaction } from "@strata/api-contract";
import { usePrivacy } from "@/components/providers/privacy-provider";
import { useTheme } from "@/components/providers/theme-provider";
import { useQuickAdd } from "@/components/transactions/quick-add-provider";
import { AmountText } from "@/components/ui/amount-text";
import { apiFetch } from "@/lib/client-fetch";
import {
  isEditableKeyboardTarget,
  matchesCommandQuery,
  resolveGoChordRoute,
} from "@/lib/command-palette/command-matcher";
import { useI18n } from "@/lib/i18n/client";
import { cn } from "@/lib/utils";
import { notifyRouteChanged } from "./transition-link";

interface CommandPaletteProps {
  profile: Profile;
  open: boolean;
  openSeq: number;
  initialQuery?: string;
  onOpenChange: (open: boolean, nextQuery?: string) => void;
}

type CommandGroupKey =
  | "actions"
  | "navigation"
  | "transactions"
  | "accounts"
  | "categories"
  | "goals"
  | "debts";

interface PaletteItem {
  id: string;
  group: CommandGroupKey;
  title: string;
  subtitle?: string;
  keywords?: string[];
  shortcut?: string;
  icon: ReactNode;
  trailing?: ReactNode;
  onSelect: () => void;
}

function formatTxDate(iso: string, locale: "ru" | "en"): string {
  const [y, m, d] = iso.slice(0, 10).split("-").map(Number);
  const dt = new Date(Date.UTC(y ?? 1970, (m ?? 1) - 1, d ?? 1));
  return new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
    day: "numeric",
    month: "short",
    timeZone: "UTC",
  }).format(dt);
}

function txSignedMinor(tx: Transaction): number {
  switch (tx.type) {
    case "income":
    case "passive_income":
    case "compensation":
    case "transit_in":
    case "debt_received_back":
    case "debt_borrowed":
      return tx.amount_minor;
    case "expense":
    case "transit_out":
    case "debt_given":
    case "debt_paid_back":
    case "transfer":
      return -tx.amount_minor;
  }
}

export function CommandPalette({
  profile,
  open,
  openSeq,
  initialQuery = "",
  onOpenChange,
}: CommandPaletteProps) {
  const router = useRouter();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const goChordTimerRef = useRef<number | null>(null);
  const goChordActiveRef = useRef(false);
  const { togglePrivacyBlur } = usePrivacy();

  // Global keyboard shortcuts: Cmd/Ctrl+K, G+O/L/C/P/F/S chords, B privacy blur, ? help
  useEffect(() => {
    const clearChord = () => {
      goChordActiveRef.current = false;
      if (goChordTimerRef.current !== null) {
        window.clearTimeout(goChordTimerRef.current);
        goChordTimerRef.current = null;
      }
    };

    const onKeyDown = (e: KeyboardEvent) => {
      const isCmdK =
        (e.metaKey || e.ctrlKey) &&
        !e.altKey &&
        (e.key.toLowerCase() === "k" || e.code === "KeyK");
      if (isCmdK) {
        e.preventDefault();
        clearChord();
        onOpenChange(!open, "");
        return;
      }

      if (open || e.defaultPrevented || e.metaKey || e.ctrlKey || e.altKey) return;
      if (isEditableKeyboardTarget(document.activeElement)) return;
      if (document.querySelector("dialog[open]")) return;

      if (goChordActiveRef.current) {
        const targetRoute = resolveGoChordRoute(e.key, e.code);
        clearChord();
        if (targetRoute) {
          e.preventDefault();
          notifyRouteChanged();
          router.push(targetRoute);
        }
        return;
      }

      const lower = e.key.toLowerCase();
      if (lower === "g" || e.code === "KeyG") {
        goChordActiveRef.current = true;
        goChordTimerRef.current = window.setTimeout(clearChord, 900);
        return;
      }

      if (lower === "b" || e.code === "KeyB") {
        e.preventDefault();
        togglePrivacyBlur();
        return;
      }

      if (e.key === "?") {
        e.preventDefault();
        onOpenChange(true, "");
      }
    };

    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      clearChord();
    };
  }, [open, onOpenChange, router, togglePrivacyBlur]);

  // Synchronize native <dialog> top-layer state
  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (open) {
      if (!dialog.open) {
        dialog.showModal();
      }
    } else if (dialog.open) {
      dialog.close();
    }
  }, [open]);

  return (
    <dialog
      ref={dialogRef}
      data-testid="command-palette-dialog"
      aria-label="Command palette"
      onCancel={(e) => {
        e.preventDefault();
        onOpenChange(false);
      }}
      onClick={(e) => {
        if (e.target === dialogRef.current) {
          onOpenChange(false);
        }
      }}
      className="strata-dialog fixed inset-x-3 top-[10vh] bottom-auto m-0 mx-auto max-h-[80dvh] w-[calc(100%-1.5rem)] max-w-xl overflow-hidden rounded-3xl border border-[var(--strata-border-strong)] bg-[var(--strata-bg-surface)] p-0 text-[var(--strata-text-primary)] shadow-[var(--strata-shadow-card)] backdrop:bg-black/55 backdrop:backdrop-blur-xs"
    >
      {open ? (
        <CommandPaletteBody
          key={openSeq}
          profile={profile}
          initialQuery={initialQuery}
          onClose={() => onOpenChange(false)}
        />
      ) : null}
    </dialog>
  );
}

function CommandPaletteBody({
  profile,
  initialQuery,
  onClose,
}: {
  profile: Profile;
  initialQuery: string;
  onClose: () => void;
}) {
  const router = useRouter();
  const { t, locale, setLocale } = useI18n();
  const { resolvedTheme, toggleCompactTheme } = useTheme();
  const { privacyBlur, togglePrivacyBlur } = usePrivacy();
  const { accounts, categories, goals, debts, openQuickAdd } = useQuickAdd();

  const [query, setQuery] = useState(initialQuery);
  const [activeIndex, setActiveIndex] = useState(0);
  const [txResults, setTxResults] = useState<Transaction[]>([]);
  const [txLoading, setTxLoading] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const listId = useId();
  const itemRefs = useRef<Array<HTMLButtonElement | null>>([]);

  useEffect(() => {
    inputRef.current?.focus();
  }, []);

  // Debounced, abortable transaction search when query >= 2 chars
  useEffect(() => {
    const trimmed = query.trim();
    if (trimmed.length < 2) {
      const id = window.setTimeout(() => {
        setTxResults([]);
        setTxLoading(false);
      }, 0);
      return () => window.clearTimeout(id);
    }

    const controller = new AbortController();
    const timer = window.setTimeout(() => {
      setTxLoading(true);
      apiFetch(
        `/api/v1/transactions?search=${encodeURIComponent(trimmed)}&limit=6`,
        { signal: controller.signal }
      )
        .then(async (res) => {
          if (!res.ok) return;
          const json = (await res.json()) as { transactions?: Transaction[] };
          if (!controller.signal.aborted) {
            setTxResults(json.transactions ?? []);
          }
        })
        .catch(() => {
          // Ignore aborted / offline requests inside palette
        })
        .finally(() => {
          if (!controller.signal.aborted) {
            setTxLoading(false);
          }
        });
    }, 180);

    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [query]);

  const navigateTo = useCallback(
    (href: string) => {
      onClose();
      notifyRouteChanged();
      router.push(href);
    },
    [onClose, router]
  );

  const items = useMemo<PaletteItem[]>(() => {
    const trimmed = query.trim();
    const hasQuery = trimmed.length > 0;
    const result: PaletteItem[] = [];

    const actions: PaletteItem[] = [
      {
        id: "act:quick-add",
        group: "actions",
        title: t.commandPalette.actions.newOperation,
        subtitle: t.commandPalette.actions.newOperationSub,
        keywords: ["add", "create", "tx", "новая", "операция", "расход", "доход"],
        shortcut: "N",
        icon: <Plus className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => {
          onClose();
          openQuickAdd();
        },
      },
      {
        id: "act:privacy",
        group: "actions",
        title: privacyBlur
          ? t.commandPalette.actions.disablePrivacy
          : t.commandPalette.actions.enablePrivacy,
        keywords: ["privacy", "blur", "hide", "маскировка", "скрыть", "блюр"],
        shortcut: "B",
        icon: privacyBlur ? (
          <Eye className="h-4 w-4" aria-hidden="true" />
        ) : (
          <EyeOff className="h-4 w-4" aria-hidden="true" />
        ),
        onSelect: () => {
          togglePrivacyBlur();
          onClose();
        },
      },
      {
        id: "act:theme",
        group: "actions",
        title:
          resolvedTheme === "dark"
            ? t.commandPalette.actions.switchToLight
            : t.commandPalette.actions.switchToDark,
        keywords: ["theme", "dark", "light", "тема", "темная", "светлая"],
        icon:
          resolvedTheme === "dark" ? (
            <Sun className="h-4 w-4" aria-hidden="true" />
          ) : (
            <Moon className="h-4 w-4" aria-hidden="true" />
          ),
        onSelect: () => {
          toggleCompactTheme();
          onClose();
        },
      },
      {
        id: "act:locale",
        group: "actions",
        title: t.commandPalette.actions.switchLocale,
        subtitle: locale === "ru" ? "RU → EN" : "EN → RU",
        keywords: ["language", "locale", "ru", "en", "язык", "русский", "english"],
        icon: <Globe className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => {
          setLocale(locale === "ru" ? "en" : "ru");
          onClose();
        },
      },
      {
        id: "act:export-json",
        group: "actions",
        title: t.commandPalette.actions.exportJson,
        keywords: ["export", "backup", "json", "экспорт", "бэкап"],
        icon: <Download className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => {
          onClose();
          window.open("/api/v1/export/json", "_blank", "noopener,noreferrer");
        },
      },
      {
        id: "act:export-csv",
        group: "actions",
        title: t.commandPalette.actions.exportCsv,
        keywords: ["export", "csv", "excel", "экспорт", "операции"],
        icon: <FileSpreadsheet className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => {
          onClose();
          window.open("/api/v1/export/csv", "_blank", "noopener,noreferrer");
        },
      },
    ];

    for (const item of actions) {
      if (matchesCommandQuery(item, trimmed)) result.push(item);
    }

    const nav: PaletteItem[] = [
      {
        id: "nav:overview",
        group: "navigation",
        title: t.nav.overview,
        keywords: ["home", "dashboard", "обзор", "главная"],
        shortcut: "G O",
        icon: <LayoutDashboard className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/"),
      },
      {
        id: "nav:operations",
        group: "navigation",
        title: t.nav.operations,
        keywords: ["ledger", "transactions", "операции", "лента"],
        shortcut: "G L",
        icon: <ArrowLeftRight className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/operations"),
      },
      {
        id: "nav:capital",
        group: "navigation",
        title: t.nav.capital,
        keywords: ["accounts", "categories", "капитал", "счета", "категории"],
        shortcut: "G C",
        icon: <Wallet className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/capital"),
      },
      {
        id: "nav:plans",
        group: "navigation",
        title: t.nav.plans,
        keywords: ["savings", "goals", "debts", "recurring", "планы", "цели", "долги"],
        shortcut: "G P",
        icon: <Compass className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/plans"),
      },
      {
        id: "nav:forecast",
        group: "navigation",
        title: t.plans.forecast.title,
        keywords: ["forecast", "cashflow", "gap", "прогноз", "кассовый", "разрыв"],
        shortcut: "G F",
        icon: <CalendarClock className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/plans?tab=forecast"),
      },
      {
        id: "nav:wrapped",
        group: "navigation",
        title: t.commandPalette.nav.wrapped,
        keywords: ["wrapped", "year", "итоги", "год"],
        icon: <Sparkles className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/wrapped"),
      },
      {
        id: "nav:settings",
        group: "navigation",
        title: t.nav.settings,
        keywords: ["settings", "security", "2fa", "настройки", "безопасность"],
        shortcut: "G S",
        icon: <Settings className="h-4 w-4" aria-hidden="true" />,
        onSelect: () => navigateTo("/settings"),
      },
      ...(profile.role === "admin"
        ? [
            {
              id: "nav:admin",
              group: "navigation" as const,
              title: t.nav.admin,
              keywords: ["admin", "telemetry", "invites", "админка", "инвайты"],
              icon: <Shield className="h-4 w-4" aria-hidden="true" />,
              onSelect: () => navigateTo("/admin"),
            },
          ]
        : []),
    ];

    for (const item of nav) {
      if (matchesCommandQuery(item, trimmed)) result.push(item);
    }

    if (hasQuery) {
      const matchedTxs = txResults.slice(0, 6);
      for (const tx of matchedTxs) {
        const signedMinor = txSignedMinor(tx);
        result.push({
          id: `tx:${tx.id}`,
          group: "transactions",
          title: tx.comment || t.commandPalette.unnamedOperation,
          subtitle: formatTxDate(tx.occurred_at, locale),
          icon: <ArrowLeftRight className="h-4 w-4" aria-hidden="true" />,
          trailing: (
            <AmountText
              minor={signedMinor}
              currency={profile.base_currency}
              showSign
              className={cn(
                "shrink-0 text-xs font-bold",
                signedMinor >= 0
                  ? "text-[var(--strata-money-income)]"
                  : "text-[var(--strata-money-expense)]"
              )}
            />
          ),
          onSelect: () => {
            onClose();
            openQuickAdd({ transaction: tx });
          },
        });
      }

      if (trimmed.length >= 2) {
        result.push({
          id: "tx:search-all",
          group: "transactions",
          title: t.commandPalette.searchAllInOperations.replace("{query}", trimmed),
          icon: <Search className="h-4 w-4" aria-hidden="true" />,
          onSelect: () => navigateTo(`/operations?search=${encodeURIComponent(trimmed)}`),
        });
      }

      const activeAccounts = accounts.filter((a) => !a.deleted_at);
      let accCount = 0;
      for (const acc of activeAccounts) {
        if (accCount >= 5) break;
        const entry: PaletteItem = {
          id: `acc:${acc.id}`,
          group: "accounts",
          title: acc.name,
          subtitle: acc.currency,
          keywords: [acc.type],
          icon: <Wallet className="h-4 w-4" aria-hidden="true" />,
          onSelect: () => navigateTo(`/operations?account=${encodeURIComponent(acc.id)}`),
        };
        if (matchesCommandQuery(entry, trimmed)) {
          result.push(entry);
          accCount += 1;
        }
      }

      const activeCategories = categories.filter((c) => !c.deleted_at);
      let catCount = 0;
      for (const cat of activeCategories) {
        if (catCount >= 5) break;
        const entry: PaletteItem = {
          id: `cat:${cat.id}`,
          group: "categories",
          title: cat.name,
          keywords: [cat.kind],
          icon: <Tag className="h-4 w-4" aria-hidden="true" />,
          onSelect: () => navigateTo(`/operations?category=${encodeURIComponent(cat.id)}`),
        };
        if (matchesCommandQuery(entry, trimmed)) {
          result.push(entry);
          catCount += 1;
        }
      }

      const activeGoals = goals.filter((g) => !g.deleted_at && !g.is_archived);
      let goalCount = 0;
      for (const goal of activeGoals) {
        if (goalCount >= 5) break;
        const entry: PaletteItem = {
          id: `goal:${goal.id}`,
          group: "goals",
          title: goal.name,
          keywords: ["goal", "цель"],
          icon: <Target className="h-4 w-4" aria-hidden="true" />,
          onSelect: () => navigateTo("/plans?tab=goals"),
        };
        if (matchesCommandQuery(entry, trimmed)) {
          result.push(entry);
          goalCount += 1;
        }
      }

      const activeDebts = debts.filter((d) => !d.deleted_at);
      let debtCount = 0;
      for (const debt of activeDebts) {
        if (debtCount >= 5) break;
        const entry: PaletteItem = {
          id: `debt:${debt.id}`,
          group: "debts",
          title: debt.counterparty,
          subtitle: debt.comment || undefined,
          keywords: [debt.direction, "debt", "долг"],
          icon: <Handshake className="h-4 w-4" aria-hidden="true" />,
          onSelect: () => navigateTo("/plans?tab=debts"),
        };
        if (matchesCommandQuery(entry, trimmed)) {
          result.push(entry);
          debtCount += 1;
        }
      }
    }

    return result;
  }, [
    query,
    t,
    privacyBlur,
    resolvedTheme,
    locale,
    profile.role,
    profile.base_currency,
    txResults,
    accounts,
    categories,
    goals,
    debts,
    onClose,
    openQuickAdd,
    togglePrivacyBlur,
    toggleCompactTheme,
    setLocale,
    navigateTo,
  ]);

  const safeActiveIndex = items.length === 0 ? 0 : Math.min(activeIndex, items.length - 1);

  const handleInputKeyDown = (e: ReactKeyboardEvent<HTMLInputElement>) => {
    if (e.key === "ArrowDown") {
      e.preventDefault();
      if (items.length === 0) return;
      const next = (safeActiveIndex + 1) % items.length;
      setActiveIndex(next);
      itemRefs.current[next]?.scrollIntoView({ block: "nearest" });
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      if (items.length === 0) return;
      const prev = (safeActiveIndex - 1 + items.length) % items.length;
      setActiveIndex(prev);
      itemRefs.current[prev]?.scrollIntoView({ block: "nearest" });
    } else if (e.key === "Enter") {
      e.preventDefault();
      items[safeActiveIndex]?.onSelect();
    } else if (e.key === "Escape") {
      e.preventDefault();
      onClose();
    }
  };

  const groupLabels: Record<CommandGroupKey, string> = {
    actions: t.commandPalette.groups.actions,
    navigation: t.commandPalette.groups.navigation,
    transactions: t.commandPalette.groups.transactions,
    accounts: t.commandPalette.groups.accounts,
    categories: t.commandPalette.groups.categories,
    goals: t.commandPalette.groups.goals,
    debts: t.commandPalette.groups.debts,
  };

  let lastGroup: CommandGroupKey | null = null;

  return (
    <div className="flex max-h-[80dvh] flex-col">
      {/* Search Input Bar */}
      <div className="flex items-center gap-2.5 border-b border-[var(--strata-border-subtle)] px-4 py-3">
        <Search
          className="h-4 w-4 shrink-0 text-[var(--strata-text-secondary)]"
          aria-hidden="true"
        />
        <input
          ref={inputRef}
          type="text"
          role="combobox"
          aria-expanded="true"
          aria-controls={listId}
          aria-activedescendant={items[safeActiveIndex]?.id}
          data-testid="command-palette-input"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            setActiveIndex(0);
          }}
          onKeyDown={handleInputKeyDown}
          placeholder={t.commandPalette.placeholder}
          className="min-w-0 flex-1 bg-transparent text-sm text-[var(--strata-text-primary)] placeholder:text-[var(--strata-text-muted)] focus:outline-none"
        />
        <button
          type="button"
          onClick={onClose}
          aria-label={t.common.close}
          className="flex h-7 w-7 shrink-0 cursor-pointer items-center justify-center rounded-lg text-[var(--strata-text-muted)] transition hover:bg-[var(--strata-bg-elevated)] hover:text-[var(--strata-text-primary)]"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      {/* Results List */}
      <div
        id={listId}
        role="listbox"
        className="flex-1 overflow-y-auto overscroll-contain p-2"
      >
        {txLoading && query.trim().length >= 2 ? (
          <div className="px-3 py-1.5 text-[11px] font-medium text-[var(--strata-text-muted)]">
            {t.commandPalette.searching}
          </div>
        ) : null}

        {items.length === 0 ? (
          <div className="px-4 py-10 text-center text-sm text-[var(--strata-text-secondary)]">
            {t.commandPalette.empty}
          </div>
        ) : (
          items.map((item, idx) => {
            const showHeader = item.group !== lastGroup;
            lastGroup = item.group;
            const active = idx === safeActiveIndex;
            return (
              <div key={item.id}>
                {showHeader ? (
                  <div className="px-3 pt-2.5 pb-1 text-[10px] font-bold uppercase tracking-wider text-[var(--strata-text-muted)]">
                    {groupLabels[item.group]}
                  </div>
                ) : null}
                <button
                  ref={(el) => {
                    itemRefs.current[idx] = el;
                  }}
                  id={item.id}
                  type="button"
                  role="option"
                  aria-selected={active}
                  onMouseMove={() => setActiveIndex(idx)}
                  onClick={item.onSelect}
                  className={cn(
                    "flex w-full cursor-pointer items-center gap-3 rounded-xl px-3 py-2 text-left text-sm transition",
                    active
                      ? "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                      : "text-[var(--strata-text-secondary)] hover:bg-[var(--strata-bg-elevated)]/60"
                  )}
                >
                  <span
                    className={cn(
                      "flex h-7 w-7 shrink-0 items-center justify-center rounded-lg",
                      active
                        ? "bg-[color-mix(in_srgb,var(--strata-accent-brand)_18%,transparent)] text-[var(--strata-accent-brand)]"
                        : "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-muted)]"
                    )}
                  >
                    {item.icon}
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-medium text-[var(--strata-text-primary)]">
                      {item.title}
                    </span>
                    {item.subtitle ? (
                      <span className="block truncate text-[11px] text-[var(--strata-text-muted)]">
                        {item.subtitle}
                      </span>
                    ) : null}
                  </span>
                  {item.trailing ?? null}
                  {item.shortcut ? (
                    <kbd className="strata-mono shrink-0 rounded-md border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-canvas)] px-1.5 py-0.5 text-[10px] font-semibold text-[var(--strata-text-muted)]">
                      {item.shortcut}
                    </kbd>
                  ) : null}
                </button>
              </div>
            );
          })
        )}
      </div>

      {/* Shortcuts Footer */}
      <div className="hidden flex-wrap items-center justify-between gap-2 border-t border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)]/55 px-4 py-2 text-[11px] text-[var(--strata-text-muted)] sm:flex">
        <div className="flex items-center gap-3">
          <span>↑↓ {t.commandPalette.hintNavigate}</span>
          <span>↵ {t.commandPalette.hintSelect}</span>
          <span>Esc {t.commandPalette.hintClose}</span>
        </div>
        <div className="flex items-center gap-2">
          <span>N</span>
          <span>·</span>
          <span>B</span>
          <span>·</span>
          <span>G+O/L/C/P/F/S</span>
        </div>
      </div>
    </div>
  );
}
