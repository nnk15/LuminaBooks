FROM maven:3.9.15-eclipse-temurin-21 AS build
WORKDIR /source
ARG SERVICE
COPY pom.xml ./
COPY common/ common/
COPY commerce-service/ commerce-service/
COPY content-service/ content-service/
COPY ai-service/ ai-service/
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -U -pl "${SERVICE}" -am package -Dmaven.test.skip=true \
    && cp -a "${SERVICE}/target/quarkus-app" /app

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN mkdir -p /data/uploads && chown -R 10001:10001 /data
COPY --from=build --chown=10001:10001 /app/ /app/
COPY --chown=10001:10001 docker-entrypoint.sh /app/docker-entrypoint.sh
RUN sed -i 's/\r$//' /app/docker-entrypoint.sh && chmod 0555 /app/docker-entrypoint.sh
USER 10001:10001
EXPOSE 8080 9000
ENTRYPOINT ["/app/docker-entrypoint.sh"]
