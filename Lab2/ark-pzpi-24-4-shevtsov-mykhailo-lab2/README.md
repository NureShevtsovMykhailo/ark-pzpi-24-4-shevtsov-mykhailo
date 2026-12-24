Харківський національний університет радіоелектроніки

Кафедра програмної інженерії

ЗВІТ

з лабораторної роботи №2

«Розробка Бази даних»

Виконав: ст. гр. ПЗПІ-24-4

Шевцов Михайло Дмитрович

Перевірив: ст.викладач

Дашенков Д.С

Харків 2026

Мета роботи

Розробити базу даних і прикладний програмний інтерфейс серверної частини системи MoodTrace («Програмна система ведення щоденника самопочуття з добровільним носимим сенсорним трекером»), реалізувати та перевірити їх роботу.

Посилання на GitHub-репозиторій: https://github.com/NureShevtsovMykhailo/ark-pzpi-24-4-shevtsov-mykhailo/tree/main/Lab2

1. Будова програмної системи

Серверна частина реалізована як один застосунок на Java 21 та Spring Boot 3.5 із трьома модулями (пакетами), як передбачено в розділі 3.1 Vision & Scope. Один застосунок простіший у розробці та розгортанні, ніж набір окремих сервісів.

  ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
  Модуль                        Пакети                                            Призначення
  ----------------------------- ------------------------------------------------- ----------------------------------------------------------------------------------------------------------------------------------------------
  1. Web API та бізнес-логіка   auth, consent, diary, device, privacy, settings   реєстрація та вхід (JWT, ролі), перевірка згод, CRUD щоденника, сесії носіння, експорт, видалення, журнал доступу

  2. Потокові та пакетні дані   ingest, aggregation, episode, stats               приймання пакетів сенсора (CRC32, дедуплікація), хвилинні вікна, добові агрегати, епізоди підвищеного пульсу, вечірні запитання, зіставлення

  3. Мовна модель               summary                                           підсумок нотаток у двох блоках, перевірка відповіді, повтори

  Додатково                     research, admin                                   анонімні агрегати для дослідника, лічильники для адміністратора
  ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------

Технології: Spring Web, Spring Security (JWT, jjwt 0.12.6), Spring Data JPA (Hibernate), PostgreSQL 16 з розширенням TimescaleDB, Flyway (міграції), Apache Commons Math (коефіцієнт Спірмена), springdoc-openapi (Swagger UI), JUnit 5, Maven, Docker Compose.

Шари застосунку: контролери (REST, DTO у вигляді record з валідацією) → сервіси (бізнес-логіка, транзакції, перевірка згод) → репозиторії Spring Data JPA → PostgreSQL. Помилки повертає єдиний GlobalExceptionHandler у форматі {status, error, message, timestamp}.

Планові завдання (@Scheduled):

-   щохвилини: нові пакети → хвилинні вікна → добові агрегати → пошук епізодів пульсу;

-   щогодини: перерахунок добових агрегатів за сьогодні та вчора;

-   кожні 5 хвилин: вечірні запитання про епізоди пульсу (push-сповіщення).

Інженерні рішення:

1.  Згоди як основа безпеки. П'ять окремих згод (DIARY, MOTION, PULSE, LLM, RESEARCH), усі вимкнені після реєстрації. ConsentService.require викликається перед кожною чутливою дією і повертає 403. Відкликання згоди одразу видаляє відповідні дані (DataEraser), а зміни записуються в consent_history.

2.  Мінімізація даних. Сирі пакети зберігаються 30 діб: політика retention TimescaleDB. Без згоди PULSE значення пульсу в пакеті обнуляються до збереження.

3.  Часові ряди. Таблиця sensor_packets є hypertable TimescaleDB з розбиттям по добі.

4.  Ідемпотентність і цілісність. Пакет із вже отриманим seq повертає DUPLICATE; неправильна контрольна сума CRC32 дає 422.

5.  Ідемпотентні обчислення. Хвилинне вікно перераховується з усіх пакетів, що його перекривають, тому запізнілі пакети (телефон був без мережі) обробляються коректно.

6.  Чесне зіставлення. Кореляція обчислюється лише від 14 придатних днів; повертається 95 % довірчий інтервал (bootstrap, 1000 вибірок) і примітка «це статистичний зв'язок, не причина».

7.  Заборона висновків про емоції. У БД та API немає полів «емоція» чи «стрес за сенсором». Відповідь мовної моделі перевіряється на структуру та заборонені слова, до 2 повторів, інакше 502.

8.  Міграції замість автогенерації. Схему створює Flyway (V1–V3), Hibernate працює в режимі validate.

2. UML діаграма прецедентів серверної частини

Актори: Користувач, Дослідник, Адміністратор, Трекер (через телефон), Планувальник (Spring @Scheduled), Мовна модель (Claude API).

  -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
  Актор                Прецеденти
  -------------------- ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
  Користувач           реєстрація та вхід; керування згодами; ведення щоденника (додати, змінити, видалити, переглянути); почати та завершити сесію носіння; переглянути епізоди та відповісти на них; переглянути денну статистику; переглянути зіставлення; створити підсумок нотаток; експортувати дані; переглянути журнал доступу; видалити дані; налаштувати час вечірнього запитання

  Трекер               надіслати пакет сенсорних даних

  Планувальник         обчислити хвилинні вікна й добові агрегати; знайти епізоди пульсу; надіслати вечірнє запитання

  Мовна модель         згенерувати підсумок

  Дослідник            переглянути анонімні агрегати

  Адміністратор        переглянути лічильники системи
  -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------

Зв'язки include: кожен прецедент із чутливими даними включає «Перевірити згоду»; «Створити підсумок» включає «Викликати мовну модель» і «Перевірити відповідь».

[]

Рисунок 2.1 — UML діаграма прецедентів серверної частини

3. ER діаграма даних

Основні сутності та зв'язки:

-   users 1—N consents, diary_entries, tags, devices, wear_sessions, minute_windows, daily_aggregates, pulse_episodes, summaries, access_log, deletion_requests, fcm_tokens; 1—1 user_settings.

-   consents — актуальний стан згоди (унікальна пара user + type); consent_history — журнал змін.

-   diary_entries N—M tags через diary_entry_tags.

-   devices 1—N wear_sessions; wear_sessions 1—N sensor_packets.

-   minute_windows та daily_aggregates — похідні від пакетів і щоденника.

-   pulse_episodes 1—0..1 episode_answers.

[]

Рисунок 3.1 — ER діаграма даних

4. База даних

БД PostgreSQL 16 з TimescaleDB розгортається через docker-compose.yml (образ timescale/timescaledb:latest-pg16). Схема створюється міграціями Flyway.

  -------------------------------------------------------------------------------------------------
  Міграція               Зміст
  ---------------------- --------------------------------------------------------------------------
  V1__init.sql           18 таблиць, зовнішні ключі з ON DELETE CASCADE, CHECK-обмеження, індекси

  V2__timescale.sql      розширення TimescaleDB, hypertable sensor_packets, retention 30 діб

  V3__processing.sql     поле processed та частковий індекс для планового завдання агрегації
  -------------------------------------------------------------------------------------------------

Таблиці:

  --------------------------------------------------------------------------------------------------------------------------------------
  Таблиця                  Призначення                               Ключові обмеження
  ------------------------ ----------------------------------------- -------------------------------------------------------------------
  users                    облікові записи                           email UNIQUE; role ∈ {USER, RESEARCHER, ADMIN}

  user_settings            час вечірнього запитання, часовий пояс    PK = user_id

  consents                 стан згод                                 UNIQUE (user_id, type); type ∈ 5 значень

  consent_history          історія змін згод                         identity PK

  diary_entries            записи щоденника                          score CHECK 1..10; індекс (user_id, entry_date)

  tags, diary_entry_tags   теги                                      UNIQUE (user_id, name)

  devices                  пристрої                                  FK на users

  wear_sessions            сесії носіння                             status ∈ {ACTIVE, STOPPED}

  sensor_packets           сирі пакети (hypertable)                  PK (session_id, seq, start_ts); retention 30 діб

  minute_windows           рух, пульс, якість контакту за хвилину    PK (user_id, window_start)

  daily_aggregates         добові рух, самооцінка, придатність дня   PK (user_id, day)

  pulse_episodes           епізоди підвищеного пульсу                індекс (user_id, started_at)

  episode_answers          відповідь користувача                     category ∈ {STRESS, CAFFEINE, ARGUMENT, EXERCISE, OTHER, UNKNOWN}

  fcm_tokens               токени push-сповіщень                     FK на users

  summaries                підсумки нотаток                          content JSONB

  access_log               журнал доступу (лише факт дії)            identity PK

  deletion_requests        запити на видалення                       FK на users
  --------------------------------------------------------------------------------------------------------------------------------------

Фрагмент міграції V2 (TimescaleDB):

SELECT create_hypertable('sensor_packets', 'start_ts',

chunk_time_interval => INTERVAL '1 day');

SELECT add_retention_policy('sensor_packets', INTERVAL '30 days');

5. Діаграма структури БД

[]

Рисунок 5.1 — Структура БД: користувачі, згоди, щоденник, службові таблиці

[]

Рисунок 5.2 — Структура БД: сесії, сенсорні дані, агрегати, епізоди

6. Функції роботи з БД (ORM)

Використано ORM Hibernate через Spring Data JPA. Кожна таблиця має сутність (@Entity), складені ключі задано через @EmbeddedId. Запити — похідні методи репозиторіїв та JPQL.

Сутність із складеним ключем (сирий пакет):

@Entity

@Table(name = "sensor_packets")

public class SensorPacket {

@EmbeddedId private SensorPacketId id; // session_id, seq, start_ts

@MapsId("sessionId")

@ManyToOne(fetch = FetchType.LAZY, optional = false)

@JoinColumn(name = "session_id")

private WearSession session;

@Column(nullable = false) private byte[] accel;

@Column(nullable = false) private byte[] contact;

@Column(nullable = false) private byte[] hr;

@Column(nullable = false) private long crc;

@Column(nullable = false) private boolean processed;

}

Репозиторій з JPQL-запитами:

public interface SensorPacketRepository extends JpaRepository<SensorPacket, SensorPacketId> {

boolean existsByIdSessionIdAndIdSeq(UUID sessionId, int seq);

@Query("select p from SensorPacket p join fetch p.session where p.processed = false "

+ "order by p.id.startTs")

List<SensorPacket> findUnprocessed(Pageable pageable);

@Query("select p from SensorPacket p where p.session.user.id = :userId "

+ "and p.id.startTs >= :from and p.id.startTs < :to")

List<SensorPacket> findForUser(UUID userId, Instant from, Instant to);

}

Видалення даних при відкликанні згоди:

private void deleteData(UUID userId, ConsentType type) {

switch (type) {

case DIARY -> eraser.eraseDiary(userId);

case MOTION -> eraser.eraseMotion(userId);

case PULSE -> eraser.erasePulse(userId);

case LLM -> eraser.eraseSummaries(userId);

case RESEARCH -> { }

}

}

Перерахунок добового агрегату (запис у БД):

@Transactional

public void refreshDay(UUID userId, LocalDate day) {

ZoneId zone = settings.zone(userId);

List<MinuteWindow> list = windows.findInRange(userId,

day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant());

int quality = 0; double sum = 0; int count = 0;

for (MinuteWindow w : list) {

if (w.isQuality()) { quality++; if (w.getMotion() != null) { sum += w.getMotion(); count++; } }

}

DailyAggregate a = daily.findById(new DailyAggregateId(userId, day)).orElseGet(DailyAggregate::new);

a.setMotion(count == 0 ? null : sum / count);

a.setQualityWindows(quality);

a.setValidDay(quality >= MIN_QUALITY_WINDOWS); // 360

a.setSelfScore(diary.averageScore(userId, day));

daily.save(a);

}

7. Прикладний програмний інтерфейс (API)

API реалізовано як REST у форматі JSON. Автентифікація — JWT (заголовок Authorization: Bearer <токен>), термін дії 120 хвилин. Доступ до /api/research/** має роль RESEARCHER, до /api/admin/** — ADMIN. Дані кожного користувача ізольовані: усі запити фільтруються за userId з токена.

Коди відповідей: 200/201/204 — успіх; 400 — помилка валідації; 401 — немає або недійсний токен; 403 — немає згоди або ролі; 404 — не знайдено; 409 — конфлікт стану; 422 — не пройшла перевірка цілісності; 429 — перевищено ліміт; 502 — мовна модель не дала коректної відповіді.

8. Специфікація API

Специфікацію OpenAPI 3 згенеровано автоматично (springdoc) і збережено у файлі docs/openapi.yaml; інтерактивна документація доступна за адресою /swagger-ui.html.

(Рисунок 8.1 — загальний вигляд Swagger UI зі списком усіх груп ендпоінтів: скриншот Swagger)

  ---------------------------------------------------------------------------------------------------------------------------------------------------------------
  Метод         Адреса                       Призначення                                                             Відповіді
  ------------- ---------------------------- ----------------------------------------------------------------------- --------------------------------------------
  POST          /api/auth/register           реєстрація, створює 5 вимкнених згод                                    201, 400, 409

  POST          /api/auth/login              вхід, повертає JWT                                                      200, 401

  GET           /api/me                      поточний користувач                                                     200

  GET, PUT      /api/me/settings             час вечірнього запитання, часовий пояс                                  200, 400

  PUT           /api/me/fcm-token            токен push-сповіщень                                                    204

  GET, PUT      /api/consents                перегляд і зміна згод, відкликання видаляє дані                         200

  POST, GET     /api/diary/entries           додати запис, список із фільтром за датами                              201, 200, 403

  PUT, DELETE   /api/diary/entries/{id}      змінити, видалити запис                                                 200, 204, 404

  POST          /api/sessions                почати сесію носіння                                                    201, 403, 409

  POST          /api/sessions/{id}/stop      завершити сесію                                                         200, 404, 409

  POST          /api/sessions/{id}/packets   приймання пакета                                                        201 ACCEPTED, 200 DUPLICATE, 403, 409, 422

  GET           /api/episodes?date=          епізоди підвищеного пульсу за день                                      200, 403

  PUT           /api/episodes/{id}/answer    відповідь «Що це було?»                                                 200, 404

  GET           /api/stats/daily?from=&to=   денні самооцінки та рух, позначка придатності                           200

  GET           /api/stats/correlation       коефіцієнт Спірмена, інтервал, кількість днів або «недостатньо даних»   200, 403

  POST, GET     /api/summaries               створити підсумок нотаток, список підсумків                             201, 403, 422, 429, 502

  GET           /api/export                  експорт усіх даних у JSON                                               200

  GET           /api/access-log              журнал доступу                                                          200

  DELETE        /api/me/data                 повне видалення даних                                                   200

  GET           /api/research/aggregates     анонімні агрегати (роль RESEARCHER)                                     200, 403

  GET           /api/admin/stats             лічильники (роль ADMIN)                                                 200, 403
  ---------------------------------------------------------------------------------------------------------------------------------------------------------------

Формат пакета від трекера (POST /api/sessions/{id}/packets):

{

"seq": 12,

"startTs": 1766000000000,

"accel": [[0.01, -0.02, 1.00], "... всього 250 трійок"],

"contact": [1,1,1,1,1,1,1,1,1,1],

"hr": [70,71,70,69,70,72,71,70,70,69],

"crc": 49260516

}

Приклад відповіді GET /api/stats/correlation:

{

"status": "OK", "validDays": 16, "minRequiredDays": 14, "missingDays": 0,

"coefficient": 0.83, "ciLow": 0.46, "ciHigh": 0.96,

"note": "Це статистичний зв'язок, не причина."

}

При недостатній кількості днів: "status": "INSUFFICIENT_DATA", "missingDays": 4, коефіцієнт і інтервал відсутні.

(Рисунок 8.2 — Swagger: розділ Auth (register, login) з прикладом відповіді)

Відкликання згоди перевіряється запитом PUT /api/consents з тілом {"type":"DIARY","granted":false}. Сервер відповів кодом 200 і повернув поточний стан згоди: granted = false та час зміни changedAt. Одночасно з відкликанням згоди DIARY сервер видаляє записи щоденника користувача (клас DataEraser), а сама зміна фіксується в історії згод (рисунок 8.3).

[]

Рисунок 8.3 — Swagger: PUT /api/consents, відкликання згоди DIARY (відповідь 200)

Після відкликання згоди доступ до щоденника закрито. Запит до розділу щоденника (GET /api/diary) повертає код 403 Forbidden з повідомленням «Consent DIARY is not granted». Тіло помилки має єдиний формат {status, error, message, timestamp}, який формує GlobalExceptionHandler (рисунок 8.4).

[]

Рисунок 8.4 — Swagger: запит до щоденника без згоди, відповідь 403

(Рисунок 8.5 — Swagger: розділ Sessions та Ingest, відповідь 201 ACCEPTED і 200 DUPLICATE)

Запит GET /api/episodes?date=2026-12-10 повертає епізоди підвищеного пульсу за добу. У відповіді один епізод: з 09:00 до 09:12 (UTC), тобто 12 хвилин, що більше за мінімум у 5 хвилин. Середній пульс епізоду avgHr ≈ 98 уд/хв при базовому пульсі baselineHr ≈ 68 уд/хв, тобто перевищення становить понад 20 уд/хв. Поле answer дорівнює null, оскільки користувач ще не відповів на вечірнє запитання (рисунок 8.6).

[]

Рисунок 8.6 — Swagger: GET /api/episodes, епізоди підвищеного пульсу за добу

Запит GET /api/stats/daily повертає добові агрегати користувача. Для кожної доби наведено дату day, середню самооцінку selfScore, середній рівень руху motion, кількість якісних хвилинних вікон qualityWindows та ознаку придатності доби validDay. На знімку видно фрагмент відповіді — доби з 2026-12-02 по 2026-12-05: у кожної 370 якісних вікон, що перевищує мінімум у 360, тому всі вони придатні (validDay = true) (рисунок 8.7).

[]

Рисунок 8.7 — Swagger: GET /api/stats/daily, добові агрегати

Запит GET /api/stats/correlation повертає зіставлення самооцінки з рівнем руху за всі придатні доби. Статус OK означає, що придатних діб validDays = 16, а мінімум minRequiredDays = 14 (missingDays = 0). Коефіцієнт Спірмена coefficient ≈ 0,83, 95% довірчий інтервал за 1000 повторних вибірок — від ciLow ≈ 0,46 до ciHigh ≈ 0,96. Поле note нагадує, що це статистичний зв’язок, а не причина. Дані згенеровано імітатором трекера, тому зв’язок виражений сильно (рисунок 8.8).

[]

Рисунок 8.8 — Swagger: GET /api/stats/correlation, коефіцієнт Спірмена та інтервал

Запит POST /api/summaries з тілом {"from":"2026-12-01","to":"2026-12-16"} створює підсумок за період. Сервер повернув код 201 і два окремі блоки: selfReport — підсумок записів щоденника («За період зроблено записів: 15; середня самооцінка 6.8 з 10.») та sensorData — підсумок даних сенсора («Днів із даними руху: 15; епізодів підвищеного пульсу: 13, із відповіддю користувача: 0.»). Також повернуто ідентифікатори використаних записів entryIds, назву моделі model = mock (режим без зовнішнього сервісу мовної моделі) та примітку, що підсумок згенеровано автоматично і не є діагнозом чи медичною порадою (рисунок 8.9).

[]

Рисунок 8.9 — Swagger: POST /api/summaries, створення підсумку (відповідь 201)

Запит GET /api/summaries повертає список збережених підсумків користувача. У відповіді є підсумок з тим самим ідентифікатором (8dcd8531-…), що й у попередньому запиті, отже підсумок збережено в базі даних (рисунок 8.10).

[]

Рисунок 8.10 — Swagger: GET /api/summaries, список збережених підсумків

Запит GET /api/export повертає всі дані користувача одним JSON-документом. На знімку видно початок відповіді: час експорту exportedAt, відомості про користувача (user: ідентифікатор, email, роль USER, дата створення), налаштування (settings: вечірній час 21:00 і часовий пояс Europe/Kyiv) та список згод consents зі станом кожної (DIARY, MOTION, PULSE — granted = true) (рисунок 8.11).

[]

Рисунок 8.11 — Swagger: GET /api/export, експорт даних користувача

9. Програмна реалізація

9.1 Логіка взаємодії серверної частини з БД

Зміна згоди з записом історії та видаленням даних (одна транзакція):

@Transactional

public ConsentResponse update(UUID userId, ConsentType type, boolean granted) {

Consent consent = consents.findByUserIdAndType(userId, type).orElseGet(() -> {

Consent c = new Consent();

c.setUser(users.getReferenceById(userId));

c.setType(type);

return c;

});

boolean changed = consent.getId() == null || consent.isGranted() != granted;

consent.setGranted(granted);

consent.setChangedAt(Instant.now());

consents.save(consent);

if (changed) {

ConsentHistory entry = new ConsentHistory();

entry.setUserId(userId); entry.setType(type); entry.setGranted(granted);

history.save(entry);

}

if (!granted) deleteData(userId, type);

return ConsentResponse.of(consent);

}

Планова агрегація пакетів у хвилинні вікна (ідемпотентний перерахунок):

@Transactional

public int runCycle() {

List<SensorPacket> pending = packets.findUnprocessed(PageRequest.of(0, BATCH));

for (SensorPacket p : pending) {

// хвилини, яких торкається пакет

minutes.add(WindowMath.floorMinute(startMs));

minutes.add(WindowMath.floorMinute(startMs + WindowMath.PACKET_MS - 1));

p.setProcessed(true);

}

for (/* користувач, хвилина */) { recomputeWindow(userId, minute); }

for (/* користувач, день */) { refreshDay(userId, day); episodes.detectForDay(userId, day); }

return pending.size();

}

Формули хвилинного вікна (таблиця 2 Vision & Scope):

public static Result compute(List<Double> magnitudes, int contactOnes, int contactFlags, List<Integer> hrValues) {

double quality = contactOnes / (double) Math.max(contactFlags, EXPECTED_FLAGS); // 60

// середній пульс без нулів («немає даних»)

return new Result(stdDev(magnitudes), avgHr, quality, quality >= MIN_CONTACT_QUALITY); // 0,6

}

9.2 Логіка взаємодії серверної частини з клієнтами

Приймання пакета від трекера (через телефон):

@Transactional

public PacketResponse ingest(UUID userId, UUID sessionId, PacketRequest req) {

consents.require(userId, ConsentType.MOTION); // 403 без згоди

WearSession session = sessions.findByIdAndUserId(sessionId, userId)

.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Session not found"));

if (session.getStatus() != SessionStatus.ACTIVE)

throw new ApiException(HttpStatus.CONFLICT, "Session is not active");

byte[] accel = PacketCodec.encodeAccel(req.accel());

byte[] contact = PacketCodec.encodeContact(req.contact());

byte[] hr = PacketCodec.encodeHr(req.hr());

if (PacketCodec.crc32(req.seq(), req.startTs(), accel, contact, hr) != req.crc())

throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Checksum mismatch");

if (packets.existsByIdSessionIdAndIdSeq(sessionId, req.seq()))

return new PacketResponse("DUPLICATE", req.seq()); // дедуплікація

if (!consents.isGranted(userId, ConsentType.PULSE)) hr = new byte[hr.length]; // без згоди — без пульсу

// ... збереження SensorPacket

return new PacketResponse("ACCEPTED", req.seq());

}

Контролер вечірніх запитань:

@RestController

@RequestMapping("/api/episodes")

public class EpisodeController {

@GetMapping

public List<EpisodeResponse> list(@AuthenticationPrincipal UUID userId,

@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate date) {

return episodeService.list(userId, date);

}

@PutMapping("/{id}/answer")

public EpisodeResponse answer(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,

@Valid @RequestBody AnswerRequest req) {

return episodeService.answer(userId, id, req);

}

}

Зіставлення (захист від хибних кореляцій):

if (n < MIN_DAYS) { // 14

return new CorrelationResponse("INSUFFICIENT_DATA", n, MIN_DAYS, MIN_DAYS - n,

null, null, null, "Потрібно ще " + (MIN_DAYS - n) + " придатних днів.");

}

Optional<Result> r = CorrelationCalculator.spearman(self, motion, 1000, SEED);

Перевірка відповіді мовної моделі та повтори:

for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) { // перша спроба + 2 повтори

String raw = llm.complete(SYSTEM_PROMPT, prompt);

JsonNode node = mapper.readTree(stripFences(raw));

Optional<String> error = SummaryValidator.validate(node); // структура + заборонені слова

if (error.isEmpty()) return new Generated(...);

}

throw new ApiException(HttpStatus.BAD_GATEWAY, "Summary generation failed ...");

Налаштування безпеки:

.authorizeHttpRequests(a -> a

.requestMatchers("/api/auth/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()

.requestMatchers("/api/admin/**").hasRole("ADMIN")

.requestMatchers("/api/research/**").hasRole("RESEARCHER")

.anyRequest().authenticated())

10. Перевірка роботи серверної частини

Автоматичні тести (JUnit 5): WindowMathTest (формули вікна), EpisodeDetectorTest (епізоди: мінімум 5 хвилин, злиття з проміжком до 3 хвилин, не більше 5 на добу), BaselineCalculatorTest (базовий пульс, мінімум 3 дні), PacketCodecTest (кодування та CRC32), CorrelationCalculatorTest (Спірмен, довірчий інтервал), SummaryGeneratorTest (повтори, заборонені слова).

[]

Рисунок 10.1 — результат виконання mvn test: 34 тести, BUILD SUCCESS

Імітатор трекера src/main/java/TrackerSimulator.java без апаратури створює користувача, згоди, сесію та кілька діб пакетів і записів у форматі п. 3.1.

Сценарії ручної перевірки (Swagger / Postman):

1.  Реєстрація → усі згоди вимкнені; запис щоденника без згоди → 403 (рис. 8.4).

2.  Увімкнення згоди DIARY → запис створюється; відкликання → записи видалено (рис. 8.3).

3.  Сесія носіння: старт, повторний старт → 409, зупинка.

4.  Пакет: перший раз 201 ACCEPTED, повтор 200 DUPLICATE, зіпсована CRC → 422, пакет поза сесією → 409.

5.  Після запуску імітатора через 1–2 хвилини: GET /api/stats/daily показує придатні дні (рис. 8.7).

6.  GET /api/stats/correlation: 16 днів → коефіцієнт та інтервал; 10 днів → «недостатньо даних» (рис. 8.8).

7.  Епізоди пульсу та відповідь користувача (рис. 8.6).

8.  Підсумок нотаток: два блоки (рис. 8.9, 8.10).

9.  Експорт, журнал доступу, повне видалення (рис. 8.11).

10. Ролі: звичайний користувач на /api/admin/stats → 403.

(Рисунок 10.2 — Swagger: дублікат пакета, відповідь DUPLICATE)

(Рисунок 10.3 — вивід імітатора трекера в консолі)

(Рисунок 10.4 — таблиці БД після імітації: minute_windows, daily_aggregates, pulse_episodes — скриншот із DBeaver/IntelliJ)

11. Відеозапис демонстрації

Посилання на YouTube: [вставити посилання] (мова відео та субтитрів: українська)

Хронологічний опис демонстрації:

  ----------------------------------------------------------------------------
  Час       Що показано
  --------- ------------------------------------------------------------------
  0:00      Вступ, запуск БД (docker compose) та застосунку, міграції Flyway

  0:45      Структура БД, таблиці та hypertable

  1:30      Реєстрація, вхід, згоди; запис без згоди — 403

  2:30      Щоденник: створення, зміна, видалення запису

  3:30      Сесія носіння, приймання пакетів, дублікат, помилка CRC

  4:30      Запуск імітатора, хвилинні вікна й добові агрегати в БД

  5:30      Епізоди пульсу та відповідь користувача

  6:15      Зіставлення: коефіцієнт, інтервал, «недостатньо даних»

  7:00      Підсумок нотаток, експорт, журнал доступу

  7:45      Відкликання згоди та видалення даних; висновок
  ----------------------------------------------------------------------------

(Час підкоригувати під фактичний запис)

Висновки

У ході лабораторної роботи розроблено архітектуру серверної частини MoodTrace, базу даних PostgreSQL з TimescaleDB та міграціями Flyway, ORM-шар на Spring Data JPA та REST API з JWT-автентифікацією. Реалізовано функціональність розділу 3.1 Vision & Scope: згоди та видалення даних за типами, щоденник, сесії носіння, приймання пакетів із перевіркою цілісності та дедуплікацією, планові обчислення вікон та агрегатів, пошук епізодів пульсу, зіставлення з довірчим інтервалом, підсумки нотаток мовною моделлю з перевіркою відповіді, експорт, журнал доступу і видалення. Для API створено специфікацію OpenAPI, роботу перевірено автоматичними тестами та демонстрацією з імітатором трекера.
