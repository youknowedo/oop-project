FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw --batch-mode --quiet dependency:go-offline
COPY src src
# CI already runs the tests and the formatting check.
RUN ./mvnw --batch-mode --quiet package -DskipTests -Dspotless.check.skip=true

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/server.jar server.jar
USER 1000
EXPOSE 8080
CMD ["java", "-jar", "server.jar"]
