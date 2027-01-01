# AccountPal architecture and design decisions

AccountPal shares business and presentation logic through Kotlin Multiplatform. Each platform owns its UI, navigation and application startup.

## Module boundaries

| Module | Responsibilities | Depends on |
| --- | --- | --- |
| `api` | Domain models, repository contracts, business rules and intrinsic validation | No other application module |
| `implementation` | Repository implementations, contextual validation, networking, database access and caching | `api` |
| `feature:*` | Shared screen state, AndroidX ViewModels and presentation logic | `api` |
| `androidApp` | Compose screens, theme, startup, manual dependency injection and navigation | Feature modules and `implementation` |
| `webApp` | React UI, navigation, dependency wiring and Kotlin/JS integration | Feature modules and `implementation` |

Group related screens in one feature module. For example, `feature:accounts` contains separate packages for listing, creating and editing accounts.

Features receive repositories through their contracts. They do not depend on concrete implementations or other features. The app connects features and chooses which repositories to inject.

## Platform UIs

Android uses Jetpack Compose, web uses React with TypeScript, and iOS uses SwiftUI. Screen state and ViewModels live in shared Kotlin. React components live in the web project and consume the shared Kotlin code through Kotlin/JS.

Shared ViewModels decide when to fetch data and expose loading, content, errors and action outcomes. Each platform decides when to reveal that state and how to animate transitions and provide interaction feedback. Keep navigation timing and haptic effects out of shared ViewModels.

Shared screen ViewModels extend AndroidX `ViewModel` and run their work in `viewModelScope`. Each platform owns the ViewModel lifetime. Clear the owning `ViewModelStore` when the screen is discarded so pending work and repository subscriptions stop.

## Android application

Keep Compose screens in feature packages within `:androidApp`. The app also owns the Material 3 theme and reusable components. [AccountPalApplication](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/AccountPalApplication.kt) creates one shared `AppDependencies` on first use. The activity owns the shared [AuthViewModel](../kmp/feature/auth/src/commonMain/kotlin/dev/cwd/accountpal/feature/auth/AuthViewModel.kt). Only a confirmed profile can open the signed-in workspace.

### Android navigation

[Workspace](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/workspace/Workspace.kt) owns one Navigation 3 stack per signed-in user. Its root contains Transactions, Overview, Balances, Accounts and Inbox. Transactions opens first. Switching tabs changes the selection without pushing a destination. A fresh launch starts on Transactions after session restoration. A shared alert can select Inbox at the tab root. Keep the current form open if the user is editing.

- Keep the brand header, profile avatar and bottom bar on the tab root. Profile and future secondary screens occupy the full screen. Back closes the top destination first, returns to Transactions from other tabs and delegates to Android at the Transactions root.
- [WorkspaceViewModel](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/workspace/WorkspaceViewModel.kt) retains the tab selection, destination stack, shared report period and ledger totals range across configuration changes. The Transactions filter stays independent. Remove the entire workspace on logout or session expiry.
- Create shared AndroidX ViewModels lazily in their Navigation 3 entries using repository contracts. Main tabs share the root entry's lifetime. Compose only the selected tab and preserve its saveable UI state by tab name. Secondary entries release their ViewModels on removal. Collect state with lifecycle awareness and pass state and callbacks to the UI.
- Transactions uses the shared `TransactionsViewModel` directly. It loads on creation and refreshes through repository notifications after writes. Retain the applied date range and scroll position across tab switches. Keep Undo visible only on Transactions while the ViewModel holds a deletion receipt.
- Create and Edit share one full-screen Transaction Form destination and an entry-scoped `TransactionFormViewModel`. Create starts on today's date in India. Edit carries the original transaction snapshot. Route Back through `requestClose()` and pop only after saving or discarding. Keep the listing filter and explain when a saved transaction falls outside it.
- Accounts keeps its search and status filter in the shared `AccountsViewModel`. Search covers all accounts. Create and Edit use a common full-screen form with separate shared ViewModels. The name is read-only during Edit. Confirm type changes before saving and use repository notifications to refresh the list.
- Balances uses the shared `BalancesViewModel` and workspace report period. Assets, liabilities and equity show closing balances through the end date. Income and expenses show net activity within both dates. Zero balances are hidden by default. Keep the zero balance switch, side and sort selection across tab changes, refresh on account or transaction changes and allow creating the first account from the empty list.
- Overview retains the shared `OverviewViewModel` on the tab root. It shares the report period with Balances and refreshes after account and transaction changes. Expenses by account omits accounts without postings and keeps offsetting entries that net to zero. Display signed report amounts with exact paisa throughout Overview and its breakdowns. Savings is informational. The other five totals open Metric Breakdown.
- Metric Breakdown is one full-screen destination for Income, Expenses, Assets, Liabilities and Net worth. Capture the selected metric, summary and range when opening it. Its entry owns a shared `MetricBreakdownViewModel`. Keep calculations in KMP and use the state's `ledgerRange` for account rows. If the figures disagree, hide the rows and offer **Refresh Overview**. This returns to Overview and requests one refresh. Ordinary Back preserves the loaded report.
- Account Ledger is one full-screen destination with an entry-scoped `AccountLedgerViewModel`. Balances, Overview expense rows and Income or Expenses breakdowns use the selected period for totals and history. Report ledgers show debit and credit totals with net income or expense for the period, or opening and closing balances for assets, liabilities and equity. Assets, Liabilities and Net worth breakdowns include all history through the closing date. Back returns to the screen that opened the ledger. Accounts always shows full history and remembers a separate totals filter across accounts until the signed-in workspace ends. The Edit button still opens the account form.
- Profile uses the existing authentication ViewModel for confirmed sign-out and stores appearance and haptic preferences on the device.

### Android control placement

Use [ScreenWithActionBar](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/ui/components/ScreenActionBar.kt) with the active list’s `LazyListState`. Android Compose owns control placement and scroll behaviour. Keep these decisions out of shared KMP ViewModels.

- Place primary actions, search and filters directly above bottom navigation on all five main tabs. Keep navigation fixed and visible as the list scrolls.
- Hide the action bar when the user swipes up to browse further down the list. Reveal it when they reverse direction. Let the list use the freed space.
- Keep the bar visible at the top of the list and when the content fits on screen. Ignore small movements below Android’s touch threshold, flings, overscroll and programmatic scrolling.
- Keep actions that affect one record, such as **Edit**, **Review** and **Forget**, beside that record.
- In Account Ledger opened from Accounts, place **Filter totals** at the bottom of the full-screen view with the same scroll behaviour. Omit the action bar when the ledger inherits its period from a report.

### Navigation animations

Define full-screen transitions in [NavigationTransitions](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/navigation/NavigationTransitions.kt) and apply them once in the workspace’s `NavDisplay`. Switching main tabs does not push a screen or play this slide.

- On forward navigation, slide the incoming screen a full width from the end edge over 210 ms. Move the underlying screen 16% of its width to preserve context.
- Use the same `slideBack()` for ordinary Back and predictive Back so the outgoing screen slides away consistently. The ordinary return takes 180 ms. Predictive Back follows gesture progress. Cancelling restores the current screen and its content.

### Navigation-aware content presentation

Start requests as soon as the destination’s ViewModel is created. Show known information during the slide and reserve space for pending fields. Use [DeferredContent](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/ui/components/DeferredContent.kt) to wait for the Navigation 3 entry to reach `RESUMED` before revealing new results or errors. Never time a request or reveal with a copy of the slide duration.

- Show a loading indicator only if the request is still pending after 300 ms and the entry has resumed. This delay runs alongside navigation. A ready result does not wait for the timer. Fade newly revealed content in over 120 ms.
- Keep already visible content in place during Back and cancellation. Do not replay the initial reveal on returning to a loaded screen or replace existing rows with placeholders during a refresh.
- Account Ledger keeps the account name and date controls stable while the status, totals and history load. Metric Breakdown shows the selected total and period immediately. Both use report placeholders for slow requests.
- New Transaction, Edit Transaction and Review Expense reserve space for both account selectors. Show known form values, including the original account names on Edit. Wait for the account result before enabling selectors, revealing mapping choices or allowing submission.
- Profile, Create Account and Edit Account have no initial request and render immediately.

### Haptics

Android screens choose feedback for user actions through [AppHaptics](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/ui/haptics/AppHaptics.kt). Use Compose’s platform haptic feedback for selection changes, toggles, confirmation, rejection and the pull-to-refresh threshold.

- Use [actionFeedback](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/ui/haptics/ActionFeedback.kt) to observe a user-initiated attempt and give feedback once for its outcome. Confirm a save only after it succeeds. Keep reselection, cancellation, restored state and background refreshes silent.
- **Profile → Haptic feedback** defaults to on. [HapticPreferences](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/ui/haptics/HapticPreferences.kt) stores the choice locally in the `haptics` preferences under `enabled`. Apply changes immediately and only emit feedback while the app is resumed.

### Android appearance and builds

Use the [React styles](../kmp/webApp/src/styles.css) and [wallet logo](../kmp/webApp/public/logo.svg) as the visual reference for both Android builds. Android bundles DM Sans from the web app’s Fontsource package for offline use. Light mode uses the web palette. Dark mode adapts its violet accents and neutral surfaces.

Use the existing Android appearance preference (`appearance` file, `theme` key). Light and Dark override the device setting. System, missing and unknown values follow it.

| Build | Application ID | Signing | API base |
| --- | --- | --- | --- |
| AccountPal Dev (debug) | `dev.cwd.accountpal.rn` | Existing Android debug key | `http://localhost:8080/api/mobile/` |
| AccountPal (release) | `dev.cwd.accountpal` | Existing production key | `https://accountpal.tail5a5ebd.ts.net/api/mobile/` |

Build with JDK 21 and Android SDK 37 from the KMP project root.

```sh
./gradlew :androidApp:assembleDebug :androidApp:test :androidApp:lint
./gradlew :androidApp:assembleRelease -PaccountPalSigningDir=../..
```

The signing directory is relative to the project root or absolute. It holds `accountpal-production.p12` and `accountpal-production-password.txt` outside Git. Omitting the property produces an unsigned release.

The APKs share IDs and signing keys with the React Native apps and can replace them. Resume the original owner’s pending shares after fresh sign-in. Preserve existing learning data without running learning.

### Expense Inbox

- Keep Pending and Mappings in one retained [InboxViewModel](../kmp/feature/inbox/src/commonMain/kotlin/dev/cwd/accountpal/feature/inbox/InboxViewModel.kt). Refresh on resume, upload, Inbox writes and account changes. Only poll while visible with unready drafts. Wait four seconds between checks and fifteen after a failed check. Keep device counts separate from server drafts.
- Spring owns extraction and duplicate detection. A draft can be ready with a missing amount. Merchant mappings require a debit-enabled account and source mappings require a credit-enabled account. Forget sends an explicit null account ID. Ignoring or forgetting requires confirmation.
- Reuse the full-screen transaction form for Review Expense. Only Edit may keep disabled accounts. Bind duplicate confirmation to the entered amount and date. Send one approval request with the entry, remember choice and duplicate confirmation. Successful approval publishes both Inbox and transaction changes through the repositories.
- Android accepts manual plain-text shares. Consume each intent once, wait for a confirmed owner and encrypt the alert before scheduling WorkManager. Keep plaintext out of navigation, logs and work input. Read the original RN queue only for that owner and preserve its receipt dates. Verify the worker’s profile through the shared client, pause on expiry or owner mismatch and retry transient failures. Leave unreadable records intact.
- Development and production use Spring’s `ExpenseExtractor` whenever imports are enabled. `FixtureExtractor` lives only in the server’s test sources. Release tests check that the application JAR excludes it.
- The [Android development script](../kmp/androidApp/scripts/dev-backend.sh) defaults to imports off. To enable imports, configure the development database, `ACCOUNTPAL_SMS_KEY` and `ACCOUNTPAL_AI_API_KEY` in `../server/.env`, then run `INBOX_MODE=live androidApp/scripts/dev-backend.sh`. This sends redacted alerts to the configured provider, including alerts already queued in that database.

### Native authentication

Android Credential Manager opens the Google account picker on a button tap. The UI passes the Google ID token to the ViewModel for a single exchange. Keep the Activity, picker and provider cleanup in Android. The shared repository owns `AuthState`, the profile check and logout.

**Profile → App Lock** is off by default. [AppLock](../kmp/androidApp/src/main/kotlin/dev/cwd/accountpal/ui/lock/AppLock.kt) stores the setting on this device. The current user stays unlocked until five continuous minutes in the background, sign-out, process restart or removal of the phone screen lock. Foreground inactivity and rotation do not count. When locked, request authentication once the activity is resumed and its window has focus. Offer a manual retry after cancellation. Android checks a strong biometric or the device PIN, pattern or password. If the screen lock is removed, keep the workspace hidden until the user restores a screen lock and authenticates or signs out and signs back in with Google. A restored session alone cannot unlock the app.

The native Ktor client obtains an anonymous Spring session and CSRF token before each login or refresh. It sends the refresh credential only to `POST /refresh`. [MobileSessionManager](../kmp/implementation/src/commonMain/kotlin/dev/cwd/accountpal/implementation/networking/MobileSessionManager.kt) serializes renewals and retries rejected requests once with the new cookie. Each write obtains fresh CSRF. Preserve credentials on connectivity errors and avoid replaying failed writes with unknown outcomes.

Android stores the session cookie and rotating credential as one encrypted entry using Android Keystore. The first native restore removes the two RN login entries and requires Google sign-in. Preserve the old Keystore key, Inbox, learning data and appearance preferences. Successful logout or definitive expiry clears the native pair. Browser authentication remains cookie-based.

### Development login

Configure `googleWebClientId` and `productionGoogleWebClientId` as separate Gradle properties or in the ignored `kmp/local.properties`. Each value is the corresponding Spring Google **web client ID**. Register the matching Android package and signing SHA-1 in each Google project. Keep OAuth client secrets on the server.

1. From the KMP root, run `androidApp/scripts/dev-backend.sh`. It builds the sibling `server` project, reads the development `../server/.env` and starts HTTP on `127.0.0.1:8080`. Only the [debug network policy](../kmp/androidApp/src/debug/res/xml/dev_network_security.xml) allows HTTP for the exact hostname `localhost`. The release app uses HTTPS.
2. In another terminal, connect the test device over USB and run `adb reverse tcp:8080 tcp:8080` after each reconnect. Run `./gradlew :androidApp:installDebug` from the KMP root. If the [web development backend](#web-authentication) is already running, skip step 1 and use `adb reverse tcp:8080 tcp:18082` to share it while Vite uses port 8080 on the Mac.
3. Sign in, force-stop and reopen to check restoration, then sign out and reopen to check cleanup. Use a test installation. The native app replaces AccountPal Dev and requires a fresh login.

For automated verification on an isolated emulator, run `:implementation:connectedAndroidDeviceTest` for Keystore checks. Run `:androidApp:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.liveDevelopment=true` with the local server and port forwarding active for an opt-in rejection test using an invalid Google token.

## React and Kotlin/JS

Keep JavaScript exports and interop annotations such as `@JsExport` in `webApp/src/jsMain`. The `api`, `implementation` and `feature:*` modules compile for JavaScript without depending on the shape of the TypeScript API. This lets the shared models evolve independently, at the cost of maintaining explicit web mappings.

- Reuse `ScreenStore<Snapshot, Actions>` for subscriptions, snapshot caching and cleanup. Give each screen instance its own store. Repeated reads must return the same snapshot until the shared state changes.
- For each screen, provide a factory, a typed snapshot of the data React needs and actions that delegate to the shared ViewModel. Keep business rules and presentation logic in shared Kotlin. For Accounts, this includes search, refresh and retry.
- Generate TypeScript declarations from the web exports. Expose read-only arrays and typed values to React. Keep `StateFlow`, coroutine jobs and the ViewModel itself inside Kotlin.
- Create each ViewModel-backed store with [`viewModelScreenStore`](../kmp/webApp/src/jsMain/kotlin/ViewModelScreenStore.kt). Read snapshots with `useScreenState`. Unsubscribing stops observation and preserves screen state. Call `close()` when the owner discards the store to clear its AndroidX `ViewModelStore`.
- Test that mirrored web enums stay in sync with their shared counterparts. Exercise the compiled bridge through the React browser tests.

The Accounts implementation uses [a store factory and actions](../kmp/webApp/src/jsMain/kotlin/AccountsStore.kt), [snapshot mappings](../kmp/webApp/src/jsMain/kotlin/AccountsSnapshot.kt), the [generic store](../kmp/webApp/src/jsMain/kotlin/ScreenStore.kt) and the [React hook](../kmp/webApp/src/useScreenState.ts).

## Web authentication

Use a single browser origin for React, Spring OAuth and the REST API. Spring handles Google Login and owns the session. The browser manages the session cookie. The shared client restores the session through `GET /api/mobile/profile` and signs out through `POST /api/mobile/logout` with a CSRF token.

For local development, run these commands from `webApp` in separate terminals.

1. `npm run dev:backend` builds and starts the Spring JAR from `server/build/libs` on `127.0.0.1:18082`. Spring reads the development Google and Supabase settings from `server/.env` and applies pending Flyway migrations. Set `JAVA_21_HOME` to select a JDK explicitly.
2. `npm run dev` builds the shared library and serves React at [http://localhost:8080](http://localhost:8080). Use this exact origin for the registered Google callback at `http://localhost:8080/login/oauth2/code/google`.

The [Vite proxy](../kmp/webApp/vite.config.ts) preserves the browser's Host header so Spring generates the registered callback URL. React handles `/login?error`. Keep the backend credentials out of Vite and the web bundle.

## Data access

Inject repositories through the shared contracts. The Web app uses the same Ktor client for authentication, Accounts and Transactions. Transaction forms load account choices from the same Accounts repository as the listing. A failed request never falls back to sample data.

Keep the full original transaction in Kotlin for edit and delete requests. Send amounts as integer paisa and preserve the server's exact deletion timestamp for Undo.

## Test fixtures

Keep the fake repositories, `InMemoryDatabase` and `TransactionRecord` in [the shared test fixtures](../kmp/implementation/src/commonTest/fixtures). Only `implementation:commonTest` and `webApp:jsTest` compile these sources. Give each test a fresh database and share it between the two repositories when testing account and transaction interactions.

## DTO mapping

Keep serializable request and response DTOs in `implementation`. Define mappings as internal, top-level extension functions in the same file as the DTO.

- Use `AccountDto.toDomain()` to convert a response to a domain model.
- Use `CreateAccount.toDto()` to build a request from a domain object.

Only add the directions a repository needs. Test each mapping directly. Keep serialization details out of domain models and call these extensions from repositories without separate mapper classes.

## Validation

Place each rule where the information needed to evaluate it is available.

| Layer | Responsibility |
| --- | --- |
| UI and ViewModel | Format input and display errors. The ViewModel may call domain validation for immediate feedback. |
| Domain model (`api`) | Define intrinsic rules that use only the object's own data. |
| Repository implementation (`implementation`) | Always run intrinsic validation before saving, even if the ViewModel already ran it. Handle contextual rules that depend on existing data. |
| Spring Boot backend | Enforce all business rules and protect data integrity independently of client checks. |

For example, `CreateAccount.validate()` returns `AccountError.EMPTY_NAME` if the trimmed name is empty. The in-memory repository checks the trimmed name against all of the user's accounts, including disabled ones, ignoring case. When using REST, the backend enforces uniqueness and the repository maps a duplicate-name response to `AccountError.DUPLICATE_NAME`.
