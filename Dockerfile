# Stage 1: Build Traccar Java Backend with Gradle (Java 21 required for Traccar 6.18+)
FROM eclipse-temurin:21-jdk AS backend-builder
WORKDIR /app
COPY . .
RUN chmod +x gradlew && ./gradlew assemble --no-daemon

# Stage 2: Build Your Forked TRAKL Web UI
FROM node:22-alpine AS web-builder
RUN apk add --no-cache git
WORKDIR /web
ARG FRONTEND_REF=trakl-production
ARG FRONTEND_CACHEBUST=local
RUN git clone https://github.com/nicheTV/TRAKL-web.git . \\
    && git checkout "${FRONTEND_REF}" \\
    && printf '%s' "${FRONTEND_CACHEBUST}" > /tmp/frontend-cache-key
RUN npm ci && npm run build

# Stage 3: Final Lean Production Image
FROM eclipse-temurin:21-jre-alpine
WORKDIR /opt/traccar
RUN mkdir -p logs data

COPY --from=backend-builder /app/target/tracker-server.jar .
COPY --from=backend-builder /app/target/lib ./lib
COPY --from=backend-builder /app/schema ./schema
COPY --from=backend-builder /app/templates ./templates
COPY --from=backend-builder /app/setup/traccar.xml ./conf/traccar.xml
COPY --from=web-builder /web/build ./web

# Strip hardcoded H2 database lines so Fly.io Neon Postgres secrets are used
RUN sed -i '/database\./d' /opt/traccar/conf/traccar.xml

ENV CONFIG_USE_ENVIRONMENT_VARIABLES=true

EXPOSE 8082
EXPOSE 5023

ENTRYPOINT ["java", "-jar", "tracker-server.jar", "conf/traccar.xml"]
