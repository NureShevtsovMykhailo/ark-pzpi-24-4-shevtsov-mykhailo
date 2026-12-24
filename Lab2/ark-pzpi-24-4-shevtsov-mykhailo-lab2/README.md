# MoodTrace: серверна частина (ЛР №2)

Java 21, Spring Boot 3.5, Spring Data JPA (Hibernate), PostgreSQL 16 + TimescaleDB, Flyway, JWT (jjwt),
springdoc-openapi, Apache Commons Math (Спірмен), Claude API через `java.net.http`.

## Запуск
1. `docker compose up -d` — БД (TimescaleDB). Міграції Flyway V1–V3 виконаються при першому старті.
2. IntelliJ IDEA: відкрити `pom.xml` як проєкт, JDK 21, увімкнути обробку анотацій (Lombok).
3. Запустити `MoodTraceApplication`. Сервер: http://localhost:8080, Swagger UI: http://localhost:8080/swagger-ui.html
4. Тести: `mvn test` (не потребують БД).

Мовна модель: за замовчуванням `app.llm.provider: mock` (детермінований клієнт без ключа).
Для Claude API: `provider: claude` і змінна середовища `ANTHROPIC_API_KEY`.
Ролі: email з `app.researcher-emails` / `app.admin-emails` отримує роль при реєстрації.

## Модулі
| Пакет | Призначення |
|---|---|
| auth, consent, diary, device, privacy, settings | Модуль 1: API, згоди, щоденник, сесії, експорт, видалення, журнал доступу |
| ingest, aggregation, episode, stats | Модуль 2: пакети (CRC32, дедуплікація), хвилинні вікна, добові агрегати, епізоди пульсу, вечірні запитання, зіставлення |
| summary | Модуль 3: підсумок нотаток (два блоки, перевірка, до 2 повторів) |
| research, admin | Панель дослідника (агрегати, k ≥ 3) і лічильники адміністратора |

Планові завдання (`AggregationScheduler`): щохвилини — пакети → вікна → добові агрегати → епізоди;
щогодини — перерахунок сьогодні/вчора; кожні 5 хв — вечірні запитання (push через `PushSender`).
Сирі пакети видаляє політика retention TimescaleDB (30 діб).

## Демонстрація
1. `java tools/TrackerSimulator.java http://localhost:8080 16` — створює користувача, згоди, сесію, 16 діб пакетів і записів.
2. Зачекати 1–2 хв, відкрити Swagger, авторизуватись токеном із виводу симулятора:
   `GET /api/stats/daily`, `GET /api/stats/correlation`, `GET /api/episodes?date=...`, `PUT /api/episodes/{id}/answer`,
   `POST /api/summaries`, `GET /api/export`, `GET /api/access-log`, `DELETE /api/me/data`.
3. Із `days=10` зіставлення поверне `INSUFFICIENT_DATA` («потрібно ще N днів»).
4. `scripts/smoke-test.ps1` — наскрізний сценарій базових ендпоінтів.

Специфікація API: `docs/openapi.yaml`.

## Відомі обмеження
- Годинні агрегати окремою таблицею не зберігаються (є хвилинні та добові).
- Push: `LoggingPushSender` лише пише в лог; для Firebase Admin SDK замінити бін `PushSender`.
- Мінімальна кількість якісних вікон для придатного дня — 360 (таблиця 2 Vision & Scope).
