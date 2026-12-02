FROM eclipse-temurin:21-jre
WORKDIR /app
COPY deploy/accountpal.jar accountpal.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "accountpal.jar", "--vaadin.launch-browser=false"]
