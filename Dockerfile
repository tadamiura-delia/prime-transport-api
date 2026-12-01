# syntax=docker/dockerfile:1

# --- Étape 1 : construction du jar avec le JDK ---
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Le wrapper et le pom d'abord : tant qu'ils ne changent pas, Docker réutilise cette couche.
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src

# Le cache monté garde le dépôt Maven (~/.m2) d'un build à l'autre.
# Les tests ne tournent pas ici : Testcontainers a besoin de Docker. On lance "./mvnw verify" avant de déployer.
RUN --mount=type=cache,target=/root/.m2 \
	chmod +x mvnw && ./mvnw -B package -DskipTests \
	&& cp target/*.jar app.jar

# --- Étape 2 : exécution avec le JRE seul (image plus légère, sans outils de build) ---
FROM eclipse-temurin:25-jre
WORKDIR /app

# L'application ne tourne pas en root.
RUN useradd --system --uid 10001 spring
USER spring

COPY --from=build /workspace/app.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
