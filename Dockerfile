# Stage 1: Build with Maven JDK 25
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app

# Cache dependencies before copying source code
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B -q package

# Stage 2: Minimal Java 25 runtime
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/target/a1.jar ./a1.jar

ENTRYPOINT ["java", "-jar", "/app/a1.jar"]