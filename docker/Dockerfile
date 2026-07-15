# Build stage: compile the Spring app with the Maven wrapper.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Cache dependencies first: copy only build descriptors, resolve, then copy sources.
COPY mvnw ./
COPY .mvn ./.mvn
COPY pom.xml ./
# The wrapper is a shell script; strip any CRLF so it runs on Linux, then warm caches.
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline

COPY src ./src
RUN ./mvnw -q -B -DskipTests clean package

# Runtime stage: slim JRE with just the fat jar.
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
