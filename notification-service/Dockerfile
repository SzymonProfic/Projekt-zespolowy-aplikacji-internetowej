FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src/ src/
RUN mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN groupadd --system foundly && useradd --system --gid foundly foundly \
    && install -d -o foundly -g foundly /app/data
COPY --from=build /build/target/*.jar /app/app.jar
USER foundly:foundly
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
