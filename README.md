# Регистър за прозрачност (TRBg)

Информационна система на Сметната палата по Закона за прозрачност при
представителство на интереси (ЗППИ) и Наредба № Н-1 от 8 юли 2026 г.

Пълната системна архитектура и функционална спецификация:
`docs/Registar_za_prozrachnost_Arhitektura_i_specifikacia_v0.4.md`.

## Модулна карта (Maven multi-module)

| Модул | Съответства на |
| --- | --- |
| `trbg-kernel` | споделени value objects/абстракции (без Spring) |
| `trbg-m12-journal` | М12 — журнал, одит, времеви печати (append-only) |
| `trbg-m11-nomenclature` | М11 — номенклатури и информационни обекти |
| `trbg-m01-registry-record` | М01 — регистрова партида (регистрово ядро) |
| `trbg-m08-identity` | М08 — идентификация/достъп (eAuth, КЕП валидиране — dev mock портове) |
| `trbg-m02-registration` | М02 — вписване и промени (декларация → авто-вписване) |
| `trbg-m03-review` | М03 — работен списък и проверка (back-office) |
| `trbg-m04-calendar` | М04 — календар за срещи |
| `trbg-m05-legislative-footprint` | М05 — законодателен отпечатък |
| `trbg-m06-public-portal` | М06 — публичен портал и справки |
| `trbg-m07-open-data` | М07 — отворени данни и публични програмни интерфейси |
| `trbg-m09-external-registries` | М09 — външни регистри (мокирани портове) |
| `trbg-m10-notifications` | М10 — уведомления и съобщения |
| `trbg-m13-reporting` | М13 — отчетност, статистика и администриране |
| `trbg-app` | разгръщаемото Spring Boot приложение (сглобява всички модули) |

Всички модули от фаза 1–6 на пътната карта са построени, вкл. пълен ролеви
модел в М08 (eAuth вход, самостоятелна регистрация, институционално
одобрение/scoping). Остава извън обхвата на тази версия управлението на
длъжностни лица/заповеди по чл. 3 от Наредбата и административният изглед
към интеграциите.

## Уеб интерфейс

| Директория | Зона | Технология |
| --- | --- | --- |
| `trbg-web-public` | (1) публична справка, (2) публична след вход — самостоятелна регистрация (М01/М02) и вписване на срещи (М04) | React 19 + Vite, вграден в `trbg-app` |
| `trbg-web-backoffice` | (3) вътрешен back-office за длъжностни лица на СП | React 19 + Vite, отделен деплоймънт (nginx) |

Вход през dev-mock eAuth поток (идентификация само по ЕГН/ЛНЧ,
`trbg-m08-identity.IdentityProviderPort` + JWT) — реалната OIDC интеграция с
eAuth на МЕУ остава бъдеща задача. Виж `docs/local-dev-setup.md`, раздел
"Уеб интерфейс", и README-тата на двата фронтенда за подробности и
обосновката за физическото им разделяне.

## Технологичен стек

Backend: Java 21 / Spring Boot 4.2. Frontend: React 19 / Vite. Разгръщане:
PostgreSQL остава единствената bare-metal инсталация на хоста, не контейнер
— всичко останало е в Docker. `trbg-app/Dockerfile` включва build стъпка за
`trbg-web-public` (вграден като статични ресурси, един jar); `trbg-web-backoffice`
е отделен image (nginx), по подразбиране стартиран на СЪЩАТА машина от
`scripts/pull-and-run.sh`, но може да се деплойва и физически отделно за
по-силна изолация (виж README-то му и `docs/adr/ADR-0002-containerization.md`).
Детайли в `docs/adr/ADR-0001-tech-stack.md` и `docs/local-dev-setup.md`.

## Стартиране

Вижте `docs/local-dev-setup.md`. За тестова Ubuntu машина:

```
./scripts/setup-env.sh      # еднократно: Docker, PostgreSQL, роля/база trbg
./scripts/pull-and-run.sh   # git pull + docker build + docker run (при всяко следващо стартиране)
```

Активна разработка (редакция на кода, IDE) си остава директно с Maven/JDK 21 —
виж алтернативния път в `docs/local-dev-setup.md`.

## Git

Remote: `https://github.com/vam2u/trbg.git` (private). Push работи и
директно от Cowork sandbox средата (креденшълите са налични там), не само
от Windows машината.
