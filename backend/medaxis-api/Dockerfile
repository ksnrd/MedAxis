# Multi-stage image for the MedAxis Spring Boot API.
# Build with: docker build -t medaxis-api .
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
ENV SERVER_PORT=8080
COPY --from=build /workspace/target/medaxis-api-0.0.1-SNAPSHOT.jar /app/medaxis-api.jar
EXPOSE 8080
USER 10001
ENTRYPOINT ["java", "-Duser.timezone=Asia/Kolkata", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/medaxis-api.jar"]
