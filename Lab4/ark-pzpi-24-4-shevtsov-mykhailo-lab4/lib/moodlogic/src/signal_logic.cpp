#include "signal_logic.h"

#include <math.h>

namespace mood {

float magnitude(const float a[3]) {
    return sqrtf(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
}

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

float contactQuality(const uint8_t* flags, size_t n) {
    if (n == 0) return 0.0f;
    int good = 0;
    for (size_t i = 0; i < n; i++) good += flags[i] ? 1 : 0;
    return static_cast<float>(good) / n;
}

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

Activity classify(float motion, const Thresholds& t) {
    if (motion < t.rest) return Activity::REST;
    return motion < t.active ? Activity::LIGHT : Activity::ACTIVE;
}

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

bool validThresholds(const Thresholds& t) {
    return t.rest > 0 && t.rest < t.active && t.active <= 2.0f && t.step >= 0.05f &&
           t.step <= 2.0f && t.quality >= 0.1f && t.quality <= 1.0f;
}

const char* activityName(Activity a) {
    switch (a) {
        case Activity::REST: return "REST";
        case Activity::LIGHT: return "LIGHT";
        default: return "ACTIVE";
    }
}

}  // namespace mood
