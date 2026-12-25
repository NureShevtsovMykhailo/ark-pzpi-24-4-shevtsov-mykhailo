МІНІСТЕРСТВО ОСВІТИ І НАУКИ УКРАЇНИ

Харківський національний університет радіоелектроніки

Факультет комп’ютерних наук

Кафедра програмної інженерії

ЗВІТ

до лабораторної роботи № 3

з дисципліни «Аналіз та рефакторинг коду »

на тему «Розробка бізнес-логіки та функцій адміністрування серверної частини»

Виконав:

ст. гр. ПЗПІ-24-4

Шевцов Михайло Дмитрович

Перевірив:

асистент кафедри ПІ, доктор філософії

Дашенков Дмитро Сергійович

Харків 2026

# 1 ЗАВДАННЯ

Розробити та програмно реалізувати бізнес-логіку серверної частини системи MoodTrace (щоденник самопочуття з добровільним носимим сенсорним трекером) і функції її адміністрування, перевірити роботу серверної частини, побудувати UML-діаграми діяльності та взаємодії.

# 2 ОПИС ВИКОНАНОЇ РОБОТИ

## 2.1 Інженерні рішення

Основою є серверна частина з лабораторної роботи № 2: Java 21, Spring Boot, PostgreSQL з TimescaleDB, міграції Flyway. Код поділено за відповідальністю:

– пакет analytics – математичні методи в окремих класах без залежності від Spring, тому вони перевіряються модульними тестами;

– класи сервісів – поєднання бізнес-логіки з базою даних, згодами та налаштуваннями;

– контролери – маршрути REST API, читання параметрів запиту;

– пакет admin – керування користувачами, параметрами, резервними копіями, сертифікатами та журнал дій.

Роль і стан облікового запису перевіряються в базі даних під час кожного запиту, тому блокування, зміна ролі та видалення діють одразу.

## 2.2 Бізнес-логіка та математичні методи

Тренд самооцінки визначається нахилом Тейла–Сена (1) – медіаною нахилів усіх пар точок. Він стійкий до викидів і підходить для порядкової шкали 1–10.

b = median ( (yj − yi) / (xj − xi) ), i \< j (1)

Значущість тренду перевіряється критерієм Манна–Кендалла: обчислюється статистика S (2), її дисперсія з поправкою на зв’язки (3), де tk – кількість однакових значень у k-й групі, та нормоване значення z (4). Тренд вважається значущим, якщо p \< 0,05. Для розрахунку потрібно щонайменше 8 днів з оцінкою.

S = Σ sign (yj − yi), i \< j (2)

Var(S) = \[ n(n − 1)(2n + 5) − Σ tk(tk − 1)(2tk + 5) \] / 18 (3)

z = (\|S\| − 1) / √Var(S) (4)

Незвичні дні визначаються модифікованою z-оцінкою (5), де MAD – медіана абсолютних відхилень від медіани. День позначається, якщо \|z\| \> 3,5; потрібно щонайменше 10 днів.

z = 0,6745 · (x − median) / MAD (5)

Вплив тегів оцінюється різницею середніх та розміром ефекту δ Кліффа (6), де n1 і n2 – кількість записів із тегом і без нього. Кожна група має містити щонайменше 5 записів.

δ = Σ sign (ai − bj) / (n1 · n2) (6)

Додатково обчислюються ковзне середнє за календарним вікном, тижневі підсумки та серія днів поспіль із записами. Пороги можна змінити в налаштуваннях адміністратора. Результати є статистичними спостереженнями, а не діагнозом.

## 2.3 Алгоритм аналізу тренду

Послідовність дій під час аналізу тренду показано на рисунку 1.

![Діаграма діяльності](docs/diagrams/activity.png)

Рисунок 1 – UML-діаграма діяльності аналізу тренду

## 2.4 Взаємодія компонентів

Взаємодію компонентів під час відновлення даних з резервної копії показано на рисунку 2.

![Діаграма взаємодії](docs/diagrams/sequence.png)

Рисунок 2 – UML-діаграма взаємодії під час відновлення копії

## 2.5 Функції адміністрування

Перелік функцій наведено в таблиці 1. Запити /api/admin доступні лише адміністратору.

Таблиця 1 – Функції адміністрування та аналітики

| **Метод і шлях (/api)**                                 | **Доступ** | **Призначення**                       |
|---------------------------------------------------------|------------|---------------------------------------|
| GET /admin/users                                        | admin      | пошук і перелік користувачів          |
| PUT /admin/users/{id}/role, /status                     | admin      | зміна ролі, блокування                |
| DELETE /admin/users/{id}                                | admin      | видалення користувача                 |
| GET /admin/stats                                        | admin      | статистика системи                    |
| GET, PUT /admin/settings; POST /admin/settings/import   | admin      | параметри бізнес-логіки, їх імпорт    |
| POST, GET /admin/backups; POST /import, /{name}/restore | admin      | створення, імпорт і відновлення копій |
| GET /admin/backups/{name}/download; DELETE /{name}      | admin      | завантаження та видалення копії       |
| POST /admin/maintenance/cleanup, /reaggregate           | admin      | очищення та перерахунок агрегатів     |
| GET /admin/certificates; POST /inspect                  | admin      | строк дії та перевірка сертифікатів   |
| GET /admin/audit                                        | admin      | журнал дій                            |
| GET /analytics/trend, /weekly, /tags, /anomalies        | власник    | аналіз власних даних                  |

Адміністратор не може змінити власний обліковий запис і прибрати останнього активного адміністратора. Вміст щоденників йому недоступний.

Резервна копія – це дані у форматі JSON, стиснуті gzip і зашифровані AES-256-GCM. Копії створюються щоденно о 03:00 і за замовчуванням зберігаються 7 діб. Відновлення додає відсутні рядки та пропускає користувачів, які після створення копії видалили дані, відкликали згоду або були видалені. Обмеження: окремо видалені записи можуть повернутися.

## 2.6 Локалізація та інтернаціоналізація

Примітки аналітики повертаються українською або англійською мовою за заголовком Accept-Language (типово українська). Тексти зберігаються у файлах messages.properties та messages_en.properties. Перший день тижня залежить від локалі (en-US – неділя, інакше понеділок), а поточна дата визначається за часовим поясом користувача. Повідомлення про помилки API подаються англійською.

## 2.7 Захист персональних даних

Аналіз виконується лише за наявності згоди на ведення щоденника, дані про рух – за окремої згоди. Користувач може переглянути журнал доступу, вивантажити та видалити свої дані. Паролі зберігаються як хеш BCrypt, резервні копії зашифровані, ключ задається змінною середовища BACKUP_KEY.

## 2.8 Фрагменти коду бізнес-логіки

Обчислення тренду:

    /** x — номери днів (можуть мати пропуски), y — значення; x строго зростає. */
    public static Trend trend(long[] x, double[] y) {
        if (x.length != y.length) {
            throw new IllegalArgumentException("x and y must have equal length");
        }
        int n = y.length;
        if (n < MIN_POINTS) {
            return new Trend(Direction.INSUFFICIENT_DATA, null, null);
        }
        double[] slopes = new double[n * (n - 1) / 2];
        int k = 0;
        long s = 0;
        for (int i = 0; i < n - 1; i++) {
            for (int j = i + 1; j < n; j++) {
                slopes[k++] = (y[j] - y[i]) / (x[j] - x[i]);
                s += (long) Math.signum(y[j] - y[i]);
            }
        }
        Arrays.sort(slopes);
        double slope = k % 2 == 1 ? slopes[k / 2] : (slopes[k / 2 - 1] + slopes[k / 2]) / 2.0;
        double p = pValue(y, s);
        Direction direction = p >= ALPHA ? Direction.STABLE
                : s > 0 ? Direction.RISING : Direction.FALLING;
        return new Trend(direction, slope, p);
    }

Пошук незвичних днів:

    public static List<Anomaly> detect(double[] values, double threshold) {
        List<Anomaly> result = new ArrayList<>();
        if (values.length < MIN_POINTS) {
            return result;
        }
        List<Double> list = new ArrayList<>();
        for (double v : values) {
            list.add(v);
        }
        double median = BaselineCalculator.median(list);
        double mad = BaselineCalculator.median(list.stream().map(v -> Math.abs(v - median)).toList());
        if (mad == 0) {
            return result; // більшість значень однакові: оцінка відхилення не визначена
        }
        for (int i = 0; i < values.length; i++) {
            double z = SCALE * (values[i] - median) / mad;
            if (Math.abs(z) > threshold) {
                result.add(new Anomaly(i, values[i], z));
            }
        }
        return result;
    }

Розмір ефекту δ Кліффа:

    public static double cliffsDelta(List<Double> a, List<Double> b) {
        long sum = 0;
        for (double x : a) {
            for (double y : b) {
                sum += (long) Math.signum(x - y);
            }
        }
        return (double) sum / ((long) a.size() * b.size());
    }

## 2.9 Фрагменти коду адміністрування

Зміна ролі, блокування та видалення користувача:

    @Transactional
    public UserView changeRole(UUID adminId, UUID userId, Role role) {
        User user = target(adminId, userId);
        if (role != Role.ADMIN) {
            keepLastAdmin(user);
        }
        user.setRole(role);
        audit.log(adminId, "ROLE_" + role, userId.toString());
        return UserView.of(user);
    }
    @Transactional
    public UserView setBlocked(UUID adminId, UUID userId, boolean blocked) {
        User user = target(adminId, userId);
        if (blocked) {
            keepLastAdmin(user);
        }
        user.setBlocked(blocked);
        audit.log(adminId, blocked ? "USER_BLOCKED" : "USER_UNBLOCKED", userId.toString());
        return UserView.of(user);
    }
    /** Видалення облікового запису; пов'язані дані прибирає ON DELETE CASCADE. */
    @Transactional
    public void delete(UUID adminId, UUID userId) {
        User user = target(adminId, userId);
        keepLastAdmin(user);
        users.delete(user);
        audit.log(adminId, "USER_DELETED", userId.toString());
    }

Відновлення з резервної копії:

    @Transactional
    public RestoreResult restore(String name) {
        Document doc = parse(download(name));
        Set<String> excluded = new HashSet<>(jdbc.queryForList(
                "SELECT user_id::text FROM deletion_requests WHERE requested_at > ? "
                        + "UNION SELECT user_id::text FROM consent_history "
                        + "WHERE NOT granted AND changed_at > ?",
                String.class, Timestamp.from(doc.createdAt()), Timestamp.from(doc.createdAt())));
        audit.findByActionAndAtAfter("USER_DELETED", doc.createdAt())
                .forEach(a -> excluded.add(a.getTarget()));
        Map<String, List<Map<String, Object>>> tables = BackupFilter.exclude(doc.tables(), excluded);
        int added = 0;
        for (String t : TABLES) {
            List<Map<String, Object>> rows = tables.getOrDefault(t, List.of());
            if (rows.isEmpty()) {
                continue;
            }
            added += jdbc.update("INSERT INTO " + t + " OVERRIDING SYSTEM VALUE SELECT * FROM "
                    + "json_populate_recordset(null::" + t + ", ?::json) ON CONFLICT DO NOTHING",
                    write(rows));
        }
        for (String t : IDENTITY) {
            jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('" + t + "', 'id'), "
                    + "coalesce((SELECT max(id) FROM " + t + "), 0) + 1, false)", Long.class);
        }
        enforceConsents();
        return new RestoreResult(name, added);
    }

## 2.10 Правила аналізу та рефакторингу коду

Застосовані прийоми рефакторингу \[4\] наведено в таблиці 2.

Таблиця 2 – Застосовані прийоми рефакторингу

| **Проблема**                           | **Прийом**                                  | **Приклад у проєкті**                                 |
|----------------------------------------|---------------------------------------------|-------------------------------------------------------|
| обчислення змішані з доступом до даних | Extract Class                               | TrendCalculator, AnomalyDetector, TagImpactCalculator |
| повторювані перевірки                  | Extract Method                              | target, keepLastAdmin в AdminUserService              |
| числа без назви                        | Replace Magic Number with Symbolic Constant | MIN_POINTS, ALPHA, SCALE                              |
| рядкові ключі параметрів               | Replace Type Code with Class                | перелік SystemSettingKey з межами значень             |

Назви записано в стилі Java (PascalCase для класів, camelCase для методів, UPPER_CASE для констант). Коментарі пояснюють призначення, формули та обмеження \[1\]. Помилки обробляє спільний GlobalExceptionHandler.

## 2.11 Перевірка роботи

Виконано 45 модульних тестів (mvn test), помилок немає. Для демонстрації запитів API призначено сценарій scripts/lab3-demo.ps1: 18 кроків від реєстрації до журналу дій адміністратора. Результати кожного кроку наведено нижче.

Реєстрація, згоду на обробку даних і 20 записів щоденника виконано успішно.

Сервер визначає напрям тренду, зміну за тиждень і p-значення.

Оцінки згруповано за тижнями.

Порівнюються дні з тегом і без нього.

День із різко низькою оцінкою визначено як незвичний.

Та сама примітка повертається українською та англійською.

Запит без токена отримує 401, звичайний користувач на запиті адміністратора – 403.

Адміністратор бачить перелік користувачів і лічильники системи.

Блокування діє одразу, навіть на раніше виданий токен.

Адміністратор не може заблокувати сам себе (409).

Параметри бізнес-логіки змінюються без перезапуску.

Значення поза межами відхиляється (400), попередні налаштування відновлюються імпортом.

Файл копії зашифрований.

Видалену на сервері копію імпортовано з файла.

Видалений користувач не повертається.

Виконано очищення сенсорних пакетів і перерахунок агрегатів.

Сервер показує строк дії та стан переданого сертифіката.

Кожна адміністративна дія записується в журнал.

# 3 ВИСНОВКИ

Реалізовано бізнес-логіку MoodTrace: визначення тренду самооцінки за методами Тейла–Сена та Манна–Кендалла, пошук незвичних днів, оцінювання зв’язку тегів із настроєм і тижневі підсумки. Додано адміністрування користувачів і параметрів, зашифроване резервне копіювання, обслуговування, перевірку сертифікатів та журнал дій. Роботу перевірено модульними тестами. Серверна частина готова до розробки клієнта в наступній лабораторній роботі.

# СПИСОК ВИКОРИСТАНИХ ДЖЕРЕЛ

1\. Мартін Р. Чистий код: створення і рефакторинг за допомогою AGILE. – Фабула, 2019. – 416 с.

2\. Cwalina K., Abrams B. Framework Design Guidelines. – Addison-Wesley Professional, 2009. – 436 p.

3\. McConnell S. Code Complete. – Microsoft Press, 2004. – 952 p.

4\. Fowler M. Refactoring: Improving the Design of Existing Code. – Addison-Wesley Professional, 1999. – 464 p.

5\. Regulation (EU) 2016/679 (General Data Protection Regulation). – Official Journal of the European Union. – L 119, 04.05.2016.

# ДОДАТОК А

powershell -ExecutionPolicy Bypass -File .\scripts\lab3-demo.ps1

# ДОДАТОК Б

GitHub репозиторій

https://github.com/NureShevtsovMykhailo/ark-pzpi-24-4-shevtsov-mykhailo/tree/main/Lab3
