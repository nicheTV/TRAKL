# Stage 1: Build Traccar Java Backend with Gradle
FROM eclipse-temurin:17-jdk AS backend-builder
WORKDIR /app
COPY . .
RUN chmod +x gradlew && ./gradlew assemble --no-daemon

# Stage 2: Build Locked Traccar React Web UI + TRAKL Branding & Ads
FROM node:20-alpine AS web-builder
RUN apk add --no-cache git
WORKDIR /web
RUN git clone https://github.com . && \
    git checkout df09832
COPY branding/ public/
RUN sed -i 's#</head>#<script src="/trakl-ads.js"></script></head>#' index.html
RUN npm ci && npm run build

# Stage 3: Final Lean Production Image
FROM eclipse-temurin:17-jre-alpine
WORKDIR /opt/traccar

COPY --from=backend-builder /app/target/tracker-server.jar .
COPY --from=backend-builder /app/target/lib ./lib
COPY --from=backend-builder /app/schema ./schema
COPY --from=backend-builder /app/templates ./templates
COPY --from=backend-builder /app/setup/traccar.xml ./conf/traccar.xml
COPY --from=backend-builder /app/setup/default.xml ./conf/default.xml
COPY --from=web-builder /web/build ./web

# Strip hardcoded H2 database lines so Fly.io Neon Postgres secrets are used
RUN sed -i '/database\./d' /opt/traccar/conf/traccar.xml

ENV CONFIG_USE_ENVIRONMENT_VARIABLES=true

EXPOSE 8082
EXPOSE 5023

ENTRYPOINT ["java", "-jar", "tracker-server.jar", "conf/traccar.xml"]
