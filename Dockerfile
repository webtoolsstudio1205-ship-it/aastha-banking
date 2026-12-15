# Build
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src ./src
RUN ./mvnw -B -q -DskipTests package

# Run
FROM eclipse-temurin:21-jre
WORKDIR /app
# Fit a 512 MB free instance and keep GC pauses short on a shared CPU.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"
RUN useradd --system --uid 1001 banking
COPY --from=build /app/target/banking-*.jar app.jar
USER banking
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar", "--spring.profiles.active=postgres"]
