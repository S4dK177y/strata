# AGENTS.md — Strata Engineering Guide (Cross-Agent)

This file is the single source of truth for **any AI coding agent** (Antigravity, OpenCode, Claude Code, Codex, Cursor) working in the **Strata** repository.

## 1. Quick Orientation (Read First!)
Before making changes in any new chat or session:
1. Read `docs/STATUS.md` to see the current milestone, completed PRs, and next exact task.
2. Read the domain/spec doc relevant to your task:
   - UI / layout / styling → `docs/DESIGN_SYSTEM.md` (and `.agents/skills/strata-ui/SKILL.md`)
   - Financial math / formulas → `docs/DOMAIN_MATH.md` & `packages/finance-core/`
   - Database / migrations / RLS → `docs/DB_SCHEMA.md`
   - REST API / OpenAPI / Sync → `docs/API_CONTRACT.md`
   - Overall architecture → `docs/ARCHITECTURE.md`

## 2. Project Identity & Stack
- **Brand:** **Strata** (Страта) — open-source personal finance PWA & future native Android client.
- **Visual Style:** **Expressive Neobank** (deep obsidian/light-mist surfaces, subtle glassmorphism, crisp neon-gradient accents, `tabular-nums` for money, Light + Dark + System themes, Privacy Blur mode).
- **Package Manager:** **npm workspaces** (`apps/*`, `packages/*`). Do **NOT** use `pnpm` or `"workspace:*"` syntax — internal dependencies MUST use `"*"`.
- **Commands:**
  - `npm run build:tokens` — rebuild CSS / JS / Kotlin tokens from `packages/design-tokens/tokens.json`
  - `npm run typecheck` — TypeScript check across all workspaces
  - `npm run lint` — lint across workspaces
  - `npm run test` — run Vitest unit & Golden Math tests
  - `npm run build` — full production build via Turborepo

## 3. Non-Negotiable Engineering Rules
1. **Money is ALWAYS integer minor units (`BIGINT` / integer kopecks or cents):**
   - Fields end with `*_minor` (e.g., `amount_minor = 15000` for `150.00`).
   - NEVER use floating-point numbers (`float`, `REAL`, `DOUBLE`) for balances or ledger math.
   - All `transactions.amount_minor` values are strictly positive (`> 0`); direction is determined by `type`.
2. **Single Source of Financial Math (`packages/finance-core`):**
   - Never duplicate balance, Net Worth, Safe-to-Spend, NPER, Promo Radar, Debt FIFO, or Wrapped math inside UI components or SQL views without matching `packages/finance-core`.
   - Any math change MUST update/verify `packages/finance-core/test-vectors/golden-scenarios.json`.
3. **Strict Design System Compliance:**
   - NEVER hardcode raw hex colors or default Tailwind palette grays (`bg-gray-900`, `text-slate-400`, `#123456`) in feature components.
   - Always use semantic CSS tokens (`var(--strata-*)`) and UI primitives from `apps/web/src/components/ui/`.
   - Every monetary figure must support the global Privacy Blur mode (`.strata-money` / `AmountText`).
4. **Privacy by Design & RLS:**
   - Every user table MUST have RLS enabled using `(SELECT auth.uid()) = user_id`.
   - Role `admin` MUST NEVER have `SELECT` access to other users' financial tables (`accounts`, `transactions`, `debts`, `goals`, `savings_rules`, `recurring_payments`). Admin telemetry uses aggregate-only `SECURITY DEFINER` RPCs.
   - `registration_invite_only` feature flag defaults to `true` (enforced for all new registrations).
5. **Android & Offline Sync-Readiness:**
   - Every user-owned table has client-friendly `id UUID`, `created_at`, `updated_at` (trigger-maintained), and `deleted_at` (soft delete).
   - `transactions` carries `status` (`confirmed` | `draft`), `source` (`web` | `android` | `android_push` — CSV/XLSX import is intentionally excluded from scope), and `external_hash`.
   - Every API change updates Zod schemas in `packages/api-contract` so OpenAPI 3.1 stays authoritative.
6. **i18n & No Personal Hardcoding:**
   - All UI copy must use `ru` and `en` translation dictionaries — no hardcoded personal accounts/categories for all users.
7. **End-of-Task Rule:**
   - After completing any feature or PR, ALWAYS update:
     1. `docs/STATUS.md` with what was implemented, verified, and what comes next.
     2. `CHANGELOG.md` with a concise [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) entry (`Added`, `Changed`, `Fixed`, `Security`).
     3. `README.md` whenever meaningful user-facing capabilities, roadmap milestones, stack details, or badges change.
8. **Prefer Proven, Secure Libraries (Do Not Reinvent the Wheel):**
   - Use popular, well-maintained, `npm audit`-clean open-source libraries instead of building complex primitives from scratch.
   - For UI/design: prefer Radix UI / shadcn/ui primitives, `lucide-react` icons, `vaul` mobile drawers, `sonner` toasts, `recharts` charts, and `motion`/`framer-motion` animations — wrapped in `apps/web/src/components/ui/` and themed exclusively via `--strata-*` semantic design tokens.
   - For backend/API/validation: prefer `hono`, `@hono/zod-openapi`, `@scalar/hono-api-reference`, `@supabase/ssr`, and `zod`.
9. **Keep Route Skeletons (`loading.tsx`) in Sync:**
   - Whenever a page's structure, cards, headers, grids, or responsive stacking changes (e.g. `/`, `/operations`, `/capital`, `/settings`, `/admin`), ALWAYS inspect and update its corresponding `loading.tsx` skeleton in the same PR so loading states match the live layout across Mobile (`360px`), Tablet (`768px`), and Desktop (`1280px`) with zero horizontal overflow.
10. **Keep Interactive Spotlight Tour in Sync:**
   - Whenever navigation items, Hero blocks, Quick Add behavior, analytics cards, or feature locations change, ALWAYS verify every `[data-tour="..."]` target in `AppShell` / Overview across Mobile & Desktop AND update `tour.steps.*` copy in both `apps/web/src/messages/ru.json` and `en.json` in the same PR so onboarding never shows stale UI instructions.
11. **Real-World QA Engineering Standard (Mandatory on EVERY Feature, Stage & PR):**
   - Full professional QA-engineer testing is mandatory **every time a feature, stage, or PR is developed** (not a one-time audit) before marking work complete — never stop at `typecheck` + `build` + happy-path smoke tests.
   - Cover exploratory testing, smoke & full regression checklists, boundary/edge values (zero/huge minor amounts, long Russian/English labels, short months/leap years, rapid double-clicks, empty states, pagination/filter combinations), negative & error-handling scenarios (invalid inputs, expired/revoked sessions, API `4xx`/`5xx`, RLS cross-user isolation), visual & responsive verification across Mobile (`360px` & Pixel-class `412px`), Tablet (`768px`), and Desktop (`1280px`), Light + Dark themes, RU + EN locales, all 5 accent palettes, Privacy Blur ON/OFF, route `loading.tsx` skeletons, and zero browser `console.error` / uncaught page errors / unexpected failed network requests.
   - Actively hunt for real bugs, triage findings by severity (`P0`–`P3`) with clear reproduction steps, fix them, and lock every fix in with Vitest / Playwright regression tests.
   - Launch dedicated QA subagent(s) (e.g., `browser`, `research`, or `self` QA roles) whenever deeper exploratory, multi-viewport, or parallel module testing is needed.
   - **Primary Test Environment & Device:** The user's physical device is **Google Pixel 11 Pro (16/512)**; USB/Wi-Fi debugging is currently **not enabled**. Run all UI, responsive, and functional tests in the browser (Playwright Chromium + browser subagent with desktop and mobile viewport emulation) until the user enables USB/Wi-Fi debugging for on-device Android verification.
12. **Production Database Data Safety (Strictly Non-Destructive Changes):**
   - Live Supabase holds **real, actively maintained user financial data**.
   - NEVER run destructive migrations or commands (`supabase db reset`, `TRUNCATE`, `DROP TABLE`, `DROP COLUMN`, or scripts that overwrite/delete existing user rows).
   - Every schema, API, and math change MUST be strictly additive and backward-compatible (`ADD COLUMN IF NOT EXISTS ... DEFAULT ...`, safe indexes, non-breaking RPC/RLS updates) with zero impact on existing data.
   - All QA and Playwright E2E runs MUST use strictly isolated ephemeral test accounts and clean up **only** their own created `user_id`.
13. **Web ⇄ Android Lockstep & Unified SemVer (`apps/android`):**
   - The monorepo uses a single SemVer 2.0.0 version sourced from root `package.json` (`"version"`). Run `npm run version:sync` to update `apps/web/package.json` and `apps/android/version.properties`, and `npm run version:sync -- --check` to verify parity (including `CHANGELOG.md` `## [X.Y.Z]` heading).
   - Deterministic Android `versionCode` formula: `VERSION_CODE_BASE = (MAJOR * 10_000_000) + (MINOR * 100_000) + (PATCH * 1_000)`, plus `ABI_OFFSET` (`0` = `universal`, `2` = `arm64-v8a`, `3` = `x86_64`).
   - Starting with **`v1.0.0`**, no product feature is considered complete until changes are applied synchronously across `packages/*`, `apps/web`, and `apps/android`, tested on both platforms, and verified visually.
   - Before finishing any Android task or stage, run (with JDK 21 toolchain, never system JDK 27):
     `JAVA_HOME=/home/admin/.local/share/jdks/jdk-21 ./gradlew ktlintCheck detekt testDebugUnitTest lintDebug assembleDebug`
   - Never commit keystores (`*.jks`, `*.keystore`), `apps/android/signing.properties`, or `apps/android/local.properties`.
