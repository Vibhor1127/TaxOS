FROM eclipse-temurin:25.0.5.1_2-jre
WORKDIR /app
COPY target/taxos-backend-*.jar app.jar
USER 10001
ENTRYPOINT ["java", "-jar", "app.jar"]
