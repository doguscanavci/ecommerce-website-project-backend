# syntax=docker/dockerfile:1

# ---------- 1. Aşama: derleme ----------
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app

# Önce sadece bağımlılık tanımları: pom.xml değişmediği sürece
# Maven bağımlılıkları önbellekten gelir.
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Windows'ta mvnw satır sonları CRLF olabilir; Linux'ta çalışması için LF'ye çevir.
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B dependency:go-offline

# Kaynak kod: değişince sadece bu aşamadan sonrası yeniden çalışır.
COPY src src
RUN ./mvnw -B clean package -DskipTests

# ---------- 2. Aşama: çalıştırma ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Uygulamayı root yerine yetkisiz bir kullanıcıyla çalıştır.
RUN addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/target/*.jar app.jar
USER spring

EXPOSE 8080
# Konteynerin bellek sınırına göre JVM yığınını ayarla.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
