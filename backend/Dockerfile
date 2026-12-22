# ===== Build =====
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS builder
WORKDIR /app

# Gradleラッパーと設定ファイルを先にコピーして依存関係をキャッシュ
COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle ./

RUN sed -i 's/\r$//' gradlew

# 権限付与が必要な場合を考慮
RUN chmod +x ./gradlew
RUN ./gradlew dependencies --no-daemon || true

# ソースコードをコピーしてJARを作成
COPY src src
RUN ./gradlew bootJar --no-daemon

# ===== Production =====
FROM eclipse-temurin:25-jre
WORKDIR /app

# spring boot
COPY --from=builder /app/build/libs/*.jar app.jar

# minecraft（本体の jar は docker-compose.yml でマウントする minecraft-servers に置く）
RUN mkdir -p /app/minecraft

# server-data
VOLUME /app/minecraft/data

EXPOSE 8080
EXPOSE 25565

ENTRYPOINT ["java", "-jar", "app.jar"]
