# Sandbox image for generated Spring Boot projects. Every dependency and Maven plugin is downloaded
# at build time, so generated code can be compiled and tested OFFLINE (the sandbox has no network).
FROM maven:3.9-eclipse-temurin-21
RUN useradd --create-home --uid 1001 runner && mkdir /work && chown runner:runner /work
USER runner
ENV MAVEN_CONFIG=/home/runner/.m2
ENTRYPOINT []
WORKDIR /home/runner/warmup
COPY --chown=runner:runner warmup/ .
RUN mvn -B -Dstyle.color=never test && mvn -B -q dependency:go-offline && rm -rf /home/runner/warmup
WORKDIR /work
