# Changelog

Все заметные изменения проекта **Strata** документируются в этом файле в формате [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/).

## [Unreleased]

## [1.20.1] — Android Overview Donut & Light Hero Contrast Fix
### Fixed
- **Donut-диаграмма расходов (`OverviewAnalyticsSection.kt`):** `CategoryDonutCanvas` теперь всегда рисует ровный круг (`minOf(width, height)` с центрированием `topLeft`), а внутренняя подпись ограничена `widthIn(max = 108.dp)` и `maxLines = 1` — устранено сплющивание в овал и перекрытие текста с кольцом.
- **Контраст кредитной полосы в светлой теме (`OverviewHeroAndRows.kt`):** семантические акценты на `HeroCreditCoverageStrip` берутся из тёмных токенов `StrataTokens.palette(darkTheme = true)` с лёгким высветлением в светлой теме (`lerp` к белому) и более плотной подложкой (`alpha = 0.36f`), без хардкода hex-цветов.

### Changed
- **Снимки Roborazzi (`ComposeScreenshotTest.kt`):** для `OverviewSnapshotBody` включён `verticalScroll` (как в реальном `OverviewTab`) и высота снимков Обзора увеличена до `h920dp` для полного рендера карточки Hero, KPI и donut без обрезания.
- **Дорожная карта (`docs/IMPROVEMENTS_PLAN.md`):** пункт #17 (`Shared Space`) помечен отменённым пользователем (`[-]`, вне скоупа).

## [1.20.0] — Android Compose Screenshot-Diff Tests (`Roborazzi` + GitHub CI)
### Added
- **Инфраструктура screenshot-diff тестирования (`Roborazzi 1.84.0` + `Robolectric 4.18.1`, строго `test`/`debug`):** настроен плагин и `roborazzi` block в `:app` (`changeThreshold = 0.02f` против шума антиалиасинга Skia), **13 детерминированных baseline-снимков** (`360dp`, `Dark EN` + `Light RU` + `Privacy Blur ON`) для `Overview`, `Operations`, `Capital`, `Plans`, `Settings` и `Yearly Wrapped`.
- **Stateless `SettingsScreenContent`:** вынесен чистый UI-композабл без зависимости от `hiltViewModel()` (нулевое изменение поведения в проде).
- **CI-контроль регрессий (`.github/workflows/ci.yml`):** добавлен `:app:verifyRoborazziDebug` в `android-verify` и автозагрузка diff-артефактов `android-roborazzi-diffs` при падении.

### Changed
- **Память сборки (`apps/android/gradle.properties`):** увеличены `org.gradle.jvmargs=-Xmx3072m` и `kotlin.daemon.jvmargs=-Xmx2048m` для стабильной полной пересборки 16 модулей.
- **Сквозное QA `v1.20.0`:** монорепозиторный гейт (`Version sync OK: v1.20.0`, `build:tokens`, `typecheck`, `lint`, `test`, `next build`, `npm audit` `0 vulnerabilities`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` / `:app:verifyRoborazziDebug` (13/13 baseline-снимков) / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`12000002` `11M` / `12000000` `16M` / `12000003` `11M`, `v2=true`, `ZERO_GMS_OK`). Инспекция снимков сразу выявила 2 визуальных дефекта для полировки: сплюснутый по вертикали овал donut-диаграммы расходов с перекрытием подписи (`Overview`) и пониженный контраст красной/зелёной подписей в кредитной полосе Hero-карточки в светлой теме (`overview_light_ru.png`).

## [1.19.0] — Android Material You Monochrome Icon & Wear OS Tile (`zero-GMS`)
### Added
- **Адаптивная monochrome-иконка Material You (`ic_launcher_monochrome.xml` + `ic_launcher.xml`):** одноцветный трёхслойный силуэт Strata с чёткими негативными зазорами для системной тонировки Android 13–16 (themed icons) под любую палитру обоев.
- **Фирменная иконка Quick Settings Tile (`ic_tile_strata_add.xml`):** ромб Strata + `+` вместо стандартного `@android:drawable/ic_input_add` в `QuickAddTileService`.
- **Wear OS Tile (`StrataWearTileService` + `WearTilePresentation` + unit-тесты, 0 GMS):** Jetpack `androidx.wear.tiles:1.4.1` + `protolayout:1.2.1` плитка с `Safe-to-Spend`, `Net Worth` / числом черновиков, поддержкой `Privacy Blur` (`••••`), всеми 5 акцентами и кнопкой `+` для запуска `QuickAddOverlayActivity`.

### Changed
- **Сквозное QA `v1.19.0`:** монорепозиторный гейт (`Version sync OK: v1.19.0`, `build:tokens`, `typecheck`, `lint`, `test`, `next build`, `npm audit` `0 vulnerabilities`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` (включая `WearTilePresentationTest` 5/5) / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11900002` `11M` / `11900000` `16M` / `11900003` `11M`, `v2=true`, `ZERO_GMS_OK`), `aapt2 dump xmltree` (`<monochrome>` → `ic_launcher_monochrome`, `QuickAddTileService` → `ic_tile_strata_add`, `StrataWearTileService` с `BIND_TILE_PROVIDER`), живой R8 smoke-тест на `pixel-dev-api36` (`COLD 1098ms`, `QuickAddOverlayActivity 52ms`, `dumpsys` подтвердил оба сервиса, `LOGCAT_APP_ERRORS=0`).

## [1.18.0] — Period Comparison `MoM` / `YoY` (`Web ⇄ Android`)
### Added
- **Чистый движок сравнения периодов (`packages/finance-core/src/comparison.ts` + `PeriodComparisonEngine.kt` + unit/golden-тесты):** сравнение `MoM` (с переходом `Jan → Dec` прошлого года) и `YoY` (принудительный `YoY` в режиме `Year`), расчёт абсолютных и процентных дельт с инверсией полярности для расходов/категорий, дельты нормы сбережений в `п.п.`/`pp`, признак `isNew` при нулевой базе и дельты по категориям.
- **Web UI (`overview-client.tsx`, `category-breakdown-card.tsx`, EN/RU строки, `v118-period-comparison.spec.ts`):** переключатель `MoM` / `YoY` (или бейдж `к YYYY` в режиме `Year`), семантические бейджи `±X%` / `New` / `±X п.п.` на 4 KPI-карточках и строках категорий с полной поддержкой `Privacy Blur` (`.strata-money`).
- **Android UI (`OverviewAnalyticsSection.kt`, `MainViewModel.kt`, `MainShellScreen.kt`, EN/RU строки):** переключатель `MoM` / `YoY` с тактильным откликом `TAB_SWITCH`, дельты на 4 KPI-плитках и строках категорий с маскировкой `••%` / `•• п.п.` при `Privacy Blur`.

### Changed
- **Сквозное QA `v1.18.0`:** монорепозиторный гейт (`Version sync OK: v1.18.0`, `build:tokens`, `typecheck`, `lint`, `test` включая `comparison.test.ts`, `next build`, `npm audit` `0 vulnerabilities`), Playwright E2E `7/7` (`v118-period-comparison.spec.ts` `MoM` `+100%`/`−25%` → `YoY` `+25%`/`+50%` → `Year vs prev` + `.strata-money` blur + `360px`/`412px`/`768px`/`1280px` без overflow + `core-user-journey` + `public-and-auth-gates`), Android `ktlintCheck` / `detekt` (`MainViewModel.updateOverviewPeriod` вместо двух методов) / `testDebugUnitTest` (включая `PeriodComparisonEngineTest` 1:1 с TS) / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11800002` `9.9M` / `11800000` `16M` / `11800003` `10M`, `v2=true`, `ZERO_GMS_OK`), живое R8 QA на `pixel-dev-api36` (`MoM`/`YoY` переключатель, `Year` → `vs 2025`, `Privacy Blur` → `•••%`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.17.0] — Android Custom Merchant Auto-Categorization Rules (`:feature:push-capture`)
### Added
- **Движок правил по мерчанту (`MerchantCategoryRule.kt` + `MerchantRuleEngineTest`):** модели `MerchantMatchMode` (`CONTAINS`, `STARTS_WITH`, `EXACT`), `MerchantCategoryRule` и `MerchantRuleEngine` с нормализацией `ё → е`, регистронезависимым матчингом, fallback по полному тексту пуша для `CONTAINS` и защитой от битого JSON / архивных категорий / несовпадения типа (`expense`/`income`).
- **Наивысший приоритет в `AccountCategoryMatcher`:** пользовательские правила по мерчанту проверяются **первым шагом** до истории подтверждённых операций и встроенных эвристик, а также работают в превью `ParserTester`.
- **UI редактора (`MerchantRulesSection.kt` + EN/RU строки):** карточка «Автокатегоризация по мерчанту» в `:feature:push-capture` с добавлением/редактированием/переключением/удалением правил и выбором категории (расход/доход).

### Changed
- **Сквозное QA `v1.17.0`:** монорепозиторный гейт (`Version sync OK: v1.17.0`, `build:tokens`, `typecheck`, `lint`, `test`, `next build`, `npm audit` `0 vulnerabilities`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` (включая `MerchantRuleEngineTest` 6/6: приоритет над историей и эвристиками, `ё → е`, `CONTAINS`/`STARTS_WITH`/`EXACT`, `rawText` fallback, битый JSON) / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11700002` `9.9M` / `11700000` `16M` / `11700003` `10M`, `v2=true`, `ZERO_GMS_OK`), живое R8 QA на `pixel-dev-api36` (`COLD 604ms`, создание и отображение правила `VkusVill | Contains | → QA Custom Office`, `Parser tester`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.16.0] — Android Predictive Back (Android 14–16) & Haptics
### Added
- **Predictive Back примитив (`PredictiveBackFrame.kt`, `PredictiveBackContainer.kt` + `PredictiveBackTransformsTest`):** `android:enableOnBackInvokedCallback="true"` в `AndroidManifest.xml`, чистая функция масштабирования/смещения/скругления/затемнения (`scale 1.0 → 0.92`, edge-aware `translationX`, `cornerRadius 0 → 28dp`, `scrimAlpha 0.38 → 0`) и `PredictiveBackContainer` на `androidx.activity.compose.PredictiveBackHandler` для полноэкранных оверлеев (`Settings`, `PushCapture`, `Admin`, `Stories`, `Wrapped`).
- **Централизованный `StrataHaptics` (`StrataHaptics.kt`):** API-gated обёртка над `HapticFeedbackConstants` (`TAB_SWITCH`, `KEYPAD_TAP`, `SWAP`, `CONFIRM`, `TOGGLE_ON`, `TOGGLE_OFF`, `REJECT`) с фоллбэками для API 29–33, уважающая системные настройки тактильного отклика.
- **Интеграция тактильного отклика и навигации Back:** `LiquidPillBottomBar` (вкладки и `+`), `MainShellScreen` (`BackHandler` возврата на Обзор, `Privacy Blur`, `Order`/`Reset` макета, подтверждение черновиков, удаление/отмена), `ReceiptQuickAddSheet` (калькулятор, `=`, `Swap` перевода, смена типа, валидация и сохранение).

### Changed
- **Сквозное QA `v1.16.0`:** монорепозиторный гейт (`Version sync OK: v1.16.0`, `build:tokens`, `typecheck`, `lint`, `test`, `next build`, `npm audit` `0 vulnerabilities`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` (включая `PredictiveBackTransformsTest` 5/5) / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11600002` `9.8M` / `11600000` `16M` / `11600003` `10M`, `v2=true`, `ZERO_GMS_OK`), живое R8 QA на `pixel-dev-api36` (настоящий жест Android 16 Predictive Back слева из `Settings` → `Overview`, `Ledger` → `Back` → `Overview`, `Privacy Blur` ON/OFF, `Transfer` → `Swap accounts` `Main Card ↔ Reserve`, `Calculator` & валидация `Add operation` с пустой суммой, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.15.0] — Android Interactive Spotlight Tour (`tour_completed_at` Sync Parity)
### Added
- **Конечный автомат тура (`SpotlightTour.kt` + `SpotlightTourTest`):** 5 шагов (`HERO_BALANCE`, `PRIVACY_BLUR`, `QUICK_ADD`, `CAPITAL_TAB`, `SETTINGS_PUSH`), чистые переходы `start`/`next`/`previous`/`finish` и автозапуск `shouldAutoStart` при `tour_completed_at == null`.
- **Синхронизация `profiles.tour_completed_at` (`AuthRepository.markTourCompleted`, `MainViewModel.completeSpotlightTour`):** оптимистичное сохранение в Room `cached_profile` и `PATCH /api/v1/me` с отложенной доотправкой при офлайне.
- **Compose Spotlight-оверлей (`SpotlightTourOverlay.kt` + `SpotlightTargetRegistry.kt` + EN/RU строки):** тёмный scrim с вырезом `BlendMode.Clear` и акцентной рамкой, позиционирование тултипа сверху/снизу под `360dp`, блокировка фоновых тапов, `BackHandler`, счётчик `1 / 5`, кнопки `Пропустить`/`Назад`/`Далее`/`Готово`, а также кнопка **«Повторить обзорный тур»** в `SettingsScreen`.

### Changed
- **Сквозное QA `v1.15.0`:** монорепозиторный гейт (`Version sync OK: v1.15.0`, `build:tokens`, `typecheck`, `lint`, `test`, `next build`, `npm audit` `0 vulnerabilities`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11500002` `9.8M` / `11500000` `16M` / `11500003` `10M`, `v2=true`, `ZERO_GMS_OK`), живое R8 QA на `pixel-dev-api36` (`COLD 738ms`, автозапуск `1/5`, проход `1/5 → 2/5 → 3/5 → Back → 4/5 → 5/5 → Done`, реальная запись `profiles.tour_completed_at` в Supabase, повторный запуск из Настроек `1/5 → Skip`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

### Fixed
- **P0 `SpotlightTourOverlay.kt`:** исправлен приоритет унарного минуса в расчёте `offsetY` для нижних таргетов (`.coerceAtMost(-112.dp)` выполнялся до `-` и уводил тултип шагов `3/5` и `4/5` вниз за экран) — заменено на `coerceIn(minBottomPx, maxOffsetPx)` и убран двойной `statusBarsPadding`/`navigationBarsPadding`.
- **Detekt:** вынесены `SpotlightTargetRegistry.kt` и `SpotlightAutoStartEffect`, объединены `setBiometricEnabled` + `setLockTimeoutSeconds` в `MainViewModel.updateAppLockOptions`.

## [1.14.0] — Web Keyboard Shortcuts & Command Palette (`Cmd/Ctrl + K`)
### Added
- **Чистый движок поиска и аккордов (`command-matcher.ts` + `command-palette.test.ts`):** нормализация `ё → е`, многотокенный поиск по названию/подзаголовку/ключам, фильтр редактируемых полей (`input`/`textarea`/`select`/`contentEditable`) и RU/EN физические коды клавиш для `G`-аккордов (`O`/`L`/`C`/`P`/`F`/`S`).
- **`CommandPalette` (`Cmd/Ctrl + K`, `?`) и глобальные шорткаты (`AppShell`, `QuickAddProvider`):** мгновенный поиск по быстрым действиям (новая операция, `Privacy Blur`, тема, язык, экспорт JSON/CSV), навигации (включая `/plans?tab=forecast` и `/admin` строго для админов), счетам, категориям, целям, долгам и операциям (debounced `180ms` `GET /api/v1/transactions?search=`), плюс `B` (`Privacy Blur`) и `G+O/L/C/P/F/S`.
- **UI & i18n:** нативный `<dialog>` строго на `--strata-*` токенах с ARIA `combobox`/`listbox`/`option`, компактные триггеры в шапке Desktop (`⌘K`) и Mobile (`360px` без overflow), переводы EN/RU и E2E-тест `v114-command-palette.spec.ts`.

### Changed
- **Сквозное QA `v1.14.0`:** монорепозиторный гейт (`Version sync OK: v1.14.0`, `build:tokens`, `typecheck`, `lint` `0` ошибок, `test` включая `command-palette.test.ts`, `next build`, `npm audit` `0 vulnerabilities`), Playwright E2E `7/7` (`v114-command-palette.spec.ts` + `core-user-journey.spec.ts` + `public-and-auth-gates.spec.ts`, проверка `Ctrl+K`, поиска операций/счетов/целей/долгов, скрытия `/admin`, `B` Privacy Blur, `G+L` аккорда и `360px`/`412px`/`768px`/`1280px` без overflow), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` / `assembleDebug` под JDK 21.

## [1.13.0] — Android Local Room Database Encryption (`SQLCipher` + `AndroidKeyStore`)
### Added
- **Шифрование локальной БД Room (`net.zetetic:sqlcipher-android:4.22.0`, 16 KB page-size):** 256-битный случайный ключ генерируется через `SecureRandom`, оборачивается `KeystoreCrypto` (`AES/GCM/NoPadding` в `AndroidKeyStore`) и синхронно сохраняется в `DatabaseKeyManager` (`:core:security`, `MODE_PRIVATE`, `allowBackup="false"`). Используется raw-ключ `x'<64-hex>'` (без PBKDF2 для сохранения быстрого cold start).
- **Безопасная одноразовая миграция `plaintext → SQLCipher` (`SqlCipherMigration.kt`):** O(1) проверка заголовка `"SQLite format 3\0"`, `PRAGMA wal_checkpoint(TRUNCATE)`, `ATTACH ... KEY` + `SELECT sqlcipher_export('encrypted')`, восстановление `user_version`, проверка `PRAGMA quick_check == "ok"`, удаление sidecar-файлов `-wal/-shm/-journal` и атомарная замена через резервную копию с откатом при ошибке.
- **ProGuard & unit-тесты:** JNI keep-правила `net.zetetic.database.**` в `proguard-rules.pro`, JVM-тесты `DatabaseKeyManagerTest` и `SqlCipherMigrationTest`.

### Changed
- **Сквозное QA `v1.13.0`:** монорепозиторный гейт (`Version sync OK: v1.13.0`, `0 vulnerabilities`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11300002` `9.8M` / `11300000` `16M` / `11300003` `9.9M`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое in-place обновление `v1.12.0 → v1.13.0` на `pixel-dev-api36` (`v1.12.0` COLD `791ms` → 1-й запуск с миграцией `984ms` → 2-й запуск с SQLCipher `797ms`; `Net Worth 125,000.00 ₽`, `Pre-SQLCipher QA` без потери данных и без повторного входа; `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

### Fixed
- **`SqlCipherMigration.kt`:** открытие `plainDb` с `OPEN_READWRITE or CREATE_IF_NECESSARY` + `tempFile.createNewFile()` (устранило `SQLiteCantOpenDatabaseException` / `ENOENT` при `ATTACH`), переход на параметризованный `ATTACH DATABASE ? AS encrypted KEY ?;` (ключ никогда не попадает в текст SQL / `SQLiteLog`), и `rawQuery("SELECT sqlcipher_export('encrypted')")` после `disableWriteAheadLogging()`.

## [1.12.0] — Cashflow Forecast 30/90 Days (`Web ⇄ Android`)
### Added
- **Чистый движок прогноза денежного потока (`packages/finance-core/src/forecast.ts` + `CashflowForecastEngine.kt` + golden-тесты):** расчёт стартовой ликвидности (`debit`, `cash`, `savings`, `deposit` с FX-конвертацией), будущих регулярных платежей (`weekly`/`monthly`/`quarterly`/`yearly`, пропуск оплаченных и остаток по частичным), платежей по кредиткам (`creditGraceEndDate` / `creditPaymentDueDay` с ограничением по остатку долга) и ожидаемых процентов по копилкам (пересчёт на дату выплаты при истечении промо-ставки), ежедневная кривая на 30/90 дней и детектор кассового разрыва.
- **Web UI (`CashflowForecastSection`, вкладка «Прогноз» в `/plans`):** переключатель `30/90 дн.`, баннер кассового разрыва, 4 KPI-плитки, Recharts `AreaChart` с нулевой линией и маскировкой Privacy Blur, хронологический список событий, синхронизированный скелет `plans/loading.tsx`, строки RU/EN и E2E-тест `v112-cashflow-forecast.spec.ts`.
- **Android UI (`CashflowForecastSection.kt`, вкладка `FORECAST` в `PlansScreen`):** горизонтально прокручиваемая панель из 5 вкладок для `360dp`, чистый Compose `Canvas` график с линией нуля и подсветкой разрыва, маскировка Privacy Blur, 2×2 KPI, баннер дефицита, список событий и RU/EN строки.

### Changed
- **Сквозное QA `v1.12.0`:** `finance-core` `25/25` тестов + `golden-scenarios.json`, монорепозиторный гейт (`Version sync OK: v1.12.0`, `build:tokens`, `typecheck`, `lint` `0` ошибок, `test`, `next build`, `npm audit` `0 vulnerabilities`), Playwright E2E `2/2` (`v112-cashflow-forecast.spec.ts` + `core-user-journey.spec.ts`), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` / `lintDebug` / `assembleDebug` / подписанные ABI-split R8 APK (`11200002`/`11200003`/`11200000`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое R8 QA на `pixel-dev-api36` (`COLD 1157ms`, `30d`: `7,000 ₽ → −3,483.33 ₽`, `90d`: `7,000 ₽ → −24,449.99 ₽`, падение промо-ставки `20% → 10%` после `23 Jan`, `Privacy Blur` → `••••`, `FLAG_SECURE` ON, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.11.0] — Web PWA Offline Mode (`IndexedDB` Queue & Auto `sync/push`)
### Added
- **Хранилище и очередь мутаций `IndexedDB` (`offline-db.ts`, `offline-sync-queue.ts` + `offline-queue.test.ts`):** изоляция по `user_id`, кэширование снапшотов счетов/категорий/целей/долгов, сортировка очереди строго в `SYNC_ENTITY_ORDER` (`debts` → `transactions` → `transaction_splits`), коалесцирование повторных правок одного ID, сохранение при сбоях сети с ростом `attempts` и автоочистка при выходе из аккаунта.
- **Минимальный Service Worker (`public/sw.js`) и CSP (`worker-src 'self'`):** кэширует только статические ассеты и навигационный shell; маршруты `/api/*`, `/auth/*`, `/login`, `/mfa-verify`, `/invite`, `/admin` никогда не кэшируются (**Privacy by Design**).
- **UI & автосинхронизация (`OfflineSyncProvider`, `OfflineQueuePill`, `QuickAddDialog`):** индикатор `Offline` / `N queued` в шапке Desktop и Mobile (`360px` без overflow), автоматический `POST /api/v1/sync/push` при событии `online` и старте с очередью, офлайн-сохранение создания, редактирования, сплитов, долгов и удаления операций в `QuickAddDialog`.

### Changed
- **Сквозное QA `v1.11.0`:** монорепозиторный гейт (`Version sync OK: v1.11.0`, `build:tokens`, `typecheck` `5/5`, `lint` `0` ошибок, `test`, `next build`, `npm audit` `0 vulnerabilities`), Playwright E2E `7/7` (`v111-offline-queue.spec.ts` + `core-user-journey.spec.ts` + `public-and-auth-gates.spec.ts`, проверка офлайн-индикатора на `360px` без overflow и автосброса в Supabase), Android `ktlintCheck` / `detekt` / `testDebugUnitTest` / `assembleDebug` под JDK 21.

### Fixed
- **`OfflineSyncProvider` (`offline-sync-provider.tsx`):** `isOnline` переведён на `useSyncExternalStore`, начальная проверка очереди вынесена в отменяемый `setTimeout(0)` для соответствия `react-hooks/set-state-in-effect`.

## [1.10.0] — Android Local Smart Notifications (`WorkManager`, 0 GMS / 0 FCM)
### Added
- **Чистый планировщик напоминаний (`SmartRemindersPlanner.kt` + `SmartRemindersPlannerTest`):** оценка предстоящих регулярных платежей (с переходом через границу месяца), даты платежа / конца грейс-периода кредиток (только при наличии долга и с клампингом коротких месяцев вроде февраля) и истечения промо-ставки (Промо-радар), дедупликация по `dedupKey` (`maxSize = 200`), проверка тихих часов (включая ночной диапазон `22–09`) и маскировка сумм под **Privacy Blur** (`••••`).
- **Фоновый воркер `SmartRemindersWorker` (100% локально, без GMS/FCM и сети):** канал уведомлений `strata_smart_reminders`, цикл `WorkManager` 4 ч (`requiresBatteryNotLow = true`), мгновенная проверка по кнопке «Проверить сейчас», отмена задач и очистка ключей дедупликации при выходе/отзыве сессии/`401`, учёт `POST_NOTIFICATIONS` и локализация EN/RU.
- **Карточка настроек `SmartRemindersSettingsCard.kt`:** мастер-переключатель, 3 переключателя типов (регулярные, кредитки, промо-радар), выбор заблаговременности (`1 / 2 / 3 дн.`), тихие часы с пресетами (`22–09`, `23–08`, `21–08`), запрос разрешения уведомлений и кнопка «Проверить сейчас».

### Changed
- **Сквозное QA `v1.10.0`:** монорепозиторный гейт (`28s`, `Version sync OK: v1.10.0`, `0 vulnerabilities`), Android `ktlintCheck` + `detekt` (чистый вынос `buildOverviewSnapshot` из `MainViewModel`) + `testDebugUnitTest` (`SmartRemindersPlannerTest`) + `lintDebug` (inline `POST_NOTIFICATIONS` проверка) + `assembleDebug` + подписанные ABI-split R8 APK (`11000002`/`11000003`/`11000000`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое QA на `pixel-dev-api36` (3 реальных уведомления в шторке Android: `Promo rate: Promo Vault`, `Grace period: Visa Platinum`, `Upcoming bill: Internet QA`; `0` дублей при повторном нажатии; `STRATA_JOBS=29`; `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.9.0] — Restore/Import from Strata JSON `v1.0` Backup (`Web ⇄ Android`)
### Added
- **Аддитивная транзакционная RPC `public.apply_strata_backup_v1(JSONB)` (`20261229000002_backup_restore_rpc.sql`):** `SECURITY INVOKER` с сохранением RLS/MFA, `pg_advisory_xact_lock`, принудительным `user_id = auth.uid()`, FK-порядком вставки всех 10 таблиц (включая `transaction_splits`), обновлением `updated_at` для автоматического Delta Sync, безопасным переключением единственного активного `is_default` счёта и опциональным восстановлением не-привилегированных настроек профиля.
- **API & контракт (`@strata/api-contract` + `POST /api/v1/import/json`):** схемы `ImportBackupRequestSchema`, `ImportBackupResponseSchema`, `BackupConflictStrategySchema` (`skip_existing` / `prefer_newer` / `overwrite_existing`), чистый планировщик `backup-restore-planner.ts` (dry-run предпросмотр, дедупликация по `id` / `external_hash` / `savings_rules.account_id` / `recurring_payment_marks`, проверка целостности FK и суммы сплитов, опциональные висячие FK с предупреждением), обратная совместимость с бэкапами до `v1.7.0`.
- **UI Web & Android:** панель восстановления `BackupRestorePanel` внутри карточки экспорта `/settings` (строго `.json` до 10 МБ, автоматический dry-run, переключатель стратегии и профиля, бейджи по сущностям, предупреждения/ошибки, синхронизация скелета `settings/loading.tsx`), а также нативный выбор файла `OpenDocument` + диалог предпросмотра `BackupRestoreSection.kt` в Android `SettingsScreen` с автосинхронизацией Room после восстановления.

### Changed
- **Сквозное QA `v1.9.0`:** монорепозиторный гейт (`Version sync OK: v1.9.0`, `typecheck`, `lint`, Vitest `47/47` web + `api-contract` + `finance-core`, `next build`, `0 vulnerabilities`), Playwright E2E `14/14` (`v19-backup-restore.spec.ts` + `v17-splits-and-bulk.spec.ts` + регрессия), Android `ktlintCheck` + `detekt` + `testDebugUnitTest` + `lintDebug` + `assembleDebug` + подписанные ABI-split R8 APK (`10900002`/`10900003`/`10900000`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое QA на `pixel-dev-api36` против live HTTPS Vercel (`/api/v1/import/json`: `New: 6`, `Restored: 6 added, 0 updated`, `Net Worth 6,000.00 ₽`, `Net expenses 1,500.00 ₽`, DB `1/2/1/2`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

### Fixed
- **`ImportBackupRequestDto` (`BackupImportDtos.kt`):** убраны значения по умолчанию у `conflictStrategy`, `restoreProfile` и `dryRun`, чтобы все поля всегда явно сериализовались в JSON при `encodeDefaults = false`.

## [1.8.0] — Android Native Dashboard Layout
### Added
- **Нативная модель порядка секций Обзора (`DashboardLayout.kt` + `DashboardLayoutTest`):** enum `DashboardSectionId` и `DashboardLayoutOrder` (`DEFAULT`, `normalize`, `moveBy`, `toWireNames`, `decodeJson`) с полным 1:1 паритетом с контрактом `packages/api-contract` (`analytics_kpis`, `cashflow_trend`, `category_breakdown`, `accounts`, `recent_operations`).
- **Синхронизация `dashboard_layout` (`StrataApiDtos.kt`, `AuthRepository.kt` + `DashboardLayoutPatchTest`):** поле `dashboard_layout` в `ProfilePatchRequestDto` (с сохранением `explicitNulls = false` / `encodeDefaults = false`), оптимистичное сохранение в Room `cached_profile` и отправка `PATCH /api/v1/me` с отложенным доотправлением при офлайне.
- **UI редактора порядка на Обзоре Android (`OverviewLayoutEditor.kt` + EN/RU строки):** кнопка «Порядок» / «Готово» под карточкой Hero, баннер с подсказкой и кнопкой «Сбросить», пунктирная рамка в режиме редактирования, заголовки секций и кнопки вверх/вниз с плавной анимацией `LazyColumn.animateItem()`.

### Changed
- **Сквозное QA `v1.8.0`:** монорепозиторный гейт (`29s`, `Version sync OK: v1.8.0`, `typecheck`, `lint`, `test`, `build`, `0 vulnerabilities`), Android `ktlintCheck` + `detekt` + `testDebugUnitTest` + `lintDebug` + `assembleDebug` + подписанные ABI-split R8 APK (`10800002`/`10800003`/`10800000`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое QA на `pixel-dev-api36` против live HTTPS Vercel (Web → Android порядок, перемещение вверх → `PATCH /api/v1/me` в Supabase, `Reset` → `DEFAULT`, Dark+Emerald / Light+Ocean, `360dp`/`412dp`, EN/RU `Порядок`/`Готово`/`Сбросить`/`Показатели периода`, `FLAG_SECURE`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.7.0] — Receipt Multi-Category Splits & Bulk Edit (`Web ⇄ Android`)
### Added
- **Аддитивная таблица `transaction_splits` (`20261229000001_transaction_splits.sql`):** строго аддитивная миграция Supabase с `amount_minor > 0`, мягким удалением `deleted_at`, индексами `(user_id, updated_at)`, `(transaction_id) WHERE deleted_at IS NULL`, `(category_id)`, владельческим RLS и `RESTRICTIVE` политикой `transaction_splits_require_session_and_mfa`.
- **Единая математика сплитов (`@strata/finance-core` + Kotlin `:core:finance` 1:1):** `validateTransactionSplits`, распределение расходов/компенсаций по строкам сплита в `computeCategoryBreakdown` без задвоения остатков счетов, согласование остатка округления при мультивалютной конвертации (`convertTransactionsToBase`) и поддержка сплитов в `Wrapped` (`topPurchase`). Покрыто векторами `transactionSplits` в `golden-scenarios.json`.
- **API & Delta Sync (`@strata/api-contract` + Hono + Android Room v3):** CRUD-поддержка `splits` в `POST/PATCH/DELETE /api/v1/transactions`, поиск и фильтр по категориям/комментариям сплитов, массовые операции `POST /api/v1/transactions/bulk` (`update`, `delete`, `restore`), синхронизация `transaction_splits` строго после `transactions` (`SYNC_ENTITY_ORDER` + Room `MIGRATION_2_3`), а также выгрузка сплитов в JSON (`transaction_splits`) и CSV (`split_id`).
- **UI Web & Android:** редактор сплита чека в `QuickAddDialog` / `ReceiptQuickAddSheet` (`2–20` строк, автодобивка остатка, снятие сплита при редактировании), бейдж `Сплит (N)` и разбивка по категориям на Обзоре и в Операциях, режим множественного выбора с плавающей панелью массовых действий (категория, счёт, подтверждение черновиков, удаление + `Отменить`).

### Fixed
- **P1 (`OperationsScreen.kt`, поймано на живом R8 QA):** `OperationsBulkActionBar` не имел `navigationBarsPadding()`, из-за чего кнопки `Category` / `Account` / `Delete` перекрывались плавающей нижней навигацией на устройствах с 3-кнопочной панелью. Добавлен `.navigationBarsPadding().padding(bottom = 98.dp)` и увеличен нижний отступ `LazyColumn` (`248.dp`), повторно подтверждено визуально.

### Changed
- **Сквозное QA `v1.7.0`:** монорепозиторный гейт (`39s`, `0 vulnerabilities`, `Version sync OK: v1.7.0`), Vitest (`19/19` finance-core, `23/23` api-contract, `41/41` web), Playwright E2E `9/9` (`v17-splits-and-bulk.spec.ts` + регрессия), Android `ktlintCheck` + `detekt` + `testDebugUnitTest` + `lintDebug` + подписанные ABI-split R8 APK (`10700002`/`10700003`/`10700000`, `SIGNATURE_OK`, `ZERO_GMS_OK`, Room `3.json`), живое QA на `pixel-dev-api36` против live HTTPS Vercel (`2,400.00 ₽`, `Groceries 75%` / `Household 25%`, `Split (2)` чипы, `ReceiptQuickAddSheet` сплит-редактор, синхронизация правки `Apples QA_Sync` обратно в Supabase, Bulk `Delete → Undo`, `FLAG_SECURE`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.6.0] — Android Enhanced Overview (Web Hero `1A` Parity)
### Added
- **Хелперы покрытия кредитного долга (`OverviewAnalyticsMath.kt` + `OverviewAnalyticsMathTest`):** `computeCreditCoveragePercent(...)` (0–100% с защитой от нулевого долга и отрицательного буфера) и `formatShortDueDate(...)` (RU/EN краткая дата платежа).
- **Полоса кредитного покрытия `1A` в `HeroSummaryCard` (`OverviewHeroAndRows.kt`):** доступный лимит, долг / общий лимит, цветная прогресс-рейка покрытия, статус (`Без долга` / `Покрыто` / `С накопительными` / `Нехватка`) и дата платежа (с маскированием `%` под **Privacy Blur**). Нажатие открывает `Capital`.

### Changed
- **Улучшенные строки счетов и операций на Обзоре Android (`OverviewHeroAndRows.kt`):** иконки по типу счёта, звезда основной карты (`★`), бейдж эффективной ставки накопительных счетов (переход в `Capital` по тапу), а также иконки категорий, цветовая точка типа операции, название счёта и бейдж `Черновик` в списке последних операций.
- **Сквозное QA `v1.6.0`:** монорепозиторный гейт (`0 vulnerabilities`), Android checks + `ktlintCheck` + `detekt` + `OverviewAnalyticsMathTest`, подписанные ABI-split R8 APK (`10600002`/`10600003`/`10600000`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое визуальное QA на `pixel-dev-api36` (Hero `1A`: `Available 80,000.00 ₽`, `Debt 20,000.00 ₽`, `Covered w/ savings · 100%`, `Due 25 Jan`; Privacy Blur `••%`; звезда `Primary`, бейдж `16%`, иконка `Groceries` и бейдж `Draft`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.5.0] — Android Background Sync & Update Check (`WorkManager`)
### Added
- **Политика фоновой синхронизации (`BackgroundSyncPolicy.kt` + `BackgroundSyncPolicyTest`):** настраиваемый интервал (`6 ч` / `12 ч` / `24 ч`), ограничение по сети (`CONNECTED` / `UNMETERED` только по Wi-Fi), `requiresBatteryNotLow = true`, ограничение ретраев (`MAX_RETRY_ATTEMPTS = 3`) и мгновенный пропуск без бесконечных ретраев при `401`/`403` или отсутствии сессии.
- **Настройки фоновой синхронизации в `SettingsScreen.kt` (EN/RU):** переключатели «Фоновая синхронизация» и «Только по Wi-Fi», а также сегментированный выбор интервала (`6ч` / `12ч` / `24ч`), сохраняемые в DataStore (`UpdatePreferencesStore`).

### Changed
- **`DeltaSyncWorker` и `UpdateCheckWorker`:** интервал `DeltaSyncWorker` переведён с жёстких 15 минут на энергосберегающий настраиваемый цикл `6/12/24 ч` (гибкое окно 1 ч) с обязательным обновлением виджетов `Jetpack Glance` после успешного синка; `UpdateCheckWorker` переведён на суточный цикл `24 ч` (гибкое окно 2 ч) с лимитом ретраев.
- **Безопасный жизненный цикл (`AuthRepository` + `StrataApplication`):** `DeltaSyncWorker` запускается только при активной сессии и включённой настройке и гарантированно отменяется (`cancelAll`) при `signOut()`, отзыве сессии (`SessionEvent.Revoked`) или ответе `401`.
- **Сквозное QA `v1.5.0`:** монорепозиторный гейт (`0 vulnerabilities`), Android checks + `ktlintCheck` + `detekt` (чистый рефакторинг `MainViewModel.updateBackgroundSync` и `BackgroundSyncSettingsCard.kt`) + `BackgroundSyncPolicyTest`, подписанные ABI-split R8 APK (`10500002`/`10500003`/`10500000`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое QA на `pixel-dev-api36` (карточка `Background sync`, скрытие интервала при выключении, проверка `dumpsys jobscheduler` после `Sign out` — остался ровно 1 `UpdateCheckWorker` на `~22ч` с `batteryNotLow=true`, `DeltaSyncWorker` полностью отменён, `0` ошибок приложения в `logcat`, `TOTAL_LEFTOVERS 0`).

## [1.4.0] — Multi-Currency Conversion in Net Worth (`Web ⇄ Android`)
### Added
- **Единая целочисленная конвертация валют (`@strata/finance-core/src/currency.ts` + Android `CurrencyConverter.kt`):** точный расчёт через `BigInt`/`BigInteger` с округлением `roundDivJs` (`floor((2n + d) / (2d))`), масштаб `EXCHANGE_RATE_SCALE = 1_000_000`, кросс-курсы при смене базовой валюты, приоритет ручных курсов (`manualOverridesMicro`) и безопасный fallback при отсутствии курса (`missingCurrencies`).
- **REST API `GET /api/v1/exchange-rates`:** бесплатный серверный кэш (6 ч) на `open.er-api.com` с резервом `cbr-xml-daily.ru`, хранение снапшота и ручных курсов в `profiles.wrapped_settings.exchangeRates` без разрушающих миграций БД и Room.
- **Синхронный UI Web + Android:** карточка управления курсами в Настройках, автоматический пересчёт `Net Worth`, `Safe-to-Spend`, кредитных лимитов, графиков `Cashflow`/`Net Worth`, `Capital`, `Operations` и виджетов Android; бейдж отсутствующего курса и эквивалент `≈` в базовой валюте под полной защитой **Privacy Blur**.

### Fixed
- **P1 (Android `AuthRepository.kt`):** устранена утечка устаревшего локального кэша Room между разными аккаунтами при входе без явного `signOut()` — перед записью нового профиля проверяется `previous.id != cached.id` (и при `session == null` с оставшимся кэшем профиля) с полной очисткой `syncEngine.clearAllUserLocalData()`.
- **Сквозное QA `v1.4.0`:** монорепозиторный гейт (`@strata/finance-core`: `18/18`, `@strata/api-contract`: `19/19`, `@strata/web`: `40/40`, `npm audit`: `0 vulnerabilities`), Web Playwright E2E **`12/12`** (включая новый `v14-multicurrency.spec.ts` + сужение strict-mode локаторов Next.js 16 SSR в `pr85-qa-audit.spec.ts`), Android checks + `ktlintCheck` + `detekt` + JVM unit-тесты (`GoldenScenariosTest` + `NetworkClientsTest`), подписанные ABI-split R8 APK (`10400002`/`10400003`/`10400000`, `7.4–7.5 MB`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое HTTPS QA на `pixel-dev-api36` против Vercel (`Missing rate: EUR, USD` → `100,000.00 ₽`, live `Refresh rates` `Auto` для 5 валют, ручной `USD = 90` → `205,301.56 ₽` / `187,750.00 ₽`, `Capital` & `Ledger` с `≈ 87,750.00 ₽` / `≈ 17,551.56 ₽` / `≈ −2,250.00 ₽`, переключение базовой валюты `RUB → USD` → `2,281.13 $` / `2,086.11 $`, Privacy Blur `•••%`/`•••`, `LOGCAT_APP_ERRORS=0`, `TOTAL_LEFTOVERS 0`).

## [1.3.0] — Native Android Overview Charts & Analytics (`:core:finance` + `:app`)
### Added
- **Аналитическая математика графиков (`OverviewAnalyticsMath.kt` + `OverviewAnalyticsMathTest`):** чистое форматирование осей (`0`, `12,5 тыс`/`12.5k`, `1,2 млн`/`1.2M`, `5 млрд`), устойчивые границы `Cashflow` и `Net Worth` (защита от деления на ноль при 1 точке или равных значениях), `buildDonutSlices(...)` (`360°`, объединение хвоста в «Другое») и `formatSavingsRatePercent`.
- **Нативные графики и аналитика на Обзоре Android (`OverviewAnalyticsSection.kt`, чистый Compose `Canvas` на токенах `StrataTheme.colors`):**
  - Переключатель периода `Месяц | Год` с симметричными стрелками и 2×2 KPI (`Доходы`, `Чистые расходы`, `Сальдо`, `Норма сбережений`) на `BalancesEngine`.
  - Интерактивный график `Денежный поток` (парные скруглённые бары доходов/расходов + линия сальдо) и `Чистый капитал` (area-градиент + линия + точки) с выбором месяца по тапу, компактными подписями осей и пустыми состояниями.
  - Donut-диаграмма разбивки расходов по категориям + полоски прогресса бюджетов (`StrataProgressBar`, подсветка превышения лимита); тап по категории мгновенно открывает `Операции` с фильтром по этой категории и периоду (`OperationsViewModel.focusCategoryForPeriod`).
  - Полная поддержка **Privacy Blur** (размытие сумм `AmountText`, маскирование `•••%`, осей `•••` и долей `••%`) и всех 5 акцентных палитр.

### Changed
- **`:app` Настройки:** обновлено описание карточки «Автоперехват пушей и СМС» (`8 банков, СМС и свои правила · парсер и инспектор` вместо устаревшего `Сбер, Альфа-Банк, ОТП`).
- **Сквозное QA `v1.3.0`:** монорепозиторный гейт (`0 vulnerabilities`), Android checks + `ktlintCheck` + `detekt` + JVM unit-тесты (`OverviewAnalyticsMathTest`), подписанные ABI-split R8 APK (`10300002`/`10300003`/`10300000`, `7.3–7.4 MB`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое визуальное и функциональное QA на `pixel-dev-api36` (`Месяц`/`Год` KPI, `Cashflow` & `Net Worth` графики, donut-диаграмма, `Over budget` бейдж, эллипсис длинных категорий, маскирование `Privacy Blur` `•••`/`••%`, тап по `Groceries` → фильтр в `Operations`, пустой месяц `November 2026`, `0` ошибок приложения в `logcat`, `TOTAL_LEFTOVERS 0`).

## [1.2.0] — Android Expanded Bank Parser & Custom Rules (`:feature:push-capture`)
### Added
- **5 новых российских банков в `BankSource` / `BankNotificationParser`:** **Т-Банк (Тинькофф)**, **ВТБ** (включая отправитель `1000`), **Озон Банк**, **Яндекс Пэй** (включая проценты по Сейву и игнор баллов Плюса) и **Райффайзен** (включая транслитерированные SMS `RUR` / `Karta` / `Dostupno`). Итого `8` именованных банков + `GENERIC` fallback без `READ_SMS`.
- **Универсальный эвристический fallback (`looksLikeGenericBankSms`):** распознаёт банковские SMS от любых региональных банков при наличии суммы, банковского глагола и структурного признака (`*1234` / `Баланс` / `Доступно` / `СБП`), не затрагивая личную переписку.
- **Пользовательские правила парсинга (`CustomPushRule` + `CustomRuleEngine`):** сохраняемые в DataStore правила (`SUBSTRING` и `REGEX` с живой валидацией шаблонов), переопределения типа операции, банка, мерчанта и фильтра пакета, плюс карточки `CustomRulesCard` и редактор `CustomRuleEditorSheet` в `PushCaptureScreen`. Предбуферный `OtpFilter` всегда выполняется первым (невозможно обойти даже regex `.*`).
- **Покрытие тестами (`ExpandedBanksAndRulesTest`):** фикстуры по всем 5 новым банкам, `\u202F`, `ё → е`, `RUR`, эвристическому fallback, правилам `SUBSTRING`/`REGEX`, JSON roundtrip и блокировке OTP (`0` утечек).

### Changed
- **UI `:feature:push-capture`:** селектор банков в тесте парсера переведён на адаптивный `FlowRow` (без обрезаний на `360dp`/`412dp`), добавлены примеры для всех 8 банков и OTP-кода, обновлены EN/RU строки; исправлен возможный `NoSuchElementException` для `BankSource.GENERIC.defaultPackages.firstOrNull()`.
- **Сквозное QA `v1.2.0`:** монорепозиторный гейт (`0 vulnerabilities`), Android checks + `34/34` `:feature:push-capture` unit-тестов, подписанные ABI-split R8 APK (`10200002`/`10200003`/`10200000`, `7.3–7.4 MB`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое QA на `pixel-dev-api36` (парсинг `Т-Банк` и транслит `Райффайзен`, дедупликация `apush:`, блокировка OTP `0` утечек, сохранение правила `CoffeeRule → CoffeeClub` под R8, синк черновика `android_push` в живой Supabase, `0` крэшей в `logcat`, `TOTAL_LEFTOVERS 0`).

## [1.1.0] — Atomic Transaction + Debt Creation (`Web ⇄ Android`)
### Added
- **Атомарный Postgres RPC `public.create_transaction_with_debt` (`SECURITY INVOKER`):** строго аддитивная миграция `20261228000001_atomic_transaction_with_debt.sql` с сохранением всех RLS/session/MFA-политик, проверкой владения FK, идемпотентным повтором по `(debt_id, transaction_id)` и `pg_advisory_xact_lock`. При любом конфликте (напр., `external_hash`) или невалидной ссылке частичный долг не создаётся.
- **OpenAPI 3.1 / Zod контракт (`@strata/api-contract`):** добавлены `DebtTransactionTypeSchema`, `TransactionWithDebtInputSchema`, `TransactionWithDebtCreateRequestSchema` и `TransactionWithDebtResponseSchema` с контрактными тестами.
- **REST API `POST /api/v1/transactions/with-debt` (`apps/web`):** единый транзакционный endpoint с кодами `201` (создано), `200` (`idempotent_replay: true`), `400` (`VALIDATION_ERROR` / `INVALID_REFERENCE`), `403` (`FORBIDDEN`), `409` (`DUPLICATE_TRANSACTION`) + обновлённые `database.types.ts` и Vitest API-тесты.
- **Android атомарный синк (`:core:network` + `:core:data`):** добавлены `TransactionWithDebtCreateRequestDto` / `TransactionWithDebtDebtInputDto` / `TransactionWithDebtResponseDto`, метод `StrataApiClient.createTransactionWithDebt(...)`, чистый helper `partitionBatchWithAtomicDebtPairs(...)` и интеграция в `DeltaSyncEngine.pushPendingMutations()` (родительские сущности уходят раньше атомарной пары) с JVM unit-тестами `AtomicDebtSyncTest` и `NetworkClientsTest`.

### Changed
- **Web `QuickAddDialog` и `DebtFormDialog`:** создание долга вместе с операцией (`debt_given` / `debt_borrowed`) переведено с двух последовательных HTTP-запросов + ручного `DELETE`-отката на единый атомарный `POST /api/v1/transactions/with-debt` с идемпотентным ключом попытки (`atomicAttemptRef` по отпечатку формы).
- **Сквозное QA `v1.1.0`:** монорепозиторный гейт (`@strata/api-contract`: `18/18`, `@strata/web`: `39/39`, `npm audit`: `0 vulnerabilities`), Web Playwright E2E **`11/11`** (включая новый `v11-atomic-debt-tx.spec.ts` с проверкой отката `400`/`409` и `200` idempotent replay на живом Supabase RPC; также стабилизированы strict-mode локаторы Next.js 16 SSR в `core-user-journey.spec.ts` и `pr9-stories-wrapped.spec.ts`), подписанные ABI-split R8 APK (`10100002`/`10100003`/`10100000`, `7.3–7.4 MB`, `SIGNATURE_OK`, `ZERO_GMS_OK`), живое HTTPS QA на `pixel-dev-api36` (`COLD start 765 ms`, `Alex QA` `lent` `120000` + `Maria QA` `borrowed` `80000`, `source = "android"`, `0` крэшей в `logcat`, `TOTAL_LEFTOVERS 0`).

## [1.0.0] — PR 16: Web ⇄ Android Full Parity Release, UX/Code Audit & CI Hardening
### Added
- **Единый рубеж паритета `v1.0.0` (Web ⇄ REST API ⇄ Android, `versionCodeBase = 10000000`):** нативный Android-клиент (`16` модулей, без GMS/Firebase) достиг полного функционального паритета с Web PWA (`apps/web`). С `v1.0.0` все новые продуктовые фичи развиваются синхронно на обеих платформах.
- **Усиление CI/CD (`.github/workflows/ci.yml`, `release.yml`):** добавлен `concurrency` (`cancel-in-progress: true`) в `CI`, а в `Release APK` — автоматическая проверка `aapt2 dump badging` (смещения `versionCode`: `10000000` / `10000002` / `10000003`) и строгий манифест-гейт `zero-GMS` (блокировка любых упоминаний `com.google.android.gms` и `firebase`).
- **Гигиена корутин (`:core:network`):** добавлен общий helper `suspendRunCatching`, повторно пробрасывающий `CancellationException` для корректной структурной отмены; применён в `AccountSecurityRepository`, `DeltaSyncEngine`, `StoriesViewModel` и `AdminViewModel`.

### Changed
- **Полировка Настроек и навигации Android (`:app`):**
  - В строке версии отображается реальный установленный `packageInfo.longVersionCode` (напр., `10000003` на `x86_64` ABI-split) вместо базового `BuildConfig.VERSION_CODE`.
  - Безопасный порядок действий внизу Настроек: `Выйти из аккаунта` → `Удалить аккаунт навсегда` → строка версии; добавлен тонкий разделитель под закреплённой шапкой.
  - Расширен выбор базовой валюты в Настройках с 3 до 6 (`RUB`, `USD`, `EUR`, `KZT`, `TRY`, `GBP`) в паритете с Онбордингом; вся строка `Приватность и FLAG_SECURE` кликабельна целиком; QR-контейнер зафиксирован в квадрате `aspectRatio(1f)`.
  - `rememberSaveable` для `selectedTab`, `showSettings`, `showPushCapture` и `showAdmin` — смена языка больше не выкидывает из Настроек на Обзор.
  - Кнопка `Back` из `Admin Console` и `Push Capture` теперь возвращает в `Настройки`, а не на Обзор.
  - `StrataToastHost` перенесён вниз (`Alignment.BottomCenter`, `padding(bottom = 116.dp)`) над плавающим доком, чтобы не перекрывать ни верхние вкладки `Капитал` / `Планы` / `Админ-панель`, ни верхнюю кромку дока.
  - `MainViewModel.syncNow()` тихо обновляет профиль и флаги (`refreshGateQuietly()`) после успешной синхронизации.
  - Удалены устаревшие неиспользуемые строки `preview_*` из `strings.xml` (EN/RU).
- **Чистка устаревших API (`:feature:operations`):** иконки `TrendingDown` / `TrendingUp` / `Undo` переведены на `Icons.AutoMirrored.Rounded.*`; `rememberSwipeToDismissBoxState(confirmValueChange = ...)` мигрирован на современный callback `SwipeToDismissBox(..., onDismiss = ...)`.

### Fixed
- **Локализация и доступность Android:** локализованы типы счетов (`Дебетовая`, `Кредитная`, `Наличные`, `Накопительный`, `Вклад`) и статусы операций (`Подтверждено`, `Черновик`) на Обзоре; добавлены `contentDescription` на кнопки удаления инвайтов, сторис и слайдов в `AdminScreen`.
- **`StoriesViewModel`:** `isLoading` теперь корректно включён в `combine(...)` вместо чтения `.value` без реактивного триггера.
- **Web `QuickAddDialog` & `SelectTrigger` (поймано Playwright-аудитом):** исправлено обрезание бейджа `Основная` до `Осн` внутри селектора счёта (`min-w-0 max-w-full overflow-hidden` в `quick-add-dialog.tsx` и flex-обёртка `[&>span]` в `select.tsx`) — теперь сокращается только название счёта, а не бейдж.
- **Web E2E (`core-user-journey.spec.ts`):** локатор `hero-balance` уточнён до `main [data-tour="hero-balance"]` против strict-mode совпадений скрытых SSR-чанков Next.js 16 при перезагрузке.
- **Сквозное QA `v1.0.0`:** зелёные `9/9` Web Playwright E2E тестов (`public-and-auth-gates`, `core-user-journey`, `pr85-qa-audit`, `pr9-stories-wrapped`), подписанные ABI-split R8 APK (`10000002` / `10000003` / `10000000`, `7.2–7.3 MB`, `SIGNATURE_OK`, `ZERO_GMS_OK`), точный паритет `Web → Supabase → Android` (`145 500,00 ₽` / `85 500,00 ₽`), `Android → Supabase` (`300 ₽`, `source = "android"`), `FLAG_SECURE` (`25K` чёрный PNG), `0` крэшей в `logcat`, `TOTAL_LEFTOVERS 0`.

## [0.15.0] — PR 15: Android Full Settings/Security, Export, Stories, Yearly Wrapped & Mobile /admin
### Added
- **Полноценный экран настроек и безопасности (`:app`, `SettingsScreen` + `AccountSecurityViewModel`):** редактирование профиля (`display_name`, `base_currency`), выбор режима кредиток в `Safe-to-Spend` (`exclude` / `deduct_min_payment` / `deduct_full_debt`), `2FA TOTP` (генерация QR-кода через `ZXing 3.5.3` на `SURFACE_QR`, копируемый Base32-секрет, автопроверяемый 6-значный `OtpCodeInput`, отключение 2FA), безопасная смена email/пароля, список активных сессий с бейджем `Current` и отзывом текущей/других, выгрузка **JSON v1.0** и **CSV (UTF-8 BOM)** через `FileProvider` + `ACTION_SEND`, проверка обновлений и опасная зона удаления аккаунта.
- **`:feature:stories-wrapped` (15-й модуль Android):** лента кружков `StoriesStripRow` (над `HeroSummaryCard` с градиентными кольцами), полноэкранный плеер `StoryPlayerOverlay` (`9:16`, 6-секундный прогресс, тап-зоны, свайп вниз, `Coil 3.1.0`, безопасный CTA-роутинг), сезонный **`Yearly Wrapped`** (`9` слайдов, выбор года, inline-редактор коэффициентов без сброса слайда) и генератор постеров **`1080×1920` PNG** с **необратимым пиксельным Privacy Blur** (`12×` downscale/upscale).
- **`:feature:admin` (16-й модуль Android):** стелс-консоль (карточка в Настройках скрыта на 100% для `role != "admin"`, fail-closed проверка `role == "admin"` + `aal2`), 4 вкладки: агрегированная телеметрия (`Stats`), инвайт-коды (`Invites`), флаги фич (`Flags`) и CMS сторис (`Stories` с загрузкой обложек в `stories-media` через `PickVisualMedia`).
- **Сетевые расширения (`:core:network` / `:core:data`):** `Pr15ApiDtos.kt`, разделение расширений на `StrataApiUserExtensions.kt` и `StrataApiAdminExtensions.kt`, `AccountSecurityRepository`, `refreshGateQuietly()`, `cachedFeatureFlags` и unit-тесты `WrappedFeatureLogicTest`.

### Fixed
- **`P0` (живое QA `pixel-dev-api36`, подписанный R8 `app-x86_64-release.apk`, `v0.15.0` / `1500003`, cold start `245–529 ms`):** в `GoTrueEnrollFactorRequest` параметр `factorType = "totp"` отбрасывался при `encodeDefaults = false`, из-за чего Supabase возвращал `factor_type needs to be totp, phone, or webauthn`. Сделал `factorType` обязательным параметром без default-значения, добавил регрессионный тест в `NetworkClientsTest`, пересобрал подписанные R8 APK и подтвердил сквозной поток **ZXing QR → RFC 6238 → `OtpCodeInput` → `aal2` / `Enabled`**.
- **Полное QA `v0.15.0`:** подтверждён стелс-режим для `role = 'user'`, fail-closed `aal2` гейт на `Admin Console`, живая телеметрия, read-only просмотр флагов, создание `QA15TEST` инвайта и `qa15-test-story` сторис, 9 слайдов `Yearly Wrapped 2026` + сохранение индекса слайда + share-интенты, `JSON v1.0` / `CSV (BOM)` экспорт, `FLAG_SECURE` (`23K` чёрный PNG), `RU`/`EN`, `Dark`/`Light` и `0` крэшей/R8-ошибок в `logcat` (эфемерный аккаунт очищен, `TOTAL_LEFTOVERS 0`).

## [0.14.0] — PR 14: Android Push/SMS Auto-Capture, Quick Add Overlay, Tile, Shortcuts & Glance Widgets
### Added
- **`:feature:push-capture` (13-й модуль Android):** локальный on-device парсер банковских пушей и СМС в шторке для **Сбер**, **Альфа-Банк** и **ОТП Банк** (без `READ_SMS`, 0 байт наружу до синка), строгий предбуферный `OtpFilter` (не сохраняет OTP-коды даже в локальный журнал), дедупликация `external_hash = "apush:" + sha256(...|2min)` против дублей пуш+СМС, подбор счёта (`last4 → bank → default`) и категории по истории, интерактивный пуш Strata (`[✓ Подтвердить]` / `[✎ Изменить]` с учётом Privacy Blur), `PushInspectorBuffer` на 30 записей с 1-тап добавлением пакета, 2-шаговый мастер `Restricted Settings` (Android 13–16), живой тестер парсера и `26` unit-тестов (`BankNotificationParserTest`, `AccountCategoryMatcherTest`, `PushInspectorBufferTest`).
- **`:feature:widgets` (14-й модуль Android):** 2 виджета **Jetpack Glance `1.2.0`** (`StrataCompactWidget` `4×1` и `StrataDashboardWidget` `4×2`) на токенах `StrataTokens` (`ColorProvider` Light/Dark + 5 акцентов), с отображением `Net Worth`, `Safe-to-Spend`, полосы кредитки, бейджа черновиков (`OPEN_DRAFTS` → Лента → `Черновики`), тумблером Privacy Blur прямо в виджете и кнопками `− Расход` / `+ Доход` / `⇄ Перевод`.
- **Мгновенный ввод и системные интеграции (`:app`):** полупрозрачный `QuickAddOverlayActivity` (запуск `59–136 ms`, пресеты + редактирование черновиков, уважает `AppLock` и `FLAG_SECURE`), `QuickAddTileService` (плитка в шторке Android 10–16 с API 34+ `PendingIntent`) и 3 статических `App Shortcuts` (`quick_expense`, `quick_income`, `quick_transfer`).
- **Синк-хуки и чистка:** `WidgetRefreshTrigger` после локальных мутаций, синка и смены Privacy Blur/акцента, атомарный `createPushDraftOffline` (`source = "android_push"`), `getByExternalHash` (без фильтра `deleted_at`) и устранены 3 deprecation-предупреждения `AutoMirrored` икон в `:feature:capital` и `:feature:plans`.

### Fixed
- **Парсер (`BankNotificationParser` / `AccountCategoryMatcher`):** добавлена поддержка сумм без точки после `р` (`640,50р`) и узкого неразрывного пробела `\u202F` перед `₽`, нормализация `ё → е` для дедупликации и матчинга (`Пятёрочка`), Unicode-границы слов для кириллицы, а также очистка висячих `·` и предлогов (`на`/`в`/`с`) в описании кэшбэка Альфы.
- **Живое QA на подписанном R8 `app-x86_64-release.apk` (`v0.14.0`, `1400003`, cold start `475 ms`):**
  - **`P1` (`ReceiptQuickAddSheet`):** заменён `Modifier.width(IntrinsicSize.Min)` на точный расчёт через `rememberTextMeasurer()` — исправлено обрезание `640.5` до `6` при редактировании операций.
  - **`P1` (`QuickAddOverlayActivity`):** ожидание первой эмиссии `accounts` из Room перед показом `ReceiptQuickAddSheet` — теперь корректно автовыбираются `★ Sber Main` → `Alfa Daily` и не включается `Save as draft` для новых пресетов.
  - **`P2` (`MainShellScreen` / `PushCaptureScreen`):** экран автоперехвата теперь заменяет `ShellTopBar` и док (нет утечки в accessibility-дерево), поддерживает `BackHandler` и `navigationBarsPadding()`.
  - Проверены OTP-фильтр (`0/30`), дедупликация, интерактивный пуш, `OPEN_DRAFTS`, `Dark`/`Light`, `FLAG_SECURE`, 3 ярлыка, 2 виджет-провайдера, 1:1 синк `android_push` + `apush:` в Supabase и `0` крэшей в `logcat`.

## [0.13.0] — PR 13: Android Capital & Plans (Savings/Promo Radar, Recurring, Goals NPER, 2-Way FIFO Debts)
### Added
- **`:feature:capital` (11-й модуль Android):** счета (5 типов, Unified Portfolio Allocation, порядок `sort_order`, основная карта `is_default` со звездой `Star`, кредитные метаданные, архив/soft-delete), категории и месячные бюджеты (`CategoryIconPickerSheet`, прогресс-бары по `BalancesEngine.computeCategoryBreakdown`), правила доходности и Промо-радар (`7/14/30` дней, автоначисление, ручной запуск `POST /api/v1/savings-rules/accrue` с мгновенным pull дельты и 1-тап «Зачислить проценты»).
- **`:feature:plans` (12-й модуль Android):** 4 вкладки в паритете с Web `/plans` (`Копилки` / `Платежи` / `Цели` / `Долги`): регулярные платежи (`RecurringEngine`, 4 цикла, частичные оплаты, отметки и 1-тап «Оплатить»), виртуальные конверты целей (`GoalsEngine`, NPER-прогноз, распределение по счетам хранения, `goal_transfers`, архив) и 2-сторонний реестр долгов (`DebtsEngine` FIFO, дедлайны/просрочки, «Оформить как долг», ручное закрытие/переоткрытие).
- **Общие компоненты и синк-паритет:** `QuickAddPreset` в `:core:model` и `ReceiptQuickAddSheet`, `CategoryIcons.kt` + `StrataDatePickerDialog` + `StrataProgressBar` + `StrataBadge` в `:core:designsystem`, полные 9 sync-payload DTO в `SyncPayloads.kt` (включая кредитные поля PR 8.5 и явные `null`), разделённые `CapitalRepository` и `PlansRepository` с воскрешением soft-deleted строк по уникальным индексам `UNIQUE(account_id)` и `UNIQUE(recurring_payment_id, period_key)` и эксклюзивностью `is_default`.
- **Unit-тесты:** `CapitalPlansSyncPayloadTest`, расширенный `DeltaSyncOrderTest` (все 9 сущностей в FK-порядке), `CapitalLogicTest`, `PlansLogicTest` и пресет-тест в `QuickAddFormLogicTest`.

### Fixed
- **QA (Android `pixel-dev-api36`, debug & signed R8 release `1300003`, cold start `529 ms`):** смещён `StrataToastHost` ниже `ShellTopBar` (`padding(top = 56.dp)`), чтобы тост не перекрывал кнопку синхронизации; выровнены действия в `FlowRow` на карточках платежей и долгов (`itemVerticalAlignment = Alignment.CenterVertically`); сокращена подпись `cap_portfolio_debt` до `Кредитки` / `Credit` против обрезания в Unified Portfolio Allocation. Проверен полный офлайн → онлайн синк 1:1 по всем 9 таблицам Supabase (`0` крэшей в `logcat`).

## [0.12.0] — PR 12: Android Operations Ledger, Search/Filters & Full Quick Add
### Added
- **`:feature:operations` (10-й модуль Android):** нативная офлайн-лента операций (`OperationsScreen`, `OperationsViewModel`, `OperationsFilterEngine`, `TransactionTypeMeta`) строго на `StrataTheme.colors`, `tabular-nums`, `AmountText` (Privacy Blur) и полных RU/EN ресурсах.
- **Экран «Операции» (Variant A):** переключатель периода (`Месяц / Год / Всё время`), KPI-полоса на `BalancesEngine.computePeriodSummary` / `computeAllTimePeriodSummary` с полосой Cashflow Ratio без обрезаний, поиск по комментарию/сумме (с поддержкой `.`/`,` и пробелов)/категории/счёту/типу, быстрые чипы (`Все`, `Расходы`, `Доходы`, `Переводы`, `Черновики`), раскрываемая панель расширенных фильтров, группировка по датам с дневным сальдо, 1-тап подтверждение черновиков (`draft → confirmed`), редактирование по тапу и `swipe-to-delete` с отменой (`Undo`).
- **Полный `ReceiptQuickAddSheet` (паритет с Web PR 6.7):** все 11 типов операций (3 базовых + раскрываемые 8 расширенных), мягкое фоновое тонирование по типу, встроенный калькулятор выражений (`AmountCalculator`) с панелью операторов (`+ − × ÷ ( ) =`), умный дефолтный счёт (`AccountSelection.pickDefaultAccount` с бейджем `Star`), переводы со 180° `Swap`, категории с иконками, быстрые чипы `Сегодня`/`Вчера` + `DatePicker`/`TimePicker`, опциональный конверт цели, фильтр долгов по направлению + атомарное создание долга («Добавить в список долгов») и переключатель черновика.
- **Полный офлайн CRUD и LWW-защита в `:core:data` & `:core:finance`:** `BalancesEngine.computeAllTimePeriodSummary`, `StrataToastHost` с кнопкой `Undo` и 6-секундным таймером, `TransactionDraftInput`, `createTransactionFullOffline`, `updateTransactionOffline`, `confirmDraftTransactionOffline`, `softDeleteTransactionOffline`, `restoreSoftDeletedTransactionOffline`, `syncPayloadJson` (явные `null` для очищенных FK), сохранение `external_hash`, `SyncDebtPayload` и монотонный `nextMonotonicUpdatedAt` против LWW-рассинхрона часов.
- **Unit-тесты:** `BalancesEnginePeriodTest`, `TransactionSyncPayloadTest`, `OperationsFilterEngineTest`, `QuickAddFormLogicTest`.

### Changed
- **`MainShellScreen`:** переведён на не-вложенную прокрутку (`Column` + `Box(weight(1f))`), подключены `OperationsScreen`, `ReceiptQuickAddSheet`, `QuickCreateAccountDialog`, блок последних операций на Обзоре и тост с `Undo`.

### Fixed
- **Fail-closed MFA hardening (Android):** `NetworkModule.provideJson` получил `coerceInputValues = true`, `GoTrueUserDto.factors` стал nullable, `SupabaseGoTrueClient.signInWithPasswordDetailed` проверяет подтверждённые факторы прямо из ответа `/token`, `AuthRepository.signIn` сбрасывает сессию при ошибке `/api/v1/me` вместо входа в обход проверки, а `AuthFlashOverlay` не срабатывает на `AuthScreen` перед переходом на `MfaVerifyScreen`. Проверено вживую на `pixel-dev-api36` с реальным подтверждённым TOTP-фактором (и на debug, и на подписанном R8 release APK).
- **`LiquidPillBottomBar` читаемость (`P2`):** повышен уровень непрозрачности плавающего дока (`bgSurface.copy(alpha = 0.98f)` + мягкая тень в Light-теме), чтобы прокручиваемые карточки не просвечивали.
- **`StrataToastHost` Undo & `SwipeToDismissBox` (`P2`):** увеличен таймер тоста с действием до `6 с`, увеличена тач-зона кнопки `Undo`, добавлен `LaunchedEffect(tx.id)` сброс `SwipeToDismissBox` при восстановлении записи.
- **Склонение черновиков (`P3`):** добавлены корректные `plurals` для EN (`1 draft` / `2 drafts`) и RU (`1 черновик` / `2 черновика` / `5 черновиков`).
- **Визуальная полировка `ReceiptQuickAddSheet` и системных баров (`P3`):** drag-handle перенесён внутрь верхнего градиента (`dragHandle = null`) для бесшовного фона, поле суммы переведено на `width(IntrinsicSize.Min).widthIn(min = 48.dp, max = 240.dp)`, а `MainActivity` синхронизирует иконки статус- и нав-бара с текущей темой через `WindowCompat.getInsetsController`.

## [0.11.0] — PR 11: Android Finance Core, Auth/MFA/Invite/Onboarding, Offline Room Sync & App Lock
### Added
- **`:core:finance` 1:1 pure-Kotlin порт `@strata/finance-core`:** `AmountCalculator`, `BalancesEngine`, `SavingsEngine`, `RecurringEngine`, `GoalsEngine`, `DebtsEngine`, `WrappedEngine` и `AccountSelection` с 100% паритетом до 1 копейки на `packages/finance-core/test-vectors/golden-scenarios.json`.
- **Expressive Neobank дизайн-система (`:core:designsystem`):** `AuroraCurtains`, `AuthFlashOverlay`, `LiquidPillBottomBar`, `OtpCodeInput` (`Dot → Digit` с автопроверкой и shake при ошибке), `StrataToastHost`, `StrataSkeletonBox`/`StrataSkeletonCard`, `StrataTextField`/`StrataPrimaryButton`/`StrataSecondaryButton`/`StrataSegmentedPill`/`AccentSwatchRow` и `MoneyFormatter`.
- **Offline-first Room v2 + Delta Sync (`:core:database` & `:core:data`):** схема из 13 таблиц (9 синхронизируемых финансовых сущностей + `pending_mutations` outbox + `cached_profile` + `cached_feature_flags` + `app_meta`) с явной миграцией `MIGRATION_1_2` (проверено обновлением `v0.10.0 → v0.11.0` на AVD без потерь и крэшей), `DeltaSyncEngine` (FK-порядок отправки, многостраничный pull с защитой outbox, суточное автоначисление) и фоновый `DeltaSyncWorker` (`WorkManager`).
- **`:core:security`:** шифрование сессии Supabase в `AndroidKeyStore` (`AES-256-GCM`), декодер JWT claims, `PinHashManager` (`PBKDF2-HMAC-SHA256`), `AppLockManager` (биометрия + 4-значный PIN, таймауты `0s`/`30s`/`60s`, блокировка при уходе в фон и lockout после 5 ошибок).
- **`:core:network`:** `SupabaseGoTrueClient` (вход, регистрация, refresh, локальный signout, сброс пароля, MFA TOTP challenge/verify), `AuthSessionCoordinator` и типизированный `StrataApiClient` с автоповтором при истечении токена.
- **Модуль `:feature:auth` и обновлённый `:app` (`9` модулей):** `AuthScreen` (вход/регистрация/сброс, темы, RU/EN, 7 тапов для `Custom Server URL`, проверка обновлений), `MfaVerifyScreen`, `InviteGateScreen`, 3-шаговый `OnboardingScreen` (математические выражения баланса, валюта, 5 акцентов, Privacy Blur), `AppLockScreen`, а также `MainShellScreen` с `LiquidPillBottomBar`, живым `HeroSummaryCard` (`Net Worth`, `Safe-to-Spend`, бейдж очереди синхронизации), офлайн-добавлением через `+` и `SettingsDialog`.

### Changed
- **Zero-warning CI & Release workflows:** в `.github/workflows/ci.yml` и `.github/workflows/release.yml` обновлены `actions/checkout@v7`, `actions/setup-node@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6` (удалён невалидный параметр `build-root-directory`) и заменена публикация релиза на нативный `gh release create`.
- Устранён deprecation `@param:ApplicationContext` (KT-73255) в `:core:data` и `Icons.Rounded.Logout` → `Icons.AutoMirrored.Rounded.Logout` в `SettingsOverlay.kt`.

### Fixed
- **Контрастность `HeroSummaryCard` в светлой теме (`P1`):** текст и суммы (`Net Worth`, `Safe-to-Spend`, `Credit debt`) переведены на белый цвет поверх насыщенных градиентов всех 5 акцентов, а бейдж синхронизации — на контрастную полупрозрачную тёмную пилюлю.
- **Изоляция `AppLockScreen` в дереве accessibility (`P2`):** при заблокированном приложении `MainActivity` полностью исключает `MainShellScreen` из композиции, предотвращая утечку сумм и названий счетов через accessibility API.

## [0.10.0] — PR 10.0: Native Android Foundation, Sync Hardening, Updater & Release Pipeline
### Added
- **Многомодульный нативный Android-клиент (`apps/android`, без GMS/Firebase/Play Services):** 8 модулей (`:app`, `:core:model`, `:core:finance`, `:core:designsystem`, `:core:database`, `:core:network`, `:core:security`, `:core:data`) на стеке Gradle `9.1.0` / AGP `9.0.1` / Kotlin `2.3.20` / KSP `2.3.6` / Hilt `2.59.2` / Room `2.8.4` / Compose BOM `2026.03.01` / Ktor `3.1.3` / WorkManager (`minSdk = 29`, `targetSdk = 36`, `JDK 21` toolchain).
- **Стартовый экран-каркас `StrataBootstrapScreen`:** Expressive Neobank с авророй и матовым стеклом (`FrostedGlassCard`), превью `AmountText` (`tabular-nums` + Privacy Blur + `FLAG_SECURE`), переключатели темы (`System`/`Light`/`Dark`), всех 5 акцентов (`emerald`/`ocean`/`amethyst`/`sunset`/`graphite`), языка (`RU`/`EN` через Per-App Locales), скрытый диалог `Custom Server URL` (7 тапов по бейджу версии) и карточка проверки обновлений.
- **Автообновление через GitHub Releases:** `GitHubReleasesApi`, `SemVerParser`, `AbiAssetSelector` (автоподбор `arm64-v8a` / `x86_64` / `universal` + `SHA256SUMS.txt`), `AppUpdateRepository` (прогресс загрузки через `channelFlow`, потоковая проверка `SHA-256` перед установкой), `UpdateCheckWorker` (фоновая проверка каждые 12 ч с `POST_NOTIFICATIONS` на Android 13+) и установка через `FileProvider`.
- **Единое версионирование SemVer (`npm run version:sync`):** скрипт `scripts/version-sync.mjs` синхронизирует версию из корневого `package.json` в `apps/web/package.json` и `apps/android/version.properties` (`VERSION_CODE_BASE = MAJOR*10_000_000 + MINOR*100_000 + PATCH*1_000`, ABI-офсеты `0`/`2`/`3`), добавлено правило **Web ⇄ Android Lockstep** в `AGENTS.md` (правило №13).
- **Релизный пайплайн и CI:** `.github/workflows/release.yml` (по тегу `v*.*.*` проверяет паритет версий, гоняет `ktlintCheck`, `detekt`, `testDebugUnitTest`, `lintDebug`, собирает подписанные ABI-split APK с проверкой `apksigner` и публикует `strata-vX.Y.Z-{arm64-v8a,x86_64,universal}.apk` + `SHA256SUMS.txt` в GitHub Releases) и параллельная джоба `android-verify` в `.github/workflows/ci.yml`.
- **Полный генератор `StrataTokens.kt`:** `packages/design-tokens/scripts/build-tokens.mjs` теперь генерирует полные `Light`/`Dark` семантические палитры, 5 акцентов (аврора, `heroGradientStops`, `frostedBg`/`frostedBorder`) и радиусы `dp` в ktlint/detekt-чистом формате, автоматически синхронизируя их в `apps/android/core/designsystem`.
- **Локальный AOSP AVD (`pixel-dev-api36`):** создан переиспользуемый лёгкий эмулятор Android 16 (API 36, `x86_64`, `4 GiB` RAM, `4` CPU, `4 GiB` раздел данных, без снапшот-раздувания) и проведена полная визуальная и функциональная QA-приёмка (`Dark`/`Light`, `Emerald`/`Sunset`, `RU`/`EN`, `FLAG_SECURE`, проверка обновлений, `Custom Server URL`, ноль крэшей в `logcat`).

### Changed
- **Sync Hardening (`@strata/api-contract` & `apps/web`):** в `AccountUpsertPayloadSchema` и `SavingsRuleUpsertPayloadSchema` добавлены backward-compatible поля PR 8.5 (`is_default`, `credit_payment_due_day`, `credit_grace_end_date`, `credit_min_payment_minor`, `auto_accrual`, `payout_day`, `auto_accrual_mode`, `payout_account_id`, `last_accrued_period`), в `GET /api/v1/sync` — детерминированная сортировка `(updated_at ASC, id ASC)`, безопасная обработка совпадения timestamp при пагинации и курсор `next_since`, а в `POST /api/v1/sync/push` — эксклюзивность `accounts.is_default` при `upsert` / архивации / `delete`.
- **Stories Strip:** карточка `Итоги года` (`Yearly Wrapped`) на `/` переведена из прямоугольной карточки в круглый аватар (`64×64`, градиентное кольцо, иконка `Award` и бейдж года/превью) в едином стиле с остальными сторис; синхронизирован `apps/web/src/app/(app)/loading.tsx`.

### Fixed
- **QA (Android `pixel-dev-api36`):** устранены артефакты внутренней тени у полупрозрачного `FrostedGlassCard` в светлой теме (`shadowElevation = 0.dp`), улучшен контраст галочки выбранного акцента (`Color.White`), стилизовано выключенное состояние `Switch` токенами Strata и заменены сырые исключения Ktor при `403`/`404`/офлайне на лаконичные пользовательские сообщения.

---

## [0.9.1] — PR 9.1: Fullscreen Stories-Style Wrapped & Zero-Vulnerability Dependencies
### Changed
- **Yearly Wrapped (`/wrapped`) переработан в полноэкранный 9:16 Stories-плеер (в духе Instagram/Telegram/Spotify):** затемнённый fullscreen-оверлей скрывает верхний навбар и нижний док, вертикальная карточка `9:16` с уникальным aurora-градиентом для каждого слайда, анимированными сегментами прогресса (`7 с`, пауза на финальном Share-слайде / при удержании / открытой модалке / `prefers-reduced-motion`), тап-зонами (`25%` назад / `75%` вперёд), свайпами (горизонтальный — смена слайда, вниз — закрыть на `/`), клавиатурой (`←`, `→`, `Space`, `Escape`), боковыми стрелками на десктопе, плавающим пилом выбора года поверх оверлея (`z-[130]`) и синхронизированным `loading.tsx`-скелетоном.
- **Обновление зависимостей (`npm audit`: `0 vulnerabilities`):** пропатчены `hono`, `cross-spawn`, `minimatch`, а `vitest` обновлён с `^3.1.1` до `^5.1.2` (`70/70` юнит-тестов проходят).

### Fixed
- **QA:** нажатие `Escape` при открытом выпадающем списке года внутри `/wrapped` теперь закрывает только список, не закрывая сам плеер (добавлены проверки `e.defaultPrevented`, `dialog[open]` и `[role='listbox']`).
- **E2E:** `apps/web/e2e/pr9-stories-wrapped.spec.ts` теперь динамически читает актуальный статус флага `wrapped_2026` (без изменения прод-флагов).

---

## [0.9.0] — PR 9: Stories Engine, Yearly Wrapped & Smart Default Account
### Added
- **Умный выбор счёта по умолчанию (Quick Add и формы планов):** единый хелпер `account-selection.ts` (приоритет: `is_default` → `debit` → `cash` → `credit`/`savings`/`deposit` по `sort_order ASC, created_at ASC`), мгновенная синхронизация `QuickAddProvider` / `CapitalClient` без перезагрузки страницы, строгая сортировка селекторов и иконка/бейдж основной карты (`Star`) в `QuickAddDialog`, `DebtFormDialog` и `RecurringPaymentFormDialog`.
- **Supabase Storage (`stories-media`):** strictly additive миграция `20261227000002_pr9_stories_storage.sql` с публичным бакетом `stories-media` (`5 МБ`, `jpeg/png/webp/avif`) и RLS-политиками записи строго для администраторов (с проверкой активной сессии и MFA).
- **Stories Engine (API, лента и админ-редактор):** OpenAPI 3.1 контракты (`stories.ts`), роуты `GET /api/v1/stories`, `POST /api/v1/stories/{id}/view` и `/api/v1/admin/stories*` (включая загрузку изображений с проверкой magic-bytes и нулевой доступ админа к `story_views`). На `/` добавлена компактная лента сторис с градиентным кольцом непросмотренных и полноэкранным плеером (`StoryPlayerModal`: прогресс-бары, пауза, тапы/свайпы/клавиатура, безопасные CTA, `keepalive`-отметка просмотра). В `/admin` добавлен редактор сторис/слайдов и планировщик окон показа `starts_at`/`ends_at` для Feature Flags.
- **Сезонный Yearly Wrapped (`/wrapped`):** эндпоинт `GET /api/v1/wrapped?year=YYYY` на базе `computeYearlyWrapped()` из `@strata/finance-core` с флагом `wrapped_2026` и `admin_preview`, 9 интерактивных слайдов, выбор доступных лет, редактирование коэффициентов (кофе/шаурма/подписка/рабочие часы) прямо из `/wrapped` и в `/settings`, а также клиентская генерация `1080×1920` PNG share-карточки через HTML5 Canvas с необратимым пиксельным **Privacy Blur** и Web Share API / скачиванием.
- **Скелетоны, i18n и тесты:** обновлены RU/EN словари и `loading.tsx` скелетоны (`/`, `/admin`, `/settings`, `/wrapped`), добавлены юнит-тесты (`account-selection`, `feature-flags`, `pr9-contract`, `pr9-api`) и E2E-набор `apps/web/e2e/pr9-stories-wrapped.spec.ts`.

### Fixed
- **P1 (QA):** устранён блок выхода из аккаунта по CSP `form-action 'self'` на `POST /auth/signout` (редирект `303` теперь строится с фактическим `host`/`x-forwarded-host` и `proto` запроса).
- **P2/P3 (QA):** сохранение коэффициентов Wrapped больше не сбрасывает пользователя обратно на 1-й слайд (обновление данных происходит на текущем слайде); добавлен `keepalive: true` на `POST /api/v1/stories/{id}/view` и корректная обработка Hono `HTTPException` (`4xx` вместо `500`); исправлен перенос длинных заголовков слайдов в `/admin` на `412px`, перенос иконки удаления сторис на `1280px`, обрезание подзаголовка в `/wrapped` на мобильных и контраст невыбранных кнопок темы/акцента в светлой теме.

---

## [0.8.5] — PR 8.5: Real-World QA Audit, Bug-Fix & UX Polish
### Added
- **Порядок счетов и основная карта:** additive-миграция `20261227000001_pr85_accounts_savings_credit.sql` (`accounts.is_default` с частичным уникальным индексом `uq_accounts_user_default_active`, `credit_payment_due_day`, `credit_grace_end_date`, `credit_min_payment_minor`), эндпоинт `POST /api/v1/accounts/reorder`, режим сортировки (стрелки + drag-and-drop) и выбор основной карты на `/capital`, бейдж/звезда на `/` и автовыбор основной карты в `QuickAddDialog`, `DebtFormDialog` и `RecurringPaymentFormDialog`.
- **Автоначисление процентов по вкладам и накопительным счетам:** поля `auto_accrual`, `payout_day`, `auto_accrual_mode` (`draft` | `confirmed`), `payout_account_id`, `last_accrued_period` в `savings_rules`, расчёт по реальной дневной истории баланса (`daily_balance` / `min_balance`, високосные годы, клэмпинг дня выплаты) в `@strata/finance-core`, идемпотентный `POST /api/v1/savings-rules/accrue` с защитой от дублей через `external_hash` и ретро-спам гвардом, фоновая проверка раз в день и ручная кнопка «Проверить начисления».
- **3-режимный `Safe-to-Spend` и кредитные карты:** выбор стратегии в `/settings` (`exclude_credit` по умолчанию / `deduct_min_payment` / `deduct_full_debt`, при этом `Net Worth` всегда учитывает полный долг по КК) + `computeCreditCardSummary` в Hero-блоке кредитки (покрытие ликвидными/сбережениями/нехватка и ближайшая дата платежа/грейса).
- **Долги из Quick Add и старые несвязанные операции:** переключатель «Добавить в список долгов» для `debt_given` / `debt_borrowed` в `QuickAddDialog` (с автоматическим откатом долга при ошибке создания транзакции), автоподхват ранее внесённых несвязанных долговых операций в `computeDebtsLedger` с бейджем «Из операции» и кнопкой «Оформить как долг».
- **Автотесты и QA:** расширены Golden-тесты (`17/17`), контрактные (`12/12`), API-тесты (`23/23`) и добавлен E2E-набор `apps/web/e2e/pr85-qa-audit.spec.ts` (`360px`/`412px`/`768px`/`1280px`, RLS-изоляция, 5 акцентов, Privacy Blur, zero console/page/network errors) + проведён живой exploratory QA-прогон browser-сабагентом.

### Fixed
- **Устаревшее состояние UI после добавления операций:** выставлен `staleTimes.dynamic = 0`, добавлен `Cache-Control: no-store` на все `/api/v1/*`, создан `apiFetch` + эффект-фри хук `useSyncedState`, единый `notifyMutated()` и `/plans` добавлен в `TransitionLink`. Исправлен критический баг в `CapitalClient.refreshData()`, запрашивавшем только текущий месяц и ломавшем многомесячные балансы счетов до перезагрузки страницы.
- **P2 (QA):** `PeriodKeySchema` теперь отклоняет невалидные месяцы (`00` / `13`); исправлено перекрытие тултипа графика `Динамика по месяцам` нижним доком (`zIndex: 50`) и контраст метки `Сальдо`; устранена ошибка гидратации React `#418` на `/login` и `/settings` переводом `ThemeProvider` на `useSyncExternalStore` (детерминированный SSR-снапшот + отсутствие FOUC).
- **P3 (QA):** исправлено русское склонение в полосе Промо-радара (`1 ставка требует внимания`), убран дублирующийся комментарий на карточках долгов при `comment === counterparty`, добавлена синхронизация `?tab=` в URL на `/plans`, сокращена подпись `exclude_credit` для `360px`/`412px` без обрезания и закреплён футер `QuickAddDialog` (`sticky bottom-0`).

---

## [0.8.0] — PR 8: Virtual Goal Envelopes (NPER) & 2-Way FIFO Debts
### Added
- **Finance Core (`@strata/finance-core`):**
  - Добавлен `computeGoalsPortfolioSummary` с приоритизацией (`high → medium → low`), подсчётом общих накоплений/остатков/плана и распределением балансов по счетам хранения (`storageAllocation`).
  - В `GoalEnvelopeResult` добавлено поле `effectiveRate`.
  - Расширен `computeDebtsLedger` опциональным параметром `asOfDate`: добавлены `dueDate`, `comment`, `repaidTotalMinor`, `progress`, `daysUntilDue`, `isOverdue`, `repaymentTransactionIds`, а также счётчики `overdueCount` и `dueSoonCount`.
- **API Contract & REST API (`/api/v1`):**
  - Созданы OpenAPI 3.1 схемы (`packages/api-contract/src/goals.ts`, `debts.ts`) и роуты `/api/v1/goals`, `/api/v1/goal-transfers`, `/api/v1/debts` с проверкой владения счетами/целями (`400 INVALID_REFERENCE`), защитой инварианта `manual_repaid_minor <= amount_minor` и soft-delete.
  - В `GET /api/v1/transactions` добавлены фильтры `goal_id` и `debt_id`.
- **Web UI (`/plans`, Quick Add, Overview):**
  - В `/plans` добавлены вкладки **«Цели»** и **«Долги»** (адаптивная сетка `2×2` на мобильных), форма цели с живым NPER-предпросмотром, диалог виртуальных переводов между конвертами без движения реальных счетов, учёт долгов с фильтрами (`Все` / `Мне должны` / `Я должен`), 1-клик «Записать возврат» в Quick Add и опциональное создание операции при заведении долга.
  - В Quick Add добавлены пресеты `accountToId` / `goalId` / `debtId`, фильтрация долгов по направлению операции и живая синхронизация справочников.
  - На `/` Overview добавлена условная полоса уведомления о просроченных долгах.
- **Документация:** обновлён `README.md` с бейджами и дорожной картой, создан `CHANGELOG.md`, обновлены `AGENTS.md`, `docs/API_CONTRACT.md`, `docs/DOMAIN_MATH.md` и `docs/STATUS.md`.

### Fixed
- Детерминированная сортировка несвязанных возвратов в `computeDebtsLedger` (Pass 2 FIFO) по `occurredAt ASC`, исключающая зависимость от порядка сортировки транзакций в SQL-запросах.

---

## [0.7.1] — PR 7.1: Plans, Quick Add & Capital Polish
### Fixed
- Исправлено переполнение и перенос валюты `(RUB)` внутри `SelectTrigger`; расширены селекторы в Quick Add.
- Частичные оплаты регулярных платежей (`paidAmountMinor < amount_minor`) сохраняют статус частичной оплаты и резервируют в `Safe-to-Spend` только остаток до 100% покрытия.
- Для «Начислить проценты» добавлена автоподстановка `monthlyInterestMinor` и пассивной категории дохода.
- Реестр иконок категорий расширен до 36 иконок со smart-выводом для существующих категорий и быстрым `CategoryIconPicker` в `/capital`.
- Сетки и карточки `/plans` адаптированы под `360px` без горизонтального скролла.

---

## [0.7.0] — PR 7: Savings Rules, Promo Radar & Recurring Payments
### Added
- Реализованы правила доходности вкладов/счетов (`/api/v1/savings-rules` с воскрешением soft-deleted правил на `UNIQUE(account_id)`), Промо-радар с настраиваемым окном предупреждения (`7 / 14 / 30` дней) и регулярные платежи (`/api/v1/recurring-payments` + идемпотентные отметки по периодам `YYYY-MM`).
- Открыт раздел `/plans` в десктопной и мобильной навигации с живой связкой с `Safe-to-Spend` и Hero-уведомлениями на `/`.

---

## [0.6.5 – 0.6.9] — Expressive Neobank UI Redesign & Polish
### Changed
- **PR 6.9:** Редизайн `/operations` (Variant A, мобильные 2-колоночные карточки Доходы/Расходы без усечения крупных сумм, единый поиск и сворачиваемые фильтры).
- **PR 6.8:** Глубокий фон Obsidian/Mist (`BG-B`), Hero-полоса кредитных карт (`1A`) и единая карточка распределения портфеля на `/capital` (`2A`).
- **PR 6.7:** Редизайн `QuickAddDialog` в формате банковской карточки-чека (Variant B) со встроенным калькулятором и плавным демпфированием жидкого индикатора меню.
- **PR 6.6:** Hero-метрика на `/` (Variant C), симметричный переключатель периодов, адаптация 2FA/сессий на мобильных и настоящий frosted-blur на портале меню профиля.
- **PR 6.5:** Плавающая стеклянная панель навигации (Variant A), мобильный док, блокировка прокрутки в Spotlight Tour, безлимитные инвайт-коды (`max_uses = NULL`) и настраиваемый порядок карточек на Обзоре (`profiles.dashboard_layout`).

---

## [0.6.0] — PR 6: Dashboard Analytics, Spotlight Tour, Export, Admin & E2E
### Added
- Графики динамики и структуры трат (`Recharts` с поддержкой Privacy Blur), переключатель Месяц/Год и Savings Rate.
- Интерактивный 6-шаговый `SpotlightTourOverlay` с синхронизацией в БД.
- Экспорт данных в JSON v1.0 и CSV (UTF-8 BOM + защита от CSV formula-injection).
- Стелс-админка `/admin` (`404` для обычных пользователей), телеметрия, управление инвайт-кодами и Feature Flags.
- Сквозные Playwright E2E-тесты для Mobile (`360px`), Tablet (`768px`) и Desktop (`1280px`).

---

## [0.5.0 – 0.5.5] — Account Security, 2FA TOTP & Accent Palettes
### Added
- **PR 5.5:** Автоподтверждаемый `Dot → Digit` ввод 2FA-кода, 5 акцентных палитр (`emerald`, `ocean`, `amethyst`, `sunset`, `graphite`) и защищённая смена email.
- **PR 5:** Двухфакторная аутентификация (2FA TOTP) с `RESTRICTIVE` RLS, список и мгновенный отзыв активных сессий, а также необратимое удаление аккаунта с проверкой пароля, 2FA и защитой последнего администратора.

---

## [0.3.0 – 0.4.5] — Auth, Invite Gate, Onboarding & Core Ledger
### Added
- **PR 4.5:** Мягкий Privacy Blur, нейтральная обработка повторной регистрации, скелетоны маршрутов (`loading.tsx`) и View Transitions.
- **PR 4:** Полный CRUD для счетов (5 типов), категорий (расход/доход/пассивный доход) и операций (все 11 типов), глобальный `QuickAddDialog` и разделы `/operations` и `/capital`.
- **PR 3:** Аутентификация, инвайт-гейт (`redeem_invite_code`), 3-шаговый онбординг, темы Light/Dark/System и переключение `RU / EN`.

---

## [0.1.0 – 0.2.0] — Foundation, Supabase RLS & OpenAPI Sync
### Added
- **PR 2:** Версионированные SQL-миграции для 15 таблиц Supabase со строгим RLS, Hono OpenAPI 3.1 API (`/api/v1`, Scalar `/api/docs`) и двусторонний Delta Sync (`/sync`, `/sync/push`) с LWW-разрешением конфликтов.
- **PR 1:** Инициализация монорепозитория, `@strata/design-tokens`, `@strata/finance-core` с `golden-scenarios.json` и CI/CD.
