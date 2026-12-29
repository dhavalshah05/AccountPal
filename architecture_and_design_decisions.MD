# AccountPal architecture and design decisions

AccountPal shares business and presentation logic through Kotlin Multiplatform. Each platform owns its UI, navigation and application startup.

## Module boundaries

| Module | Responsibilities | Depends on |
| --- | --- | --- |
| `api` | Domain models, repository contracts, business rules and intrinsic validation | No other application module |
| `implementation` | Repository implementations, contextual validation, networking, database access and caching | `api` |
| `feature:*` | Feature UI, screen state, ViewModels and presentation logic | `api` |
| `androidApp` | Application startup, dependency injection and navigation | Feature modules and `implementation` |
| `webApp` | React UI, navigation, dependency wiring and Kotlin/JS integration | Feature modules and `implementation` |

Group related screens in one feature module. For example, `feature:accounts` contains separate packages for listing, creating and editing accounts.

Features receive repositories through their contracts. They do not depend on concrete implementations or other features. The app connects features and chooses which repositories to inject.

## Platform UIs

Android uses Jetpack Compose, web uses React with TypeScript, and iOS uses SwiftUI. Screen state and ViewModels live in shared Kotlin. React components live in the web project and consume the shared Kotlin code through Kotlin/JS.

Shared screen ViewModels extend AndroidX `ViewModel` and run their work in `viewModelScope`. Each platform owns the ViewModel lifetime. Clear the owning `ViewModelStore` when the screen is discarded so pending work and repository subscriptions stop.

## React and Kotlin/JS

Keep JavaScript exports and interop annotations such as `@JsExport` in `webApp/src/jsMain`. The `api`, `implementation` and `feature:*` modules compile for JavaScript without depending on the shape of the TypeScript API. This lets the shared models evolve independently, at the cost of maintaining explicit web mappings.

- Reuse `ScreenStore<Snapshot, Actions>` for subscriptions, snapshot caching and cleanup. Give each screen instance its own store. Repeated reads must return the same snapshot until the shared state changes.
- For each screen, provide a factory, a typed snapshot of the data React needs and actions that delegate to the shared ViewModel. Keep business rules and presentation logic in shared Kotlin. For Accounts, this includes search, refresh and retry.
- Generate TypeScript declarations from the web exports. Expose read-only arrays and typed values to React. Keep `StateFlow`, coroutine jobs and the ViewModel itself inside Kotlin.
- Create each ViewModel-backed store with [`viewModelScreenStore`](webApp/src/jsMain/kotlin/ViewModelScreenStore.kt). Read snapshots with `useScreenState`. Unsubscribing stops observation and preserves screen state. Call `close()` when the owner discards the store to clear its AndroidX `ViewModelStore`.
- Test that mirrored web enums stay in sync with their shared counterparts. Exercise the compiled bridge through the React browser tests.

The Accounts implementation uses [a store factory and actions](webApp/src/jsMain/kotlin/AccountsStore.kt), [snapshot mappings](webApp/src/jsMain/kotlin/AccountsSnapshot.kt), the [generic store](webApp/src/jsMain/kotlin/ScreenStore.kt) and the [React hook](webApp/src/useScreenState.ts).

## Web authentication

Use a single browser origin for React, Spring OAuth and the REST API. Spring handles Google Login and owns the session. The browser manages the session cookie. The shared client restores the session through `GET /api/mobile/profile` and signs out through `POST /api/mobile/logout` with a CSRF token.

For local development, run these commands from `webApp` in separate terminals.

1. `npm run dev:backend` builds and starts the Spring JAR from the sibling `accountPal-server/build/libs` directory on `127.0.0.1:18082`. Spring reads the development Google and Supabase settings from the sibling `accountpal/.env` and applies pending Flyway migrations. Set `JAVA_21_HOME` to select a JDK explicitly.
2. `npm run dev` builds the shared library and serves React at [http://localhost:8080](http://localhost:8080). Use this exact origin for the registered Google callback at `http://localhost:8080/login/oauth2/code/google`.

The [Vite proxy](webApp/vite.config.ts) preserves the browser's Host header so Spring generates the registered callback URL. React handles `/login?error`. Keep the backend credentials out of Vite and the web bundle.

## Data access

Inject repositories through the shared contracts. The Web app uses the same Ktor client for authentication, Accounts and Transactions. Transaction forms load account choices from the same Accounts repository as the listing. A failed request never falls back to sample data.

Keep the full original transaction in Kotlin for edit and delete requests. Send amounts as integer paisa and preserve the server's exact deletion timestamp for Undo.

## Test fixtures

Keep the fake repositories, `InMemoryDatabase` and `TransactionRecord` in [the shared test fixtures](implementation/src/commonTest/fixtures). Only `implementation:commonTest` and `webApp:jsTest` compile these sources. Give each test a fresh database and share it between the two repositories when testing account and transaction interactions.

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
