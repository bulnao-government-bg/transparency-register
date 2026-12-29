# syntax=docker/dockerfile:1
#
# Build context = корена на repo-то (build командата по-долу), защото това е
# Maven reactor с няколко модула — не само trbg-app. Виж scripts/pull-and-run.sh.
#
# PostgreSQL остава единствената bare-metal инсталация на хоста
# (docs/local-dev-setup.md) — контейнерът се свързва към нея през host
# мрежата (--network host), затова application.yml не се променя. Node
# стъпката по-долу е само build стъпка за публичния фронтенд, не runtime
# контейнер.

# ---- Frontend build stage (trbg-web-public — публична част на уеб интерфейса) ----
# trbg-web-backoffice (back-office, част 3) НЕ се строи тук — отделен image
# (trbg-web-backoffice/Dockerfile), стартиран от scripts/pull-and-run.sh
# редом с този; виж trbg-web-backoffice/README.md.
FROM node:22-slim AS frontend-build
WORKDIR /frontend
COPY trbg-web-public/package.json trbg-web-public/package-lock.json ./
RUN npm ci
COPY trbg-web-public/ .
RUN npm run build

# ---- Build stage ----
FROM maven:3.9.9-eclipse-temurin-21-jammy AS build
WORKDIR /workspace

# Копира целия build context (виж .dockerignore за изключенията — target/, .git,
# docs, scripts). Нарочно НЕ изброява модулите поотделно, за да не се налага
# редакция на Dockerfile при добавяне на нов модул към реактора.
COPY . .

# Публичният фронтенд влиза като статични ресурси на trbg-app ПРЕДИ mvn package,
# за да се пакетира вътре в fat jar-а (виж SpaController за routing fallback).
RUN rm -rf trbg-app/src/main/resources/static/*
COPY --from=frontend-build /frontend/dist/. trbg-app/src/main/resources/static/

# -am строи и всички зависими модули (kernel, m12, m11, m01, m08, m02, ...)
# преди trbg-app, по реда на графа на зависимостите им.
RUN mvn -B -q -pl trbg-app -am clean package -DskipTests

# ---- Runtime stage ----
FROM eclipse-temurin:21-jre-jammy
# Поправките по сигурността, които базовият образ още не съдържа. Слоят се кешира —
# за нови поправки: docker build --pull --no-cache.
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
WORKDIR /app

RUN useradd --system --no-create-home trbg
COPY --from=build /workspace/trbg-app/target/trbg-app.jar app.jar

# /app е root-owned, а SealCertificateProvider (М02) създава/чете
# ./data/seal.p12 при първото стартиране под непривилегирования trbg —
# без този chown mkdir/FileOutputStream гърми и Spring контекстът изобщо не
# се вдига. Монтирайте /app/data като volume (виж scripts/pull-and-run.sh),
# за да преживее keypair-ът рестарт — иначе всеки рестарт генерира НОВ
# self-signed сертификат.
RUN mkdir -p /app/data && chown trbg /app/data

USER trbg

EXPOSE 8080
# При изчерпана памет процесът спира и Docker го пуска отново, вместо да остане полуработещ.
ENTRYPOINT ["java", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
