# AccountPal

AccountPal is a personal accounting web app. Enter a transaction once by choosing its credit and debit accounts. The entry appears in Transactions and in both account ledgers.

## Project structure

| Path | Responsibility |
| --- | --- |
| [`src/main/kotlin`](src/main/kotlin) | Kotlin and Spring services, account and transaction logic, and PostgreSQL access through `JdbcClient` |
| [`ui-vaadin`](ui-vaadin) | Vaadin views and the Spring Boot application entry point |
| [`src/main/resources/db/migration`](src/main/resources/db/migration) | Flyway SQL migrations |

## Supabase configuration

Use this setup on your development machine and on the Linux server. Run commands from the repository root, where `gradlew` and `compose.yaml` are located.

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
   ```

`ACCOUNTPAL_PORT` sets Docker's published port and defaults to `8080`. Spring Boot reads the three database settings from `.env` during local development. Docker passes them to the container at startup. Keep the real `.env` in each checkout. Git and the Docker build context exclude it. [Spring Boot configuration](ui-vaadin/src/main/resources/application.properties) · [Git ignore rules](.gitignore) · [Docker build exclusions](.dockerignore)

Flyway applies pending migrations to the `accountpal` schema at startup. The database named in your `.env` is where the app reads and writes accounts and transactions. [Migrations](src/main/resources/db/migration)

## Local development

### Google login

Add the development web client's `ACCOUNTPAL_GOOGLE_CLIENT_ID` and `ACCOUNTPAL_GOOGLE_CLIENT_SECRET` to the repository-root `.env`. Register `http://localhost:8080/login/oauth2/code/google` as an authorized redirect URI in that client's Google Cloud settings. If you change the browser port, register the matching callback URL. [Spring Security Google login](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/core.html)

Sign in and open **Profile** to see your email and Google user ID or to sign out. Each Google user has a private ledger. Flyway migration V4 adds ownership to accounts and transactions. On a database with existing entries, those rows are hidden until assigned.

To assign the old ledger, open the SQL Editor for that Supabase project after V4 has run. Paste [the assignment script](src/main/resources/db/manual/assign_existing_ledger.sql), enter the owner's Google user ID between the empty quotes, and run the whole block before creating accounts with the same names. It assigns only unclaimed rows, including deleted transactions, in a single transaction. Refresh the Accounts and Transactions views after it succeeds.

### Set up and run

Install a **Java 21 JDK**, clone the repository, and configure Supabase as described above. Use the included Gradle wrapper for the project's Gradle version. [Java toolchain](ui-vaadin/build.gradle.kts) · [Gradle wrapper](gradle/wrapper/gradle-wrapper.properties)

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

To package just the executable production JAR, run `./gradlew :ui-vaadin:bootJar`. The JAR is written to `ui-vaadin/build/libs/`. [Vaadin production packaging](https://vaadin.com/docs/latest/getting-started/starters/gradle#building-for-production)

## Production on Linux with Docker

### Prepare the server

1. Install Docker Engine and the Compose plugin **2.30 or newer**. Check them with `docker version` and `docker compose version`. [Install Docker Compose on Linux](https://docs.docker.com/compose/install/linux/) · [Compose env file format](https://docs.docker.com/reference/compose-file/container-spec/#format)
2. Clone the repository on the server and create its own `.env` using the Supabase setup above.
3. Set `ACCOUNTPAL_PORT=9090` in `.env` if you want to publish a different host port. Leave it at `8080` for the default.

### Build and start

```sh
./start-docker.sh
```

The [Dockerfile](Dockerfile) builds the Vaadin production JAR and runs it with Java 21. The [startup script](start-docker.sh) reads the host port and starts the app through Compose. Compose passes the database credentials as literal values, including characters such as `$`. On the first build, Docker downloads the Java base images and Gradle dependencies. The startup logs report when Vaadin is running in production mode.

### Open the app

Docker publishes the app on the server's localhost address. Open it on the server at `http://127.0.0.1:8080/transactions` with the default port. To access it privately from your computer, run the following command there, replacing `user@linux-host` with your SSH login. Keep the tunnel running while you use the app. [SSH port forwarding](https://man.openbsd.org/ssh#L)

```sh
ssh -N -L 127.0.0.1:8080:127.0.0.1:8080 user@linux-host
```

Open [Transactions](http://127.0.0.1:8080/transactions) on your computer. If you set `ACCOUNTPAL_PORT=9090`, replace the last `8080` in the SSH command with `9090`. The first port is the one you open in your browser.

### Update, check logs, and stop

| Task | Command |
| --- | --- |
| Deploy the latest version | `git pull` followed by `./start-docker.sh` |
| Apply a change to `.env` | `./start-docker.sh` |
| Check container status | `docker compose --env-file /dev/null ps` |
| Follow app logs | `docker compose --env-file /dev/null logs -f accountpal` |
| Stop the app | `docker compose --env-file /dev/null down` |

Compose restarts the app after a crash or Docker restart unless you stopped it. Transactions and accounts are stored in Supabase and remain there across container updates. [Compose configuration](compose.yaml)

### Start with Docker Engine alone

If the server has Docker Engine without Compose, the same script can build and start a named container using your `.env`.

```sh
./start-docker.sh --engine-only
```

Use `docker logs -f accountpal` to check startup and `docker stop accountpal` to stop it. To deploy a new version or apply a change to `.env`, stop and remove the existing container with `docker stop accountpal` and `docker rm accountpal`, then rerun the script with `--engine-only`. [Startup script](start-docker.sh)
