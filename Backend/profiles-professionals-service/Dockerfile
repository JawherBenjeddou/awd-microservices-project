FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /app/target/*.jar service.jar
# Verification documents: the "profiles-uploads" volume takes the ownership of this directory
RUN mkdir -p /data/uploads && chown 10001 /data/uploads
USER 10001
ENTRYPOINT ["java","-jar","service.jar"]
