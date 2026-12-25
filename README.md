# AccountPal

AccountPal is a personal accounting web app. Sign in with Google to open your own ledger. Enter a transaction once by choosing its credit and debit accounts. The entry appears in Transactions and in both account ledgers.

## Project structure

| Path | Responsibility |
| --- | --- |
| [`src/main/kotlin`](src/main/kotlin) | Kotlin and Spring services, account and transaction logic, and PostgreSQL access through `JdbcClient` |
| [`ui-vaadin`](ui-vaadin) | Vaadin views and the Spring Boot application entry point |
| [`src/main/resources/db/migration`](src/main/resources/db/migration) | Flyway SQL migrations |

## Configure each environment

Use the development Supabase database and Google OAuth client on your computer. Use the production database and client on the Pi. Run commands from the repository root, where `gradlew` and `compose.yaml` are located.

1. Open your Supabase project, choose **Connect**, and select **Session pooler**. Copy its host and database username. Use the database password you set for the project. [Supabase connection guide](https://supabase.com/docs/guides/database/connecting-to-postgres#shared-pooler-session-mode)
2. If the checkout has no `.env` yet, create one from the template.

   ```sh
   cp .env.example .env
   ```

3. Replace the placeholders with your settings. Enter values without surrounding quotes.

   ```dotenv
   ACCOUNTPAL_DB_URL=jdbc:postgresql://your-pooler-host:5432/postgres?sslmode=require
   ACCOUNTPAL_DB_USERNAME=postgres.your-project-ref
   ACCOUNTPAL_DB_PASSWORD=your-database-password
   ACCOUNTPAL_PORT=8080
   ACCOUNTPAL_GOOGLE_CLIENT_ID=your-google-web-client-id
   ACCOUNTPAL_GOOGLE_CLIENT_SECRET=your-google-web-client-secret
   ```

`ACCOUNTPAL_PORT` sets Docker's published port and defaults to `8080`. Spring Boot reads the database and Google credentials from `.env` during local development. Docker passes them to the container at startup. Keep the real `.env` in each checkout. Git and the Docker build context exclude it. [Spring Boot configuration](ui-vaadin/src/main/resources/application.properties) · [Git ignore rules](.gitignore) · [Docker build exclusions](.dockerignore)

Flyway applies pending migrations to the `accountpal` schema at startup. The database named in your `.env` is where the app reads and writes accounts and transactions. [Migrations](src/main/resources/db/migration)

### Google login

In each Google Cloud project, open **Google Auth Platform → Clients**, select the **Web application** client, and enter the matching URL under **Authorized redirect URIs**. If you change the browser-facing host or port, update the callback to match. [Spring Security Google login](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/core.html)

| Google Cloud project | Authorized redirect URI |
| --- | --- |
| Development | `http://localhost:8080/login/oauth2/code/google` |
| Production (Pi over Tailscale) | `https://accountpal.tail5a5ebd.ts.net/login/oauth2/code/google` |

### Assign an existing ledger after upgrading

On startup, Flyway applies [V4](src/main/resources/db/migration/V4__add_ledger_ownership.sql) automatically. Existing rows are hidden until an owner claims them. New entries belong to the signed-in user immediately. Skip the manual assignment for an empty database.

1. Sign in to the upgraded app as the ledger owner and copy the **Google user ID** from **Profile**.
2. Open the matching Supabase project's **SQL Editor**. Paste the assignment script, fill in `owner_google_id` in the editor, and run the whole block before creating accounts with the same names. It assigns only unclaimed accounts and transactions, including deleted transactions, in one database transaction. [Assignment script](src/main/resources/db/manual/assign_existing_ledger.sql)
3. Refresh **Accounts** and **Transactions** to see the assigned ledger. You can sign out from **Profile**.

## Local development

### Set up and run

Install a **Java 21 JDK**, clone the repository, and configure the development credentials and Google callback above. Use the included Gradle wrapper for the project's Gradle version. [Java toolchain](ui-vaadin/build.gradle.kts) · [Gradle wrapper](gradle/wrapper/gradle-wrapper.properties)

```sh
java -version
./gradlew :ui-vaadin:bootRun
```

Open [Transactions](http://localhost:8080/transactions) or [Accounts](http://localhost:8080/accounts). Press `Ctrl+C` in the terminal to stop the app. To use another local development port on macOS or Linux, run `SERVER_PORT=9090 ./gradlew :ui-vaadin:bootRun`. [Spring Boot environment variables](https://docs.spring.io/spring-boot/reference/features/external-config.html)

### Run from IntelliJ IDEA

1. Open the repository root as a Gradle project.
2. Set the **Project SDK** and **Gradle JVM** to Java 21. Use the Gradle wrapper as the Gradle distribution.
3. Run the Gradle task `:ui-vaadin:bootRun` from the Gradle tool window or create a Gradle run configuration for that task. The task uses the repository root as its working directory and reads `.env` there. [IntelliJ Gradle setup](https://www.jetbrains.com/help/idea/gradle.html) · [AccountPal bootRun configuration](ui-vaadin/build.gradle.kts)

### Build and test

```sh
./gradlew build
```

### Prepare a production release

On your development machine, build the source you intend to release:

```sh
./gradlew :ui-vaadin:test :ui-vaadin:bootJar
```

The `bootJar` task packages the production frontend and server, then automatically copies the executable JAR from `ui-vaadin/build/libs/` to `deploy/accountpal.jar`. Commit that file with the corresponding source changes and include both in `releases/production`. The Pi receives the JAR on its next Git pull. [Gradle build configuration](ui-vaadin/build.gradle.kts) · [Vaadin production packaging](https://vaadin.com/docs/latest/getting-started/starters/gradle#building-for-production)

## Production on Linux with Docker

### Prepare the server

1. Install Docker Engine and the Compose plugin **2.30 or newer**. Check them with `docker version` and `docker compose version`. [Install Docker Compose on Linux](https://docs.docker.com/compose/install/linux/) · [Compose env file format](https://docs.docker.com/reference/compose-file/container-spec/#format)
2. Clone the repository on the server, check out `releases/production`, and create its own `.env` with the production Supabase and Google credentials.
3. Set `ACCOUNTPAL_PORT=9090` in `.env` if you want to publish a different host port. Leave it at `8080` for the default.
4. For the Pi deployment, add the following line to the Pi's `.env` so Spring sends the external HTTPS callback to Google when Docker receives HTTP from the proxy. [Spring OAuth client settings](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/core.html#oauth2login-boot-property-mappings) · [Spring Boot environment variable names](https://docs.spring.io/spring-boot/reference/features/external-config.html#features.external-config.typesafe-configuration-properties.relaxed-binding.environment-variables)

   ```dotenv
   SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_REDIRECTURI=https://accountpal.tail5a5ebd.ts.net/login/oauth2/code/google
   ```

### Pull and start on the Pi

```sh
git pull --ff-only && ./start-docker.sh
```

The startup script reads the host port and recreates the container so it opens the JAR from the new checkout. Compose mounts `deploy/accountpal.jar` read-only in a Java 21 runtime container and loads credentials from the Pi's `.env`. Docker downloads the runtime image on first use. Look for `Vaadin is running in production mode` and `Started AccountpalApplicationKt` in the startup logs. [Startup script](start-docker.sh) · [Compose configuration](compose.yaml)

### Open the app

Connect your device to Tailscale, open the Pi's Transactions page, and select **Sign in with Google**. After Google returns you to AccountPal, open **Profile** to confirm the account. If this is the first deployment of V4 over an existing ledger, complete the assignment above. [Production Transactions](https://accountpal.tail5a5ebd.ts.net/transactions) · [Assign an existing ledger](#assign-an-existing-ledger-after-upgrading)

### Update, check logs, and stop

| Task | Command |
| --- | --- |
| Deploy the latest version | `git pull --ff-only && ./start-docker.sh` |
| Apply a change to `.env` | `./start-docker.sh` |
| Check container status | `docker compose --env-file /dev/null ps` |
| Follow app logs | `docker compose --env-file /dev/null logs -f accountpal` |
| Stop the app | `docker compose --env-file /dev/null down` |

Compose restarts the app after a crash or Docker restart unless you stopped it. Transactions and accounts are stored in Supabase and remain there across container updates. [Compose configuration](compose.yaml)

### Start with Docker Engine alone

If the server has Docker Engine without Compose, the same script can start a named container using the committed JAR and your `.env`.

```sh
./start-docker.sh --engine-only
```

Use `docker logs -f accountpal` to check startup and `docker stop accountpal` to stop it. To deploy a new version or apply a change to `.env`, stop and remove the existing container with `docker stop accountpal` and `docker rm accountpal`, then rerun the script with `--engine-only`. [Startup script](start-docker.sh)

### Android builds

| Build | App name | Android application ID | API |
| --- | --- | --- | --- |
| Trial and debug | AccountPal Dev | `dev.cwd.accountpal.rn` | `https://localhost:8443/api/mobile` |
| Release | AccountPal | `dev.cwd.accountpal` | `https://accountpal.tail5a5ebd.ts.net/api/mobile` |

The trial updates the existing development installation. Dev has a blue icon with an orange corner. The two application IDs keep sessions and offline queues separate. Only the trial build packages the development certificate. Both apps import expenses through Android sharing without requesting SMS access.

For release, set `ORG_GRADLE_PROJECT_productionGoogleWebClientId` to the production **web** OAuth client ID. From `mobile-rn/android`, run `./gradlew :app:assembleRelease` with Java 21. Without this property the unsigned APK can be inspected but Google sign-in is disabled. The production build never uses the development Google client ID. Before distribution, sign the release with your permanent signing key and register the package and certificate SHA-1 as an Android OAuth client in the same Google project. The server must also have the mobile endpoints and [V7](src/main/resources/db/migration/V7__persistent_mobile_login.sql).

### Mobile sign-in

Sign in with Google once after upgrading. The mobile backend returns a session cookie and a separate random credential for this installation. Android encrypts both with a Keystore key. The server stores the credential hash, Google subject and email in the environment's database. When the Spring session expires, the app or SMS worker can exchange the credential once for a new session and a rotated credential. Each exchange starts a new 90-day window. Signing out revokes that installation's renewal and clears the local login. Browser login is unchanged.

### Share an entry to Splitwise on Android

In **Entries**, open an entry’s **⋯** menu and choose **Share to Splitwise**. On first use, tap **Open settings**, enable **Splitwise autofill** under Accessibility, then return to AccountPal and share again. You can disable the service in the same settings.

AccountPal opens Splitwise’s Add Expense screen and selects INR and the entry date, then fills the amount and optional description. Review the details, payer and participants before tapping **Save** in Splitwise. Sharing again opens another draft. Changes in either app do not sync.

The service listens for Splitwise events only. It keeps the selected values in memory for up to 15 seconds and skips the form if the amount or description already has a value. It never taps Save. Splitwise updates can change the screen or field IDs. If autofill fails, enter the details manually.

### Test the React Native Android app

The separate **AccountPal Dev** app uses React Native 0.88, Fabric, Hermes and a code-generated Android TurboModule. Spring manages login sessions and provides the mobile ledger API. The installable trial APK includes its JavaScript bundle, so the phone only needs the connection to the HTTPS development backend.

1. Register the Android package `dev.cwd.accountpal.rn` with the development Google OAuth project and the SHA-1 of your Android debug signing key. The build reads the web client ID from the development `.env`.
2. From `mobile-rn`, run `npm ci`. From the repository root, start `scripts/react-native-trial server` with Java 21 and leave it running.
3. Run `scripts/react-native-trial build` with Java 21, then `scripts/react-native-trial install` with your Android phone connected over ADB. The default APK targets arm64. Set `ANDROID_ABI=x86_64` for an x86_64 emulator or `ANDROID_SERIAL` to choose between connected devices.
4. Open **AccountPal Dev** and sign in. Overview shows closing balances, Entries handles transfers and undo, and Accounts opens ledgers and account settings. The app uses the development database configured in the repository’s `.env`.

Run `npm test -- --runInBand` and `npx tsc --noEmit` from `mobile-rn` to check the React Native client.

### Review SMS expenses locally

Use the development Supabase project in `.env`. The trial server runs Flyway (including [V5](src/main/resources/db/migration/V5__sms_imports.sql) and [V6](src/main/resources/db/migration/V6__distinguish_live_sms_receipts.sql)), enables SMS processing, and listens on loopback for [Vaadin](http://localhost:8080/inbox) and Android HTTPS on port 8443.

1. Set `ACCOUNTPAL_AI_API_KEY` in the ignored `.env` to a client key for the home AI proxy. Set `ACCOUNTPAL_SMS_KEY` once to the output of `openssl rand -hex 32`. Keep this encryption key stable while messages are queued. The optional model and endpoint settings are in [.env.example](.env.example).
2. Start, build and install the trial as above. Sign in on both devices with the same Google account. After reconnecting a phone, run `adb reverse tcp:8443 tcp:8443` again.
3. In Messages, select a single expense alert and share it as **plain text** to **AccountPal Dev**. For a synthetic test, use “INR 125.50 spent at Cafe using Example Bank card XX1234 Ref 123456789012”. Choosing the app immediately queues the full text without an import prompt or content checks. Share only messages you intend to send to the backend.
4. Review the suggested date, amount, credit account (payment source) and debit account (expense) in either Inbox. Refresh the web page after extraction. Approve once or ignore. Leave **Remember choices** selected to reuse the payment source and merchant mappings. Change or forget mappings in either client. Sharing the same SMS again should produce no new transaction.

The app encrypts shared text in the signed-in account’s offline queue. WorkManager retries connection failures. After a session expires, sign in with the original Google account to resume. The backend accepts shared text without content checks, including messages containing OTPs. Only share expenses. It checks for duplicates by payment reference or normalized text. AI suggests fields for review. If it cannot extract the amount, enter it during review. An identical manual share cannot distinguish two payments without distinct references or message text. A server rejection clears that share from the upload queue and leaves a notice in Inbox.

The backend redacts common identifiers and balances and encrypts the queued text. It removes the payload after extraction or dismissal. The home proxy receives the redacted message over LAN HTTP and can log or forward it upstream. Redaction is best effort. Use synthetic data if that exposure is unacceptable.

### On-device expense learning

Open **Inbox → AI learning** in the React Native app. Learning starts automatically for future manual shares on this device. AccountPal queues the original text for upload first. A separate local task scores each share before recording it as an expense example. This task runs in the app process. If Android stops the process before it finishes, that observation can be missed. Upload retries never teach the model a second time.

- **Progress** shows the latest score and how often new expense formats were recognized on first sight. Scores describe model predictions. They never determine whether a message is sent. Practice with **Test SMS** to score text locally without adding it to the training set or upload queue.
- **Review** shows the first prediction for each masked format. Select **All** to review every format. A label correction applies to the whole format. Two different alerts can have the same masked text. Ignoring or approving a draft has no effect on training.
- **Train now** runs early when changes are pending. Otherwise the model retrains after 10 distinct new or corrected formats. Repeated shares of a format increase the share count without overweighting it. Training uses logistic regression with character sequences of length 3–5 and adjacent word pairs. Each run fits the current labels and starter examples from scratch so corrections replace earlier labels.
- **History** shows the last 30 runs. A candidate replaces the active model only if the validation set includes both classes and the candidate has no more total mistakes or OTP false alarms. The separate synthetic test set on Progress is excluded from model selection. Formats matching training data are excluded from evaluation. These small synthetic sets cannot establish real-world precision or safety.
- **Pause** stops recording new examples without changing expense imports. **Reset learning** erases this account’s local training data, corrections and learned weights, restores the starter model and preserves the pause setting.

The learning store uses the Android Keystore encryption already used for the upload queue. It retains masked formats, labels, scores, counts, timestamps, training history and model weights per account. Only a fixed vocabulary and placeholders survive masking. This store is separate from the original message in the upload queue. No SMS permissions, background inbox scanning or model uploads are required.

Run `./gradlew :app:testDebugUnitTest` from `mobile-rn/android` to test learning on synthetic inputs. Run `npm test -- --runInBand` and `npx tsc --noEmit` from `mobile-rn` for the dashboard and app.
