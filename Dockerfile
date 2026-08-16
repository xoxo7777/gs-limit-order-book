FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY build/libs/gs-limit-order-book-1.0.0.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseG1GC", "-XX:MaxGCPauseMillis=10", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]
