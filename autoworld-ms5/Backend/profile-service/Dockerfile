# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,id=autoworld-m2,target=/root/.m2,sharing=locked \
    mvn -B package -DskipTests \
      -Daether.transport.http.retryHandler.count=10 \
      -Daether.transport.http.connectionMaxTtl=60 \
      -Dmaven.wagon.http.retryHandler.count=10

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN mkdir -p /data/uploads
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "app.jar"]
