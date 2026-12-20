# ---- Build ----
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# ---- Runtime ----
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/target/sorteos-api-0.0.1-SNAPSHOT.jar app.jar
# Las imágenes subidas van a un volumen para que sobrevivan a los reinicios
ENV APP_UPLOAD_DIR=/data/uploads
VOLUME ["/data/uploads"]
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
