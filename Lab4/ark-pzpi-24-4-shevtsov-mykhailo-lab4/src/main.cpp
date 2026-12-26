// MoodTrace wearable tracker (ESP32 + MPU-6050), laboratory work 4.
// loop() reads sensors and runs the business logic, networkTask() talks to the server.
#include <Arduino.h>
#include <WiFi.h>
#include <Wire.h>
#include <sys/time.h>

#include "api.h"
#include "packet.h"
#include "settings.h"
#include "signal_logic.h"

static const int PIN_BUTTON = 14, PIN_LED = 2, PIN_CONTACT = 27, PIN_PULSE = 34;
static const uint8_t IMU = 0x68;
static const int BUFFER_PACKETS = 12;  // 2 minutes without a connection

enum class State { IDLE, STARTING, RECORDING, STOPPING };

static Settings cfg;
static Api api(cfg);
static volatile State state = State::IDLE;
static volatile bool netEnabled = true;
static volatile bool abortSession = false;
static QueueHandle_t queue;
static String sessionId;  // owned by the network task

static mood::Packet* current = nullptr;
static int sample = 0;
static uint32_t nextSeq = 0;
static int64_t lastStart = 0;
static uint32_t sent = 0, dropped = 0;
static bool shake = false;
static bool contactNow = true;

static int64_t nowMs() {
    timeval tv;
    gettimeofday(&tv, nullptr);
    return static_cast<int64_t>(tv.tv_sec) * 1000 + tv.tv_usec / 1000;
}

static bool timeReady() { return time(nullptr) > 1700000000; }

static const char* stateName() {
    switch (state) {
        case State::IDLE: return "IDLE";
        case State::STARTING: return "STARTING";
        case State::RECORDING: return "RECORDING";
        default: return "STOPPING";
    }
}

// ---------- sensors ----------

static void imuBegin() {
    Wire.begin(21, 22);
    Wire.beginTransmission(IMU);
    Wire.write(0x6B);  // power management: wake up
    Wire.write(0);
    if (Wire.endTransmission() != 0) Serial.println("[imu] MPU-6050 not found");
}

// Acceleration in g (range +-2 g).
static bool imuRead(float a[3]) {
    Wire.beginTransmission(IMU);
    Wire.write(0x3B);
    if (Wire.endTransmission(false) != 0 || Wire.requestFrom(IMU, (uint8_t)6) != 6) return false;
    for (int i = 0; i < 3; i++) {
        uint8_t hi = Wire.read();
        uint8_t lo = Wire.read();
        int16_t raw = static_cast<int16_t>((hi << 8) | lo);
        a[i] = raw / 16384.0f;
    }
    return true;
}

static uint16_t readPulse() {
    return static_cast<uint16_t>(map(analogRead(PIN_PULSE), 0, 4095, 45, 180));
}

// ---------- session ----------

static void clearPacket() {
    free(current);
    current = nullptr;
    sample = 0;
}

static void startRequest() {
    if (state != State::IDLE) {
        Serial.printf("[session] cannot start in state %s\r\n", stateName());
        return;
    }
    Serial.println("[session] starting...");
    state = State::STARTING;
}

static void stopRequest() {
    if (state == State::STARTING) {
        state = State::IDLE;
        Serial.println("[session] start cancelled");
    } else if (state == State::RECORDING) {
        clearPacket();  // an unfinished 10 s packet is discarded
        state = State::STOPPING;
        Serial.println("[session] recording stopped, sending the rest...");
    }
}

static void finishPacket() {
    mood::Analysis r = mood::analyze(current->accel, mood::SAMPLES_PER_PACKET, current->contact,
                                     current->hr, mood::FLAGS_PER_PACKET, cfg.th);
    Serial.printf("[logic] seq=%u motion=%.3f g activity=%s steps=%d contact=%.0f%% %s pulse=%d\r\n",
                  (unsigned)current->seq, r.motion, mood::activityName(r.activity), r.steps,
                  r.contactQuality * 100, r.goodQuality ? "OK" : "LOW", r.pulse);

    if (xQueueSend(queue, &current, 0) != pdTRUE) {  // buffer is full: drop the oldest
        mood::Packet* old = nullptr;
        if (xQueueReceive(queue, &old, 0) == pdTRUE) {
            free(old);
            dropped++;
        }
        if (xQueueSend(queue, &current, 0) != pdTRUE) free(current);
    }
    current = nullptr;
    sample = 0;
}

static void takeSample() {
    if (!current) {
        current = static_cast<mood::Packet*>(calloc(1, sizeof(mood::Packet)));
        if (!current) {
            Serial.println("[memory] no space for a packet");
            return;
        }
        current->seq = nextSeq++;
        lastStart = max(lastStart + 10000, nowMs());
        current->startTs = lastStart;
    }

    float* a = current->accel[sample];
    if (!imuRead(a)) a[0] = a[1] = a[2] = 0;
    if (shake) a[2] += 0.45f * sinf(2 * PI * 2.0f * sample / mood::SAMPLE_HZ);  // simulated walking
    for (int i = 0; i < 3; i++) {
        if (a[i] == 0.0f) a[i] = 0.0f;  // no negative zero: it would break the CRC
    }

    if (sample % mood::SAMPLE_HZ == 0) {
        int second = sample / mood::SAMPLE_HZ;
        current->contact[second] = contactNow ? 1 : 0;
        current->hr[second] = contactNow ? readPulse() : 0;
    }

    if (++sample >= mood::SAMPLES_PER_PACKET) finishPacket();
}

// ---------- network ----------

static void handleSend(mood::Packet*& pending) {
    int code = api.sendPacket(sessionId, *pending);
    Serial.printf("[api] packet seq=%u -> %d\r\n", (unsigned)pending->seq, code);
    if (code == 200 || code == 201) {
        sent++;
    } else if (code == 404 || code == 409) {
        abortSession = true;  // the session no longer exists on the server
    } else if (code == 400 || code == 422) {
        dropped++;
    } else {
        if (code == 403) Serial.println("[api] check the MOTION consent");
        vTaskDelay(pdMS_TO_TICKS(3000));
        return;  // keep the packet and try again
    }
    free(pending);
    pending = nullptr;
}

static void networkTask(void*) {
    mood::Packet* pending = nullptr;
    for (;;) {
        vTaskDelay(pdMS_TO_TICKS(200));
        if (!netEnabled || WiFi.status() != WL_CONNECTED) continue;

        if (state == State::STARTING) {
            if (!timeReady()) continue;
            String id;
            int code = api.startSession(id);
            Serial.printf("[api] start session -> %d\r\n", code);
            if (state != State::STARTING) {  // cancelled while waiting
                if (code == 201) api.stopSession(id);
            } else if (code == 201 && id.length()) {
                sessionId = id;
                nextSeq = 0;
                sent = dropped = 0;
                state = State::RECORDING;
                Serial.println("[session] recording, id=" + id);
            } else if (code > 0) {
                if (code == 403) Serial.println("[api] MOTION consent is required");
                if (code == 409) Serial.println("[api] an active session exists: run setup-demo.ps1");
                state = State::IDLE;
            } else {
                vTaskDelay(pdMS_TO_TICKS(3000));
            }
            continue;
        }

        if (!pending) xQueueReceive(queue, &pending, 0);
        if (pending && !abortSession) {
            handleSend(pending);
        } else if (abortSession) {
            free(pending);
            pending = nullptr;
        } else if (state == State::STOPPING) {
            int code = api.stopSession(sessionId);
            Serial.printf("[api] stop session -> %d\r\n", code);
            if (code == 200 || code == 404 || code == 409) {
                Serial.printf("[session] closed, sent=%u dropped=%u\r\n", (unsigned)sent, (unsigned)dropped);
                state = State::IDLE;
            } else {
                vTaskDelay(pdMS_TO_TICKS(3000));
            }
        }
    }
}

// ---------- self test and commands ----------

static void check(const char* name, bool ok, int& failed) {
    Serial.printf("  [%s] %s\r\n", ok ? "PASS" : "FAIL", name);
    if (!ok) failed++;
}

static void selfTest() {
    int failed = 0;
    mood::Thresholds t;

    float flat[mood::SAMPLES_PER_PACKET];
    float walk[mood::SAMPLES_PER_PACKET];
    for (int i = 0; i < mood::SAMPLES_PER_PACKET; i++) {
        flat[i] = 1.0f;
        walk[i] = 1.0f + 0.4f * sinf(2 * PI * 2.0f * i / mood::SAMPLE_HZ);
    }
    check("CRC32 reference value", mood::crc32Update(0, (const uint8_t*)"123456789", 9) == 0xCBF43926u, failed);
    check("no motion: deviation is 0", mood::stdDev(flat, mood::SAMPLES_PER_PACKET) == 0.0f, failed);
    int steps = mood::countSteps(walk, mood::SAMPLES_PER_PACKET, t.step);
    check("walking 2 Hz for 10 s: about 20 steps", steps >= 19 && steps <= 21, failed);
    check("walking is classified as ACTIVE",
          mood::classify(mood::stdDev(walk, mood::SAMPLES_PER_PACKET), t) == mood::Activity::ACTIVE, failed);
    uint8_t six[10] = {1, 1, 1, 1, 1, 1, 0, 0, 0, 0};
    check("contact quality 60%", fabsf(mood::contactQuality(six, 10) - 0.6f) < 0.001f, failed);
    uint16_t hr[5] = {70, 72, 0, 180, 71};
    check("median pulse ignores zeros and spikes", mood::medianPulse(hr, 5) == 71 || mood::medianPulse(hr, 5) == 72, failed);
    mood::Thresholds wrong;
    wrong.rest = 0.5f;
    check("wrong thresholds are rejected", !mood::validThresholds(wrong), failed);
    Serial.printf("Self test finished, failed: %d\r\n", failed);
}

static void printStatus() {
    Serial.printf("state=%s net=%s wifi=%s time=%s buffered=%u sent=%u dropped=%u contact=%d shake=%d\r\n",
                  stateName(), netEnabled ? "on" : "off",
                  WiFi.status() == WL_CONNECTED ? "connected" : "no",
                  timeReady() ? "ok" : "waiting",
                  (unsigned)uxQueueMessagesWaiting(queue), (unsigned)sent, (unsigned)dropped,
                  contactNow, shake);
    printSettings(cfg);
}

static void command(String line) {
    line.trim();
    if (line == "help") {
        Serial.println("status | start | stop | selftest | net on|off | shake on|off | set <key> <value> | reset");
        Serial.println("keys: ssid wifipass url email password device rest active step quality");
    } else if (line == "status") printStatus();
    else if (line == "start") startRequest();
    else if (line == "stop") stopRequest();
    else if (line == "selftest") {
        if (state == State::IDLE) selfTest();
        else Serial.println("stop the session first");
    } else if (line == "net off" || line == "net on") {
        netEnabled = line == "net on";
        Serial.printf("[net] %s\r\n", netEnabled ? "on" : "off (connection loss is simulated)");
    } else if (line == "shake on" || line == "shake off") {
        shake = line == "shake on";
        Serial.printf("[sim] walking %s\r\n", shake ? "on" : "off");
    } else if (line.startsWith("set ") || line == "reset") {
        if (state != State::IDLE) {
            Serial.println("settings can be changed only when the session is stopped");
        } else if (line == "reset") {
            resetSettings(cfg);
            api.forgetToken();
            Serial.println("settings restored to defaults");
        } else {
            int space = line.indexOf(' ', 4);
            if (space > 0 && applySetting(cfg, line.substring(4, space), line.substring(space + 1))) {
                api.forgetToken();
                if (line.startsWith("set ssid") || line.startsWith("set wifipass")) {
                    WiFi.begin(cfg.ssid.c_str(), cfg.wifiPass.c_str());
                }
                Serial.println("saved");
            } else {
                Serial.println("unknown key or wrong value");
            }
        }
    } else if (line.length()) {
        Serial.println("unknown command, type help");
    }
}

static void readSerial() {
    static String line;
    while (Serial.available()) {
        char c = Serial.read();
        if (c == '\n' || c == '\r') {
            if (line.length()) command(line);
            line = "";
        } else if (line.length() < 150) {
            line += c;
        }
    }
}

static void readButton() {
    static bool stable = HIGH, last = HIGH;
    static uint32_t changed = 0;
    bool now = digitalRead(PIN_BUTTON);
    if (now != last) {
        last = now;
        changed = millis();
    }
    if (millis() - changed > 40 && now != stable) {
        stable = now;
        if (stable == LOW) {
            if (state == State::IDLE) startRequest();
            else stopRequest();
        }
    }
}

// Off: idle. On: recording. Slow blink: bad contact. Fast blink: waiting for the server.
static void updateLed() {
    bool slow = (millis() / 500) % 2, fast = (millis() / 150) % 2;
    bool on = false;
    if (state == State::RECORDING) on = contactNow ? true : slow;
    else if (state != State::IDLE) on = fast;
    digitalWrite(PIN_LED, on);
}

void setup() {
    Serial.begin(115200);
    pinMode(PIN_BUTTON, INPUT_PULLUP);
    pinMode(PIN_CONTACT, INPUT);
    pinMode(PIN_LED, OUTPUT);
    loadSettings(cfg);
    imuBegin();
    WiFi.begin(cfg.ssid.c_str(), cfg.wifiPass.c_str(), 6);
    configTime(0, 0, "pool.ntp.org", "time.google.com");
    queue = xQueueCreate(BUFFER_PACKETS, sizeof(mood::Packet*));
    xTaskCreatePinnedToCore(networkTask, "network", 12288, nullptr, 1, nullptr, 0);
    Serial.println("\r\nMoodTrace tracker ready. Press the button to start a session, type help.");
}

void loop() {
    static uint32_t nextSample = 0;
    readSerial();
    readButton();
    contactNow = digitalRead(PIN_CONTACT) == HIGH;
    updateLed();

    if (abortSession) {
        clearPacket();
        mood::Packet* p;
        while (xQueueReceive(queue, &p, 0) == pdTRUE) free(p);
        state = State::IDLE;
        abortSession = false;
        Serial.println("[session] closed by the server");
    }

    if (state == State::RECORDING && static_cast<int32_t>(millis() - nextSample) >= 0) {
        // 25 Hz without drift; after a long pause start counting anew
        nextSample = millis() - nextSample > 200 ? millis() + 40 : nextSample + 40;
        takeSample();
    }
    delay(2);
}