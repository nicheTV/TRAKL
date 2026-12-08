# Stage 1: Build Traccar from source
FROM maven:3.8-eclipse-temurin-17 AS builder
WORKDIR /app
COPY . .

# Build the project (this downloads the web UI automatically)
RUN mvn clean package -DskipTests

# Stage 2: Run the application
FROM eclipse-temurin:17-jre-alpine
WORKDIR /opt/traccar

# Copy the compiled files from the builder stage
COPY --from=builder /app/target/tracker-server.jar .
COPY --from=builder /app/target/conf /opt/traccar/conf
COPY --from=builder /app/target/web /opt/traccar/web

# Copy your branding files
COPY branding/ /opt/traccar/custom-branding/

# Set environment variables
ENV CONFIG_USE_ENVIRONMENT_VARIABLES=true
ENV WEB_OVERRIDE=/opt/traccar/custom-branding

# Inject your ads script into the COMPILED web UI index.html
RUN sed -i 's#</head>#<script src="/custom-branding/trakl-ads.js"></script></head>#' /opt/traccar/web/index.html

# Expose web and tracker ports
EXPOSE 8082
EXPOSE 5023

ENTRYPOINT ["java", "-jar", "tracker-server.jar", "conf/traccar.xml"]
