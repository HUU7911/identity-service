
# ==========================================
# Stage 1: Build application
# ==========================================
FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /app

# Copy Maven configuration
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw .

# Download dependencies
RUN mvn dependency:go-offline -B

# Copy source code
COPY src ./src

# Build application
RUN mvn clean package -DskipTests -B


# ==========================================
# Stage 2: Runtime
# ==========================================
FROM eclipse-temurin:25-jre

WORKDIR /app

# Create non-root user
RUN groupadd -r spring && \
    useradd -r -g spring spring

# Copy executable JAR
COPY --from=builder /app/target/*.jar app.jar

# Set permissions
RUN chown -R spring:spring /app

USER spring

# Application port
EXPOSE 8080

# JVM configuration
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

# Start application
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
