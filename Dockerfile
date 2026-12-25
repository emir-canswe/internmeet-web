# syntax=docker/dockerfile:1
# InternMeet Web uretim imaji. Iki asamali: once Maven ile jar uretilir, sonra yalnizca JRE iceren kucuk imaja kopyalanir.
# Imajda veri, sifre ya da ortam ayari yoktur; bunlar calisirken ortam degiskenleriyle verilir (bkz. deploy/compose.yaml).

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -q dependency:go-offline
COPY src src
# Testler pipeline'in onceki asamalarinda calisti; burada yalnizca paketlenir.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -q package -DskipTests \
    && cp target/internmeet-web-*.jar app.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /workspace/app.jar app.jar
USER app

# Hangi surumun calistigi /actuator/info'da gorunur (pipeline commit kimligini verir).
ARG APP_VERSION=dev
ENV APP_VERSION=${APP_VERSION} \
    SPRING_DOCKER_COMPOSE_ENABLED=false \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
