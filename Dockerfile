# 1) Compila el jar con todo incluido
FROM gradle:8.10-jdk17 AS construir
WORKDIR /app
COPY . .
RUN gradle buildFatJar --no-daemon

# 2) Imagen final, solo con el JRE
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=construir /app/build/libs/api-muestras.jar api.jar
EXPOSE 8080
CMD ["java", "-jar", "api.jar"]
