# SplitBill — End-term project

**SplitBill** is an Android app that splits restaurant bills and shared expenses between friends and keeps track of who still owes money to whom.

## Purpose

When a group pays with one card, three problems appear: dividing the receipt fairly (people ordered different things, plus a service charge), remembering who has already paid back, and settling many small debts. A calculator solves only the first one. SplitBill solves all three, works offline, reminds about unpaid debts, and converts amounts when the group pays abroad.

The project extends HW_4. Kotlin, Jetpack Compose, Material 3, Room, Retrofit, Firebase, WorkManager.

- [Features](#features) · [Guest and authenticated user](#guest-and-authenticated-user) · [Screenshots](#screenshots)
- [Architecture](#architecture) · [Authentication and profile](#authentication-and-profile-firebase) · [Network](#network-integration) · [Room](#room-database) · [Offline and sync](#offline-work-and-synchronization) · [Notifications](#notifications) · [Background tasks](#background-tasks-workmanager)
- [Installation](#installation) · [Firebase setup](#firebase-setup) · [Tests](#build-and-tests) · [Limitations](#known-limitations)

## Features

| Feature | Description |
|---|---|
| **Quick split** | One-time calculation: a common amount split equally + personal orders + service charge. The result can be shared or converted. Nothing is saved |
| **Currencies** | Live rates of about 165 currencies to the tenge with search, and a converter between any two of them. Works offline from the cache |
| **Account** | Sign-up, sign-in, sign-out, session kept after a restart |
| **Profile** | Remote profile from Cloud Firestore, name editing, reminder settings |
| **Bills** | Create, edit, search, filter; items with quantity, split between everyone or any subset; service charge distributed proportionally |
| **Settle up** | Who owes whom, marking repayments, progress, sharing the breakdown to a messenger |
| **Friends** | Add, rename, delete (blocked while the friend is in a bill), spending and balance of each friend |
| **Balances** | All debts netted together and a plan with the fewest transfers |
| **History and trash** | Journal of every change, 7-day statistics, restoring deleted bills within 30 days |
| **Debt reminders** | A notification with the real number and total of unpaid debts |

## Guest and authenticated user

| | Guest | Authenticated user |
|---|:---:|:---:|
| Quick split, sharing the result | ✓ | ✓ |
| Exchange rates and converter, also offline | ✓ | ✓ |
| Saving bills, items, participants | – | ✓ |
| Friends, balances, repayments | – | ✓ |
| History, trash, restoring | – | ✓ |
| Profile and debt reminders | – | ✓ |

Restricted functions are protected on two levels, not only by hiding buttons:

1. **Navigation** — every private destination in `SplitBillNavHost` is wrapped in `RequireAccount`. For a guest the private screen is not composed and its ViewModel is not created; an explanation with sign-in and registration buttons is shown instead.
2. **Data** — `SplitBillRepository` returns empty lists to a guest, and every write throws `AuthRequiredException`.

## Screenshots

All screenshots were taken from the normal debug build on an emulator (Android 17, API 37) connected to a real Firebase project and the live exchange rate API. Names and bills are test input. Email addresses and user IDs are covered with grey blocks.

### Guest

| Quick split | Currencies (live API) | Offline, from the cache | Account required |
|---|---|---|---|
| ![](docs/screenshots/guest-quick-split.png) | ![](docs/screenshots/currencies.png) | ![](docs/screenshots/currencies-offline.png) | ![](docs/screenshots/account-required.png) |

| No network and no cache | Registration | Sign-in error |
|---|---|---|
| ![](docs/screenshots/currencies-error.png) | ![](docs/screenshots/register.png) | ![](docs/screenshots/login-error.png) |

### Authenticated user

| Bills (empty) | Bills | New bill | New item |
|---|---|---|---|
| ![](docs/screenshots/bills-empty.png) | ![](docs/screenshots/bills.png) | ![](docs/screenshots/bill-editor.png) | ![](docs/screenshots/item-editor.png) |

| Bill | Settle up | Balances | Friends |
|---|---|---|---|
| ![](docs/screenshots/bill-detail.png) | ![](docs/screenshots/settle.png) | ![](docs/screenshots/balances.png) | ![](docs/screenshots/friends.png) |

| Journal | Trash | Profile | Profile offline |
|---|---|---|---|
| ![](docs/screenshots/history.png) | ![](docs/screenshots/trash.png) | ![](docs/screenshots/profile.png) | ![](docs/screenshots/profile-offline.png) |

| Notifications denied | Debt reminder |
|---|---|
| ![](docs/screenshots/profile-denied.png) | ![](docs/screenshots/notification.png) |

## Architecture

MVVM + Repository. Dependencies go one way: UI → ViewModel → Repository → data sources. Dependency injection is manual (`AppContainer`), as in the previous homework.

```mermaid
flowchart TB
    subgraph UI["UI (Compose)"]
        Screens["Screens + reusable components"]
        Guard["RequireAccount"]
    end
    subgraph VM["ViewModels (StateFlow)"]
        VMs["Bills, Editor, Friends, Balances, History,<br/>Currency, Auth, Profile, QuickSplit"]
    end
    subgraph Domain["Domain (pure Kotlin)"]
        Calc["BillCalculator, Balances, CurrencyConverter,<br/>ReminderPolicy, AuthValidator"]
    end
    subgraph Repo["Repositories"]
        SBR[SplitBillRepository]
        CR[CurrencyRepository]
        PR[ProfileRepository]
        AR[AuthRepository]
    end
    subgraph Background["Background"]
        SM[SessionManager]
        W["DebtReminderWorker<br/>CurrencySyncWorker<br/>TrashCleanupWorker"]
        N[DebtNotifier]
    end
    Room[("Room<br/>splitbill.db")]
    API["open.er-api.com<br/>(Retrofit)"]
    Auth["Firebase Authentication"]
    FS["Cloud Firestore<br/>users/{uid}"]

    Screens --> VMs
    Guard --> Screens
    VMs --> Calc
    VMs --> SBR & CR & PR & AR
    SBR --> Room
    CR --> Room
    CR --> API
    PR --> Room
    PR --> FS
    AR --> Auth
    W --> SBR & CR
    W --> N
    SM --> AR
    SM -->|schedules and cancels| W
```

| Package | Content |
|---|---|
| `model/` | Domain models and pure logic without Android: splitting, netting, conversion, reminder policy, validation |
| `data/` | Room entities, DAOs, migrations, repositories |
| `data/remote/` | Retrofit interface and DTO; `firebase/` — Firebase Authentication and Firestore |
| `session/` | `SessionManager`: what must happen on sign-in and sign-out |
| `work/`, `notifications/` | WorkManager workers, scheduling, notification channel |
| `ui/` | One package per feature: screen + ViewModel; `components/`, `navigation/`, `theme/` |

Three kinds of models are kept separate, e.g. for a rate: `ExchangeRatesResponse` (DTO) → `CurrencyRateEntity` (Room) → `CurrencyRate` (domain).

## Authentication and profile (Firebase)

- **Firebase Authentication**, email + password (`FirebaseAuthRepository`). Firebase stores the session in the private storage of the app and restores it after a restart. The app never stores the password.
- `AuthRepository.authState` is `Loading → Guest | Authenticated`. While it is `Loading`, only a progress indicator is shown, so no private screen flashes at startup.
- Forms validate input (email format, password of at least 8 characters with letters and digits, confirmation), can show the password, block double submission, and translate Firebase error codes to readable messages.
- **Cloud Firestore**, document `users/{uid}`: `displayName`, `email`, `createdAt`, `updatedAt`. `ProfileRepository` loads it every time the Profile screen opens and caches it in Room.
- **Interrupted registration.** The account and the Firestore document cannot be created in one transaction. So the document is created in exactly one place, `ProfileRepository.refresh()`, whenever it is missing. If the network fails after the account is created, the next refresh repairs the profile.
- **Security rules** ([`firestore.rules`](firestore.rules)): only the owner can read and write the document; the email must match the token; `email` and `createdAt` cannot be changed later; listing users is forbidden.

## Network integration

`GET https://open.er-api.com/v6/latest/KZT` — ExchangeRate-API, open access, no key. Retrofit + kotlinx.serialization + coroutines.

```
REST API → Retrofit → CurrencyRepository → Room → Flow → CurrencyViewModel → StateFlow → Compose
```

- The response is validated: `result`, base currency, finite positive rates. Only then the cache is replaced, in one transaction.
- A request is sent only when the cache is empty or the provider has published newer rates (`time_next_update_unix`). A `Mutex` merges simultaneous requests from the screen and the worker. Refresh and Retry always ask the server.
- Timeouts, missing network, HTTP errors, broken JSON and API errors have separate messages.
- The total of a bill or of a quick split can be opened in the converter.

## Room database

`splitbill.db`, version 3.

```mermaid
erDiagram
    friends ||--o{ bills : "pays (payerId, SET NULL)"
    bills ||--o{ bill_participants : CASCADE
    friends ||--o{ bill_participants : CASCADE
    bills ||--o{ items : CASCADE
    items ||--o{ item_shares : CASCADE
    friends ||--o{ item_shares : CASCADE
    bills ||--o{ repayments : CASCADE
    friends ||--o{ repayments : CASCADE
    friends { long id PK
        string ownerId "Firebase UID"
        string name
        bool isMe }
    bills { long id PK
        string ownerId "Firebase UID"
        string title
        long payerId FK
        long deletedAt "null = active" }
    items { long id PK
        long billId FK
        long price
        int quantity }
    activity { long id PK
        string ownerId
        string type
        string text }
    currency_rates { string code PK
        double kztPerUnit
        long fetchedAt
        long expiresAt }
    user_profiles { string uid PK
        string displayName
        string email }
    reminder_settings { string ownerId PK
        bool enabled
        long lastReminderAt }
```

- `BillWithDetails` uses `@Relation` (many-to-one, one-to-many, many-to-many through `Junction`), so a bill is read with all its parts in one `@Transaction`.
- All reads are `Flow`s: after any change every screen updates by itself.
- **Isolation of accounts:** `friends`, `bills` and `activity` have `ownerId`, and every query filters by the UID of the current session. Participants, items and repayments are reachable only through a bill whose owner was checked.

**Migrations** (no destructive fallback):

| Migration | Changes |
|---|---|
| 1 → 2 (HW_3) | `bills.deletedAt`, table `activity` |
| 2 → 3 (End-term) | `ownerId` in three tables with indices, tables `currency_rates`, `user_profiles`, `reminder_settings` |

Rows from versions 1–2 were created before accounts existed, so their owner is unknown. They are kept with an empty `ownerId` and are not shown to any account, instead of being given to whoever signs in first. The exported schemas of all versions are in `app/schemas/`, and `MigrationTest` checks 1 → 3 and 2 → 3.

## Offline work and synchronization

| Data | Source of truth | Offline | Synchronization |
|---|---|---|---|
| Bills, friends, debts, history | Room | Full create/read/update/delete | **Local only**, see below |
| Exchange rates | REST API, cached in Room | Last rates and converter; a notice and the date of the rates are shown | On opening the screen if outdated, manually, and by `CurrencySyncWorker` |
| Profile | Firestore, cached in Room | Last received copy is shown with a notice; editing needs a connection | On opening the profile, manually |

A failed request never deletes cached data. Bills are not uploaded to the cloud: they stay on the device after sign-out, are visible only to their owner's account, and do not move to another phone.

## Notifications

- Channel `debt_reminders`; permission `POST_NOTIFICATIONS` is requested on Android 13+ when the user turns reminders on in the Profile or taps "Включить" in Balances. If it was denied for good, the same button opens the system settings. Without the permission the app works normally and explains why reminders do not come.
- Text example: "3 невозвращённых долга на сумму 12 500 ₸". The numbers are calculated from the database. Only debts in which the user takes part are counted.
- A tap opens Balances, but only for the account the reminder was made for.
- No spam: at most once per 20 hours, and a new reminder replaces the previous one. On a locked screen only the title is visible.
- On sign-out the notification is removed and the reminders are cancelled.

## Background tasks (WorkManager)

| Worker | Schedule | Constraints | Failure |
|---|---|---|---|
| `DebtReminderWorker` | about once a day, in the evening; only while signed in and reminders are on | battery not low | retry with exponential backoff, at most 3 times |
| `CurrencySyncWorker` | every 12 hours | network connected | retry on network errors and HTTP 5xx/429; no retry on an invalid answer; the cache is kept |
| `TrashCleanupWorker` | once a day | – | retry, at most 3 times |

All have unique names (`enqueueUniquePeriodicWork`, `KEEP`). `AppWorkerFactory` gives them repositories through the constructor, so they work when Android starts the process without any screen. Android chooses the exact time of periodic work.

**To see it without waiting:** Profile → **«Проверить долги сейчас»** runs the same `DebtReminderWorker` immediately as one-time work. `CurrencySyncWorker` and `TrashCleanupWorker` run right after the first launch; their state is visible in Android Studio → *App Inspection → Background Task Inspector*.

## Technologies

Kotlin 2.1 · Jetpack Compose, Material 3 · Navigation Compose (type-safe routes) · ViewModel, StateFlow, `collectAsStateWithLifecycle` · Coroutines, Flow · Room 2.7 (KSP) · Retrofit 2.11, kotlinx.serialization · Firebase Authentication, Cloud Firestore (BoM 33.16) · WorkManager 2.10 · JUnit, coroutines-test, Compose UI Test, Room/WorkManager testing. minSdk 26, targetSdk 35.

## Installation

Requirements: Android Studio, JDK 17 or 21 for Gradle (Gradle 8.11 does not support 25+), Android SDK 35, a device or emulator with API 26+ and Google Play services.

1. Clone the repository and open the **`Endterm`** folder in Android Studio (**File → Open**).
2. **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**: choose 17 or 21.
3. Do the [Firebase setup](#firebase-setup) below.
4. Wait for Gradle Sync and press **Run**.

Without step 3 the project still builds and the guest mode works, but signing in shows "Firebase не настроен".

### Firebase setup

`google-services.json` is not in the repository, because it belongs to a specific Firebase project. It takes about five minutes to create your own, and the free Spark plan is enough.

1. Open <https://console.firebase.google.com> → **Create a project**. Google Analytics is not needed.
2. On the project page click the **Android** icon. Package name: `kz.example.splitbill.endterm` (exactly). The SHA-1 is not needed for email sign-in. Click **Register app**.
3. Download **`google-services.json`** and put it into **`Endterm/app/`**. Skip the remaining steps of the wizard: the plugin and the SDK are already configured.
4. **Build → Authentication → Get started → Sign-in method → Email/Password → Enable → Save**. Do not skip **Get started**: without it the app shows "В проекте Firebase не включена Authentication".
5. **Build → Firestore Database → Create database** → the `(default)` database, a location near you → **production mode**.
6. In Firestore open the **Rules** tab, replace everything with the content of [`firestore.rules`](firestore.rules) and press **Publish**. (Or with the Firebase CLI: `firebase deploy --only firestore:rules --project YOUR_PROJECT_ID`.)
7. In Android Studio: **File → Sync Project with Gradle Files**, then **Run**. Create an account in the app: **Профиль → Создать аккаунт**. The user appears in *Authentication → Users*, and the document in *Firestore → users*.

Do not put service account keys into the project: the app does not need them.

| Message in the app | Cause |
|---|---|
| Firebase не настроен: добавьте google-services.json | `app/google-services.json` is missing, or Gradle was not synced after adding it |
| В проекте Firebase не включена Authentication | Step 4 was not done in the project of this `google-services.json` |
| Вход по email выключен в настройках Firebase | Email/Password provider is disabled |
| Нет доступа к профилю | `firestore.rules` were not published |
| Нет подключения к серверу (in the Profile) | No internet, or the Firestore database was not created; the cached profile is shown |

## Build and tests

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)   # or 17
./gradlew assembleDebug               # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest           # JVM unit tests
./gradlew lintDebug                   # static analysis
./gradlew connectedDebugAndroidTest   # needs a running emulator with API 33+
```

| Tests | What they check |
|---|---|
| `BillCalculatorTest`, `BalancesTest`, `ActivityStatsTest` | Splitting, netting, statistics (from the previous homework) |
| `CurrencyRepositoryTest`, `CurrencyViewModelTest`, `CurrencyConverterTest` | Validation, caching, fresh/expired cache, failure with and without a cache, merged requests, conversion |
| `AuthValidatorTest`, `AuthViewModelTest` | Form rules, double submission, errors |
| `ProfileRepositoryTest` | Caching, repairing an interrupted registration, failed update, accounts |
| `DebtReminderTest`, `WorkSchedulerTest`, `QuickSplitViewModelTest` | Reminder policy and text, schedule, quick split |
| `MigrationTest` (device) | 1 → 3 and 2 → 3 without losing data |
| `SplitBillRepositoryTest` (device) | CRUD, guest access, isolation of accounts, trash retention |
| `WorkersTest` (device) | All three workers: success, retry, failure, sign-out, permission |
| `EndToEndTest` (device) | The main user scenarios through the real UI with fake servers |

Automated tests replace the Firebase and exchange rate servers with test doubles, so the real Firebase project was checked separately (below).

### Verification on a real Firebase project

Done on 12 December 2026 with the debug build on an emulator (Android 17), a real Firebase project set up as described above, and two accounts created in the app.

| Check | Result |
|---|---|
| Registration, sign-in, wrong password ("Неверный email или пароль"), sign-out | Works |
| Session after force-stop and restart, also in airplane mode | Kept |
| `users/{uid}` created on registration, loaded in Profile, name change saved to Firestore | Confirmed in Firestore (`displayName`, `email`, `createdAt`, `updatedAt`) |
| Interrupted registration (the reply of the sign-up request was lost on a slow network) | The account existed without a document; the first Profile refresh created it |
| Security rules, with real ID tokens of both accounts through the Firestore REST API | 14 of 14: own profile readable and renamable; another user's profile, listing, unauthenticated access, changing `email`, unknown fields, empty or 31-character name, deleting, other collections: all denied |
| Isolation of bills, friends, balances, history | Account B saw nothing of A, and A nothing of B, on the same device |
| Notifications denied | Nothing is posted; Profile and Balances explain it; "Проверить долги сейчас" says that notifications are forbidden |
| Notifications allowed | "1 невозвращённый долг на сумму 6 600 ₸"; a tap opens Balances; B with no debts gets no notification |
| Sign-out | Notification removed, periodic `DebtReminderWorker` cancelled |
| Offline with an account | Cached profile with a notice; adding an item to a bill works |
| Live rates without any proxy | 165 currencies, loaded by `CurrencySyncWorker` at start |

## Known limitations

- Bills are stored only on the device. Uninstalling the app deletes them.
- Changing the password, password recovery and deleting the account are not implemented.
- The profile can be edited only with a connection.
- Amounts in bills are whole tenge; other currencies are available in the converter only.
- Exchange rates are updated by the provider once a day, so they are not suitable for trading.
- Android may delay periodic background work, especially in battery saving mode.
