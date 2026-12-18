# Multi-stage build for Java 17 Spring Boot application (glibc-based for gRPC/Firestore native compatibility)
FROM maven:3.9.9-eclipse-temurin-17 AS builder

WORKDIR /app

COPY pom.xml .
COPY src ./src

# Build the application
RUN mvn clean package -DskipTests

# Runtime stage (glibc Jammy avoids musl/Alpine SIGSEGV in netty-tcnative used by Firestore)
FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

COPY --from=builder /app/target/backend-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

CMD ["java", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]
