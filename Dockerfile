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
# Las fechas sin zona de la API son hora de Lima
ENV TZ=America/Lima
# curl lo usa el healthcheck de docker-compose (la imagen base no lo trae)
RUN apt-get update && apt-get install -y --no-install-recommends curl tzdata \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /app/target/sorteos-api-0.0.1-SNAPSHOT.jar app.jar
# Imágenes públicas y comprobantes de pago (privados) van a volúmenes para que sobrevivan a los reinicios.
# La API corre sin privilegios de administrador.
ENV APP_UPLOAD_DIR=/data/uploads \
    APP_COMPROBANTES_DIR=/data/comprobantes
RUN groupadd --system app && useradd --system --gid app --home-dir /app app \
    && mkdir -p /data/uploads /data/comprobantes \
    && chown -R app:app /data /app
VOLUME ["/data/uploads", "/data/comprobantes"]
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-Duser.timezone=America/Lima", "-jar", "app.jar"]
