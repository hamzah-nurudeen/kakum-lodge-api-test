# The API under test, built from its unchanged source.
FROM maven:3.10.2-eclipse-temurin-21 AS build
WORKDIR /api
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre-noble
COPY --from=build /api/target/cabins-api-1.0.0.jar /api.jar
CMD ["java", "-jar", "/api.jar"]
