# AccountPal Server

This Spring Boot application serves the AccountPal REST API, handles Google sign-in and stores ledger data in PostgreSQL. The React client runs separately during development.

## Project structure

| Path | Responsibility |
| --- | --- |
| [`src/main/kotlin`](src/main/kotlin) | Kotlin and Spring services, account and transaction logic, and PostgreSQL access through `JdbcClient` |
| [`src/main/kotlin/dev/cwd/accountpal/mobile`](src/main/kotlin/dev/cwd/accountpal/mobile) | REST controllers and session handling for web and mobile clients |
| [`src/test/kotlin`](src/test/kotlin) | Server tests, including PostgreSQL integration tests |
| [`src/main/resources/db/migration`](src/main/resources/db/migration) | Flyway SQL migrations |

## Configure each environment

Use the development Supabase database and Google OAuth client on your computer. Use production credentials on the Pi or VPS. Run local development commands from `server/`, where `gradlew` and `compose.yaml` are located.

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

`ACCOUNTPAL_PORT` sets Docker's published port and defaults to `8080`. Spring Boot reads the database and Google credentials from `.env` during local development. Docker passes them to the container at startup. Keep the development `.env` in `server/` and the production `.env` in the deployment directory. Git and the Docker build context exclude it. [Spring Boot configuration](src/main/resources/application.properties) · [Git ignore rules](.gitignore) · [Docker build exclusions](.dockerignore)

Flyway applies pending migrations to the `accountpal` schema at startup. The database named in your `.env` is where the app reads and writes accounts and transactions. [Migrations](src/main/resources/db/migration)

### Inbox extraction

Development and production use [ExpenseExtractor](src/main/kotlin/dev/cwd/accountpal/imports/ExpenseExtractor.kt) whenever SMS imports are enabled. [SmsWorker](src/main/kotlin/dev/cwd/accountpal/imports/SmsWorker.kt) uses it directly. A provider failure leaves the alert queued for retry. [FixtureExtractor](src/test/kotlin/dev/cwd/accountpal/imports/FixtureExtractor.kt) is a test helper and is excluded from both application JARs.

Set `ACCOUNTPAL_SMS_ENABLED=true` in the container environment to enable imports. Configure a stable `ACCOUNTPAL_SMS_KEY` and the provider's `ACCOUNTPAL_AI_API_KEY` first. Enabling imports also processes existing queued alerts in that database.

For native Android development, configure those keys in `server/.env` and run `INBOX_MODE=live androidApp/scripts/dev-backend.sh` from the sibling KMP project. The script defaults to imports off. Live mode sends redacted alert text to the configured provider, including synthetic messages. Run `./gradlew test --tests '*SmsTests'` in the server project to test extraction without a provider call.

### Google login

In each Google Cloud project, open **Google Auth Platform → Clients**, select the **Web application** client, and enter the matching URL under **Authorized redirect URIs**. If you change the browser-facing host or port, update the callback to match. [Spring Security Google login](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/core.html)

| Google Cloud project | Authorized redirect URI |
| --- | --- |
| Development | `http://localhost:8080/login/oauth2/code/google` |
| Production (Pi over Tailscale) | `https://accountpal.tail5a5ebd.ts.net/login/oauth2/code/google` |

### Assign an existing ledger after upgrading

On startup, Flyway applies [V4](src/main/resources/db/migration/V4__add_ledger_ownership.sql) automatically. Existing rows are hidden until an owner claims them. New entries belong to the signed-in user immediately. Skip the manual assignment for an empty database.

1. Sign in as the ledger owner and copy `googleId` from the authenticated response to `GET /api/mobile/profile`.
2. Open the matching Supabase project's **SQL Editor**. Paste the assignment script, fill in `owner_google_id` in the editor, and run the whole block before creating accounts with the same names. It assigns only unclaimed accounts and transactions, including deleted transactions, in one database transaction. [Assignment script](src/main/resources/db/manual/assign_existing_ledger.sql)
3. Refresh **Accounts** and **Transactions** to see the assigned ledger.

## Local development

### Set up and run

Install a **Java 21 JDK**, clone the repository, and configure the development credentials and Google callback above. Use the included Gradle wrapper for the project's Gradle version. [Java toolchain](build.gradle.kts) · [Gradle wrapper](gradle/wrapper/gradle-wrapper.properties)

```sh
java -version
./gradlew bootRun
```

Check [the session endpoint](http://localhost:8080/api/mobile/csrf) for a JSON response. The server runs without a bundled frontend. Press `Ctrl+C` in the terminal to stop the app. To use another local development port on macOS or Linux, run `SERVER_PORT=9090 ./gradlew bootRun`. [Spring Boot environment variables](https://docs.spring.io/spring-boot/reference/features/external-config.html)

### Run from IntelliJ IDEA

1. Open the `server/` directory as a Gradle project.
2. Set the **Project SDK** and **Gradle JVM** to Java 21. Use the Gradle wrapper as the Gradle distribution.
3. Run the Gradle task `bootRun` from the Gradle tool window or create a Gradle run configuration for that task. The task uses the `server/` directory as its working directory and reads `.env` there. [IntelliJ Gradle setup](https://www.jetbrains.com/help/idea/gradle.html) · [AccountPal bootRun configuration](build.gradle.kts)

### Build and test

```sh
./gradlew build
```

Docker is required for the PostgreSQL integration tests. Testcontainers skips them when Docker is unavailable.

### Build and release a server ZIP

The [local release script](../scripts/release-server.sh) builds the web client and server on your Mac. Run the commands in this section from `server/`. See the [root README](../README) for the equivalent commands from the monorepo root.

#### Prepare the Mac

Install JDK 21, Node.js with npm, Chrome, Docker with Compose 2.30 or newer, `zip`, `unzip` and `shasum`. Start Docker for the PostgreSQL tests. Set `JAVA_21_HOME` to choose a JDK explicitly.

#### Configure publishing credentials

Publishing requires Git push access to `dhavalshah05/AccountPal` and [GitHub CLI](https://cli.github.com/). Git pushes the tag using `origin`. The script reads `GH_TOKEN` from `scripts/.env` and passes it only to GitHub CLI commands. Your usual GitHub CLI login stays unchanged.

From `server/`, copy the [template](../scripts/.env.example) if needed and set owner-only permissions.

```sh
cp -n ../scripts/.env.example ../scripts/.env
chmod 600 ../scripts/.env
```

Edit `../scripts/.env` and put the token after `GH_TOKEN=` on a single line without quotes or spaces. Use a fine-grained token limited to AccountPal with **Contents** set to **Read and write**. The token is stored in plaintext. Git ignores this file. Keep credentials out of the example file. The ZIP contains the server's `.env.example` only.

#### Build or publish

Choose one of these commands. Replace the example version with three numbers, without a leading `v`. The publish command always rebuilds and tests the selected commit.

```sh
../scripts/release-server.sh --build-only 1.2.3  # Local ZIP only, no GitHub login required
../scripts/release-server.sh 1.2.3               # Build and publish a new version
```

Publish from a clean `main` checkout after pushing your source changes. The script rejects existing local or remote tags and duplicate GitHub releases. It confirms that `main` still matches the original commit and GitHub before tagging.

The build installs locked frontend dependencies, builds React, runs Playwright and Kotlin/JS tests and passes the production `dist` directory to [Gradle](build.gradle.kts). Both revision fields in the JAR manifest record the monorepo commit. [Server release tests](src/test/kotlin/dev/cwd/accountpal/PackagedWebTests.kt) exercise the bundled app with temporary PostgreSQL and a local OAuth stub.

The ZIP and checksum are written under `build/packages/`. The script extracts the ZIP, compares its JAR with the tested build and validates Compose using the example environment. The ZIP contains only these files.

```text
compose.yaml
start-docker.sh
.env.example
VERSION
deploy/accountpal.jar
```

Use the [deployment instructions](#production-on-linux-with-docker) to install a published ZIP. The Compose project name is fixed at `accountpal`, so starting another copy on the same Docker host can replace the running service.

#### If publication stops after tagging

Keep the verified files in `build/packages/`. Check `git show server-v1.2.3`, the remote tag and [GitHub Releases](https://github.com/dhavalshah05/AccountPal/releases) before retrying. If only the tag push failed, push that same tag after resolving the error. If the remote tag already points at the tested commit and no release or draft exists, finish the upload using the original files.

```sh
GH_TOKEN=$(sed -n 's/^GH_TOKEN=//p' ../scripts/.env) \
  gh release create server-v1.2.3 build/packages/accountpal-server-v1.2.3.zip \
    build/packages/accountpal-server-v1.2.3.zip.sha256 \
    --repo dhavalshah05/AccountPal --verify-tag --generate-notes --title "AccountPal Server 1.2.3"
```

If GitHub created a draft, inspect its attachments and complete it using those same files. Use a new version for changed code. Publishing does not deploy to the Pi.

## Production on Linux with Docker

The [deployment script](../scripts/deploy-server.sh) contains both the Mac and Linux commands. Each run sends the Linux commands to Bash over SSH. The host downloads public release assets directly from GitHub. It needs no installed deployment script, AccountPal management service, source checkout, build tools or publishing credentials.

### Production on the Pi

AccountPal runs in a dedicated Linux container on the Pi. The migration to ZIP releases is complete. The old checkout, `accountpal-deploy.socket`, `accountpal-deploy@.service`, SSH command handler and Git release script were removed. The `accountpal-deploy` **user** remains in use.

- Connect over Tailscale. SSH permits this account from the Tailscale IPv4 range `100.64.0.0/10`. Password login and non-interactive Bash commands are enabled. There is no forced command. Forwarding and terminal allocation are disabled.
- The user belongs to the `docker` group. On the Pi, `root:accountpal-deploy` owns both `/opt/accountpal` (mode `0775`) and the shared `.env` (mode `0640`). The deployment account can read the configuration and write release directories.
- [Compose](compose.yaml) runs the Java 21 container with a read-only JAR mount and a loopback port. Docker restarts it unless it was explicitly stopped.

The verified layout immediately after migration was

```text
/opt/accountpal/
├── .env
├── current -> releases/v1.0.1
├── previous -> releases/legacy
├── deployment.log
└── releases/
    ├── v1.0.1/
    │   ├── .env -> ../../.env
    │   ├── compose.yaml
    │   ├── start-docker.sh
    │   └── deploy/accountpal.jar
    └── legacy/
        ├── .env -> ../../.env
        ├── compose.yaml
        ├── start-docker.sh
        └── deploy/accountpal.jar
```

The tree shows the runtime files. Keep `VERSION`, `.verified` and any `.successful` markers alongside them. The legacy JAR is an independent copy of the last build from the Git checkout. Later deployments move `previous` to the most recent distinct working version. Always check `status` before rollback.

### Set up a fresh VPS

These commands target an empty **Debian or Ubuntu** VPS. Use an administrator session on the new host for steps 1–3. Skip these steps on the configured Pi. A fresh installation needs no Git checkout, legacy backup, management service or copy of the Mac's credentials.

#### 1. Install the runtime tools

Install Docker Engine and the Compose plugin using the official [Debian](https://docs.docker.com/engine/install/debian/) or [Ubuntu](https://docs.docker.com/engine/install/ubuntu/) instructions. Use Compose 2.30 or newer for the raw environment file format. Then run

```sh
sudo apt-get update
sudo apt-get install -y openssh-server bash ca-certificates curl unzip coreutils util-linux diffutils
sudo systemctl enable --now docker
sudo docker info --format '{{.ServerVersion}}'
sudo docker compose version --short
df -h /opt
```

Reserve at least 256 MiB free for the deployment check, plus space for the Java image and retained releases. Allow outbound connections to GitHub release assets, Docker Hub, the production database and Google.

#### 2. Prepare the deployment account

Restrict SSH access to a private network or trusted source addresses before allowing password login. Keep your administrator session open until the new login is verified. The [Docker group grants root-level privileges](https://docs.docker.com/engine/install/linux-postinstall/) with a standard rootful daemon. Use a trusted, dedicated account with a unique password.

```sh
sudo useradd --create-home --user-group --shell /bin/bash accountpal-deploy
sudo passwd accountpal-deploy
sudo usermod -aG docker accountpal-deploy
sudo install -d -o root -g accountpal-deploy -m 0770 /opt/accountpal
sudo ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub
```

The script needs SSH password authentication for this account and permission to execute `bash -s`. If the provider disables password login, have the administrator scope any exception to this account and trusted network. Keep forwarding and PTY allocation disabled where practical. Check changes with `sudo sshd -t` before applying them. See [OpenSSH server settings](https://man.openbsd.org/sshd_config). Sign in through a new session to pick up Docker group membership.

#### 3. Configure the application and HTTPS

Create the private production file once. These commands preserve existing contents. Use your preferred editor to fill in the settings from [the template](.env.example) and [environment guide](#configure-each-environment).

```sh
sudo touch /opt/accountpal/.env
sudo chown root:accountpal-deploy /opt/accountpal/.env
sudo chmod 0640 /opt/accountpal/.env
sudoedit /opt/accountpal/.env
```

Set the production database URL, username, password and Google client ID and secret. Keep the same SMS encryption key if moving an installation with queued messages. Back up the database before deploying a release with migrations.

Point the new hostname at the VPS and configure a TLS certificate and HTTPS reverse proxy on the same host. Forward requests to `http://127.0.0.1:8080`, replacing `8080` if you set `ACCOUNTPAL_PORT`. Register the exact public callback in [Google Cloud](#google-login) and set the same URL in the production `.env`. Replace the example hostname with yours.

```dotenv
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_REDIRECTURI=https://your-server.example.com/login/oauth2/code/google
```

#### 4. Connect from the Mac

Install `sshpass`. From the monorepo root, create the private file if needed and restrict its permissions.

```sh
cp -n scripts/.env.example scripts/.env
chmod 600 scripts/.env
```

Set `DEPLOY_HOST`, `DEPLOY_PORT`, `DEPLOY_USER`, `DEPLOY_PASSWORD`, `DEPLOY_DIRECTORY` and `DEPLOY_KEEP_RELEASES` following the [root README](../README). Check the destination before each deployment, especially when switching between the Pi and a VPS. The publishing token stays on the Mac.

Connect once with the same host, port and user. Compare the ED25519 fingerprint with the one printed in step 2 before accepting it into `~/.ssh/known_hosts`. The command checks Docker access and the directory permissions without printing secrets.

```sh
ssh -F /dev/null -T -p 22 -o PreferredAuthentications=password -o HostKeyAlgorithms=ssh-ed25519 accountpal-deploy@your-server.example.com \
  'docker info >/dev/null && docker compose version && test -w /opt/accountpal && test -r /opt/accountpal/.env'
```

### Deploy and verify

From the **monorepo root on the Mac**, run the read-only checks first. `check` verifies prerequisites, required settings and the existing JAR mount. `status` reports the release links, container mount and HTTP health.

```sh
./scripts/deploy-server.sh check
./scripts/deploy-server.sh status
```

On a fresh VPS, expect `check` to report no mounted JAR. Before the first deployment, `status` shows no release links and the app will normally be unhealthy. Choose a [published server version](https://github.com/dhavalshah05/AccountPal/releases) without the tag prefix. The example installs `server-v1.0.1`. Expect brief downtime when replacing an existing container.

```sh
./scripts/deploy-server.sh 1.0.1
./scripts/deploy-server.sh status
```

On first download the script checks the ZIP's SHA-256, file list, version and JAR. The startup script and Compose file must match the Mac checkout. If they differ, review the changes and use the matching trusted checkout. The script stores extracted files under `releases/v1.0.1/`, links the shared `.env`, checks Compose and runs the packaged [startup script](start-docker.sh). Redeploying a cached version verifies the saved file hashes and recreates the container, which also applies changes to `.env`.

The script checks the mounted JAR, homepage, JavaScript asset and a signed-out HTTP 401 from `/api/mobile/profile` before updating the release links. Confirm that `status` reports the requested version, its mounted JAR and healthy HTTP status. Check Google sign-in and sign-out through the public HTTPS URL. The script keeps three successful numbered releases by default and preserves the Pi's legacy backup separately.

### Recover or inspect a deployment

On a fresh VPS the first successful deployment creates `current`. The first successful upgrade to a different version creates `previous`. If an upgrade fails to start or pass health checks, the script attempts to restart the working version and returns an error. To switch back manually from the Mac, first confirm that `status` lists the version you want under `previous`, then run

```sh
./scripts/deploy-server.sh rollback
./scripts/deploy-server.sh status
```

Rollback reuses the previous files and the current production `.env`. It does **not** undo Flyway migrations. Check database compatibility before switching versions. After a failed recovery or interrupted SSH session, inspect `status` from the Mac. On the host, use the deployment directory and the fixed Compose project name to inspect logs.

```sh
cd /opt/accountpal
tail -n 50 deployment.log
docker compose --env-file /dev/null -p accountpal ps
docker compose --env-file /dev/null -p accountpal logs --tail 100 accountpal
```

### Android builds

| Build | App name | Android application ID | API |
| --- | --- | --- | --- |
| Trial and debug | AccountPal Dev | `dev.cwd.accountpal.rn` | `https://localhost:8443/api/mobile` |
| Release | AccountPal | `dev.cwd.accountpal` | `https://accountpal.tail5a5ebd.ts.net/api/mobile` |

The trial updates the existing development installation. Dev has a blue icon with an orange corner. The two application IDs keep sessions and offline queues separate. Only the trial build packages the development certificate. Both apps import expenses through Android sharing without requesting SMS access.

For release, set `ORG_GRADLE_PROJECT_productionGoogleWebClientId` to the production **web** OAuth client ID. From `mobile-rn/android`, run `./gradlew :app:assembleRelease` with Java 21. Without this property the unsigned APK can be inspected but Google sign-in is disabled. The production build never uses the development Google client ID. Before distribution, sign the release with your permanent signing key and register the package and certificate SHA-1 as an Android OAuth client in the same Google project. The server must also have the mobile endpoints and [V7](src/main/resources/db/migration/V7__persistent_mobile_login.sql).

### Mobile sign-in

Sign in with Google once after upgrading. The mobile backend returns a session cookie and a separate random credential for this installation. Android encrypts both with a Keystore key. The server stores the credential hash, Google subject and email in the environment's database. When the Spring session expires, the app or SMS worker can exchange the credential once for a new session and a rotated credential. Each exchange starts a new 90-day window. Signing out revokes that installation's renewal and clears the local login. Browser login is unchanged.

### Test the React Native Android app

The separate **AccountPal Dev** app uses React Native 0.88, Fabric, Hermes and a code-generated Android TurboModule. Spring manages login sessions and provides the mobile ledger API. The installable trial APK includes its JavaScript bundle, so the phone only needs the connection to the HTTPS development backend.

1. Register the Android package `dev.cwd.accountpal.rn` with the development Google OAuth project and the SHA-1 of your Android debug signing key. The build reads the web client ID from the development `.env`.
2. From `mobile-rn`, run `npm ci`. From the `server/` directory, start `scripts/react-native-trial server` with Java 21 and leave it running.
3. Run `scripts/react-native-trial build` with Java 21, then `scripts/react-native-trial install` with your Android phone connected over ADB. The default APK targets arm64. Set `ANDROID_ABI=x86_64` for an x86_64 emulator or `ANDROID_SERIAL` to choose between connected devices.
4. Open **AccountPal Dev** and sign in. Overview shows closing balances, Entries handles transfers and undo, and Accounts opens ledgers and account settings. The app uses the development database configured in `server/.env`.

Run `npm test -- --runInBand` and `npx tsc --noEmit` from `mobile-rn` to check the React Native client.

### Review SMS expenses locally

Use the development Supabase project in `.env`. The trial server runs Flyway (including [V5](src/main/resources/db/migration/V5__sms_imports.sql) and [V6](src/main/resources/db/migration/V6__distinguish_live_sms_receipts.sql)), enables SMS processing, and serves the API on loopback over HTTP on port 8080 and HTTPS on port 8443.

1. Set `ACCOUNTPAL_AI_API_KEY` in the ignored `.env` to a client key for the home AI proxy. Set `ACCOUNTPAL_SMS_KEY` once to the output of `openssl rand -hex 32`. Keep this encryption key stable while messages are queued. The optional model and endpoint settings are in [.env.example](.env.example).
2. Start, build and install the trial as above. Sign in on the phone. After reconnecting a phone, run `adb reverse tcp:8443 tcp:8443` again.
3. In Messages, select a single expense alert and share it as **plain text** to **AccountPal Dev**. For a synthetic test, use “INR 125.50 spent at Cafe using Example Bank card XX1234 Ref 123456789012”. Choosing the app immediately queues the full text without an import prompt or content checks. Share only messages you intend to send to the backend.
4. Review the suggested date, amount, credit account (payment source) and debit account (expense) in the Android Inbox. Approve once or ignore. Leave **Remember choices** selected to reuse the payment source and merchant mappings. Change or forget mappings in the app. Sharing the same SMS again should produce no new transaction.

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
