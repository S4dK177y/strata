# Мастер-план нативной Android-версии Strata (`apps/android`)

> **Статус:** Утверждён пользователем (2026-12-27) — готов к старту с **Этапа 0 (`PR 10.0` · `v0.10.0`)**.
> **Расположение:** `apps/android` внутри монорепозитория `/mnt/Data/Programming/Apps/strata`.
> **Текущее состояние Web:** `v0.9.1` (завершены PR 1–9.1, см. `docs/STATUS.md` и `CHANGELOG.md`).

Этот документ — единая самодостаточная точка входа для разработки Android-клиента **Strata** в новом чате. Перед началом работ обязательно также прочитать `AGENTS.md`, `docs/STATUS.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md`, `docs/DB_SCHEMA.md`, `docs/DOMAIN_MATH.md` и `docs/DESIGN_SYSTEM.md`.

---

## 1. Зафиксированные продуктовые и архитектурные решения (15/15)

1. **Репозиторий:** монорепозиторий Strata (`apps/android` внутри `/mnt/Data/Programming/Apps/strata`) — общие дизайн-токены, golden-тесты математики и единый CI.
2. **Функциональный масштаб:** полный нативный паритет с Web (все разделы, 11 типов операций, Планы, Капитал, 2FA, экспорт, Сторис, Yearly Wrapped, `/admin`) + нативные Android-суперсилы, разбитый на 7 чётких этапов (`PR 10.0` → `PR 16` / `v1.0.0`).
3. **Архитектура данных и расчётов:** строгий **Offline-First** — локальная БД `Room` (все 9 финансовых таблиц + outbox мутаций `pending_mutations`) + `WorkManager` Delta Sync + 1:1 порт `@strata/finance-core` на Kotlin (`:core:finance`, проверка по `golden-scenarios.json`).
4. **Модель автоперехвата банковских пушей:** строго on-device парсер (`0` байт наружу) → всегда черновик (`status = "draft"`, `source = "android_push"`) с автоподбором карты по `last4`/банку и интерактивным уведомлением Strata с кнопками `[✓ Подтвердить]` и `[✎ Изменить]`.
5. **Банки из коробки:** **Сбер**, **Альфа-Банк**, **ОТП Банк**.
6. **Каналы уведомлений:** и пуши самих приложений банков (включая альтернативные/переименованные APK-пакеты Сбера/Альфы), и СМС-уведомления в шторке (`900` / `Alfa-Bank` / `OTP Bank`) — **без** запроса опасного разрешения `READ_SMS`.
7. **Типы извлекаемых операций и диагностика:** `expense` (покупки/оплаты/СБП/списания), `income` (пополнения/входящие переводы), `passive_income` (кэшбэк/проценты) + локальный **«Инспектор пушей»** в Настройках (кольцевой буфер последних `30` уведомлений только в памяти устройства, OTP-коды отбрасываются до записи).
8. **Визуальный язык:** фирменный **Expressive Neobank** 1-в-1 с Web (расширенный `StrataTokens.kt`, аврора, матовое стекло, 5 акцентных палитр `emerald`, `ocean`, `amethyst`, `sunset`, `graphite`, нижний плавающий pill-бар с кнопкой `+`, `tabular-nums` + глобальный Privacy Blur).
9. **Защита на устройстве:** вход по биометрии (отпечаток / Face Unlock) + локальный 4-значный PIN + скрытие сумм в меню недавних приложений (`FLAG_SECURE` / Privacy Shield).
10. **Быстрые точки входа и виджеты:**
    - Два виджета **Jetpack Glance**: компактный `4×1` (`Safe-to-Spend` + тумблер Privacy Blur + `+`) и расширенный `4×2` (`Safe-to-Spend` + мини-полоса кредиток + бейдж пуш-черновиков + 3 кнопки `+ Расход`, `+ Доход`, `+ Перевод`).
    - Мгновенное плавающее окно чека **`QuickAddOverlayActivity`** (`<0.5 сек`) поверх любого приложения.
    - Плитка в шторке Android (`Quick Settings Tile`: «Strata: + Операция») и `App Shortcuts` по долгому тапу на иконку.
11. **Сторис, Yearly Wrapped и `/admin`:** нативные Compose-сторис (`9:16`), 9 слайдов `Yearly Wrapped` с экспортом `1080×1920` PNG share-карточки (необратимый Privacy Blur) **и** мобильная стелс-админка (`/admin`: телеметрия, инвайты, feature flags, CMS сторис/слайдов с загрузкой картинок в `stories-media`).
12. **Канал распространения и версии Android:** **GitHub Releases** (подписанный APK, `minSdk = 29` / Android 10+, `targetSdk = 36` / Android 16, **0 зависимостей от Google Play / GMS / FCM / Firebase**) + **релиз APK после каждого этапа** (`v0.10.0` → `v0.11.0` → … → `v1.0.0`) + встроенная проверка, Android-уведомление о выходе новой версии и установка обновлений с проверкой `SHA-256` (готовы уже с `PR 10.0`) + пошаговый гайд для `Restricted Settings` на Android 13–16 + скрытый переключатель `Custom Server URL` для эмулятора и отладки.
13. **Доработки монорепо (Этап 0):** разрешено в `PR 10.0` аккуратно доработать `packages/api-contract/src/sync.ts` и `apps/web/src/server/api/routes/sync.ts` (поля PR 8.5, эксклюзивность `is_default`, надёжная пагинация `has_more`), расширить `packages/design-tokens/scripts/build-tokens.mjs` для полного `StrataTokens.kt` и вызывать идемпотентный `POST /api/v1/savings-rules/accrue` с Android.
14. **Подпись релизов и CI/CD:** настраивается уже в **Этапе 0 (`PR 10.0`)** — автоматическая сборка подписанных APK в GitHub Actions по единому тегу `v*` → автопубликация в GitHub Releases (`keystore` хранится локально вне git и в GitHub Secrets), чтобы пользователь мог ставить сборку и проверять уведомления об обновлениях после каждого этапа.
15. **Тестовый контур и эмулятор:** JVM Golden Math + unit/integration тесты + Roborazzi/Compose UI + **единый переиспользуемый лёгкий AOSP Android Emulator (AVD, `4 GiB` RAM)** на ноутбуке для автономных прогонов агентом через `android` CLI и интерактивного просмотра в **Android Device Hub** + живая проверка на физическом **Google Pixel 11 Pro (16/512)** (когда пользователь включит USB/Wi-Fi debugging).

---

## 2. Единое версионирование, именование APK и параллельная разработка (Web ⇄ Android Lockstep)

Вводится **единый стандарт SemVer 2.0.0** для всего монорепозитория, чтобы Web и Android никогда не расходились по функционалу.

### 2.1. Правила смены версий (агент принимает решение самостоятельно)
Сейчас Web находится на `0.9.1`.
- **`0.10.0` – `0.15.0`:** промежуточные этапы разработки Android до полного паритета с Web.
- **`1.0.0`:** первый единый релиз паритета (Android на 100% догоняет Web `0.9.1` + получает Android-суперсилы, проходит полный QA и публикует первый релиз в GitHub Releases).
- **`PATCH` (`1.0.1`, `1.0.2`…):** багфиксы, визуальная полировка, обновление словарей/регулярок банковских пушей, патчи безопасности зависимостей, оптимизации без новых таблиц и эндпоинтов.
- **`MINOR` (`1.1.0`, `1.2.0`…):** любая новая пользовательская фича, аналитика, новый банк/виджет, additive SQL-миграция или расширение API — **делается синхронно в `apps/web` и `apps/android`** до выпуска тега.
- **`MAJOR` (`2.0.0`…):** несовместимые изменения API (`/api/v2`), новый протокол синхронизации, смена формата JSON-бэкапа `v2.0` или повышение `minSdk`.

### 2.2. Единый источник версии и формула `versionCode`
Скрипт `npm run version:sync` синхронизирует версию из корневого `package.json` в `apps/web/package.json`, `apps/android/version.properties` и проверяет соответствие заголовку `CHANGELOG.md`.

Детерминированная формула `versionCode` для Android (гарантирует монотонный рост и обновление ABI-сборок поверх друг друга):

```text
versionCode = (MAJOR * 10_000_000) + (MINOR * 100_000) + (PATCH * 1_000) + ABI_OFFSET
```

Где `ABI_OFFSET`:
- `0` — `universal`
- `2` — `arm64-v8a` (ARMv8)
- `3` — `x86_64` (эмуляторы / ПК)

Пример для `v1.2.3` (`arm64-v8a`): `versionCode = 10203002`.

### 2.3. Стандарт git-тегов и имён APK в GitHub Releases
- **Git-тег:** единый `vX.Y.Z` (например, `v1.0.0`, `v1.2.3`). Пуш тега `v*` запускает `.github/workflows/release.yml`.
- **Артефакты релиза** (стандарт Obtainium / F-Droid / open-source Android):
  - `strata-vX.Y.Z-arm64-v8a.apk` — основная лёгкая 64-битная ARMv8-сборка (Pixel 11 Pro и большинство современных смартфонов).
  - `strata-vX.Y.Z-x86_64.apk` — сборка для локального эмулятора AVD и x86_64-сред.
  - `strata-vX.Y.Z-universal.apk` — универсальный fallback-APK.
  - `SHA256SUMS.txt` — контрольные суммы всех APK для проверки целостности встроенным апдейтером.

### 2.4. Закон параллельной разработки (зафиксировать в `AGENTS.md`)
Начиная с `v1.0.0`, **ни одна продуктовая задача не считается завершённой**, пока изменения не внесены синхронно в `packages/*`, `apps/web` и `apps/android`, не покрыты тестами обеих платформ и не проверены визуально.

---

## 3. Архитектура и модульная структура `apps/android`

```mermaid
flowchart TD
    subgraph Shared["Общие пакеты монорепо (/packages)"]
        TOK["design-tokens/tokens.json"] -->|"npm run build:tokens"| KT["StrataTokens.kt (Light/Dark + 5 Accents)"]
        GOLD["finance-core/test-vectors/golden-scenarios.json"] -->|"JUnit Golden Suite"| FIN[":core:finance (Kotlin Long *_minor)"]
        ZOD["api-contract (OpenAPI 3.1)"] -->|"DTO и контрактные тесты"| NET[":core:network (Ktor + kotlinx.serialization)"]
    end

    subgraph Android["Нативный клиент (apps/android)"]
        UI[":feature:* (Compose UI + ViewModels + MVI)"] --> DOM[":core:data (Repositories + SyncEngine)"]
        UI --> DESIGN[":core:designsystem (Expressive Neobank + Blur + Aurora)"]
        KT --> DESIGN
        DOM --> FIN
        DOM --> DB[":core:database (Room SQLite + PendingMutations Outbox)"]
        DOM --> SEC[":core:security (Keystore + Biometric + PIN + Supabase GoTrue)"]
        DOM --> NET

        NLS[":feature:push-capture (NotificationListenerService)"] -->|"draft + android_push"| DOM
        TILE["QuickSettings Tile + App Shortcuts"] -->|"<0.5s Overlay"| QAO["QuickAddOverlayActivity"]
        GLANCE[":feature:widgets (Jetpack Glance 4x1 & 4x2)"] --> DOM
        GLANCE --> QAO
        QAO --> DOM
    end

    subgraph Cloud["Облако ($0 Free Tier)"]
        SEC -->|"Login / Refresh / TOTP MFA (aal2)"| SUPA["Supabase Auth (eu-north-1)"]
        NET -->|"Bearer JWT (/api/v1/sync, stories, wrapped, admin)"| HONO["Vercel Hono REST API (arn1)"]
        HONO -->|"RLS: auth.uid() = user_id"| PG["Supabase PostgreSQL + Storage (stories-media)"]
    end
```

### 3.1. Технологический стек (0 зависимостей от GMS / Firebase / Play Services)
- **Язык и сборка:** Kotlin `2.3.x`, AGP `9.0.x`, KSP, Gradle Version Catalog (`apps/android/gradle/libs.versions.toml`), Gradle JVM Toolchain `JDK 21`.
- **SDK:** `minSdk = 29` (Android 10+), `compileSdk = 36`, `targetSdk = 36` (Android 16, Edge-to-Edge, Predictive Back).
- **UI & Графика:** Jetpack Compose + Material 3 (структурные примитивы: BottomSheet, Ripple, Accessibility) + кастомный `StrataTheme`, `Coil 3` (изображения `stories-media` и SVG), кастомные Compose Canvas-графики трендов и долей.
- **DI и навигация:** `Hilt` + типобезопасный `Navigation Compose` (`kotlinx.serialization` маршруты).
- **Локальное хранилище:** `Room` (SQLite WAL, транзакционный Outbox, `Flow`-реактивность) + `DataStore` + `Google Tink` / `Android Keystore` для шифрования JWT-сессии и хеша локального PIN.
- **Сеть и Auth:** `Ktor Client` (OkHttp engine) + `kotlinx.serialization` + `supabase-kt` (`auth-kt` строго для GoTrue: Email/Password, Refresh Token rotation, TOTP MFA enrollment/challenge/verify `aal1 → aal2`). Все бизнес-операции идут через единый Hono `/api/v1/*` с `Authorization: Bearer <jwt>`.
- **Фон и ОС-интеграции:** `WorkManager`, `NotificationListenerService`, `Jetpack Glance`, `TileService`, `BiometricPrompt`, `Storage Access Framework` / Share Sheet.
- **Локализация:** полная `RU` / `EN` (`AppCompatDelegate.setApplicationLocales` / Per-App Language Android 13+) с синхронизацией `profiles.locale`.
- **Качество кода:** `Detekt` + `ktlint` (с учётом существующих практик в соседнем проекте `/mnt/Data/Programming/Apps/Android/mood-diary`).

### 3.2. Модули `apps/android`
- `:app` — точка входа, `MainActivity`, `QuickAddOverlayActivity`, граф навигации, `App Shortcuts`, ABI splits, `FileProvider` и проверка обновлений GitHub Releases.
- `:core:model` — чистые Kotlin-модели домена (все деньги строго `Long` в копейках/центах, даты `kotlinx-datetime`).
- `:core:finance` — pure-Kotlin модуль (без Android SDK, гоняется на чистой JVM за `<1 сек`): 1:1 порт `@strata/finance-core` (`calculator`, `balances`, `savings`, `recurring`, `goals`, `debts`, `wrapped`, `accountSelection`).
- `:core:designsystem` — сгенерированный `StrataTokens.kt`, `StrataTheme`, 5 акцентов, `AuroraBackground`, `FrostedGlassCard`, `AmountText` (`tnum` + `PrivacyBlur`), `LiquidPillBottomBar`, тосты и скелетоны.
- `:core:database` — `Room` (9 финансовых таблиц + `pending_mutations` + кэш `profile`, `feature_flags`, `stories`, `push_capture_logs`), DAO и миграции.
- `:core:network` — типизированный клиент `/api/v1/*`, перехватчик обновления JWT, обработка `401` / `403 INVITE_REQUIRED` / `403 MFA_REQUIRED`, поддержка скрытого `Custom Server URL`.
- `:core:security` — Keystore-хранилище токенов, `AppLockManager` (биометрия + PIN + тайм-аут блокировки), `FLAG_SECURE`, User-Agent вида `StrataAndroid/1.0.0 (Android 16; Pixel 11 Pro)`.
- `:core:data` — репозитории, `DeltaSyncEngine`, LWW-конфликты, триггер `POST /api/v1/savings-rules/accrue`, экспорт `JSON v1.0` и `CSV (UTF-8 BOM)`.
- `:feature:auth` — Login/Signup, подтверждение пароля, `Invite Gate`, `2FA TOTP` (автопроверка `Dot → Digit` без кнопки Submit + пост-2FA flash), 3-шаговый `Onboarding`, экран локальной разблокировки (PIN / биометрия).
- `:feature:overview` — `Hero` (3 режима `Safe-to-Spend` + кредитная полоса покрытия и даты платежа), лента `Stories` + круглый аватар `Yearly Wrapped`, кастомизация `dashboard_layout`, графики динамики и категорий, `Spotlight Tour`.
- `:feature:operations` — `Variant A` (карточка периода + Cashflow Ratio без обрезания), фильтры (11 типов / счета / категории / черновики), свайпы, чек-форма `ReceiptQuickAddSheet` с калькулятором выражений (`320+185*2`).
- `:feature:plans` — `Регулярные платежи` (частичные оплаты, ключевые слова, ручные отметки), `Виртуальные конверты целей (NPER)` (включая внутренние переводы и распределение по счетам), `Долги 2-Way FIFO` (включая несвязанные `debt_given`/`debt_borrowed` и «Оформить как долг»).
- `:feature:capital` — счета (5 типов, drag-and-drop порядок, основная карта `Star`, кредитные грейс/мин. платёж/дата), категории и бюджеты, правила доходности + `Промо-радар` + автоначисление процентов.
- `:feature:stories-wrapped` — полноэкранный `9:16` плеер `Stories` + 9 слайдов `Yearly Wrapped` с редактированием коэффициентов и экспортом `1080×1920` PNG (с необратимым Privacy Blur).
- `:feature:settings` — профиль, тема/5 акцентов/язык, режим кредиток, коэффициенты Wrapped, безопасность (смена email/пароля, 2FA TOTP, активные сессии с отзывом, удаление аккаунта), биометрия/PIN, настройка перехвата пушей + «Инспектор пушей», экспорт данных и проверка обновлений APK.
- `:feature:admin` — стелс-админка (строго `profile.role == "admin"` + `aal2`): телеметрия, инвайт-коды, `Feature Flags` (`admin_preview` и `starts_at`/`ends_at`), CMS сторис и слайдов с загрузкой картинок (`PhotoPicker` → `stories-media`).
- `:feature:push-capture` — `StrataNotificationListenerService`, парсер `Сбер` / `Альфа` / `ОТП` (пуши + СМС в шторке), дедупликация, `BroadcastReceiver` кнопок `[✓ Подтвердить]` / `[✎ Изменить]`, мастер `Restricted Settings` и «Инспектор пушей».
- `:feature:widgets` — два виджета `Jetpack Glance` (`4×1`, `4×2`) и `QuickAddTileService`.

---

## 4. Детальные спецификации ключевых контуров и находки аудита

### 4.1. Обязательные доработки монорепо на Этапе 0 (находки аудита кода)
1. **Рассинхрон `sync/push` после PR 8.5:**
   - В `packages/api-contract/src/sync.ts` сейчас отсутствуют новые поля PR 8.5 в `AccountUpsertPayloadSchema` (`is_default`, `credit_payment_due_day`, `credit_grace_end_date`, `credit_min_payment_minor`) и `SavingsRuleUpsertPayloadSchema` (`auto_accrual`, `payout_day`, `auto_accrual_mode`, `payout_account_id`, `last_accrued_period`). Добавить их с безопасными дефолтами (strictly backward-compatible).
   - В `apps/web/src/server/api/routes/sync.ts` обеспечить эксклюзивность `is_default` при `sync/push` и стабильную сортировку `(updated_at ASC, id ASC)` с безопасным перекрытием курсора `since` при пагинации `has_more = true`.
   - Покрыть новыми Vitest-тестами.
2. **Генератор `StrataTokens.kt`:**
   - Сейчас `packages/design-tokens/dist/StrataTokens.kt` содержит только заглушку `StrataDarkHex` (23 цвета). Расширить `packages/design-tokens/scripts/build-tokens.mjs`, чтобы из `tokens.json` генерировались полные `Light` и `Dark` семантические цвета (включая `rgba(...)` для стекла, границ и авроры), все 5 акцентных палитр (`emerald`, `ocean`, `amethyst`, `sunset`, `graphite`), радиусы и цвета колец сторис.

### 4.2. Финансовая математика (`:core:finance`)
- Строго `Long` (`*_minor`) для всех сумм, балансов, лимитов и долгов.
- `BigDecimal` с округлением `HALF_UP` до целых копеек для ставок и промежуточных формул, идентично `@strata/finance-core`.
- JUnit-тест напрямую читает `../../packages/finance-core/test-vectors/golden-scenarios.json` — расхождение хотя бы в `1` копейку валит сборку и CI.

### 4.3. Offline-First (`Room`) и `DeltaSyncEngine`
- Любое локальное действие атомарно в одной SQLite-транзакции пишет строку в таблицу сущности (с клиентским `UUID v4` и `updated_at = Clock.System.now()`) и в `pending_mutations`.
- Триггеры синка: после локальной мутации (debounce `500 мс`), при входе в foreground, по `Swipe-to-Refresh` и периодически через `WorkManager` при сети:
  1. `PUSH`: пачками до `500` в FK-порядке (`POST /api/v1/sync/push`). `applied` → удалить из outbox; `conflict_server_wins` → обновить серверной версией.
  2. `PULL`: `GET /api/v1/sync?since=<cursor>&limit=500` в цикле до `has_more == false`, применяя upsert и tombstones (`deleted_at != null`), не затирая неотправленные записи outbox.
  3. `AUTO-ACCRUAL`: раз в сутки после успешного синка вызывать идемпотентный `POST /api/v1/savings-rules/accrue` и дотягивать дельту.

### 4.4. On-Device парсер банковских пушей и СМС (`Сбер`, `Альфа`, `ОТП`)
- **0 байт наружу, без `READ_SMS`:** читает только `EXTRA_TITLE` / `EXTRA_TEXT` / `EXTRA_BIG_TEXT` из `NotificationListenerService`.
- **Источники:**
  - Приложения банков (включая альтернативные APK-пакеты): Сбер (`ru.sberbankmobile` + альтернативные СБОЛ + эвристика), Альфа (`ru.alfabank.mobile.android` + альтернативные сборки), ОТП (`ru.otpbank.mobile`). Пользователь может добавить любой пакет в 1 тап из «Инспектора пушей».
  - СМС в шторке (`com.google.android.apps.messaging`, AOSP Messaging) — строго по отправителю (`900`, `Sberbank`, `Alfa-Bank`, `AlfaBank`, `OTP Bank`, `OTP_Bank`, `OTP`).
- **Фильтр OTP:** уведомления с одноразовыми кодами (`Никому не сообщайте код`, `Код:`, `пароль`) отбрасываются мгновенно и **не попадают** даже в локальный буфер инспектора.
- **Типы:** `expense` (покупка/оплата/СБП/списание), `income` (зачисление/пополнение/входящий перевод/зарплата), `passive_income` (кэшбэк/вознаграждение/проценты).
- **Дедупликация:** `external_hash = "apush:" + sha256(bank + type + amount_minor + last4 + merchant_norm + minute_bucket_2min)` — защищает от дублей, когда одновременно приходят пуш банка и СМС.
- **Обогащение:** подбор счёта по `last4_digits` → `bank_name` → умный дефолт (`is_default` → `debit` → `cash`); подсказка категории по локальной истории подтверждённых операций.
- **Интерактивный пуш Strata:** `«Черновик: −640,00 ₽ · Пятёрочка · Сбер •• 4821 · Продукты»` (с учётом Privacy Blur) и кнопки **`[✓ Подтвердить]`** (в фоне обновляет `draft → confirmed` и виджет) / **`[✎ Изменить]`** (открывает `QuickAddOverlayActivity`).
- **Инспектор пушей:** локальный кольцевой буфер последних `30` банковских уведомлений (не синхронизируется с сервером, есть кнопка очистки, тест произвольного текста, добавление `packageName` в 1 тап).
- **Мастер `Restricted Settings` (Android 13–16):** 2-шаговый гайд с кнопкой `Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)` для разблокировки доступа к уведомлениям у sideloaded APK.

### 4.5. Автообновление, уведомления и релизный пайплайн (внедряется в Этапе 0 / `PR 10.0`)
- **Проверка релизов:** `GET https://api.github.com/repos/S4dK177y/strata/releases?per_page=10` (фильтрация `draft == false` и сравнение по SemVer, чтобы одинаково надёжно срабатывали и `v0.10.0`..`v0.15.0`, и `v1.0.0+`).
- **Фоновый чек и уведомление о новой версии:** периодическая задача `WorkManager` + ручная кнопка «Проверить обновления» (в `PR 10.0` доступна прямо на экране-заглушке, далее переезжает в Настройки). При появлении новой версии и выданном runtime-разрешении `POST_NOTIFICATIONS` (Android 13+) показывается системное уведомление Android со ссылкой на обновление; повторно та же версия не спамит.
- **Безопасная установка:** определение ABI устройства (`Build.SUPPORTED_ABIS.firstOrNull()`), скачивание нужного `strata-vX.Y.Z-<abi>.apk`, сверка `SHA-256` по `SHA256SUMS.txt` и запуск системного установщика через `FileProvider` (`REQUEST_INSTALL_PACKAGES`).
- **Релиз после КАЖДОГО этапа:** после настройки `keystore` и 4 GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, плюс `STRATA_API_BASE_URL`, `SUPABASE_URL`, `SUPABASE_ANON_KEY`) в конце каждого этапа пушится тег `vX.Y.Z` (`v0.10.0` → `v0.11.0` → `v0.12.0` → `v0.13.0` → `v0.14.0` → `v0.15.0` → `v1.0.0`), чтобы пользователь мог сразу ставить свежий APK и тестировать живое уведомление о выходе следующей версии с бесшовным обновлением поверх старой.

### 4.6. Окружение хоста, AVD и правила безопасности прод-данных
- **Хост:** CachyOS (Arch Linux), Huawei MateBook D16 (Ryzen 5 4600H, `14 GiB` RAM).
- **Установлено:** `~/Android/Sdk` (`android-36`, `build-tools 36.0.0`), `android` CLI `1.1.16919734`.
- **Важно про JDK:** системный `/usr/bin/java` — `OpenJDK 27`. Не трогать системную Java! В `apps/android/settings.gradle.kts` подключить `org.gradle.toolchains.foojay-resolver-convention`, чтобы Gradle автоматически использовал **`JDK 21 Toolchain`**. Ограничить Gradle daemon `-Xmx2048m` и Kotlin daemon `-Xmx1024m`.
- **Локальный эмулятор (AVD):**
  - **Образ и профиль:** через `android sdk install` установить `emulator` и `system-images;android-36;default;x86_64` (лёгкий AOSP без GMS). Создать **один общий переиспользуемый AVD** (например, `pixel-dev-api36`) под разные проекты, чтобы образ `android-36` (`~2.5–3.5 ГБ`) скачался только один раз. Разрешение класса **Pixel 11 Pro** (`412×915 dp`, `420–480 dpi`).
  - **Производительность:** KVM (`/dev/kvm`), **`4096 MB` RAM (`4 GiB`)**, `4` CPU-ядра, `vm.heapSize = 512M` — запас для плавной работы Android 16 + Compose + авроры/анимаций без лагов.
  - **Контроль диска (без скрытого разрастания):** ограничить раздел данных (`disk.dataPartition.size = 4096M` или `6144M`) и запускать с `-no-snapshot-save`, чтобы Quick Boot снапшоты не раздували `~/.android/avd/`.
  - **Как запускать:** агент запускает и проверяет через `android emulator`, `android run`, `android layout`, `android screen` и `adb logcat`; интерактивно смотреть и тыкать — через панель **Android Device Hub** в Antigravity, через терминал или через опциональный ярлык `.desktop` в `~/.local/share/applications/` для меню приложений KDE Plasma.
  - **Проверка и очистка диска (1 строка):**
    - `du -sh ~/Android/Sdk/system-images ~/Android/Sdk/emulator ~/.android/avd/*` — точный размер образов и AVD;
    - `emulator -avd pixel-dev-api36 -wipe-data` — сброс накопленных данных/кэша AVD до заводского состояния;
    - `android emulator delete pixel-dev-api36` — полное удаление AVD при необходимости.
- **Физическое устройство пользователя:** Google Pixel 11 Pro (16/512) — проверять на нём после включения USB/Wi-Fi debugging.
- **Безопасность прод-данных Supabase (КРИТИЧНО, правило №12 `AGENTS.md`):** живой Supabase хранит реальные финансовые данные. **Запрещены** любые деструктивные миграции/сбросы/удаления. Все изменения схемы/API строго additive. Любой QA и E2E выполняется только на изолированных эфемерных тестовых аккаунтах с очисткой только их собственного `user_id`.

---

## 5. Поэтапная дорожная карта (`PR 10.0` → `PR 16` / `v1.0.0`)

На **каждом** этапе действуют обязательные требования правила №11 `AGENTS.md`: unit/integration/Golden тесты, визуальная проверка на AVD (Light + Dark, RU + EN, 5 акцентов, Privacy Blur ON/OFF, крайние значения, ноль крэшей/ошибок в logcat), обновление `docs/STATUS.md`, `CHANGELOG.md` (и `README.md` при значимых изменениях).

### Этап 0 (`PR 10.0` · `v0.10.0`) — Подготовка монорепо, Sync Hardening, `StrataTokens.kt`, AVD, Updater и первый релиз APK
- Обновить `packages/api-contract/src/sync.ts` и `apps/web/src/server/api/routes/sync.ts` (поля PR 8.5, эксклюзивность `is_default`, пагинация `(updated_at, id)` и тесты Vitest).
- Расширить `packages/design-tokens/scripts/build-tokens.mjs` (полный `StrataTokens.kt`: Light/Dark + 5 акцентов + стекло/аврора/радиусы).
- Добавить скрипт `npm run version:sync` и закрепить правило Web ⇄ Android Lockstep в `AGENTS.md`.
- Создать многомодульный каркас `apps/android` (`JDK 21` toolchain, Hilt, Room, Ktor, Detekt/ktlint, ABI splits `arm64-v8a` / `x86_64` / `universal`), сгенерировать локальный keystore (вне git) и развернуть общий лёгкий AOSP `android-36` `x86_64` AVD (`pixel-dev-api36`, **`4096 MB` RAM**, `4` CPU, `disk.dataPartition.size` лимит, `-no-snapshot-save`; опционально `.desktop`-ярлык для меню приложений KDE).
- **Сразу в Этапе 0:** реализовать рабочий модуль автообновления (`GET /repos/S4dK177y/strata/releases?per_page=10`, фильтрация draft, SemVer-сравнение, `WorkManager` + `POST_NOTIFICATIONS` уведомление о новой версии, ручная кнопка проверки на стартовом экране-каркасе, сверка `SHA-256` и установка через `FileProvider`) и создать `.github/workflows/release.yml` (по тегу `v*` собирает, подписывает и публикует `strata-vX.Y.Z-arm64-v8a.apk`, `strata-vX.Y.Z-x86_64.apk`, `strata-vX.Y.Z-universal.apk`, `SHA256SUMS.txt`).
- Настроить 4 GitHub Secrets для подписи и выпустить первый релиз **`v0.10.0`** — дальше **каждый** этап завершается пушем нового тега и релизом подписанного APK, чтобы сразу проверять уведомления и обновление поверх старой версии.
- **Exit Criteria:** `npm run build:tokens && npm run typecheck && npm run lint && npm run test && npm run build` зелёные; `apps/android` собирается и запускается на AVD; тег `v0.10.0` опубликован в GitHub Releases с подписанными APK и `SHA256SUMS.txt`.

### Этап 1 (`PR 11` · `v0.11.0`) — Ядро `:core:finance`, дизайн-система Expressive Neobank, Room + Delta Sync и Auth/Security
- 1:1 порт `@strata/finance-core` в `:core:finance` + 100% прохождение `golden-scenarios.json`.
- Примитивы `:core:designsystem` (`StrataTheme`, 5 акцентов, `AuroraBackground`, `FrostedGlassCard`, `AmountText`, `LiquidPillBottomBar`, тосты, скелетоны).
- Схема `Room` (9 таблиц + `pending_mutations`) + `DeltaSyncEngine` (`WorkManager`, LWW, вызов `savings-rules/accrue`).
- Поток Auth и безопасности: Login/Signup, скрытый `Custom Server URL`, `Invite Gate`, `2FA TOTP` (`Dot → Digit` + flash), 3-шаговый `Onboarding`, локальная блокировка (`BiometricPrompt` + 4-значный PIN + `FLAG_SECURE`).
- **Exit Criteria:** все golden-тесты Kotlin зелёные; офлайн-запись → онлайн-синк и 2FA-вход проверены на AVD (Light/Dark, RU/EN, 5 акцентов); выпущен тег **`v0.11.0`** в GitHub Releases (проверка уведомления о новой версии и обновления с `v0.10.0`).

### Этап 2 (`PR 12` · `v0.12.0`) — Обзор (`Overview`), Операции (`Operations`) и `Receipt Quick Add`
- Экран **Обзор**: `Hero` (`Net Worth`, 3 режима `Safe-to-Spend`, кредитная полоса покрытия и дата платежа), `dashboard_layout`, Compose-графики динамики и категорий, `Spotlight Tour` (`tour_completed_at`).
- Экран **Операции**: `Variant A` (период + Cashflow Ratio без обрезаний), поиск и фильтры (11 типов / счета / категории / черновики), свайп-действия, мягкое удаление с Undo.
- **`ReceiptQuickAddSheet`**: все 11 типов, калькулятор выражений, автовыбор основной карты (`Star`), обмен счетов перевода в 1 тап, «Добавить в список долгов» для `debt_given`/`debt_borrowed`, черновики.
- **Exit Criteria:** CRUD и расчёты полностью совпадают с Web; визуальная приёмка на AVD (`412×915 dp`, Privacy Blur ON/OFF, длинные строки, пустые состояния); выпущен тег **`v0.12.0`** в GitHub Releases.

### Этап 3 (`PR 13` · `v0.13.0`) — Капитал (`Capital`) и Планы (`Plans`: Регулярные, NPER-Цели, 2-Way FIFO Долги)
- **Капитал**: 5 типов счетов, drag-and-drop порядок, основная карта, кредитные поля, категории/бюджеты, правила доходности + `Промо-радар` (`7/14/30` дней) + настройки и ручной запуск автоначисления процентов.
- **Планы**: регулярные платежи (4 цикла, частичные оплаты, ключевые слова, ручные метки), виртуальные конверты целей (NPER, переводы между целями, распределение по счетам), 2-сторонний реестр долгов (FIFO, дедлайны, подхват несвязанных долговых операций, «Оформить как долг»).
- **Exit Criteria:** все инварианты Промо-радара/NPER/FIFO покрыты тестами; сценарии пересчёта совпадают с Web; выпущен тег **`v0.13.0`** в GitHub Releases.

### Этап 4 (`PR 14` · `v0.14.0`) — Автоперехват пушей/СМС (`Сбер`, `Альфа`, `ОТП`), Оверлей чека, Шторка и Виджеты `Glance`
- `StrataNotificationListenerService` + парсер Сбер/Альфа/ОТП (пуши + СМС в шторке), фильтр OTP, дедупликация `external_hash`, автоподбор карты и категории.
- Интерактивные пуши (`[✓ Подтвердить]` / `[✎ Изменить]`), мастер `Restricted Settings` (Android 13–16), локальный «Инспектор пушей».
- `QuickAddOverlayActivity` (`<0.5 с`), `Quick Settings Tile`, `App Shortcuts` и 2 виджета `Jetpack Glance` (`4×1`, `4×2` с тумблером Privacy Blur и бейджем черновиков).
- **Exit Criteria:** обширный набор unit-тестов парсера (позитивные, граничные и OTP-негативные примеры для всех 3 банков); проверка виджетов, плитки и оверлея на AVD; выпущен тег **`v0.14.0`** в GitHub Releases.

### Этап 5 (`PR 15` · `v0.15.0`) — Настройки, Безопасность аккаунта, Экспорт, Сторис, Yearly Wrapped и мобильный `/admin`
- Полные **Настройки**: профиль, тема/акценты/язык, безопасность (смена email/пароля, привязка/отвязка 2FA TOTP, активные сессии с отзывом, удаление аккаунта), экспорт **JSON v1.0** и **CSV (UTF-8 BOM)**, перенос кнопки ручной проверки обновлений внутрь Настроек.
- Лента и плеер **Stories** (`9:16`) + 9 слайдов **Yearly Wrapped** с настройками коэффициентов и экспортом `1080×1920` PNG (необратимый Privacy Blur).
- Мобильная стелс-админка **`/admin`** (`role == "admin"` + `aal2`): телеметрия, инвайт-коды, `Feature Flags`, CMS сторис/слайдов с загрузкой картинок в `stories-media`.
- **Exit Criteria:** проверены все сценарии безопасности, экспорта, сторис, PNG-шеринга и админки (включая отсутствие доступа у обычного пользователя); выпущен тег **`v0.15.0`** в GitHub Releases.

### Этап 6 (`PR 16` · Релиз **`v1.0.0`**) — CI-укрепление, сквозной QA-аудит, документация и финальный релиз паритета
- Расширение `.github/workflows/ci.yml` (параллельная проверка Web + Android: линтеры, JUnit Golden Math, сборка) и финальная полировка `.github/workflows/release.yml`.
- Полный сквозной регрессионный QA-аудит (`Web` ↔ `Delta Sync` ↔ `Android AVD`, проверка живого автообновления `v0.15.0 → v1.0.0` + живая проверка на Pixel 11 Pro при включённой отладке).
- Финальное обновление `README.md`, `CHANGELOG.md`, `docs/STATUS.md` и выпуск единого тега паритета **`v1.0.0`**.

---

## 6. Стартовый промт для нового чата в проекте `strata`

```text
Прочитай AGENTS.md, docs/STATUS.md и docs/ANDROID_PLAN.md. План утверждён — начинай с Этапа 0 (PR 10.0).
```
