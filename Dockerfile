FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -B -DskipTests package

# A JDK (not a JRE) is required: Java parsing uses the compiler API.
FROM eclipse-temurin:21-jdk
WORKDIR /app
RUN useradd --system app
COPY --from=build /app/target/repomind-ai-1.0.0.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
