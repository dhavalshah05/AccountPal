import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
	kotlin("jvm") version "2.4.21"
	kotlin("plugin.spring") version "2.4.21"
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "dev.cwd"
version = "0.0.1-SNAPSHOT"

repositories {
	mavenCentral()
}

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
	implementation("tools.jackson.module:jackson-module-kotlin")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	runtimeOnly("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")

	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
	compilerOptions {
		freeCompilerArgs.addAll("-Xjsr305=strict")
	}
}

val webDist = providers.gradleProperty("webDist").orNull

tasks.named<BootJar>("bootJar") {
	archiveFileName.set("accountpal.jar")
	if (webDist != null) {
		destinationDirectory.set(layout.buildDirectory.dir("release"))
		val frontend = file(webDist)
		require(frontend.resolve("index.html").length() > 0) { "Missing frontend index.html in $frontend" }
		from(frontend) {
			include("index.html", "assets/**", "logo.svg", "wallet.svg", "google-sign-in.png")
			into("BOOT-INF/classes/static")
		}
		manifest.attributes(
			"AccountPal-Server-Revision" to providers.gradleProperty("serverRevision").getOrElse("local"),
			"AccountPal-Web-Revision" to providers.gradleProperty("webRevision").getOrElse("local"),
		)
	}
}

tasks.test {
	useJUnitPlatform()
	if (webDist == null) {
		exclude("**/PackagedWebTests*")
	} else {
		val jar = tasks.named<BootJar>("bootJar").flatMap { it.archiveFile }
		inputs.file(jar)
		inputs.dir(file(webDist))
		systemProperty("release.jar", jar.get().asFile.absolutePath)
		systemProperty("release.webDist", file(webDist).absolutePath)
	}
}
