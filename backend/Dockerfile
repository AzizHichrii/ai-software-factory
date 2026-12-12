FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
ARG SKIP_TESTS=true
RUN mvn -B -q package -DskipTests=${SKIP_TESTS}

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 1001 aif && mkdir -p /data && chown aif /data
USER aif
COPY --from=build /build/target/ai-software-factory-*.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
