ARG BASE_IMAGE=eclipse-temurin:21-jre-alpine
FROM ${BASE_IMAGE}

RUN addgroup -S -g 10001 spring \
    && adduser -S -D -H -u 10001 -G spring spring \
    && mkdir -p /home/spring/logs/nacos /app/logs \
    && chown -R 10001:10001 /home/spring /app

WORKDIR /app
ARG JAR_FILE
COPY --chown=10001:10001 ${JAR_FILE} /app/app.jar

USER 10001:10001

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
