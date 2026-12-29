# syntax=docker/dockerfile:1
#
# ОТДЕЛЕН image от trbg-app (виж README.md за причината — физическо
# разделяне на back-office от публичния интернет). scripts/pull-and-run.sh
# по подразбиране строи и стартира този image на СЪЩАТА тестова машина като
# trbg-app (обикновен port mapping, TRBG_BACKOFFICE_PORT от .env). За
# по-силна изолация (вътрешна мрежа/VPN, отделен хост от публичния адрес на
# trbg-app) строете/стартирайте само този Dockerfile там, вместо през
# pull-and-run.sh.

FROM node:22-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.30-alpine
# Поправките по сигурността, които базовият образ още не съдържа. Слоят се кешира —
# за нови поправки: docker build --pull --no-cache.
RUN apk upgrade --no-cache
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
