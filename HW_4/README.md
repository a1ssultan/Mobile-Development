# SplitBill — HW_4: Networking with Retrofit (REST API)

This project extends the **HW_3** SplitBill app (the `HW_3` folder is left unchanged). Every HW_3 feature still works: Room storage, bills/items/friends CRUD, balances, history and trash, and navigation. HW_4 connects the app to a **REST API** with Retrofit and adds a new **Currency Rates** screen.

Built with Kotlin, Jetpack Compose, Material 3, Navigation Compose, ViewModel + StateFlow, Room, **Retrofit** and **Kotlin coroutines**.

## Homework 4 Task

Connect the app to a REST API with Retrofit, describe the response with Kotlin data classes, make the request with coroutines, handle the **loading / success / error** states, and show the data in a `LazyColumn`. The API must be reached through the **Repository and ViewModel**, never directly from the UI.

## New Feature: Currency Rates

SplitBill counts money in tenge. When friends split a bill abroad or pay in another currency, they need to know the exchange rate. The new screen shows how many **KZT** one unit of each popular currency costs:

`USD, EUR, GBP, RUB, CNY, TRY, AED, JPY, KRW, CHF`, each shown as, for example, **1 USD = 457.04 KZT**, with the flag and full name.

- **How to open it:** on the main **Bills** screen («Счета»), tap the **currency exchange icon** in the top-right corner of the app bar. Back returns to the bills list.
- **Loading:** a `CircularProgressIndicator` with the text "Loading exchange rates…".
- **Success:** a header card (base currency, last update time from the API) and a `LazyColumn` of rates with stable keys (the currency code).
- **Error:** an icon, a meaningful message (for example, "No internet connection. Check your network and try again.") and a **Retry** button.
- **Refresh:** the refresh icon in the app bar reloads the rates. It is disabled while a request is running.
- Every rate comes from the API. Nothing is hardcoded except the list of currencies to show.

| Entry point (Bills) | Success | Error + Retry |
|---|---|---|
| ![](screenshots/bills-rates-button.png) | ![](screenshots/currency-rates.png) | ![](screenshots/currency-error.png) |

## Selected REST API

**ExchangeRate-API, Open Access endpoint**: free, **no API key, no registration**, and it supports KZT.

```
GET https://open.er-api.com/v6/latest/KZT
```

Response (shortened):

```json
{
  "result": "success",
  "base_code": "KZT",
  "time_last_update_unix": 1796083351,
  "rates": { "KZT": 1, "USD": 0.002188, "EUR": 0.002012, "RUB": 0.180399, ... }
}
```

`rates` means "1 KZT = x units of the currency". The repository converts it into "1 unit = y KZT" with `y = 1 / x` (for example, 1 / 0.002188 = 457.04). Rates are updated by the provider once a day. On failure the API returns `{"result": "error", "error-type": "..."}`, which the app shows as an error.

## Technologies Used

| Technology | Purpose |
|---|---|
| Retrofit 2.11 | HTTP client: the `CurrencyApi` interface with a `suspend` `@GET` method |
| kotlinx.serialization + `converter-kotlinx-serialization` | JSON → Kotlin data classes (already used in the project for type-safe navigation, so no new JSON library was needed) |
| Kotlin coroutines | `viewModelScope.launch` runs the request without blocking the UI. It is cancelled automatically when the screen is closed |
| StateFlow + `collectAsStateWithLifecycle()` | The ViewModel exposes the UI state, and Compose observes it only while the screen is visible |
| Jetpack Compose, Material 3 | `Scaffold`, `TopAppBar`, `LazyColumn`, `Card`, `CircularProgressIndicator`, `Button` |
| Navigation Compose | New type-safe route `CurrencyRatesRoute` |
| JUnit + kotlinx-coroutines-test | Unit tests for the repository mapping and the ViewModel states |

No dependency injection framework is used. As in HW_3, `AppContainer` creates the dependencies manually.

## Architecture and Data Flow

```
Compose UI ──▶ CurrencyViewModel ──▶ CurrencyRepository ──▶ Retrofit (CurrencyApi) ──▶ REST API
(CurrencyRatesScreen)     │                    │
      ▲                   │                    └─ maps ExchangeRatesResponse (DTO) → CurrencyRates (domain model)
      └── StateFlow<CurrencyUiState> ◀─────────┘
```

1. `CurrencyRatesScreen` opens and the ViewModel is created through `AppViewModelProvider.Factory`.
2. `CurrencyViewModel.init` calls `loadRates()`: the state becomes `Loading`, and a coroutine is launched in `viewModelScope`.
3. `CurrencyRepository.getRates()` calls `api.getLatestRates("KZT")`. Retrofit sends the HTTP request on a background thread and kotlinx.serialization parses the JSON into `ExchangeRatesResponse`.
4. The repository checks `result == "success"`, keeps only the 10 popular currencies, inverts the rates and returns `CurrencyRates`.
5. The ViewModel sets `Success(data)`. If an exception was thrown, it sets `Error(message)` instead.
6. The screen collects `uiState` with `collectAsStateWithLifecycle()` and recomposes. Retry and Refresh call `viewModel.loadRates()` again.

### Loading, Success and Error States

```kotlin
sealed interface CurrencyUiState {
    data object Loading : CurrencyUiState
    data class Success(val data: CurrencyRates) : CurrencyUiState
    data class Error(val message: String) : CurrencyUiState
}
```

| State | When | What the user sees |
|---|---|---|
| `Loading` | Screen opened, Retry or Refresh tapped | `CircularProgressIndicator`, with Refresh disabled |
| `Success` | The API answered with `"result": "success"` | Header card + `LazyColumn` of 10 rates |
| `Error` | No internet (`IOException`), HTTP error (`HttpException`), API error or empty result (`CurrencyApiException`), or another failure | Message + **Retry** button |

A `when (state)` in the UI must handle all three cases. The sealed interface guarantees that the compiler checks this. `CancellationException` is re-thrown, not shown as an error, because it only means the screen was closed or the request was replaced by a newer one.

## HW_4 Project Structure (new and changed files)

```
app/src/main/
├── AndroidManifest.xml                     ← INTERNET permission
└── java/kz/example/splitbill/
    ├── SplitBillApp.kt                     ← AppContainer.currencyRepository
    ├── data/
    │   ├── CurrencyRepository.kt           ★ network request + DTO → domain mapping
    │   └── remote/
    │       ├── CurrencyApi.kt              ★ Retrofit interface, suspend @GET
    │       ├── ExchangeRatesResponse.kt    ★ @Serializable DTO
    │       └── RetrofitClient.kt           ★ single Retrofit instance
    ├── model/CurrencyRate.kt               ★ Currency, CurrencyRate, CurrencyRates
    └── ui/
        ├── AppViewModelProvider.kt         ← CurrencyViewModel initializer
        ├── bills/BillsScreen.kt            ← currency icon in the top app bar
        ├── currency/
        │   ├── CurrencyViewModel.kt        ★ CurrencyUiState + ViewModel
        │   └── CurrencyRatesScreen.kt      ★ Compose screen + previews of all 3 states
        └── navigation/
            ├── Routes.kt                   ← CurrencyRatesRoute
            └── SplitBillNavHost.kt         ← composable<CurrencyRatesRoute>
app/src/test/java/kz/example/splitbill/
├── data/CurrencyRepositoryTest.kt          ★ JSON parsing, rate inversion, API error
└── ui/currency/CurrencyViewModelTest.kt    ★ Loading → Success, Error → Retry, Refresh
app/build.gradle.kts                        ← Retrofit, converter, coroutines-test; applicationId …hw4
```

★ new file, ← changed file. The application ID is `kz.example.splitbill.hw4`, so HW_3 and HW_4 can be installed side by side.

## How to Run

1. Open the `HW_4` folder in Android Studio (**File → Open**).
2. Gradle JDK: 17 or 21 (**Settings → Build Tools → Gradle → Gradle JDK**). Newer JDKs (25+) are not supported by Gradle 8.11.
3. Wait for Gradle Sync, choose an emulator or device (API 26+) **with internet access**, and click **Run**.
4. On the **Bills** screen, tap the currency icon in the top-right corner.

From the command line (macOS):

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)   # or 17
./gradlew assembleDebug        # build the APK → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # run all unit tests
```

**To see the error state:** turn on airplane mode and tap Refresh. Turn it off and tap **Retry**.

## HW_4 Requirements Checklist

| Requirement | Where |
|---|---|
| Retrofit connected to a REST API | `data/remote/RetrofitClient.kt`, `CurrencyApi.kt`; `https://open.er-api.com/v6/latest/KZT` |
| Kotlin data classes for the response | `ExchangeRatesResponse` (DTO), `Currency` / `CurrencyRate` / `CurrencyRates` (domain) |
| Coroutines for async requests | `suspend fun getLatestRates`, `suspend fun getRates`, `viewModelScope.launch` |
| Loading, success, error states | `sealed interface CurrencyUiState`, handled with `when` in `CurrencyRatesContent` |
| `LazyColumn` | `RatesList` in `CurrencyRatesScreen.kt`, `key = currency.code` |
| API only through Repository + ViewModel | UI → `CurrencyViewModel` → `CurrencyRepository` → `CurrencyApi` |
| `CircularProgressIndicator`, error message + Retry, Refresh | `LoadingState`, `ErrorState`, top-bar refresh `IconButton` |
| Integrated into navigation | `CurrencyRatesRoute` + icon on the Bills screen |
| `collectAsStateWithLifecycle` | `CurrencyRatesScreen` |
| INTERNET permission | `AndroidManifest.xml` |
| Tests | `CurrencyRepositoryTest` (5), `CurrencyViewModelTest` (4), plus the HW_3 tests (10) |

---

# HW_3 Description (still valid): MVVM and local data storage

This project extends the **Midterm** SplitBill app (the `Midterm` folder is left unchanged). Every Midterm feature still works. HW_3 adds a new feature: **History and Trash**, which brings undo/restore and a persistent activity history with statistics.

Built with Kotlin, Jetpack Compose, Material 3, Navigation Compose, ViewModel + StateFlow, and Room.

## Additional Feature: History and Trash

A new **«История»** tab in the bottom bar, with two sub-tabs:

**Trash (soft delete with restore)**
- Deleting a bill (trash icon → confirmation dialog) no longer destroys it. The bill gets a `deletedAt` timestamp and moves to the trash.
- A trashed bill immediately disappears from **Bills**, **Balances**, **Friends** and the debt summary, because all of them observe the same Room `Flow`. Its debts no longer count.
- In the trash each bill shows its total, participants, unpaid debts and **how many days remain** before auto-deletion.
- **Restore** brings the bill back with all its items and repayments, and every screen updates automatically. A snackbar offers **«Открыть»** to jump straight to the bill.
- **Delete permanently** (one bill) and **Empty trash** (all bills) both ask for confirmation. Items, participants and repayments are removed by `ON DELETE CASCADE`.
- Bills that stay in the trash for longer than **30 days** are purged automatically when the app starts (`SplitBillApp` → `repository.purgeOldTrash()`).
- A friend who is part of a trashed bill still cannot be deleted, so restoring a bill never loses people.

**Journal (activity history + statistics)**
- Every data change made through the repository is written to an `activity` table: bill created/edited/trashed/restored/deleted, item added/edited/deleted/restored (snackbar Undo), service charge changed, repayment marked or cancelled, and friend added/renamed/deleted.
- Entries are grouped by day («Сегодня», «Вчера», date). Each has a type-specific icon, its time, and an amount for money events.
- Tapping an entry whose bill still exists opens that bill. Entries for trashed or deleted bills are not clickable.
- A **statistics card** for the last 7 days shows the amount returned (cancelled repayments are subtracted), the number of repayments, new bills, total actions, and bills in the trash.
- **Clear history** (with confirmation) resets the log without touching bills.

| Journal + statistics | Move to trash (confirmation) | Trash | After restore (persists after restart) |
|---|---|---|---|
| ![](screenshots/history-log.png) | ![](screenshots/trash-confirm.png) | ![](screenshots/trash.png) | ![](screenshots/history-restored.png) |

### How to Try It
1. Open **История → Корзина**. The demo bill «Такси в аэропорт» is already there. Tap **Восстановить**, and it appears in **Счета**, while **Балансы** now shows the 2 300 ₸ you owe Dana.
2. Open any bill → trash icon → **В корзину**. The bill disappears from every screen and appears in the trash, and the journal records the event.
3. Mark a repayment on **Рассчитаться**. The journal shows it in green, and «Возвращено» in the statistics grows. Untick it, and the amount is subtracted.
4. Close the app completely and reopen it: the trash, journal and statistics are unchanged (Room).

### HW_3 Implementation
| Layer | Changes |
|---|---|
| Entity | `BillEntity.deletedAt: Long?`, new `ActivityEntity` (`activity` table, index on `createdAt`, no FK so the history survives deletes) |
| DAO | `setDeletedAt`, `trashed`, `trashedBefore`, `activity(): Flow`, `insertActivity`, `clearActivity` |
| Migration | `MIGRATION_1_2` adds the column and the table **without wiping existing data** (DB version 2) |
| Repository | `bills` (active) and `trash` flows derived from one combined flow, `activity` flow, `moveBillToTrash` / `restoreBill` / `deleteBillForever` / `emptyTrash` / `purgeOldTrash` / `clearHistory`, and every write method logs an entry |
| Model | `model/Activity.kt`: `ActivityType`, `Activity`, `ActivityStats.of()` (pure Kotlin, unit-tested in `ActivityStatsTest`) |
| ViewModel | `ui/history/HistoryViewModel.kt`: `combine(activity, trash, bills)` → `StateFlow<HistoryUiState>`, selected tab and one-off snackbar messages as `StateFlow` |
| UI | `ui/history/HistoryScreen.kt`: `PrimaryTabRow`, two `LazyColumn`s with stable keys (`day-<date>`, `activity-<id>`, bill id), reusable `ConfirmDialog`, `StatsCard`, `ActivityRow`, `TrashCard`, and empty states for both tabs |
| Navigation | `HistoryRoute` as the 4th bottom-bar tab; journal entries and the snackbar navigate to `BillDetailRoute` |

### HW_3 Requirements Checklist
| Requirement | Where |
|---|---|
| `LazyColumn` with stable keys | Bills (`bill.id`), bill detail (`share-`, `item-`), Friends, Balances, Journal (`activity-<id>`), Trash (`bill.id`) |
| List and detail screens with Navigation Compose | `BillsRoute` → `BillDetailRoute(billId)`, type-safe routes in `ui/navigation/` |
| Create/edit forms with validation | `BillEditorScreen` (title, ≥ 2 participants, payer), `ItemEditorScreen` (title, price > 0, max price), `NewFriendDialog` (non-blank, duplicates rejected) |
| Delete with confirmation dialog | Bill → trash, delete permanently, empty trash, clear history |
| Additional feature | History and Trash (above) |
| Empty states and feedback | `EmptyState` on Bills, Bill items, Balances, Journal, Trash; snackbars for restore, delete, undo |
| ViewModel + StateFlow + `collectAsStateWithLifecycle()` | 7 ViewModels, all screens |
| Separate UI / ViewModel / Repository / data source | `ui/`, `ui/*/…ViewModel`, `data/SplitBillRepository`, `data/SplitBillDao` + `AppDatabase` |
| Room Entity + DAO, full CRUD | 7 entities, `SplitBillDao`, with create/read/update/delete for bills, items, friends and repayments |
| Room `Flow` → automatic UI updates across screens | all reads are `Flow`s; trashing or restoring a bill updates Bills, Balances, Friends and History at once |
| Persistence after restart | Room database `splitbill.db` with a migration from v1 |

---

# Midterm Description (still valid)

This project extends the HW_2 SplitBill app. HW_2 split a single restaurant bill on one screen, and its data was lost when the app closed. The midterm version keeps a **history of bills with friends**. For each bill it tracks **who paid**, **who still owes money**, and how the group can **settle all debts with the fewest transfers**.

Built with Kotlin, Jetpack Compose, Material 3, Navigation Compose, ViewModel + StateFlow, and Room.

## Features

- **Bills list**: all bills with search (by title, place or friend) and filters (all / open / settled). A summary card shows how much you are owed and how much you owe.
- **Create / edit bill**: title, place, participants (friends can be added inline), who paid, and the service charge.
- **Bill detail**: total, service, each person's share, and the item list. Tap an item to edit it. Deleting an item shows a snackbar with **Undo**.
- **Item editor**: price, quantity, and split between **everyone or any subset of people** (HW_2 only supported one person or everyone). A live preview shows what each person pays. "Add and enter another" lets you type in a whole receipt quickly.
- **Settle up**: who owes the payer and how much. Mark repayments with checkboxes, track progress, and **share the breakdown** to WhatsApp or Telegram through the Android share sheet.
- **Friends**: add, rename, delete (blocked if the friend is in a bill), with each friend's spending and net balance.
- **Balances**: debts across all bills netted together, plus a **simplified transfer plan** (for example, 4 debts become 2 transfers).
- Data is stored in a **Room database** and survives app restarts. A fresh install contains demo data.
- Money is stored as whole tenge (`Long`), and rounding never loses or creates a tenge.

## How to Run

1. Open the `HW_4` folder in Android Studio (**File → Open**).
2. Gradle JDK: 17 or 21 (**Settings → Build Tools → Gradle → Gradle JDK**).
3. Wait for Gradle Sync, choose an emulator (API 26+), and click **Run**.

From the command line: `./gradlew assembleDebug` builds the app and `./gradlew testDebugUnitTest` runs the unit tests. HW_4 needs internet access for the Currency Rates screen.

## Requirements Checklist

| Requirement | Where |
|---|---|
| ≥ 3 screens with Navigation Compose | 7 screens, `ui/navigation/SplitBillNavHost.kt`, `Routes.kt` |
| ≥ 3 meaningful features | bill splitting (subsets, quantity, service), settle-up tracking + sharing, cross-bill balances with debt simplification, search/filter, friends |
| Material 3, reusable components, consistent styling | `ui/theme/Theme.kt` (light/dark), `ui/components/Common.kt` (`Avatar`, `SectionHeading`, `MoneyRow`, `EmptyState`, `BackButton`), `NewFriendDialog` reused on 2 screens |
| User input, events, interactive state | text fields, chips, segmented buttons, checkboxes, quantity stepper, dialogs, snackbar with Undo |
| `remember` | `SnackbarHostState` (`BillDetailScreen`, `FriendsScreen`), `remember(amount, sharers)` split preview (`ItemEditorScreen`) |
| `rememberSaveable` | dialog flags (`confirmDelete`, `addFriend`, `adding`, `renamingId`), typed name in `NewFriendDialog` |
| State hoisting | `BillsScreen` (stateful) → `BillsContent` (stateless, has `@Preview`); `BillCard`, `ItemCard`, `DebtRow`, `ShareCard` take data + callbacks |
| ViewModel + StateFlow + lifecycle-aware collection | 6 ViewModels, `stateIn(WhileSubscribed(5000))`, `collectAsStateWithLifecycle()` in every screen |
| Separation of UI / logic / state | `model/` (pure logic), `data/` (storage), `ui/*/ViewModel` (state), `ui/*/Screen` (UI) |
| Kotlin classes, collections, functions, coroutines | data/sealed classes, enums, `groupBy`/`associate`/`flatMap`, extension functions, `viewModelScope.launch`, `Flow.combine` |
| Configuration changes | forms, query and filter live in ViewModels; dialogs in `rememberSaveable`; data in Room |

### How to Check Rotation

1. Open **New bill**, type a title, select friends, then rotate the screen: the form is unchanged (ViewModel).
2. Open **Friends → Add**, type a name, then rotate: the dialog and the typed text remain (`rememberSaveable`).
3. On **Bills**, type a search query and pick a filter, then rotate: the list stays filtered.

## Architecture (MVVM + Repository)

```
UI (Compose screens)  ──events──▶  ViewModel  ──suspend calls──▶  Repository  ──▶  Room DAO  ──▶  SQLite
        ▲                              │                              │
        └────── StateFlow<UiState> ◀───┴──── Flow<List<Bill>> ◀───────┘
```

| Layer | Package | Responsibility |
|---|---|---|
| Model (domain) | `model/` | Pure Kotlin: `Bill`, `Friend`, `BillItem`, `Debt`. `BillCalculator` splits money and `Balances` nets and simplifies debts. No Android dependencies, so it is unit-tested. |
| Data | `data/` | Room entities (6 tables), `SplitBillDao`, `AppDatabase` (with seed data), and `SplitBillRepository`, which combines the tables into domain `Bill` objects. |
| ViewModel | `ui/*/…ViewModel.kt` | Holds screen state as `StateFlow`, turns repository flows into UI state with `map`/`combine` + `stateIn`, and runs writes in `viewModelScope`. |
| UI | `ui/*/…Screen.kt` | Stateless where possible: reads state with `collectAsStateWithLifecycle()` and sends events to the ViewModel. |
| DI | `SplitBillApp.kt`, `ui/AppViewModelProvider.kt` | Manual dependency injection: `AppContainer` creates the database and repository once, and a `viewModelFactory` builds each ViewModel. |

**Unidirectional data flow:** the UI never changes data directly. For example, tapping a checkbox calls `viewModel.setRepaid()`, which writes to Room. Room re-emits its `Flow`, the repository rebuilds `Bill`, the ViewModel emits new state, and Compose recomposes. Every screen updates automatically, including the Bills list and Balances.

## Navigation

Type-safe Navigation Compose (`ui/navigation/`). Each destination is a `@Serializable` class, and its fields are the arguments:

- Bottom-bar tabs: `BillsRoute`, `FriendsRoute`, `BalancesRoute`. They use `popUpTo(start) { saveState = true }`, `launchSingleTop` and `restoreState`, so each tab keeps its scroll position and is never duplicated.
- `BillDetailRoute(billId)`, `BillEditorRoute(billId = 0 → new)`, `ItemEditorRoute(billId, itemId = 0 → new)`, `SettleRoute(billId)`.
- ViewModels read arguments from `SavedStateHandle` (`savedStateHandle.toRoute<ItemEditorRoute>()`).
- After a new bill is created, the editor is replaced by the bill detail (`popUpTo<BillEditorRoute> { inclusive = true }`), so Back returns to the list rather than the empty form.
- The bottom bar is shown only on the top-level destinations (checked with `destination.hierarchy.any { it.hasRoute(...) }`).

## State Management

| Where | What | Survives rotation | Survives app restart |
|---|---|---|---|
| `remember` | `SnackbarHostState` | ✗ | ✗ |
| `rememberSaveable` | dialog visibility, the name typed in the friend dialog | ✓ | ✗ |
| ViewModel `StateFlow` | form contents (bill / item editor), search query, filter | ✓ | ✗ |
| Room | friends, bills, items, repayments | ✓ | ✓ |

Text field values in the editors are kept in a `MutableStateFlow` that is updated synchronously, rather than a flow that goes through the database, so typing is never delayed.

## Money Calculation

- An item split among *n* people: each pays `amount / n`, and the first `amount % n` people pay 1 ₸ more.
- Service = `round(subtotal × percent)`. It is distributed in proportion to each person's order using the **largest remainder method**, so leftover tenge go to whoever has the largest fractional part, never to someone who ordered nothing.
- Debts: every participant except the payer owes the payer their full share.
- Balances: unpaid debts are netted per person. A greedy algorithm (largest debtor pays largest creditor) produces at most *n − 1* transfers.

Tests: `app/src/test/.../BillCalculatorTest.kt`, `BalancesTest.kt` and `ActivityStatsTest.kt`.

## Screenshots

| Bills | Bill detail | Balances |
|---|---|---|
| ![](screenshots/bills.png) | ![](screenshots/bill-detail.png) | ![](screenshots/balances.png) |

| New bill | New item |
|---|---|
| ![](screenshots/bill-editor.png) | ![](screenshots/item-editor.png) |
