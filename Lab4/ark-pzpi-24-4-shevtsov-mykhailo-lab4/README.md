МІНІСТЕРСТВО ОСВІТИ І НАУКИ УКРАЇНИ

Харківський національний університет радіоелектроніки

Факультет комп’ютерних наук

Кафедра програмної інженерії

ЗВІТ

до лабораторної роботи № 4

з дисципліни «Аналіз та рефакторинг коду»

на тему «Розробка IoT клієнта (бізнес-логіки та функцій налаштування)»

Виконав:

ст. гр. ПЗПІ-24-4

Шевцов Михайло Дмитрович

Перевірив:

асистент кафедри ПІ, доктор філософії

Дашенков Дмитро Сергійович

Харків 2026

# 1 ЗАВДАННЯ

Розробити будову програмного забезпечення IoT-клієнта системи MoodTrace, реалізувати його бізнес-логіку та функції налаштування, побудувати UML-діаграми прецедентів і діяльності, перевірити роботу клієнта та його взаємодію із сервером.

# 2 ОПИС ВИКОНАНОЇ РОБОТИ

## 2.1 Інженерні рішення

IoT-клієнт – прототип носимого трекера на платі ESP32 з акселерометром MPU-6050. Прошивку написано мовою C++ (фреймворк Arduino, PlatformIO), роботу пристрою змодельовано в симуляторі Wokwi для VS Code. Серверна частина – застосунок MoodTrace з лабораторної роботи № 3.

Таблиця 1 – Склад апаратної моделі

| Елемент | Вивід ESP32 | Призначення |
|---|---|---|
| MPU-6050 | GPIO 21, 22 (I2C) | вимірювання прискорення |
| перемикач | GPIO 27 | імітація контакту зі шкірою |
| потенціометр | GPIO 34 | імітація пульсу 45–180 уд/хв |
| кнопка | GPIO 14 | початок і завершення сесії |
| світлодіод | GPIO 2 | індикація стану |

Для обміну з сервером використано Wi-Fi та HTTP із даними у форматі JSON. Клієнт входить за обліковим записом і передає токен JWT у кожному запиті, а цілісність пакета перевіряється контрольною сумою CRC32. Час синхронізується за протоколом NTP. У Vision & Scope передачу передбачено через Bluetooth і телефон, але Wokwi не моделює Bluetooth, тому в прототипі пристрій звертається до сервера напряму по Wi-Fi.

## 2.2 Будова програмного забезпечення

- lib/moodlogic/signal_logic – математична обробка сигналів, не залежить від мережі та датчиків;

- lib/moodlogic/packet – формування пакета, JSON і CRC32;

- src/api – вхід на сервер, сесії та надсилання пакетів;

- src/settings – зберігання налаштувань в енергонезалежній пам’яті;

- src/main.cpp – стани пристрою, датчики, кнопка, індикація та команди.

Пристрій має стани IDLE, STARTING, RECORDING і STOPPING. Зчитування датчиків виконується в основному циклі, а мережевий обмін – в окремій задачі FreeRTOS, тому очікування відповіді сервера не зупиняє вимірювання. Задачі обмінюються пакетами через чергу на 12 пакетів (2 хвилини даних). Світлодіод горить під час запису, повільно блимає за відсутності контакту та швидко – під час відкриття або закриття сесії.

## 2.3 Діаграма прецедентів

Дії користувача та взаємодію клієнта із зовнішніми системами показано на рисунку 1. Команди start і stop виконують ту саму дію, що й кнопка сесії.

![Рисунок 1](docs/fig01.png)

Рисунок 1 – UML-діаграма прецедентів IoT-клієнта

## 2.4 Бізнес-логіка та математичні методи

Акселерометр опитується з частотою 25 Гц, дані обробляються вікнами по 10 секунд (250 вимірів). Для кожного виміру обчислюється модуль прискорення (1), а інтенсивність руху вікна визначається його стандартним відхиленням (2).

mᵢ = √(axᵢ² + ayᵢ² + azᵢ²)      (1)

σ = √( Σ(mᵢ − m̄)² / N )      (2)

Рух класифікується за порогами: REST, якщо σ \< 0,05 g; LIGHT, якщо 0,05 g ≤ σ \< 0,20 g; ACTIVE, якщо σ ≥ 0,20 g. Крок фіксується, коли відхилення модуля від середнього перевищує поріг 0,15 g і від попереднього кроку минуло щонайменше 0,28 с (7 вимірів). Наступний крок можливий після спаду відхилення нижче третини порогу.

Контакт і пульс зчитуються раз на секунду. Якість контакту визначається часткою секунд із контактом (3); вікно вважається якісним, якщо q ≥ 0,6. Пульс вікна – медіана ненульових значень, тому поодинокий викид майже не впливає на результат.

q = k / n      (3)

Обчислення на пристрої дають користувачу миттєвий результат. На сервер передаються необроблені виміри, тому сервер обчислює свої показники самостійно.

## 2.5 Алгоритм роботи під час сесії

Послідовність дій під час сесії показано на рисунку 2.

![Рисунок 2](docs/fig02.png)

Рисунок 2 – UML-діаграма діяльності IoT-клієнта

## 2.6 Функції налаштування

Налаштування вводяться командами через монітор порту, зберігаються в пам’яті Preferences і змінюються лише тоді, коли сесію зупинено.

Таблиця 2 – Команди та параметри пристрою

| Команда або параметр | Призначення |
|---|---|
| status | стан пристрою та поточні налаштування |
| set \<ключ> \<значення> | зміна параметра |
| reset | повернення стандартних значень |
| ssid, wifipass | параметри Wi-Fi |
| url, email, password, device | сервер, обліковий запис, назва пристрою |
| rest, active | пороги активності: 0 \< rest \< active ≤ 2 g |
| step | поріг кроку: від 0,05 до 2 g |
| quality | мінімальна якість контакту: від 0,1 до 1 |
| start, stop | керування сесією |
| selftest | перевірка бізнес-логіки |
| net on/off, shake on/off | імітація втрати зв’язку та ходьби |

## 2.7 Взаємодія з сервером

Таблиця 3 – Запити IoT-клієнта

| Метод і шлях | Призначення |
|---|---|
| POST /api/auth/login | вхід, отримання JWT |
| POST /api/sessions | відкриття сесії носіння |
| POST /api/sessions/{id}/packets | передача пакета |
| POST /api/sessions/{id}/stop | завершення сесії |

Пакет містить номер, час початку, 250 трійок прискорення, по 10 значень контакту й пульсу та CRC32. Відповіді 200 і 201 означають, що пакет прийнято. Після 401 клієнт повторно входить на сервер. Пакет із помилкою 400 або 422 відкидається, відповіді 404 і 409 завершують сесію, а за інших помилок відправлення повторюється. Якщо черга заповнена, видаляється найстаріший пакет.

## 2.8 Фрагменти коду бізнес-логіки

Стандартне відхилення та підрахунок кроків:

```cpp
// Population standard deviation (the same formula as on the server).
float stdDev(const float* v, size_t n) {
    if (n == 0) return 0.0f;
    double sum = 0;
    for (size_t i = 0; i < n; i++) sum += v[i];
    double mean = sum / n;
    double sq = 0;
    for (size_t i = 0; i < n; i++) sq += (v[i] - mean) * (v[i] - mean);
    return static_cast<float>(sqrt(sq / n));
}

// Peak detector with hysteresis and a 0.3 s dead time between steps.
int countSteps(const float* m, size_t n, float threshold) {
    if (n == 0) return 0;
    double sum = 0;
    for (size_t i = 0; i < n; i++) sum += m[i];
    float mean = static_cast<float>(sum / n);

    const int deadTime = SAMPLE_HZ * 3 / 10;
    int steps = 0;
    int last = -deadTime;
    bool armed = true;
    for (size_t i = 0; i < n; i++) {
        float d = m[i] - mean;
        if (armed && d > threshold && static_cast<int>(i) - last >= deadTime) {
            steps++;
            last = static_cast<int>(i);
            armed = false;
        } else if (d < threshold / 3) {
            armed = true;
        }
    }
    return steps;
}
```

Медіана пульсу:

```cpp
// Median of non-zero readings: a single spike does not change the result.
int medianPulse(const uint16_t* hr, size_t n) {
    uint16_t v[FLAGS_PER_PACKET];
    size_t k = 0;
    for (size_t i = 0; i < n && k < FLAGS_PER_PACKET; i++) {
        if (hr[i] == 0) continue;
        size_t j = k++;
        while (j > 0 && v[j - 1] > hr[i]) {
            v[j] = v[j - 1];
            j--;
        }
        v[j] = hr[i];
    }
    if (k == 0) return 0;
    return k % 2 ? v[k / 2] : (v[k / 2 - 1] + v[k / 2]) / 2;
}
```

Аналіз вікна даних:

```cpp
Analysis analyze(const float accel[][3], size_t samples, const uint8_t* contact,
                 const uint16_t* hr, size_t flags, const Thresholds& t) {
    static float m[SAMPLES_PER_PACKET];  // used by the sampling loop only
    if (samples > SAMPLES_PER_PACKET) samples = SAMPLES_PER_PACKET;
    for (size_t i = 0; i < samples; i++) m[i] = magnitude(accel[i]);

    Analysis r;
    r.motion = stdDev(m, samples);
    r.steps = countSteps(m, samples, t.step);
    r.contactQuality = contactQuality(contact, flags);
    r.pulse = medianPulse(hr, flags);
    r.activity = classify(r.motion, t);
    r.goodQuality = r.contactQuality >= t.quality - 1e-6f;
    return r;
}
```

Контрольна сума пакета:

```cpp
uint32_t packetCrc(const Packet& p) {
    uint32_t crc = 0;
    crc = crcBig(crc, p.seq, 4);
    crc = crcBig(crc, static_cast<uint64_t>(p.startTs), 8);
    for (int i = 0; i < SAMPLES_PER_PACKET; i++) {
        for (int j = 0; j < 3; j++) {
            uint32_t bits;
            memcpy(&bits, &p.accel[i][j], sizeof(bits));
            crc = crcBig(crc, bits, 4);
        }
    }
    crc = crc32Update(crc, p.contact, FLAGS_PER_PACKET);
    for (int i = 0; i < FLAGS_PER_PACKET; i++) crc = crcBig(crc, p.hr[i], 2);
    return crc;
}
```

## 2.9 Фрагменти коду налаштування

Зміна параметра з перевіркою:

```cpp
bool applySetting(Settings& s, const String& key, const String& value) {
    Settings n = s;
    if (value.length() == 0 || value.length() > 100) return false;
    if (key == "ssid") n.ssid = value;
    else if (key == "wifipass") n.wifiPass = value;
    else if (key == "url") {
        if (!value.startsWith("http://") && !value.startsWith("https://")) return false;
        n.url = value;
    } else if (key == "email") n.email = value;
    else if (key == "password") n.password = value;
    else if (key == "device") n.device = value;
    else if (key == "rest") n.th.rest = value.toFloat();
    else if (key == "active") n.th.active = value.toFloat();
    else if (key == "step") n.th.step = value.toFloat();
    else if (key == "quality") n.th.quality = value.toFloat();
    else return false;
    if (!mood::validThresholds(n.th)) return false;
    s = n;
    saveSettings(s);
    return true;
}
```

Перевірка меж порогів:

```cpp
bool validThresholds(const Thresholds& t) {
    return t.rest > 0 && t.rest < t.active && t.active <= 2.0f && t.step >= 0.05f &&
           t.step <= 2.0f && t.quality >= 0.1f && t.quality <= 1.0f;
}
```

Завантаження збережених налаштувань:

```cpp
void loadSettings(Settings& s) {
    Preferences p;
    p.begin(NS, false);
    s.ssid = p.getString("ssid", s.ssid);
    s.wifiPass = p.getString("wifipass", s.wifiPass);
    s.url = p.getString("url", s.url);
    s.email = p.getString("email", s.email);
    s.password = p.getString("password", s.password);
    s.device = p.getString("device", s.device);
    s.th.rest = p.getFloat("rest", s.th.rest);
    s.th.active = p.getFloat("active", s.th.active);
    s.th.step = p.getFloat("step", s.th.step);
    s.th.quality = p.getFloat("quality", s.th.quality);
    p.end();
}
```

## 2.10 Правила аналізу та рефакторингу коду

Таблиця 4 – Застосовані прийоми рефакторингу

| Проблема | Прийом | Приклад у проєкті |
|---|---|---|
| обчислення змішані з роботою з пристроєм | Extract Class (модуль) | signal_logic, packet, api, settings |
| числа без назви | Replace Magic Number with Symbolic Constant | SAMPLE_HZ, SAMPLES_PER_PACKET, BUFFER_PACKETS |
| стани як числа | Replace Type Code with Class | enum class State, Activity |
| повторення входу в запитах | Extract Method | Api::authorized |

## 2.11 Перевірка роботи

Перевірку виконано в симуляторі Wokwi з запущеним сервером MoodTrace.

Прошивку зібрано та запущено, схему пристрою показано в симуляторі (рисунок 3).

![Рисунок 3](docs/fig03.png)

Рисунок 3 – Модель пристрою в симуляторі Wokwi

Команда selftest виконує 7 перевірок: CRC32, відсутність руху, підрахунок кроків, класифікацію, якість контакту, медіану пульсу та відхилення неправильних порогів (рисунок 4).

![Рисунок 4](docs/fig04.png)

Рисунок 4 – Самоперевірка бізнес-логіки

Команда status показує стан пристрою та налаштування (рисунок 5).

![Рисунок 5](docs/fig05.png)

Рисунок 5 – Стан і налаштування пристрою

Допустиме значення порогу зберігається, а значення поза межами відхиляється (рисунок 6).

![Рисунок 6](docs/fig06.png)

Рисунок 6 – Зміна та перевірка налаштувань

Команда reset повертає стандартні значення (рисунок 7).

![Рисунок 7](docs/fig07.png)

Рисунок 7 – Відновлення стандартних налаштувань

Під час імітації ходьби клієнт визначає активність і кроки та передає пакети на сервер (рисунок 8).

![Рисунок 8](docs/fig08.png)

Рисунок 8 – Обробка даних і передача пакетів

Без зв’язку пакети накопичуються в черзі та надсилаються після його відновлення (рисунок 9).

![Рисунок 9](docs/fig09.png)

Рисунок 9 – Буферизація під час втрати зв’язку

Команда stop завершує сесію на сервері (рисунок 10).

![Рисунок 10](docs/fig10.png)

Рисунок 10 – Завершення сесії

Отримання даних сервером перевірено сценарієм check-server.ps1 (рисунок 11).

![Рисунок 11](docs/fig11.png)

Рисунок 11 – Дані клієнта на сервері

## 2.12 Обмеження прототипу

- контакт зі шкірою імітується перемикачем, а пульс – потенціометром замість датчика MAX30102;

- передача виконується по Wi-Fi напряму, без телефона та Bluetooth;

- буфер вміщує 12 пакетів замість 60, передбачених у Vision & Scope;

- індикацію заряду акумулятора не реалізовано; самодіагностика датчика обмежена повідомленням, якщо MPU-6050 не знайдено під час запуску.

# 3 ВИСНОВКИ

Розроблено прототип IoT-клієнта системи MoodTrace на ESP32. Реалізовано визначення інтенсивності руху, класифікацію активності, підрахунок кроків, оцінювання якості контакту та медіани пульсу, функції налаштування з перевіркою значень, буферизацію та передачу пакетів із CRC32 на сервер. Роботу клієнта перевірено в симуляторі Wokwi разом із серверною частиною. Подальший розвиток – реальний датчик пульсу, передача через Bluetooth і контроль заряду.

# СПИСОК ВИКОРИСТАНИХ ДЖЕРЕЛ

1\. Мартін Р. Чистий код: створення і рефакторинг за допомогою AGILE. – Фабула, 2019. – 416 с.

2\. Fowler M. Refactoring: Improving the Design of Existing Code. – Addison-Wesley Professional, 1999. – 464 p.

3\. McConnell S. Code Complete. – Microsoft Press, 2004. – 952 p.

4\. ESP32 Series Datasheet. – Espressif Systems.

5\. Wokwi Documentation. – URL: https://docs.wokwi.com

# ДОДАТОК А

Запуск та перевірка:

```powershell
docker compose up -d
mvn spring-boot:run
powershell -ExecutionPolicy Bypass -File .\scripts\setup-demo.ps1
# PlatformIO: Build; Wokwi: Start Simulator
pio device monitor --port rfc2217://localhost:4000 --baud 115200 --echo
powershell -ExecutionPolicy Bypass -File .\scripts\check-server.ps1
```

# ДОДАТОК Б

GitHub репозиторій

https://github.com/NureShevtsovMykhailo/ark-pzpi-24-4-shevtsov-mykhailo/tree/main/Lab4
