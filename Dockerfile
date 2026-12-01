FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

COPY gradlew build.gradle.kts settings.gradle.kts ./
COPY gradle/wrapper/ gradle/wrapper/
COPY src/ src/
COPY ui-vaadin/build.gradle.kts ui-vaadin/
COPY ui-vaadin/src/ ui-vaadin/src/

RUN ./gradlew --no-daemon :ui-vaadin:bootJar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/ui-vaadin/build/libs/*.jar accountpal.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "accountpal.jar", "--vaadin.launch-browser=false"]
