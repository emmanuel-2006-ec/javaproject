
FROM maven:3.9-eclipse-temurin-8 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN mvn clean package

FROM eclipse-temurin:8-jre

WORKDIR /app

COPY --from=build /app/target/teachconnect-server-1.0.0.jar app.jar

EXPOSE 8080

CMD ["java", "-jar", "app.jar"]
